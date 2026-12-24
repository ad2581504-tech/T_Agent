//! Dosya Gezgini'nde (ya da masaüstünde) seçili öğelerin gerçek yolları.
//! Ekrandaki ad uzantıyı gizleyebilir, boyutu model yanlış okuyabilir; silme
//! denetimi bu yüzden kabuğun kendisine sorar.

use std::path::PathBuf;

use windows::core::{w, Interface};
use windows::Win32::Foundation::HWND;
use windows::Win32::System::Com::{
    CoCreateInstance, CoInitializeEx, CoTaskMemFree, IDispatch, IServiceProvider, CLSCTX_ALL,
    COINIT_MULTITHREADED,
};
use windows::Win32::System::Variant::VARIANT;
use windows::Win32::UI::Shell::{
    IFolderView, IShellBrowser, IShellItemArray, IShellWindows, SID_STopLevelBrowser, ShellWindows,
    CSIDL_DESKTOP, SIGDN_FILESYSPATH, SVGIO_SELECTION, SWC_DESKTOP, SWFO_NEEDDISPATCH,
};
use windows::Win32::UI::WindowsAndMessaging::{
    FindWindowExW, GetAncestor, GetClassNameW, GetForegroundWindow, GA_ROOT,
};

/// Öndeki klasör penceresinde ya da masaüstünde seçili öğeler. Pencere klasör
/// değilse, seçim boşsa ya da bir öğe dosya sisteminde değilse `None`.
pub fn selected_files() -> Option<Vec<PathBuf>> {
    // SAFETY: COM bu iş parçacığında açılır; dönen arayüzler kapsamda bırakılır.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
        let front = GetForegroundWindow();
        let windows: IShellWindows = CoCreateInstance(&ShellWindows, None, CLSCTX_ALL).ok()?;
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
                    .ok()?;
                browser_of(&desktop)?
            }
            _ => return None,
        };
        let view: IFolderView = browser.QueryActiveShellView().ok()?.cast().ok()?;
        let items: IShellItemArray = view.Items(SVGIO_SELECTION).ok()?;
        let count = items.GetCount().ok()?;
        let mut paths = Vec::new();
        for i in 0..count {
            let raw = items
                .GetItemAt(i)
                .ok()?
                .GetDisplayName(SIGDN_FILESYSPATH)
                .ok()?;
            let path = raw.to_string();
            CoTaskMemFree(Some(raw.0 as *const _));
            paths.push(PathBuf::from(path.ok()?));
        }
        (!paths.is_empty()).then_some(paths)
    }
}

/// `top` penceresinin açık sekmesi. Windows 11'de bütün sekmeler aynı üst
/// pencerededir; öndeki sekme ilk `ShellTabWindowClass` çocuğudur.
unsafe fn folder_browser(windows: &IShellWindows, top: HWND) -> Option<IShellBrowser> {
    let tab = FindWindowExW(Some(top), None, w!("ShellTabWindowClass"), None).ok();
    (0..windows.Count().ok()?).find_map(|i| {
        let browser = browser_of(&windows.Item(&VARIANT::from(i)).ok()?)?;
        let hwnd = browser.GetWindow().ok()?;
        (GetAncestor(hwnd, GA_ROOT) == top && tab.is_none_or(|t| t == hwnd)).then_some(browser)
    })
}

unsafe fn browser_of(window: &IDispatch) -> Option<IShellBrowser> {
    window
        .cast::<IServiceProvider>()
        .ok()?
        .QueryService(&SID_STopLevelBrowser)
        .ok()
}
