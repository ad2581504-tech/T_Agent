//! Overlay: sanal imleç halkası, hedef vurgusu ve ipucu balonu.
//!
//! Windows'ta tek bir `WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOPMOST |
//! WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE` pencere tüm sanal ekranı kaplar;
//! render iş parçacığı 125 Hz'de (8 ms) **yalnızca durum değiştiğinde**
//! yeniden boyar (`dirty` bayrağı) ve boşaldığında pencereyi gizler.

#[cfg_attr(not(windows), allow(unused_imports))]
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::Instant;

use agent_core::error::{AgentError, Result};
#[cfg(windows)]
use agent_core::overlay_renderer::OverlayRenderer;
use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use agent_core::types::BBox;

pub mod renderer;
#[cfg(windows)]
pub mod window;

/// Süre (ms): gizleme sönümlemesi.
#[allow(dead_code)]
const FADE_MS: u128 = 180;
/// Render periyodu (µs): 125 Hz.
#[allow(dead_code)]
const TICK_US: u64 = 8_000;
/// İmleç animasyonu yakınsama eşiği (piksel).
#[allow(dead_code)]
const CURSOR_EPS: f64 = 0.5;
/// İmleç animasyon katsayısı (her 8 ms'de kalan mesafenin oranı).
/// 0.12 ≈ 300 ms'de yumuşak bir süzülme (ease-out).
#[allow(dead_code)]
const CURSOR_LERP: f64 = 0.12;
/// Tıklama dalgası süresi (ms).
pub const RIPPLE_MS: u128 = 450;

/// Overlay'in paylaşılan durumu (trait çağrıları ↔ render iş parçacığı).
#[derive(Debug, Clone)]
pub struct OverlayState {
    /// Hedef konum (mutlak ekran koordinatı).
    pub cursor: Option<(f64, f64)>,
    /// Animasyondaki mevcut konum.
    pub cursor_pos: (f64, f64),
    pub cursor_style: CursorStyle,
    pub highlight: Option<(BBox, HighlightStyle)>,
    pub tooltip: Option<(String, f64, f64)>,
    /// Son tıklama anı (dalga animasyonu için).
    pub click_at: Option<Instant>,
    /// Görünürlük (sönümleme tamamlanınca `false` olur).
    pub visible: bool,
    /// Sönümleme başlangıcı.
    pub fade_start: Option<Instant>,
    /// Genel saydamlık (255 → 0).
    pub alpha: u8,
    /// Yeniden çizim gerekli.
    pub dirty: bool,
}

impl OverlayState {
    /// Başlangıç durumu (gizli).
    #[allow(dead_code)]
    fn initial() -> Self {
        Self {
            cursor: None,
            cursor_pos: (0.0, 0.0),
            cursor_style: CursorStyle::Idle,
            highlight: None,
            tooltip: None,
            click_at: None,
            visible: false,
            fade_start: None,
            alpha: 255,
            dirty: false,
        }
    }

    /// Animasyonları ilerletir; değişiklik varsa `dirty` işaretlenir.
    #[allow(dead_code)]
    fn advance(&mut self) {
        // İmleç yakınsaması.
        if let Some((tx, ty)) = self.cursor {
            let (cx, cy) = self.cursor_pos;
            let dx = tx - cx;
            let dy = ty - cy;
            if dx.abs() > CURSOR_EPS || dy.abs() > CURSOR_EPS {
                self.cursor_pos = (cx + dx * CURSOR_LERP, cy + dy * CURSOR_LERP);
                self.dirty = true;
            } else if self.cursor_pos != (tx, ty) {
                self.cursor_pos = (tx, ty);
                self.dirty = true;
            }
        }
        // Tıklama dalgası: süre boyunca her karede yeniden çiz.
        if let Some(at) = self.click_at {
            if at.elapsed().as_millis() >= RIPPLE_MS {
                self.click_at = None;
            }
            self.dirty = true;
        }
        // Sönümleme (255 → 0 doğrusal).
        if let Some(start) = self.fade_start {
            let elapsed = start.elapsed().as_millis();
            let linear = if elapsed >= FADE_MS {
                0u8
            } else {
                (255u32 as u128 * (FADE_MS - elapsed) / FADE_MS) as u8
            };
            if self.alpha != linear {
                self.alpha = linear;
                self.dirty = true;
            }
            if linear == 0 {
                self.visible = false;
                self.fade_start = None;
                // Bir sonraki görev temiz başlasın.
                self.highlight = None;
                self.tooltip = None;
                self.click_at = None;
                self.dirty = true;
            }
        }
    }
}

/// Kilit zehirlenmesini tek yere çevirir.
#[cfg_attr(not(windows), allow(dead_code))]
fn lock_state(state: &Mutex<OverlayState>) -> Result<MutexGuard<'_, OverlayState>> {
    state
        .lock()
        .map_err(|_| AgentError::Other("overlay durumu kilitlendi".into()))
}

/// Windows overlay uygulaması (render iş parçacığını başlatır).
#[cfg(windows)]
pub struct WindowsOverlay {
    state: Arc<Mutex<OverlayState>>,
}

#[cfg(windows)]
impl WindowsOverlay {
    /// Overlay'i başlatır: katmanlı pencere + 125 Hz render iş parçacığı.
    pub fn start() -> Result<Self> {
        let state = Arc::new(Mutex::new(OverlayState::initial()));
        let thread_state = Arc::clone(&state);
        std::thread::Builder::new()
            .name("agent-overlay".into())
            .spawn(move || {
                if let Err(e) = window::render_loop(thread_state) {
                    tracing::error!("overlay render döngüsü durdu: {e}");
                }
            })
            .map_err(|e| AgentError::Other(format!("overlay iş parçacığı: {e}")))?;
        tracing::info!("overlay başlatıldı (125 Hz, dirty-flag)");
        Ok(Self { state })
    }
}

#[cfg(windows)]
impl OverlayRenderer for WindowsOverlay {
    fn move_cursor(&self, x: f64, y: f64) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        if s.cursor.is_none() || !s.visible {
            // İlk görünüş: gerçek imlecin olduğu yerden süzülmeye başla.
            s.cursor_pos = window::real_cursor_pos().unwrap_or((x, y));
        }
        s.cursor = Some((x, y));
        s.fade_start = None;
        s.visible = true;
        s.alpha = 255;
        s.dirty = true;
        Ok(())
    }

    fn set_cursor_style(&self, style: CursorStyle) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        if style == CursorStyle::Clicking {
            s.click_at = Some(Instant::now());
        }
        if s.cursor_style != style {
            s.cursor_style = style;
            s.dirty = true;
        }
        Ok(())
    }

    fn clear_highlight(&self) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        if s.highlight.take().is_some() {
            s.dirty = true;
        }
        Ok(())
    }

    fn highlight(&self, bbox: BBox, style: HighlightStyle) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        s.highlight = Some((bbox, style));
        s.fade_start = None;
        if !s.visible {
            s.visible = true;
            s.alpha = 255;
        }
        s.dirty = true;
        Ok(())
    }

    fn tooltip(&self, text: &str, x: f64, y: f64) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        let short: String = text.chars().take(120).collect();
        s.tooltip = Some((short, x, y));
        s.fade_start = None;
        if !s.visible {
            s.visible = true;
            s.alpha = 255;
        }
        s.dirty = true;
        Ok(())
    }

    fn hide(&self) -> Result<()> {
        let mut s = lock_state(&self.state)?;
        if s.visible && s.fade_start.is_none() {
            s.fade_start = Some(Instant::now());
            s.dirty = true;
        }
        Ok(())
    }

    fn set_visible(&self, visible: bool) -> Result<()> {
        if visible {
            let mut s = lock_state(&self.state)?;
            s.fade_start = None;
            if !s.visible || s.alpha != 255 {
                s.visible = true;
                s.alpha = 255;
                s.dirty = true;
            }
        } else {
            self.hide()?;
        }
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Duration;

    #[test]
    fn fade_completes_to_hidden() {
        let mut state = OverlayState::initial();
        state.visible = true;
        state.fade_start = Some(Instant::now() - Duration::from_millis(FADE_MS as u64 + 10));
        state.advance();
        assert_eq!(state.alpha, 0);
        assert!(!state.visible);
        assert!(state.dirty);
    }

    #[test]
    fn cursor_converges_and_stops_dirty() {
        let mut state = OverlayState::initial();
        state.cursor = Some((100.0, 100.0));
        state.cursor_pos = (0.0, 0.0);
        for _ in 0..60 {
            state.advance();
        }
        assert!((state.cursor_pos.0 - 100.0).abs() <= CURSOR_EPS);
        assert!((state.cursor_pos.1 - 100.0).abs() <= CURSOR_EPS);
        state.dirty = false;
        state.advance();
        assert!(!state.dirty, "yakınsadıktan sonra dirty kalmamalı");
    }

    #[test]
    fn click_ripple_expires() {
        let mut state = OverlayState::initial();
        state.click_at = Some(Instant::now() - Duration::from_millis(RIPPLE_MS as u64 + 5));
        state.advance();
        assert!(state.click_at.is_none());
        state.click_at = Some(Instant::now());
        state.dirty = false;
        state.advance();
        assert!(state.dirty, "dalga sürerken yeniden çizilmeli");
    }

    #[test]
    fn initial_state_is_hidden() {
        let state = OverlayState::initial();
        assert!(!state.visible);
        assert_eq!(state.alpha, 255);
        assert!(!state.dirty);
    }
}
