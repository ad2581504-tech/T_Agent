//! Global kill-switch kısayolu: `Ctrl+Alt+Shift+K`.
//!
//! Ayrı bir iş parçacığında `RegisterHotKey` ile kaydedilir; uygulama
//! penceresi odakta olmasa bile (ajan başka bir uygulamayı kullanırken)
//! çalışır. Windows dışı platformlarda hiçbir şey yapmaz.

use std::sync::Arc;

/// Kısayol basıldığında çağrılacak geri çağırım.
pub type KillCallback = Arc<dyn Fn() + Send + Sync + 'static>;

/// Kısayolu dinleyen iş parçacığını başlatır.
#[cfg(windows)]
pub fn spawn_kill_hotkey(on_kill: KillCallback) {
    use windows::Win32::UI::Input::KeyboardAndMouse::{
        RegisterHotKey, MOD_ALT, MOD_CONTROL, MOD_NOREPEAT, MOD_SHIFT,
    };
    use windows::Win32::UI::WindowsAndMessaging::{GetMessageW, MSG, WM_HOTKEY};

    const HOTKEY_ID: i32 = 0x4B11;
    const VK_K: u32 = 0x4B;

    let spawned = std::thread::Builder::new()
        .name("agent-kill-hotkey".into())
        .spawn(move || unsafe {
            if let Err(e) = RegisterHotKey(
                None,
                HOTKEY_ID,
                MOD_CONTROL | MOD_ALT | MOD_SHIFT | MOD_NOREPEAT,
                VK_K,
            ) {
                tracing::warn!(
                    "Ctrl+Alt+Shift+K kaydedilemedi (başka uygulama kullanıyor olabilir): {e}"
                );
                return;
            }
            tracing::info!("kill switch kısayolu etkin: Ctrl+Alt+Shift+K");
            let mut msg = MSG::default();
            while GetMessageW(&mut msg, None, 0, 0).as_bool() {
                if msg.message == WM_HOTKEY && msg.wParam.0 as i32 == HOTKEY_ID {
                    on_kill();
                }
            }
        });
    if let Err(e) = spawned {
        tracing::warn!("kill switch kısayol iş parçacığı başlatılamadı: {e}");
    }
}

/// Windows dışı: kısayol yok.
#[cfg(not(windows))]
pub fn spawn_kill_hotkey(_on_kill: KillCallback) {
    tracing::debug!("global kısayol yalnızca Windows'ta desteklenir");
}
