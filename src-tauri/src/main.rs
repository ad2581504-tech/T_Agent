//! `tubitak-bilgisayar-kullanicisi` — Tauri 2 giriş noktası (bin crate).
//!
//! Uygulama durumu (`src_tauri::state::AppState`) kurar, olay akışını
//! (`src_tauri::ipc::forward_events`) başlatır ve komutları kaydeder.

#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use src_tauri::ipc::forward_events;
use src_tauri::state::AppState;
use tauri::{Builder, Manager};

fn main() {
    dotenvy::dotenv().ok();
    tracing_subscriber::fmt::init();

    Builder::default()
        .setup(|app| {
            let (state, event_rx) = AppState::new(app.handle())?;
            let app_handle = app.handle().clone();

            tauri::async_runtime::spawn(forward_events(app_handle, event_rx));

            app.manage(state);

            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            src_tauri::commands::agent_start_goal,
            src_tauri::commands::agent_send_message,
            src_tauri::commands::agent_follow_up,
            src_tauri::commands::agent_resume,
            src_tauri::commands::agent_close_box,
            src_tauri::commands::agent_resolve_consent,
            src_tauri::commands::agent_trigger_kill,
            src_tauri::commands::agent_reset_kill,
            src_tauri::commands::agent_state,
            src_tauri::commands::agent_permissions,
            src_tauri::commands::agent_set_permission,
            src_tauri::commands::agent_settings,
            src_tauri::commands::agent_set_settings,
            src_tauri::commands::agent_set_api_key,
            src_tauri::commands::agent_api_key_present,
            src_tauri::commands::agent_set_backup_key,
            src_tauri::commands::agent_backup_key_present,
            src_tauri::commands::agent_test_connection,
            src_tauri::commands::agent_audit,
            src_tauri::commands::agent_models,
            src_tauri::commands::agent_budget_status,
            src_tauri::commands::agent_audit_view,
            src_tauri::commands::agent_set_eleven_key,
            src_tauri::commands::agent_eleven_key_present,
            src_tauri::commands::agent_tts,
            src_tauri::commands::local_model_status,
            src_tauri::commands::local_model_download,
        ])
        .run(tauri::generate_context!())
        .expect("Tauri uygulaması başlatılamadı");
}
