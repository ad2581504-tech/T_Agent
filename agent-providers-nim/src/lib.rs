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

/// Varsayılan uç adresi.
pub const DEFAULT_BASE_URL: &str = "https://integrate.api.nvidia.com/v1";

/// Varsayılan model: Nemotron 3.5 Super VL (görsel girdi alır; canlı testlerde en hızlısı).
pub const DEFAULT_MODEL: &str = "nvidia/nemotron-3.5-super-vl-120b-a12b";
