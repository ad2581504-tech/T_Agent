//! NVIDIA NIM sağlayıcısı — `https://integrate.api.nvidia.com/v1`.
//!
//! OpenAI-uyumlu `chat/completions` (SSE streaming) ve `models` uçları.
//! KVKK/veri politikası: `data_retention=false`, `no_training=true`
//! yapılandırmada sabittir; isteğe bağlı başlık olarak da iletilir.

mod client;
mod diagnose;
mod pricing;
pub mod tts;

pub use client::{NimConfig, NimProvider};
pub use diagnose::{DiagStep, Diagnosis};
pub use pricing::price_for;

/// Varsayılan uç adresi: SSB EVREN LLM çıkarım servisi (OpenAI uyumlu).
/// Tüm kurulumlar bu adresi kullanır; kullanıcı ayarı yoktur.
pub const DEFAULT_BASE_URL: &str = "https://evren-llmapi.ssyz.org.tr/v1";

/// Varsayılan model: DeepSeek-V4.1-Flash (Windows görev ölçümünde en hızlı
/// ve en başarılı; "mimo-v2.6-pro" EVREN'de bu modele yönlenen takma ad).
pub const DEFAULT_MODEL: &str = "deepseek-v4.1-flash";
