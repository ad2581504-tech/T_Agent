//! Windows dışı derlemeler için mock uygulamalar.
//!
//! Geliştirme ve Linux CI'da uçtan uca akışın (capture → parse → execute →
//! overlay) çalışmasını sağlar; üretim hedefi Windows'tur.

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use agent_core::action_executor::ActionExecutor;
use agent_core::error::{AgentError, Result};
use agent_core::overlay_renderer::{CursorStyle, HighlightStyle, OverlayRenderer};
use agent_core::screen_parser::{ScreenCapture, ScreenParser};
use agent_core::types::{
    Action, ActionOutcome, BBox, CapturedFrame, ElementRole, ScreenElement, ScreenParseResult,
};

use crate::capture::{now_ms, preview_png};

/// Sentetik ekran yakalayıcı: degrade arka plan + iki "blok".
pub struct MockCapture {
    crop: Option<BBox>,
    width: u32,
    height: u32,
}

impl MockCapture {
    pub fn new() -> Self {
        Self {
            crop: None,
            width: 1280,
            height: 720,
        }
    }
}

impl Default for MockCapture {
    fn default() -> Self {
        Self::new()
    }
}

impl ScreenCapture for MockCapture {
    fn capture(&mut self) -> Result<CapturedFrame> {
        let (w, h) = (self.width, self.height);
        let mut rgba = vec![0u8; w as usize * h as usize * 4];
        for y in 0..h {
            for x in 0..w {
                let i = (y * w + x) as usize * 4;
                rgba[i] = (x * 255 / w) as u8;
                rgba[i + 1] = (y * 255 / h) as u8;
                rgba[i + 2] = 64;
                rgba[i + 3] = 255;
            }
        }
        // "Buton" bloğu.
        for y in 100..144u32 {
            for x in 100..260u32 {
                let i = (y * w + x) as usize * 4;
                rgba[i] = 37;
                rgba[i + 1] = 99;
                rgba[i + 2] = 235;
            }
        }
        let mut frame = CapturedFrame {
            rgba,
            width: w,
            height: h,
            monitor: 0,
            captured_at_ms: now_ms(),
        };
        if let Some(crop) = &self.crop {
            if let Some(cropped) = crate::capture::crop_rgba(&frame, crop) {
                frame = cropped;
            }
        }
        Ok(frame)
    }

    fn encode_png(&self, frame: &CapturedFrame, max_width: u32) -> Result<Vec<u8>> {
        preview_png(frame, max_width)
    }

    fn encode_model(
        &self,
        frame: &CapturedFrame,
        max_width: u32,
    ) -> Result<(Vec<u8>, &'static str)> {
        Ok((
            super::capture::preview_jpeg(frame, max_width, 70)?,
            "image/jpeg",
        ))
    }

    fn backend_name(&self) -> &str {
        "mock"
    }

    fn set_crop(&mut self, crop: Option<BBox>) {
        self.crop = crop;
    }
}

/// Sabit eleman listesi döndüren mock ayrıştırıcı.
#[derive(Default)]
pub struct MockParser;

impl MockParser {
    pub fn new() -> Self {
        Self
    }
}

impl ScreenParser for MockParser {
    fn parse(&self, frame: &CapturedFrame) -> Result<ScreenParseResult> {
        let mk = |id: &str, x: f64, y: f64, w: f64, h: f64, role: ElementRole, caption: &str| {
            ScreenElement {
                id: id.to_string(),
                bbox: BBox::new(x, y, w, h),
                role,
                caption: caption.to_string(),
                confidence: 0.95,
                text: String::new(),
                is_password: false,
                automation_id: format!("mock-{id}"),
                class_name: "MockControl".to_string(),
                app: "mock-app".to_string(),
            }
        };
        let elements = vec![
            mk(
                "el-0",
                100.0,
                100.0,
                160.0,
                44.0,
                ElementRole::Button,
                "Devam",
            ),
            mk(
                "el-1",
                100.0,
                180.0,
                300.0,
                32.0,
                ElementRole::Edit,
                "Arama alanı",
            ),
            mk(
                "el-2",
                100.0,
                240.0,
                480.0,
                20.0,
                ElementRole::Text,
                "Sonuç bulunamadı",
            ),
        ];
        Ok(ScreenParseResult {
            elements,
            text_dump: "Mock ekran: Devam butonu, arama alanı, Sonuç bulunamadı metni.".into(),
            screenshot_png_b64: None,
            width: frame.width,
            height: frame.height,
            backend: "mock".into(),
            captured_at_ms: frame.captured_at_ms,
        })
    }

    fn backend_name(&self) -> &str {
        "mock"
    }
}

/// Mock yürütücü: kill switch'i uygular ve eylemleri kaydeder.
pub struct MockExecutor {
    kill: AtomicBool,
    overlay: Option<Arc<dyn OverlayRenderer>>,
    last_action: Mutex<Option<Action>>,
}

impl MockExecutor {
    pub fn new(overlay: Option<Arc<dyn OverlayRenderer>>) -> Self {
        Self {
            kill: AtomicBool::new(false),
            overlay,
            last_action: Mutex::new(None),
        }
    }

    /// Son uygulanan eylem (test yardımcısı).
    pub fn last_action(&self) -> Option<Action> {
        self.last_action.lock().ok().and_then(|g| g.clone())
    }
}

#[async_trait::async_trait]
impl ActionExecutor for MockExecutor {
    async fn execute(&self, action: &Action) -> Result<ActionOutcome> {
        if self.kill.load(Ordering::SeqCst) {
            return Err(AgentError::Killed);
        }
        if let Ok(mut slot) = self.last_action.lock() {
            *slot = Some(action.clone());
        }
        match action {
            Action::Wait { ms } => {
                tokio::time::sleep(Duration::from_millis((*ms).min(30_000))).await;
                Ok(ActionOutcome {
                    success: true,
                    detail: format!("{ms} ms bekledi (mock)"),
                })
            }
            Action::Fail { reason } => Ok(ActionOutcome {
                success: false,
                detail: reason.clone(),
            }),
            // Gerçek yürütücü gibi: izin listesinde olmayan uygulama açılmaz.
            Action::OpenApp { app } if agent_core::apps::resolve(app).is_none() => {
                Ok(ActionOutcome {
                    success: false,
                    detail: format!("'{app}' izin listesinde yok (mock)"),
                })
            }
            Action::MoveMouse { x, y } => {
                if let Some(overlay) = &self.overlay {
                    let _ = overlay.move_cursor(*x, *y);
                }
                Ok(ActionOutcome {
                    success: true,
                    detail: format!("imleç taşındı (mock): ({x:.0}, {y:.0})"),
                })
            }
            other => Ok(ActionOutcome {
                success: true,
                detail: format!("uygulandı (mock): {}", other.describe_tr()),
            }),
        }
    }

    fn set_kill_switch(&self, active: bool) {
        self.kill.store(active, Ordering::SeqCst);
    }

    fn notify_move(&self, x: f64, y: f64) {
        if let Some(overlay) = &self.overlay {
            let _ = overlay.move_cursor(x, y);
        }
    }
}

/// Mock overlay durumu (testlerde doğrulama için).
#[derive(Debug, Clone, Default)]
pub struct MockOverlayState {
    pub cursor: Option<(f64, f64)>,
    pub cursor_style: CursorStyle,
    pub highlight: Option<(BBox, HighlightStyle)>,
    pub tooltip: Option<String>,
    pub visible: bool,
    pub hidden: bool,
}

/// Çağrıları kaydeden mock overlay.
pub struct MockOverlay {
    inner: Mutex<MockOverlayState>,
}

impl MockOverlay {
    pub fn new() -> Self {
        Self {
            inner: Mutex::new(MockOverlayState::default()),
        }
    }

    pub fn snapshot(&self) -> MockOverlayState {
        self.inner.lock().map(|g| g.clone()).unwrap_or_default()
    }
}

impl Default for MockOverlay {
    fn default() -> Self {
        Self::new()
    }
}

impl OverlayRenderer for MockOverlay {
    fn move_cursor(&self, x: f64, y: f64) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.cursor = Some((x, y));
        s.visible = true;
        s.hidden = false;
        Ok(())
    }

    fn set_cursor_style(&self, style: CursorStyle) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.cursor_style = style;
        Ok(())
    }

    fn highlight(&self, bbox: BBox, style: HighlightStyle) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.highlight = Some((bbox, style));
        s.visible = true;
        s.hidden = false;
        Ok(())
    }

    fn tooltip(&self, text: &str, _x: f64, _y: f64) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.tooltip = Some(text.to_string());
        s.visible = true;
        s.hidden = false;
        Ok(())
    }

    fn hide(&self) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.visible = false;
        s.hidden = true;
        Ok(())
    }

    fn set_visible(&self, visible: bool) -> Result<()> {
        let mut s = self
            .inner
            .lock()
            .map_err(|_| AgentError::Other("overlay kilit".into()))?;
        s.visible = visible;
        s.hidden = !visible;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn mock_capture_produces_frame_and_png() {
        let mut cap = MockCapture::new();
        let frame = cap.capture().expect("kare");
        assert_eq!((frame.width, frame.height), (1280, 720));
        assert_eq!(frame.rgba.len(), 1280 * 720 * 4);
        let frame = cap.capture().expect("kare");
        let png = cap.encode_png(&frame, 480).expect("png");
        assert_eq!(&png[..8], &[137, 80, 78, 71, 13, 10, 26, 10]);
        assert_eq!(cap.backend_name(), "mock");
    }

    #[test]
    fn mock_capture_respects_crop() {
        let mut cap = MockCapture::new();
        cap.set_crop(Some(BBox::new(10.0, 10.0, 100.0, 50.0)));
        let frame = cap.capture().expect("kare");
        assert_eq!((frame.width, frame.height), (100, 50));
    }

    #[test]
    fn mock_parser_returns_elements() {
        let parser = MockParser::new();
        let mut cap = MockCapture::new();
        let frame = cap.capture().expect("kare");
        let result = parser.parse(&frame).expect("parse");
        assert_eq!(result.elements.len(), 3);
        assert_eq!(result.backend, "mock");
        assert!(!result.text_dump.is_empty());
    }

    #[tokio::test]
    async fn mock_executor_honors_kill_switch() {
        let exec = MockExecutor::new(None);
        exec.set_kill_switch(true);
        let res = exec.execute(&Action::Wait { ms: 1 }).await;
        assert!(matches!(res, Err(AgentError::Killed)));
    }
}
