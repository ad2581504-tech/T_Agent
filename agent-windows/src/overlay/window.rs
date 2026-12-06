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
use windows::Win32::Foundation::{COLORREF, HWND, LPARAM, LRESULT, POINT, SIZE, WPARAM};
use windows::Win32::Graphics::Gdi::{
    BeginPaint, CreateCompatibleDC, CreateDIBSection, DeleteDC, DeleteObject, EndPaint, GetDC,
    ReleaseDC, SelectObject, AC_SRC_ALPHA, AC_SRC_OVER, BITMAPINFO, BITMAPINFOHEADER,
    BLENDFUNCTION, DIB_RGB_COLORS, HBITMAP, HDC, HGDIOBJ, PAINTSTRUCT,
};
use windows::Win32::System::LibraryLoader::GetModuleHandleW;
use windows::Win32::UI::HiDpi::{
    SetProcessDpiAwarenessContext, DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2,
};
use windows::Win32::UI::WindowsAndMessaging::{
    CreateWindowExW, DefWindowProcW, DestroyWindow, DispatchMessageW, GetCursorPos,
    GetSystemMetrics, IsWindow, LoadCursorW, PeekMessageW, PostQuitMessage, RegisterClassExW,
    SetWindowDisplayAffinity, SetWindowPos, ShowWindow, TranslateMessage, UpdateLayeredWindow,
    CS_HREDRAW, CS_VREDRAW, HWND_TOPMOST, IDC_ARROW, MSG, PM_REMOVE, SM_CXVIRTUALSCREEN,
    SM_CYVIRTUALSCREEN, SM_XVIRTUALSCREEN, SM_YVIRTUALSCREEN, SWP_NOACTIVATE, SWP_NOMOVE,
    SWP_NOSIZE, SW_HIDE, SW_SHOWNOACTIVATE, ULW_ALPHA, WDA_EXCLUDEFROMCAPTURE, WINDOW_EX_STYLE,
    WM_DESTROY, WM_PAINT, WM_QUIT, WNDCLASSEXW, WS_EX_LAYERED, WS_EX_NOACTIVATE, WS_EX_TOOLWINDOW,
    WS_EX_TOPMOST, WS_EX_TRANSPARENT, WS_POPUP,
};

/// Gerçek fare imlecinin ekran konumu.
pub fn real_cursor_pos() -> Option<(f64, f64)> {
    let mut pt = POINT::default();
    unsafe { GetCursorPos(&mut pt) }.ok()?;
    Some((pt.x as f64, pt.y as f64))
}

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
        // Koordinatlar fiziksel piksel olmalı (ekran görüntüsü + SendInput ile
        // aynı uzay). Süreç zaten DPI-farkındaysa çağrı başarısız olur; sorun değil.
        let _ = SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);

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
        // Overlay ekran görüntülerine girmesin: model kendi imlecini görmez.
        if let Err(e) = SetWindowDisplayAffinity(hwnd, WDA_EXCLUDEFROMCAPTURE) {
            tracing::warn!("overlay yakalamadan hariç tutulamadı (Windows 10 2004+ gerekir): {e}");
        }

        let mut surface =
            Surface::new(vw, vh).ok_or_else(|| "overlay yüzeyi oluşturulamadı".to_string())?;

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
                        let _ = ShowWindow(hwnd, SW_SHOWNOACTIVATE);
                        // Sonradan açılan "en üstte" pencerelerin altında kalma.
                        let _ = SetWindowPos(
                            hwnd,
                            Some(HWND_TOPMOST),
                            0,
                            0,
                            0,
                            0,
                            SWP_NOMOVE | SWP_NOSIZE | SWP_NOACTIVATE,
                        );
                        st.dirty = true;
                        shown = true;
                    }
                    if st.dirty {
                        draw(&mut pixmap, &st, (vx, vy), font.as_ref(), Instant::now());
                        st.dirty = false;
                        present = true;
                    }
                } else if shown {
                    let _ = ShowWindow(hwnd, SW_HIDE);
                    shown = false;
                }
            }
            if present {
                surface.present(hwnd, &pixmap);
            }

            let elapsed = last_tick.elapsed();
            if elapsed < TICK {
                std::thread::sleep(TICK - elapsed);
            } else {
                std::thread::yield_now();
            }
            last_tick = Instant::now();
        }

        drop(surface);
        let _ = DestroyWindow(hwnd);
        Ok(())
    }
}

/// Kalıcı 32-bit DIB yüzeyi: her karede bitmap yeniden yaratılmaz.
struct Surface {
    hdc_screen: HDC,
    hdc_mem: HDC,
    bitmap: HBITMAP,
    prev: HGDIOBJ,
    bits: *mut u8,
    width: i32,
    height: i32,
}

impl Surface {
    fn new(width: i32, height: i32) -> Option<Self> {
        unsafe {
            let hdc_screen = GetDC(None);
            if hdc_screen.is_invalid() {
                return None;
            }
            let hdc_mem = CreateCompatibleDC(Some(hdc_screen));
            if hdc_mem.is_invalid() {
                let _ = ReleaseDC(None, hdc_screen);
                return None;
            }
            let bmi = BITMAPINFO {
                bmiHeader: BITMAPINFOHEADER {
                    biSize: std::mem::size_of::<BITMAPINFOHEADER>() as u32,
                    biWidth: width,
                    biHeight: -height, // üstten aşağı
                    biPlanes: 1,
                    biBitCount: 32,
                    biCompression: 0, // BI_RGB
                    ..Default::default()
                },
                ..Default::default()
            };
            let mut bits: *mut core::ffi::c_void = std::ptr::null_mut();
            let bitmap =
                match CreateDIBSection(Some(hdc_mem), &bmi, DIB_RGB_COLORS, &mut bits, None, 0) {
                    Ok(b) if !b.is_invalid() && !bits.is_null() => b,
                    _ => {
                        let _ = DeleteDC(hdc_mem);
                        let _ = ReleaseDC(None, hdc_screen);
                        return None;
                    }
                };
            let prev = SelectObject(hdc_mem, bitmap.into());
            Some(Self {
                hdc_screen,
                hdc_mem,
                bitmap,
                prev,
                bits: bits as *mut u8,
                width,
                height,
            })
        }
    }

    /// Premultiplied RGBA pixmap'i BGRA DIB'e kopyalayıp pencereye basar.
    fn present(&mut self, hwnd: HWND, pixmap: &Pixmap) {
        if pixmap.width() as i32 != self.width || pixmap.height() as i32 != self.height {
            return;
        }
        let len = self.width as usize * self.height as usize * 4;
        let src = pixmap.data();
        if src.len() < len {
            return;
        }
        unsafe {
            let dst = std::slice::from_raw_parts_mut(self.bits, len);
            for (d, s) in dst.chunks_exact_mut(4).zip(src.chunks_exact(4)) {
                d[0] = s[2];
                d[1] = s[1];
                d[2] = s[0];
                d[3] = s[3];
            }
            let size = SIZE {
                cx: self.width,
                cy: self.height,
            };
            let src_pt = POINT { x: 0, y: 0 };
            let blend = BLENDFUNCTION {
                BlendOp: AC_SRC_OVER as u8,
                BlendFlags: 0,
                SourceConstantAlpha: 255,
                AlphaFormat: AC_SRC_ALPHA as u8,
            };
            let _ = UpdateLayeredWindow(
                hwnd,
                Some(self.hdc_screen),
                None,
                Some(&size as *const SIZE),
                Some(self.hdc_mem),
                Some(&src_pt as *const POINT),
                COLORREF(0),
                Some(&blend as *const BLENDFUNCTION),
                ULW_ALPHA,
            );
        }
    }
}

impl Drop for Surface {
    fn drop(&mut self) {
        unsafe {
            let _ = SelectObject(self.hdc_mem, self.prev);
            let _ = DeleteObject(self.bitmap.into());
            let _ = DeleteDC(self.hdc_mem);
            let _ = ReleaseDC(None, self.hdc_screen);
        }
    }
}
