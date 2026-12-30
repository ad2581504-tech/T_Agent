//! Dosya Gezgini'nde (ya da masaüstünde) seçili öğelerin gerçek yolları.
//! Ekrandaki ad uzantıyı gizleyebilir, boyutu model yanlış okuyabilir; silme
//! denetimi bu yüzden kabuğun kendisine sorar.

use std::path::PathBuf;

use windows::core::{w, Interface, HSTRING};
use windows::Win32::Foundation::HWND;
use windows::Win32::System::Com::{
    CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize, IDispatch, IServiceProvider,
    CLSCTX_ALL, COINIT_APARTMENTTHREADED,
};
use windows::Win32::System::Variant::VARIANT;
use windows::Win32::UI::Shell::{
    FileOperation, IFileOperation, IFolderView, IShellBrowser, IShellItem, IShellItemArray,
    IShellWindows, SHCreateItemFromParsingName, SID_STopLevelBrowser, ShellWindows, CSIDL_DESKTOP,
    FOFX_RECYCLEONDELETE, FOF_ALLOWUNDO, FOF_NOCONFIRMATION, FOF_NOERRORUI, FOF_SILENT,
    FOF_WANTNUKEWARNING, SIGDN_FILESYSPATH, SVGIO_SELECTION, SWC_DESKTOP, SWFO_NEEDDISPATCH,
};
use windows::Win32::UI::WindowsAndMessaging::{
    FindWindowExW, GetAncestor, GetClassNameW, GetForegroundWindow, GA_ROOT,
};

/// Öndeki klasör penceresinde ya da masaüstünde seçili öğeler. Pencere klasör
/// değilse, seçim boşsa ya da bir öğe dosya sisteminde değilse `None`.
pub fn selected_files() -> Option<Vec<PathBuf>> {
    read_selection()
        .inspect_err(|e| tracing::debug!("Gezgin seçimi okunamadı: {e}"))
        .ok()
}

/// [`selected_files`]; okunamadıysa hangi adımda kaldığı. `GetWindow` girdiyle
/// eşzamanlı bir COM çağrısıdır ve MTA'dan yapılamaz (ölçüldü: 0x8001010D);
/// bu yüzden iş kendi STA iş parçacığında yapılır.
pub fn read_selection() -> Result<Vec<PathBuf>, String> {
    // Gezgin takılırsa ajan da takılmasın: süre dolunca "okunamadı" sayılır.
    let (tx, rx) = std::sync::mpsc::channel();
    std::thread::spawn(move || tx.send(read_in_sta()));
    rx.recv_timeout(std::time::Duration::from_secs(3))
        .unwrap_or_else(|e| Err(format!("yanıt yok: {e}")))
}

/// Öğeleri Geri Dönüşüm Kutusu'na taşır. Kutuya sığmayan ya da kutusu
/// olmayan sürücüdeki öğede Windows kalıcı silmeden önce kendisi sorar.
pub fn recycle(paths: &[PathBuf]) -> Result<(), String> {
    let paths = paths.to_vec();
    std::thread::spawn(move || {
        // SAFETY: COM yalnızca bu iş parçacığında açılıp kapanır.
        unsafe {
            CoInitializeEx(None, COINIT_APARTMENTTHREADED)
                .ok()
                .map_err(|e| format!("COM: {e}"))?;
            let r = recycle_in_sta(&paths).map_err(|e| format!("silinemedi: {e}"));
            CoUninitialize();
            r
        }
    })
    .join()
    .unwrap_or_else(|_| Err("silme kesildi".into()))
}

unsafe fn recycle_in_sta(paths: &[PathBuf]) -> windows::core::Result<()> {
    let op: IFileOperation = CoCreateInstance(&FileOperation, None, CLSCTX_ALL)?;
    op.SetOperationFlags(
        FOF_ALLOWUNDO
            | FOFX_RECYCLEONDELETE
            | FOF_WANTNUKEWARNING
            | FOF_NOCONFIRMATION
            | FOF_NOERRORUI
            | FOF_SILENT,
    )?;
    for p in paths {
        // Kabuk `\\?\` önekini tanımaz ve yalnızca ters bölü kabul eder.
        let text = p.to_string_lossy().replace('/', "\\");
        let item: IShellItem =
            SHCreateItemFromParsingName(&HSTRING::from(text.trim_start_matches(r"\\?\")), None)?;
        op.DeleteItem(&item, None)?;
    }
    op.PerformOperations()
}

fn read_in_sta() -> Result<Vec<PathBuf>, String> {
    // SAFETY: COM yalnızca bu iş parçacığında açılıp kapanır; arayüzler
    // `read_open_window` dönerken bırakılmıştır.
    unsafe {
        CoInitializeEx(None, COINIT_APARTMENTTHREADED)
            .ok()
            .map_err(|e| format!("COM: {e}"))?;
        let r = read_open_window();
        CoUninitialize();
        r
    }
}

unsafe fn read_open_window() -> Result<Vec<PathBuf>, String> {
    let at = |step: &'static str| move |e: windows::core::Error| format!("{step}: {e}");
    let front = GetForegroundWindow();
    let windows: IShellWindows =
        CoCreateInstance(&ShellWindows, None, CLSCTX_ALL).map_err(at("ShellWindows"))?;
    let mut class = [0u16; 64];
    let n = GetClassNameW(front, &mut class) as usize;
    let browser = match String::from_utf16_lossy(&class[..n]).as_str() {
        "CabinetWClass" => folder_browser(&windows, front)?,
        "Progman" | "WorkerW" => {
            let mut hwnd = 0i32;
            let desktop = windows
                .FindWindowSW(
                    &VARIANT::from(CSIDL_DESKTOP as i32),
                    &VARIANT::default(),
                    SWC_DESKTOP,
                    &mut hwnd,
                    SWFO_NEEDDISPATCH,
                )
                .map_err(at("masaüstü"))?;
            browser_of(&desktop).map_err(at("masaüstü görünümü"))?
        }
        other => return Err(format!("klasör penceresi değil: {other}")),
    };
    let view = browser.QueryActiveShellView().map_err(at("görünüm"))?;
    let view: IFolderView = view.cast().map_err(at("klasör görünümü"))?;
    let items: IShellItemArray = view.Items(SVGIO_SELECTION).map_err(at("seçim"))?;
    let mut paths = Vec::new();
    for i in 0..items.GetCount().map_err(at("sayı"))? {
        let raw = items
            .GetItemAt(i)
            .and_then(|item| item.GetDisplayName(SIGDN_FILESYSPATH))
            .map_err(at("yol"))?;
        let path = raw.to_string();
        CoTaskMemFree(Some(raw.0 as *const _));
        paths.push(PathBuf::from(path.map_err(|e| e.to_string())?));
    }
    if paths.is_empty() {
        return Err("seçim boş".into());
    }
    Ok(paths)
}

/// `top` penceresinin açık sekmesi. Windows 11'de bütün sekmeler aynı üst
/// pencerededir; öndeki sekme ilk `ShellTabWindowClass` çocuğudur.
unsafe fn folder_browser(windows: &IShellWindows, top: HWND) -> Result<IShellBrowser, String> {
    let tab = FindWindowExW(Some(top), None, w!("ShellTabWindowClass"), None).ok();
    let count = windows
        .Count()
        .map_err(|e| format!("pencere sayısı: {e}"))?;
    let mut seen = format!("önde {top:?}, sekme {tab:?}, {count} pencere");
    for i in 0..count {
        let browser = windows
            .Item(&VARIANT::from(i))
            .and_then(|w| browser_of(&w))
            .and_then(|b| b.GetWindow().map(|h| (b, h)));
        match browser {
            Ok((b, h)) if GetAncestor(h, GA_ROOT) == top && tab.is_none_or(|t| t == h) => {
                return Ok(b)
            }
            Ok((_, h)) => seen.push_str(&format!("; {h:?} kök {:?}", GetAncestor(h, GA_ROOT))),
            Err(e) => seen.push_str(&format!("; {e}")),
        }
    }
    Err(format!("pencere bulunamadı: {seen}"))
}

unsafe fn browser_of(window: &IDispatch) -> windows::core::Result<IShellBrowser> {
    window
        .cast::<IServiceProvider>()?
        .QueryService(&SID_STopLevelBrowser)
}
