//! Ekran yakalama ve ayrıştırma trait'leri.
//!
//! Akış: `ScreenCapture::capture()` → `CapturedFrame` → `ScreenParser::parse()`
//! → [`ScreenParseResult`](crate::types::ScreenParseResult).
//!
//! Arka uçlar (agent-windows içinde):
//! - `dxgi` : DXGI Desktop Duplication (birincil, 60 FPS hedefi)
//! - `gdi`  : BitBlt/PrintWindow (yedek)
//! - `uia`  : UI Automation eleman ağacı + yerel OCR (Tesseract) yedeği

use crate::error::Result;
use crate::types::{CapturedFrame, ScreenParseResult};

/// Ekran yakalayıcı. Platform implementasyonu (`agent-windows`).
pub trait ScreenCapture: Send {
    /// Son kareyi yakala (gerekirse oturumu başlatır).
    fn capture(&mut self) -> Result<CapturedFrame>;

    /// Riskli onay modalı için küçük PNG önizleme (base64 değil, ham PNG).
    fn capture_png_preview(&mut self, max_width: u32) -> Result<Vec<u8>>;

    /// Arka ad ("dxgi", "gdi").
    fn backend_name(&self) -> &str;

    /// Yakalama bölgesinde kırpma (KVKK: kullanıcı bölge seçimi).
    fn set_crop(&mut self, crop: Option<crate::types::BBox>);
}

/// Ham kareyi yapılandırılmış elemanlara dönüştürücü.
pub trait ScreenParser: Send + Sync {
    /// Kareyi ayrıştır. `capture` izni verilmiş olmalıdır (çağran taraf kontrol eder).
    fn parse(&self, frame: &CapturedFrame) -> Result<ScreenParseResult>;

    /// Arka ad ("uia", "omniparser", "ocr").
    fn backend_name(&self) -> &str;
}

/// Düz metin + eleman JSON birleştirmesi: planlayıcıya giden güvenli yük.
///
/// Serbest metin prompt'a yığma yapılmaz; elemanlar JSON şemasıyla gider
/// (prompt injection savunmasının yapılandırılmış veri şartı).
pub fn build_observation_payload(result: &ScreenParseResult, max_elements: usize) -> String {
    #[derive(serde::Serialize)]
    struct Payload<'a> {
        width: u32,
        height: u32,
        elements: &'a [crate::types::ScreenElement],
        text: &'a str,
    }
    let elements: Vec<crate::types::ScreenElement> =
        result.elements.iter().take(max_elements).cloned().collect();
    let payload = Payload {
        width: result.width,
        height: result.height,
        elements: &elements,
        text: &result.text_dump,
    };
    serde_json::to_string(&payload).unwrap_or_else(|_| "{\"elements\":[],\"text\":\"\"}".into())
}
