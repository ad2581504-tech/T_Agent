//! Win32 katmanlı pencere + 125 Hz render döngüsü (cfg(windows)).
//!
//! Tek bir `WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE |
//! WS_EX_TOOLWINDOW | WS_EX_TOPMOST` pencere **sanal ekranı** kaplar;
//! render iş parçacığı 8 ms'de bir `OverlayState::advance()` çağırır ve
//! yalnızca `dirty` işaretlendiğinde yeniden boyar (`UpdateLayeredWindow`).

use super::renderer::{self, draw};
use super::OverlayState;
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use tiny_skia::Pixmap;
use windows::Win32::Foundation::{COLORREF, HWND, LPARAM, LRESULT, SIZE, WPARAM};
use windows::Win32::Graphics::Gdi::{
    BeginPaint, CreateCompatibleBitmap, CreateCompatibleDC, DeleteDC, DeleteObject, EndPaint,
    GetDC, ReleaseDC, SelectObject, SetDIBits, AC_SRC_ALPHA, AC_SRC_OVER, BITMAPINFOHEADER,
    BLENDFUNCTION, DIB_RGB_COLORS, HBITMAP, HGDIOBJ, PAINTSTRUCT,
};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DestroyWindow, DispatchMessageW, GetSystemMetrics, IsWindow,
    LoadCursorW, PeekMessageW, PostQuitMessage, RegisterClassExW, ShowWindow, TranslateMessage,
    UpdateLayeredWindow, CS_HREDRAW, CS_VREDRAW, IDC_ARROW, MSG, PM_REMOVE, SM_CXVIRTUALSCREEN,
    SM_CYVIRTUALSCREEN, SM_XVIRTUALSCREEN, SM_YVIRTUALSCREEN, SW_HIDE, SW_SHOW, ULW_ALPHA,
    WINDOW_EX_STYLE, WM_DESTROY, WM_PAINT, WM_QUIT, WNDCLASSEXW, WS_EX_LAYERED, WS_EX_NOACTIVATE,
    WS_EX_TOOLWINDOW, WS_EX_TOPMOST, WS_EX_TRANSPARENT, WS_POPUP,
};

/// Render periyodu (125 Hz).
const TICK: Duration = Duration::from_millis(8);

unsafe extern "system" fn wnd_proc(
    hwnd: HWND,
    msg: u32,
    wparam: WPARAM,
    lparam: LPARAM,
) -> LRESULT {
    match msg {
        WM_PAINT => {
            let mut ps = PAINTSTRUCT::default();
            let _hdc = BeginPaint(hwnd, &mut ps);
            let _ = EndPaint(hwnd, &ps);
            LRESULT(0)
        }
        WM_DESTROY => {
            PostQuitMessage(0);
            LRESULT(0)
        }
        _ => DefWindowProcW(hwnd, msg, wparam, lparam),
    }
}

/// Sanal ekran ölçüsü: `(x, y, w, h)`.
fn virtual_screen() -> (i32, i32, i32, i32) {
    unsafe {
        (
            GetSystemMetrics(SM_XVIRTUALSCREEN),
            GetSystemMetrics(SM_YVIRTUALSCREEN),
            GetSystemMetrics(SM_CXVIRTUALSCREEN),
            GetSystemMetrics(SM_CYVIRTUALSCREEN),
        )
    }
}

/// Overlay penceresini oluşturur ve 125 Hz render döngüsünü çalıştırır.
/// Yalnızca kill/çöküş ile biter; iş parçacığı process sonuna kadar yaşar.
pub fn render_loop(state: Arc<Mutex<OverlayState>>) -> Result<(), String> {
    unsafe {
        let class_name = windows::core::w!("TubitakOverlayWindowClass");
        let ex_style: WINDOW_EX_STYLE =
            WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW | WS_EX_TOPMOST;

        let hinstance = GetModuleHandleW(None).map(|h| h.into()).unwrap_or_default();

        let wc = WNDCLASSEXW {
            cbSize: std::mem::size_of::<WNDCLASSEXW>() as u32,
            style: CS_HREDRAW | CS_VREDRAW,
            lpfnWndProc: Some(wnd_proc),
            hInstance: hinstance,
            hCursor: LoadCursorW(None, IDC_ARROW).unwrap_or_default(),
            lpszClassName: class_name,
            ..Default::default()
        };
        let _ = RegisterClassExW(&wc); // 0 ⇒ zaten kayıtlı olabilir.

        let (vx, vy, vw, vh) = virtual_screen();
        if vw <= 0 || vh <= 0 {
            return Err("sanal ekran ölçüsü alınamadı".into());
        }

        let hwnd = CreateWindowExW(
            ex_style,
            class_name,
            windows::core::w!("Tubitak Overlays"),
            WS_POPUP,
            vx,
            vy,
            vw,
            vh,
            None,
            None,
            Some(hinstance),
            None,
        )
        .map_err(|e| e.to_string())?;
        if hwnd.is_invalid() {
            return Err("overlay penceresi oluşturulamadı".into());
        }

        let mut pixmap = Pixmap::new(vw as u32, vh as u32)
            .ok_or_else(|| "overlay pixmap oluşturulamadı".to_string())?;
        let font = renderer::load_font();
        let mut shown = false;
        let mut last_tick = Instant::now();
        let mut msg = MSG::default();

        loop {
            while PeekMessageW(&mut msg, None, 0, 0, PM_REMOVE).as_bool() {
                if msg.message == WM_QUIT {
                    break;
                }
                let _ = TranslateMessage(&msg);
                DispatchMessageW(&msg);
            }
            if msg.message == WM_QUIT || !IsWindow(Some(hwnd)).as_bool() {
                break;
            }

            let mut present = false;
            {
                let mut st = state
                    .lock()
                    .map_err(|_| "overlay durumu kilitlendi".to_string())?;
                st.advance();
                if st.visible && st.alpha > 0 {
                    if !shown {
                        let _ = ShowWindow(hwnd, SW_SHOW);
                        st.dirty = true;
                        shown = true;
                    }
                    if st.dirty {
                        draw(&mut pixmap, &st, (vx, vy), font.as_ref());
                        st.dirty = false;
                        present = true;
                    }
                } else if shown {
                    let _ = ShowWindow(hwnd, SW_HIDE);
                    shown = false;
                }
            }
            if present {
                present_frame(hwnd, &pixmap);
            }

            let elapsed = last_tick.elapsed();
            if elapsed < TICK {
                std::thread::sleep(TICK - elapsed);
            } else {
                std::thread::yield_now();
            }
            last_tick = Instant::now();
        }

        let _ = DestroyWindow(hwnd);
        Ok(())
    }
}

/// Pixmap'i (RGBA) layered pencereye kopyalar (RGBA → BGRA, SetDIBits).
fn present_frame(hwnd: HWND, pixmap: &Pixmap) {
    let width = pixmap.width();
    let height = pixmap.height();
    let data = pixmap.data();
    if width == 0 || height == 0 || data.len() < width as usize * height as usize * 4 {
        return;
    }
    unsafe {
        let hdc_window = GetDC(Some(hwnd));
        if hdc_window.is_invalid() {
            return;
        }
        let hdc_mem = CreateCompatibleDC(Some(hdc_window));
        if hdc_mem.is_invalid() {
            let _ = ReleaseDC(Some(hwnd), hdc_window);
            return;
        }
        let hbmp: HBITMAP = CreateCompatibleBitmap(hdc_window, width as i32, height as i32);
        if hbmp.is_invalid() {
            let _ = DeleteDC(hdc_mem);
            let _ = ReleaseDC(Some(hwnd), hdc_window);
            return;
        }
        let prev: HGDIOBJ = SelectObject(hdc_mem, hbmp.into());

        let mut bgra = data.to_vec();
        for px in bgra.chunks_exact_mut(4) {
            px.swap(0, 2);
        }
        let mut bmi = BITMAPINFOHEADER {
            biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32,
            biWidth: width as i32,
            biHeight: -(height as i32), // üstten aşağı sıralı
            biPlanes: 1,
            biBitCount: 32,
            biCompression: 0u32, // BI_RGB
            ..Default::default()
        };
        let _ = SetDIBits(
            Some(hdc_mem),
            hbmp,
            0,
            height,
            bgra.as_ptr() as *const _,
            &mut bmi as *mut _ as *mut _,
            DIB_RGB_COLORS,
        );

        let size = SIZE {
            cx: width as i32,
            cy: height as i32,
        };
        let blend = BLENDFUNCTION {
            BlendOp: AC_SRC_OVER as u8,
            BlendFlags: 0,
            SourceConstantAlpha: 255,
            AlphaFormat: AC_SRC_ALPHA as u8,
        };
        let _ = UpdateLayeredWindow(
            hwnd,
            Some(hdc_window),
            None,
            Some(&size as *const SIZE),
            Some(hdc_mem),
            None,
            COLORREF(0),
            Some(&blend as *const BLENDFUNCTION),
            ULW_ALPHA,
        );

        let _ = SelectObject(hdc_mem, prev);
        let _ = DeleteObject(hbmp.into());
        let _ = DeleteDC(hdc_mem);
        let _ = ReleaseDC(Some(hwnd), hdc_window);
    }
}
