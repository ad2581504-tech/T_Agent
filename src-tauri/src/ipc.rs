//! Çalışma-zamanı olaylarını Tauri penceresine `agent-event` olarak iletir.

use agent_core::types::AgentEvent;
use tauri::{AppHandle, Emitter};

pub async fn forward_events(
    app: AppHandle,
    mut rx: tokio::sync::mpsc::UnboundedReceiver<AgentEvent>,
) {
    while let Some(event) = rx.recv().await {
        // Olay nesne olarak gönderilir (JSON dizgesi değil): ön uç
        // `event.payload.kind` alanını doğrudan okur.
        let _ = app.emit("agent-event", &event);
    }
}
