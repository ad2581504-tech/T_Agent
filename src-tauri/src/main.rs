//! `tubitak-bilgisayar-kullanicisi` â€” Tauri 2 giriÅŸ noktasÄ± (bin crate).
//!
//! Uygulama durumu (`src_tauri::state::AppState`) kurar, olay akÄ±ÅŸÄ±nÄ±
//! (`src_tauri::ipc::forward_events`) baÅŸlatÄ±r ve komutlarÄ± kaydeder.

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
            src_tauri::commands::agent_audit,
            src_tauri::commands::agent_models,
            src_tauri::commands::agent_budget_status,
            src_tauri::commands::agent_audit_view,
        ])
        .run(tauri::generate_context!())
        .expect("Tauri uygulamasÄ± baÅŸlatÄ±lamadÄ±");
}

