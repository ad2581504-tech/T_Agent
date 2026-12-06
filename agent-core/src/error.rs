//! Tüm üretim yolları için `Result` tabanlı hata modeli.
//! Üretim kodunda `unwrap()` kullanılmaz (bkz. CONTRIBUTING.md).

use thiserror::Error;

#[derive(Debug, Error)]
pub enum AgentError {
    #[error("izin reddedildi: {capability}")]
    PermissionDenied { capability: String },

    #[error("durdurma anahtarı (kill switch) etkin — ajan durduruldu")]
    Killed,

    #[error("maliyet bütçesi aşıldı: {limit_usd:.2} USD / {spent_usd:.2} USD harcandı")]
    BudgetExceeded { limit_usd: f64, spent_usd: f64 },

    #[error("sağlayıcı hatası ({provider}): {message}")]
    Provider { provider: String, message: String },

    #[error("plan çözümlenemedi: {0}")]
    PlanParse(String),

    #[error("ekran yakalama hatası: {0}")]
    Capture(String),

    #[error("ekran ayrıştırma hatası: {0}")]
    Parse(String),

    #[error("eylem yürütme hatası: {0}")]
    Action(String),

    #[error("güvenlik modeli tarafından engellendi: {0}")]
    GuardBlocked(String),

    #[error("bu platform desteklenmiyor: {0}")]
    UnsupportedPlatform(String),

    #[error("geçersiz istek: {0}")]
    InvalidRequest(String),

    #[error("IO hatası: {0}")]
    Io(#[from] std::io::Error),

    #[error("JSON hatası: {0}")]
    Json(#[from] serde_json::Error),

    #[error("{0}")]
    Other(String),
}

impl AgentError {
    /// Sağlayıcı kökenli hata üreticisi.
    pub fn provider(provider: impl Into<String>, message: impl Into<String>) -> Self {
        Self::Provider {
            provider: provider.into(),
            message: message.into(),
        }
    }
}

/// Kullanılan kısaltılmış sonuç tipi.
pub type Result<T> = std::result::Result<T, AgentError>;
