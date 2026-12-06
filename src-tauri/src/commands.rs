//! Tauri komutları — ön uçla (IPC) sözleşme. Tüm komutlar
//! [`agent_core::AgentRuntime`] üzerinden çalışır ve güvenlik katmanlarını
//! (izin, bütçe, guard, kill switch) çalışma-zamanı uygular.

use agent_core::audit::AuditEntry;
use agent_core::budget::BudgetStatus;
use agent_core::error::AgentError;
use agent_core::permission::Grant;
use agent_core::runtime::RuntimeSettings;
use agent_core::types::{AgentStateSnapshot, Capability, ConsentDecision, ModelInfo};
use serde::Serialize;
use tauri::State;

use crate::state::AppState;

type CommandResult<T> = std::result::Result<T, String>;

// ---------------------------------------------------------------------------
// Görev / sohbet
// ---------------------------------------------------------------------------

/// Bir hedefi uçtan uca yürütür (plan → uygula → gözlemle → yeniden planla).
#[tauri::command]
pub async fn agent_start_goal(state: State<'_, AppState>, goal: String) -> CommandResult<String> {
    state
        .runtime
        .run_goal(goal)
        .await
        .map_err(|e| e.to_string())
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
    state.runtime.set_settings(settings);
    Ok(())
}

// ---------------------------------------------------------------------------
// API anahtarı (keyring / Credential Manager)
// ---------------------------------------------------------------------------

#[tauri::command]
pub fn agent_set_api_key(state: State<'_, AppState>, key: String) -> CommandResult<()> {
    state
        .secure_store
        .set("nim_api_key", &key)
        .map_err(|e| AgentError::Other(e.to_string()).to_string())?;
    Ok(())
}

#[tauri::command]
pub fn agent_api_key_present(state: State<'_, AppState>) -> bool {
    state
        .secure_store
        .get("nim_api_key")
        .ok()
        .flatten()
        .map(|k| !k.trim().is_empty())
        .unwrap_or(false)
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
    state
        .provider
        .list_models()
        .await
        .map_err(|e| e.to_string())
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
