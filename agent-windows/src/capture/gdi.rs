//! GDI yedek yakalayıcı (`uiautomation` screenshot API, BitBlt tabanlı).
//!
//! DXGI oturumu başlatılamadığında veya ekran değişmediğinde kullanılır.

use agent_core::error::{AgentError, Result};
use agent_core::screen_parser::ScreenCapture;
use agent_core::types::{BBox, CapturedFrame};
use uiautomation::screenshots::Screenshot;

use super::{crop_rgba, now_ms, preview_png};

/// Tam masaüstü ekran görüntüsü alır (RGBA, sol üst köşe orijinli).
pub fn capture_now(crop: Option<&BBox>) -> Result<CapturedFrame> {
    let shot =
        Screenshot::capture_desktop().map_err(|e| AgentError::Capture(format!("GDI: {e}")))?;
    let rgba_shot = shot.to_rgba();
    let mut frame = CapturedFrame {
        rgba: rgba_shot.pixels().to_vec(),
        width: rgba_shot.width(),
        height: rgba_shot.height(),
        monitor: 0,
        captured_at_ms: now_ms(),
    };
    if let Some(crop) = crop {
        if let Some(cropped) = crop_rgba(&frame, crop) {
            frame = cropped;
        }
    }
    Ok(frame)
}

/// Yedek GDI yakalayıcısı.
pub struct GdiCapture {
    crop: Option<BBox>,
}

impl GdiCapture {
    pub fn new() -> Result<Self> {
        Ok(Self { crop: None })
    }
}

impl ScreenCapture for GdiCapture {
    fn capture(&mut self) -> Result<CapturedFrame> {
        capture_now(self.crop.as_ref())
    }

    fn encode_png(&self, frame: &CapturedFrame, max_width: u32) -> Result<Vec<u8>> {
        preview_png(frame, max_width)
    }

    fn encode_model(
        &self,
        frame: &CapturedFrame,
        max_width: u32,
    ) -> Result<(Vec<u8>, &'static str)> {
        Ok((super::preview_jpeg(frame, max_width, 70)?, "image/jpeg"))
    }

    fn backend_name(&self) -> &str {
        "gdi"
    }

    fn set_crop(&mut self, crop: Option<BBox>) {
        self.crop = crop;
    }
}
