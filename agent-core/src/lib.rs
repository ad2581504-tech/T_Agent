//! `agent-core` — arayüzden bağımsız bilgisayar-kullanımı ajanı çalışma zamanı.
//!
//! Bu crate platform bilmez: ekran yakalama, girdi enjeksiyonu ve overlay
//! işlemleri `agent-windows` gibi platform crate'leri tarafından
//! [ScreenCapture], [ActionExecutor], [OverlayRenderer] trait'leriyle
//! uygulanır. Güvenlik varsayılanı: **her şey kapalı** (default-deny).
//!
//! Modül haritası:
//! - [runtime]  : AgentRuntime — DeskDive tarzı gözlemle → araç çağır → uygula döngüsü
//! - [dive]     : DeskDive araç sözleşmesi, yanıt çözümleme, oturum geçmişi
//! - [planner]  : TaskPlanner — LLM tabanlı adım planlayıcı
//! - [provider] : Provider trait — NIM vb. sağlayıcılar için
//! - [permission] : PermissionManager — izin/rıza akışı
//! - [audit]    : AuditLog — PII maskeli denetim kaydı
//! - [guard_model] : GuardModel — prompt injection tespiti
//! - [redaction] : KVKK/PII maskeleme
//! - [risk]     : RiskClassifier — riskli eylem sınıflandırma
//! - [grounder] : Grounder — tıklama noktasını küçük görsel modele sorma
//! - [verifier] : CompletionVerifier — `done` iddiasını ekranda doğrulama
//! - [json_extract] : model çıktısından dayanıklı JSON çıkarma

pub mod action_executor;
pub mod apps;
pub mod audit;
pub mod budget;
pub mod delete_check;
pub mod dive;
pub mod error;
pub mod failover;
pub mod fastpath;
pub mod files;
pub mod finish_check;
pub mod geom;
pub mod grounder;
pub mod guard_model;
pub mod json_extract;
pub mod macro_cache;
pub mod overlay_renderer;
pub mod permission;
pub mod planner;
pub mod provider;
pub mod redaction;
pub mod risk;
pub mod runtime;
pub mod screen_parser;
pub mod secrets;
pub mod sites;
pub mod som;
pub mod terminology;
pub mod types;
pub mod verifier;
pub mod write_guard;

pub use error::{AgentError, Result};

/// Sistem isteminin (system prompt) sabit sürümü. Kullanıcı tarafından
/// değiştirilemez; planlayıcı her isteğin başına bu metni ekler.
pub const SYSTEM_PROMPT_VERSION: &str = "sys-prompt/1.3.0";
