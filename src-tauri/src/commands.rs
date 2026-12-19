//! Tauri komutları — ön uçla (IPC) sözleşme. Tüm komutlar
//! [`agent_core::AgentRuntime`] üzerinden çalışır ve güvenlik katmanlarını
//! (izin, bütçe, guard, kill switch) çalışma-zamanı uygular.

use agent_core::audit::AuditEntry;
use agent_core::budget::BudgetStatus;
use agent_core::error::AgentError;
use agent_core::permission::Grant;
use agent_core::provider::Provider;
use agent_core::runtime::RuntimeSettings;
use agent_core::types::{AgentStateSnapshot, Capability, ConsentDecision, ModelInfo};
use serde::Serialize;
use tauri::State;

use crate::state::AppState;

type CommandResult<T> = std::result::Result<T, String>;

// ---------------------------------------------------------------------------
// Görev / sohbet
// ---------------------------------------------------------------------------

/// Bir hedefi uçtan uca yürütür (DeskDive tarzı gözlemle → araç çağır →
/// uygula). Görev başlarken yüzen görev kutusu açılır.
#[tauri::command]
pub async fn agent_start_goal(
    app: tauri::AppHandle,
    state: State<'_, AppState>,
    goal: String,
) -> CommandResult<String> {
    if let Err(e) = crate::floating::show(&app) {
        tracing::warn!("yüzen kutu açılamadı: {e}");
    }
    state
        .runtime
        .run_goal(goal)
        .await
        .map_err(|e| e.to_string())
}

/// Yüzen kutudan yazılan istek: görev sürüyorsa ek talimat olarak sıraya
/// girer (duraklatılmışsa sürdürür), görev yoksa aynı sohbette yeni tur başlar.
#[tauri::command]
pub async fn agent_follow_up(state: State<'_, AppState>, text: String) -> CommandResult<String> {
    if state.runtime.follow_up(&text) {
        return Ok(String::new());
    }
    if text.trim().is_empty() {
        return Err("Boş istek gönderilemez.".into());
    }
    state
        .runtime
        .continue_goal(text)
        .await
        .map_err(|e| e.to_string())
}

/// Elle müdahale sonrası duraklatılan görevi sürdürür.
#[tauri::command]
pub fn agent_resume(state: State<'_, AppState>) {
    state.runtime.resume_after_takeover();
}

/// Yüzen kutuyu kapatır, ana pencereyi geri getirir.
#[tauri::command]
pub fn agent_close_box(app: tauri::AppHandle) -> CommandResult<()> {
    crate::floating::hide(&app).map_err(|e| e.to_string())
}

/// Basit sohbet akışı (plan üretmez). Yanıt toplanıp döndürülür.
#[tauri::command]
pub async fn agent_send_message(state: State<'_, AppState>, text: String) -> CommandResult<String> {
    state
        .runtime
        .send_message(&text)
        .await
        .map_err(|e| e.to_string())
}

// ---------------------------------------------------------------------------
// Onay (consent) akışı
// ---------------------------------------------------------------------------

/// UI'dan gelen eylem / izin onay kararı.
#[tauri::command]
pub fn agent_resolve_consent(
    state: State<'_, AppState>,
    request_id: String,
    decision: String,
) -> CommandResult<bool> {
    let decision = match decision.as_str() {
        "approve" => ConsentDecision::Approve,
        "reject" => ConsentDecision::Reject,
        "approve_always" => ConsentDecision::ApproveAlways,
        _ => return Err("geçersiz onay kararı".to_string()),
    };
    Ok(state.runtime.resolve_consent(&request_id, decision))
}

// ---------------------------------------------------------------------------
// Kill switch
// ---------------------------------------------------------------------------

/// Kill switch'i tetikler (hotkey / tepsi / ön uç).
#[tauri::command]
pub fn agent_trigger_kill(state: State<'_, AppState>, source: String) {
    state.runtime.trigger_kill(&source);
}

/// Kill switch'i sıfırlar (yeniden başlatma).
#[tauri::command]
pub fn agent_reset_kill(state: State<'_, AppState>) {
    state.runtime.reset_kill();
}

// ---------------------------------------------------------------------------
// Durum / yetenek / ayar
// ---------------------------------------------------------------------------

#[tauri::command]
pub fn agent_state(state: State<'_, AppState>) -> AgentStateSnapshot {
    state.runtime.state_snapshot()
}

#[tauri::command]
pub fn agent_permissions(state: State<'_, AppState>) -> Vec<Grant> {
    state.permissions.snapshot()
}

/// Yeteneği açar / kapar (`remember`: oturum sonrası kalıcılık).
#[tauri::command]
pub fn agent_set_permission(
    state: State<'_, AppState>,
    capability: Capability,
    enabled: bool,
    remember: bool,
) -> CommandResult<Grant> {
    state
        .permissions
        .set(capability, enabled, remember)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn agent_settings(state: State<'_, AppState>) -> RuntimeSettings {
    state.runtime.settings()
}

#[tauri::command]
pub fn agent_set_settings(
    state: State<'_, AppState>,
    settings: RuntimeSettings,
) -> CommandResult<()> {
    // Model ve servis sabittir (EVREN); yalnızca diğer ayarlar değişir.
    let settings = crate::state::pin_evren(settings);
    state.backup.set_base_url(&settings.backup_base_url);
    state
        .failover
        .configure(crate::state::failover_config(&settings));
    // Kaydedilemese de ayar bu oturumda geçerlidir; hata yalnızca loglanır.
    if let Err(e) = crate::state::save_settings(&state.settings_path, &settings) {
        tracing::warn!("ayarlar kaydedilemedi: {e}");
    }
    state.runtime.set_settings(settings);
    Ok(())
}

// ---------------------------------------------------------------------------
// API anahtarı (keyring / Credential Manager)
// ---------------------------------------------------------------------------

#[tauri::command]
pub fn agent_set_api_key(state: State<'_, AppState>, key: String) -> CommandResult<()> {
    let key = key.trim().to_string();
    if key.is_empty() {
        return Err("API anahtarı boş olamaz".to_string());
    }
    state
        .secure_store
        .set("nim_api_key", &key)
        .map_err(|e| AgentError::Other(e.to_string()).to_string())?;
    // Yeni anahtar yeniden başlatmadan hemen kullanılır.
    state.nim.set_api_key(&key);
    Ok(())
}

/// Anahtar ayarlı mı? (keyring veya `.env` içindeki `NIM_API_KEY`).
#[tauri::command]
pub fn agent_api_key_present(state: State<'_, AppState>) -> bool {
    state.nim.has_api_key()
}

/// Yedek servis anahtarı (boş: anahtarı siler; yerel servisler anahtarsız çalışır).
#[tauri::command]
pub fn agent_set_backup_key(state: State<'_, AppState>, key: String) -> CommandResult<()> {
    let key = key.trim().to_string();
    let stored = if key.is_empty() {
        state.secure_store.delete("backup_api_key")
    } else {
        state.secure_store.set("backup_api_key", &key)
    };
    stored.map_err(|e| AgentError::Other(e.to_string()).to_string())?;
    state.backup.set_api_key(&key);
    Ok(())
}

/// Bağlantı testi: DNS → TCP → anahtar → küçük model isteği. `target`:
/// `"nim"` (NVIDIA, seçili model) veya `"backup"` (yedek servis).
#[tauri::command]
pub async fn agent_test_connection(
    state: State<'_, AppState>,
    target: String,
) -> CommandResult<agent_providers_nim::Diagnosis> {
    let settings = state.runtime.settings();
    let (provider, model) = match target.as_str() {
        "backup" => (std::sync::Arc::clone(&state.backup), settings.backup_model),
        _ => (std::sync::Arc::clone(&state.nim), settings.model),
    };
    if model.trim().is_empty() {
        return Err("Önce bir model adı girin.".into());
    }
    Ok(provider.diagnose(model.trim()).await)
}

/// Yedek servis için kayıtlı anahtar var mı?
#[tauri::command]
pub fn agent_backup_key_present(state: State<'_, AppState>) -> bool {
    state
        .secure_store
        .get("backup_api_key")
        .ok()
        .flatten()
        .is_some_and(|k| !k.trim().is_empty())
}

// ---------------------------------------------------------------------------
// Doğal ses (Gemini / ElevenLabs)
// ---------------------------------------------------------------------------

/// ElevenLabs anahtarı (boş: siler). Credential Manager'da saklanır.
#[tauri::command]
pub fn agent_set_eleven_key(state: State<'_, AppState>, key: String) -> CommandResult<()> {
    let key = key.trim().to_string();
    let stored = if key.is_empty() {
        state.secure_store.delete("elevenlabs_api_key")
    } else {
        state.secure_store.set("elevenlabs_api_key", &key)
    };
    stored.map_err(|e| AgentError::Other(e.to_string()).to_string())
}

#[tauri::command]
pub fn agent_eleven_key_present(state: State<'_, AppState>) -> bool {
    state
        .secure_store
        .get("elevenlabs_api_key")
        .ok()
        .flatten()
        .is_some_and(|k| !k.trim().is_empty())
}

/// Kısa bir cümleyi doğal sesle seslendirir. `engine`: `"gemini"` (yedek servis Gemini ise onun anahtarı)
/// ya da `"elevenlabs"`. Hata olursa arayüz Windows'un kendi sesine geçer.
#[tauri::command]
pub async fn agent_tts(
    state: State<'_, AppState>,
    engine: String,
    text: String,
    model: Option<String>,
    voice: Option<String>,
) -> CommandResult<agent_providers_nim::tts::SpeechAudio> {
    let text: String = text.chars().take(600).collect();
    if text.trim().is_empty() {
        return Err("Okunacak yazı yok".into());
    }
    let key_of = |name: &str| -> Option<String> {
        state
            .secure_store
            .get(name)
            .ok()
            .flatten()
            .filter(|k| !k.trim().is_empty())
    };
    match engine.as_str() {
        "gemini" => {
            let settings = state.runtime.settings();
            if !settings
                .backup_base_url
                .contains("generativelanguage.googleapis.com")
            {
                return Err("Gemini sesi için Ayarlar'da Google Gemini anahtarı gerekli.".into());
            }
            let key = key_of("backup_api_key").ok_or("Google Gemini anahtarı kayıtlı değil.")?;
            let model = model
                .filter(|m| !m.trim().is_empty())
                .unwrap_or_else(|| "gemini-3.8-flash-lite-tts".into());
            let voice = voice
                .filter(|v| !v.trim().is_empty())
                .unwrap_or_else(|| "Kore".into());
            agent_providers_nim::tts::gemini_tts(&key, model.trim(), voice.trim(), &text).await
        }
        "elevenlabs" => {
            let key = key_of("elevenlabs_api_key").ok_or("ElevenLabs anahtarı kayıtlı değil.")?;
            let voice = voice
                .filter(|v| !v.trim().is_empty())
                .unwrap_or_else(|| "EXAVITQu4vr4xnSDxMaL".into());
            agent_providers_nim::tts::elevenlabs_tts(&key, voice.trim(), &text).await
        }
        _ => Err("Bilinmeyen ses servisi".into()),
    }
}

// ---------------------------------------------------------------------------
// Denetim / model / bütçe
// ---------------------------------------------------------------------------

#[tauri::command]
pub fn agent_audit(state: State<'_, AppState>, limit: usize) -> Vec<AuditEntry> {
    state.audit.tail(limit)
}

#[tauri::command]
pub async fn agent_models(state: State<'_, AppState>) -> CommandResult<Vec<ModelInfo>> {
    state.nim.list_models().await.map_err(|e| e.to_string())
}

#[tauri::command]
pub fn agent_budget_status(state: State<'_, AppState>) -> BudgetStatus {
    state.budget.status()
}

// ---------------------------------------------------------------------------
// Denetim girişini sergilemek için yardımcı (Serde açıktır zaten).
// ---------------------------------------------------------------------------

#[derive(Serialize)]
pub struct AuditView {
    pub entries: Vec<AuditEntry>,
}

#[tauri::command]
pub fn agent_audit_view(state: State<'_, AppState>, limit: usize) -> AuditView {
    AuditView {
        entries: state.audit.tail(limit),
    }
}

// ---------------------------------------------------------------------------
// Yerel konumlandırıcı (GoClick-TR)
// ---------------------------------------------------------------------------

#[tauri::command]
pub fn local_model_status(state: State<'_, AppState>) -> crate::local_model::LocalModelStatus {
    state.local_model.status()
}

/// Modeli indirir ve yükler; ilerleme `local_model_status` ile okunur.
#[tauri::command]
pub async fn local_model_download(state: State<'_, AppState>) -> CommandResult<()> {
    std::sync::Arc::clone(&state.local_model)
        .download(std::sync::Arc::clone(&state.runtime))
        .await
}
