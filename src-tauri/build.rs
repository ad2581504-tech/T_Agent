fn main() {
    // Uygulamanın kendi `#[tauri::command]` fonksiyonları için
    // `allow-$command` / `deny-$command` izinlerini üretir; bu izinler
    // `capabilities/default.json` içinden referanslanır.
    const COMMANDS: &[&str] = &[
        "agent_start_goal",
        "agent_send_message",
        "agent_follow_up",
        "agent_resume",
        "agent_close_box",
        "agent_resolve_consent",
        "agent_trigger_kill",
        "agent_reset_kill",
        "agent_state",
        "agent_permissions",
        "agent_set_permission",
        "agent_settings",
        "agent_set_settings",
        "agent_set_api_key",
        "agent_api_key_present",
        "agent_audit",
        "agent_models",
        "agent_budget_status",
        "agent_audit_view",
        "local_model_status",
        "local_model_download",
    ];

    tauri_build::try_build(
        tauri_build::Attributes::new()
            .app_manifest(tauri_build::AppManifest::new().commands(COMMANDS)),
    )
    .expect("tauri-build başarısız oldu");
}
