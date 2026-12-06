//! Uygulama durumu — `AgentRuntime` ile platform katmanının birleştirildiği
//! paylaşılan durum. Tauri [`tauri::State`] üzerinden komutlara erişilir.

use agent_core::audit::AuditLog;
use agent_core::budget::Budget;
use agent_core::error::Result;
use agent_core::permission::PermissionManager;
use agent_core::provider::Provider;
use agent_core::risk::RiskClassifier;
use agent_core::runtime::{AgentRuntime, RuntimeDeps};
use agent_core::secrets::SecureStore;
use agent_core::types::AgentEvent;
use agent_providers_nim::{NimConfig, NimProvider};
use agent_windows::{
    create_capture, create_executor, create_overlay, create_parser, create_secure_store,
};
use std::path::PathBuf;
use std::sync::Arc;
use tauri::{AppHandle, Manager};
use tokio::sync::mpsc;

/// Paylaşılan uygulama durumu.
pub struct AppState {
    pub runtime: Arc<AgentRuntime>,
    pub event_tx: mpsc::UnboundedSender<AgentEvent>,
    pub provider: Arc<dyn Provider>,
    pub secure_store: Arc<dyn SecureStore>,
    pub audit: Arc<AuditLog>,
    pub permissions: Arc<PermissionManager>,
    pub budget: Arc<Budget>,
}

impl AppState {
    /// Tauri `AppHandle` üzerinden platform ve NIM bağımlılıklarını çözer ve
    /// çalışma zamanını kurar. `(durum, olay_alıcısı)` döndürür; alıcı
    /// `ipc::forward_events` tarafından tüketilir.
    pub fn new(app: &AppHandle) -> Result<(AppState, mpsc::UnboundedReceiver<AgentEvent>)> {
        let app_dir = app
            .path()
            .app_data_dir()
            .unwrap_or_else(|_| PathBuf::from(":memory:"));
        let _ = std::fs::create_dir_all(&app_dir);

        // Denetim kaydı ve izin yöneticisi (varsayılan: hepsi kapalı).
        let audit = Arc::new(AuditLog::open(&app_dir)?);
        // "Hatırla" ile verilen izinler permissions.json'a yazılır ve sonraki
        // açılışta geri yüklenir (dizin verilmezse hiçbir zaman kalıcı olmazdı).
        let permissions = Arc::new(PermissionManager::new((*audit).clone(), Some(&app_dir)));
        let budget = Arc::new(Budget::new(Some(&app_dir)));

        let guard = Arc::new(agent_core::guard_model::GuardModel::default());
        let risk = Arc::new(RiskClassifier::new(Vec::new()));

        // Güvenli saklayıcı: Windows Credential Manager (keyring). Linux'ta
        // mock döner; üretim hedefi Windows'tur.
        let secure_store: Arc<dyn SecureStore> = create_secure_store()?;

        // NIM sağlayıcısı. Anahtar sırası: keyring (kalıcı), NIM_API_KEY ortamı.
        let api_key = secure_store
            .get("nim_api_key")
            .ok()
            .flatten()
            .filter(|k| !k.trim().is_empty())
            .or_else(|| std::env::var("NIM_API_KEY").ok())
            .filter(|k| !k.trim().is_empty() && k.trim() != "nvapi-SIZIN_API_ANAHTARINIZ")
            .unwrap_or_default();
        let mut config = NimConfig::from_env();
        // Örnek (yer tutucu) anahtar asla kullanılmaz.
        config.api_key = api_key;
        // Anahtar yoksa da uygulama açılır; ilk istekte anlaşılır hata döner.
        let provider: Arc<dyn Provider> = Arc::new(NimProvider::new(config)?);

        // Platform katmanı: yakalama, ayrıştırıcı, overlay, yürütücü.
        let capture = create_capture()?;
        let parser = create_parser()?;
        let overlay = create_overlay()?;
        // Sanal imleci çalışma zamanı yönetir (Overlay iznine bağlı); yürütücü
        // yalnızca gerçek girdiyi enjekte eder.
        let executor = create_executor(None);

        let (event_tx, event_rx) = mpsc::unbounded_channel::<AgentEvent>();

        let deps = RuntimeDeps {
            provider: Arc::clone(&provider),
            capture,
            parser: Arc::clone(&parser),
            executor: Arc::clone(&executor),
            overlay: Arc::clone(&overlay),
            permissions: Arc::clone(&permissions),
            audit: Arc::clone(&audit),
            guard: Arc::clone(&guard),
            budget: Arc::clone(&budget),
            risk: Arc::clone(&risk),
            events: event_tx.clone(),
        };
        let runtime = Arc::new(AgentRuntime::new(deps));

        // Global kill switch: Ctrl+Alt+Shift+K (uygulama odakta olmasa da).
        let hotkey_runtime = Arc::clone(&runtime);
        agent_windows::spawn_kill_hotkey(Arc::new(move || {
            hotkey_runtime.trigger_kill("hotkey");
        }));

        Ok((
            AppState {
                runtime,
                event_tx,
                provider,
                secure_store,
                audit,
                permissions,
                budget,
            },
            event_rx,
        ))
    }
}
