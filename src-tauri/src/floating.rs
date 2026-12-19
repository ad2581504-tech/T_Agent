//! Yüzen görev kutusu: görev başlayınca ekranın üstünde açılan şeffaf,
//! her zaman üstte duran küçük pencere (DeskDive'daki "Ask DeskDive to do
//! something…" hapının T-Agent karşılığı). Kullanıcı buraya yazarak göreve
//! ek talimat verir, onay isteklerini yanıtlar, duraklatılan görevi sürdürür
//! ya da durdurur. Pencere ekran yakalamasından gizlenir: model onu görmez.

use tauri::{AppHandle, Manager, WebviewUrl, WebviewWindowBuilder};

/// Pencere etiketi (ön uç `#kutu` adresini açınca kutuyu çizer).
pub const LABEL: &str = "kutu";
const WIDTH: f64 = 640.0;
const HEIGHT: f64 = 84.0;
const TOP_MARGIN: f64 = 14.0;

/// Kutuyu açar (yoksa oluşturur) ve ana pencereyi simge durumuna küçültür;
/// böylece ajan ekranda kendi penceresiyle değil kullanıcının işiyle uğraşır.
pub fn show(app: &AppHandle) -> tauri::Result<()> {
    let window = match app.get_webview_window(LABEL) {
        Some(w) => w,
        None => {
            let w =
                WebviewWindowBuilder::new(app, LABEL, WebviewUrl::App("index.html#kutu".into()))
                    .title("T-Agent görev kutusu")
                    .inner_size(WIDTH, HEIGHT)
                    .resizable(false)
                    .decorations(false)
                    .transparent(true)
                    .shadow(false)
                    .always_on_top(true)
                    .skip_taskbar(true)
                    .visible(false)
                    .build()?;
            // Ekranın üst ortasına yerleştir (DeskDive hapı gibi).
            if let Ok(Some(monitor)) = w.primary_monitor() {
                let scale = monitor.scale_factor();
                let size = monitor.size().to_logical::<f64>(scale);
                let pos = monitor.position().to_logical::<f64>(scale);
                let _ = w.set_position(tauri::LogicalPosition::new(
                    pos.x + (size.width - WIDTH) / 2.0,
                    pos.y + TOP_MARGIN,
                ));
            }
            #[cfg(windows)]
            if let Ok(hwnd) = w.hwnd() {
                agent_windows::exclude_from_capture(hwnd.0 as isize);
            }
            w
        }
    };
    window.show()?;
    let _ = window.set_always_on_top(true);
    if let Some(main) = app.get_webview_window("main") {
        let _ = main.minimize();
    }
    Ok(())
}

/// Kutuyu gizler ve ana pencereyi geri getirir.
pub fn hide(app: &AppHandle) -> tauri::Result<()> {
    if let Some(w) = app.get_webview_window(LABEL) {
        w.hide()?;
    }
    if let Some(main) = app.get_webview_window("main") {
        let _ = main.unminimize();
        let _ = main.set_focus();
    }
    Ok(())
}
