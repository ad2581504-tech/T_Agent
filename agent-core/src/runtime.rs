//! AgentRuntime — planla → uygula → gözlemle döngüsü.
//!
//! Güvenlik katmanları bu dosyada sırayla uygulanır:
//! 1. Kill switch kontrolü (her adım başında)
//! 2. Bütçe kontrolü (her API çağrısından önce)
//! 3. İzin kontrolü (default-deny; yoksa `PermissionRequest` + onay bekleme)
//! 4. Risk sınıflandırması (modal onay / engelleme)
//! 5. Guard model taraması (prompt injection → engelle + uyarı)
//! 6. Eylem yürütme + denetim kaydı

use std::collections::{HashMap, HashSet};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, RwLock};
use std::time::Duration;

use base64::Engine;
use serde::{Deserialize, Serialize};
use tokio::sync::{mpsc, oneshot};
use tracing::warn;

use crate::action_executor::ActionExecutor;
use crate::audit::{AuditEntry, AuditLog};
use crate::budget::Budget;
use crate::error::{AgentError, Result};
use crate::guard_model::GuardModel;
use crate::overlay_renderer::{CursorStyle, HighlightStyle, OverlayRenderer};
use crate::permission::PermissionManager;
use crate::planner::TaskPlanner;
use crate::provider::{ChatMessage, ChatRequest, Provider};
use crate::risk::RiskClassifier;
use crate::screen_parser::{build_observation_payload, ScreenCapture, ScreenParser};
use crate::types::*;

// ---------------------------------------------------------------------------
// Kill switch
// ---------------------------------------------------------------------------

/// Anlık durdurma anahtarı. Tetiklendiğinde: eylemler donar, overlay söner,
/// bekleyen onaylar reddedilir, oturum izinleri geri alınır.
#[derive(Default)]
pub struct KillSwitch {
    active: AtomicBool,
    source: Mutex<String>,
}

impl KillSwitch {
    pub fn new() -> Self {
        Self::default()
    }

    /// Tetikle. İlk tetikleme `true` döner.
    pub fn trigger(&self, source: &str) -> bool {
        let first = !self.active.swap(true, Ordering::SeqCst);
        if let Ok(mut s) = self.source.lock() {
            *s = source.to_string();
        }
        first
    }

    pub fn reset(&self) {
        self.active.store(false, Ordering::SeqCst);
    }

    pub fn is_active(&self) -> bool {
        self.active.load(Ordering::SeqCst)
    }

    pub fn source(&self) -> String {
        self.source
            .lock()
            .map(|s| s.clone())
            .unwrap_or_else(|_| "unknown".into())
    }
}

// ---------------------------------------------------------------------------
// Yapılandırma
// ---------------------------------------------------------------------------

/// Runtime ayarları (değişebilir).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RuntimeSettings {
    /// Planlama/sohbet modeli.
    pub model: String,
    /// Guard model için ikinci LLM taraması açık mı?
    pub guard_llm_enabled: bool,
    /// Guard LLM modeli.
    pub guard_model: String,
    /// Türkçe terminoloji çevirisi açık mı?
    pub terminology_enabled: bool,
}

impl Default for RuntimeSettings {
    fn default() -> Self {
        Self {
            model: "nvidia/nemotron-3.5-super-vl-120b-a12b".to_string(),
            guard_llm_enabled: false,
            guard_model: "meta/llama-3.3-70b-instruct".to_string(),
            terminology_enabled: true,
        }
    }
}

/// Runtime zaman aşımı ayarları.
#[derive(Debug, Clone)]
pub struct RuntimeConfig {
    /// Onay beklemesi zaman aşımı (varsayılan ret).
    pub consent_timeout: Duration,
    /// Başarısız adımda yeniden planlama hakkı.
    pub max_replans: u32,
    /// Gözleme giden maksimum öğe sayısı.
    pub observation_element_limit: usize,
}

impl Default for RuntimeConfig {
    fn default() -> Self {
        Self {
            consent_timeout: Duration::from_secs(180),
            max_replans: 2,
            observation_element_limit: 120,
        }
    }
}

// ---------------------------------------------------------------------------
// Bağımlılıklar
// ---------------------------------------------------------------------------

/// Runtime'ı kurmak için platform bağımlılıkları.
pub struct RuntimeDeps {
    pub provider: Arc<dyn Provider>,
    pub capture: Box<dyn ScreenCapture + Send>,
    pub parser: Arc<dyn ScreenParser>,
    pub executor: Arc<dyn ActionExecutor>,
    pub overlay: Arc<dyn OverlayRenderer>,
    pub permissions: Arc<PermissionManager>,
    pub audit: Arc<AuditLog>,
    pub guard: Arc<GuardModel>,
    pub budget: Arc<Budget>,
    pub risk: Arc<RiskClassifier>,
    pub events: mpsc::UnboundedSender<AgentEvent>,
}

// ---------------------------------------------------------------------------
// Runtime
// ---------------------------------------------------------------------------

/// Ajan çalışma zamanı.
pub struct AgentRuntime {
    provider: Arc<dyn Provider>,
    capture: Mutex<Box<dyn ScreenCapture + Send>>,
    parser: Arc<dyn ScreenParser>,
    executor: Arc<dyn ActionExecutor>,
    overlay: Arc<dyn OverlayRenderer>,
    permissions: Arc<PermissionManager>,
    audit: Arc<AuditLog>,
    guard: Arc<GuardModel>,
    budget: Arc<Budget>,
    risk: Arc<RiskClassifier>,
    events: mpsc::UnboundedSender<AgentEvent>,

    kill: Arc<KillSwitch>,
    state: RwLock<AgentState>,
    goal: RwLock<String>,
    current_step: RwLock<Option<u32>>,
    settings: RwLock<RuntimeSettings>,
    last_observation: Mutex<Option<ScreenParseResult>>,
    /// "Bu uygulama için her zaman izin ver" listesi (oturum içi).
    always_allowed_apps: Mutex<HashSet<String>>,
    pending: Mutex<HashMap<String, oneshot::Sender<ConsentDecision>>>,
    config: RuntimeConfig,
}

impl AgentRuntime {
    pub fn new(deps: RuntimeDeps) -> Self {
        Self {
            provider: deps.provider,
            capture: Mutex::new(deps.capture),
            parser: deps.parser,
            executor: deps.executor,
            overlay: deps.overlay,
            permissions: deps.permissions,
            audit: deps.audit,
            guard: deps.guard,
            budget: deps.budget,
            risk: deps.risk,
            events: deps.events,
            kill: Arc::new(KillSwitch::new()),
            state: RwLock::new(AgentState::Idle),
            goal: RwLock::new(String::new()),
            current_step: RwLock::new(None),
            settings: RwLock::new(RuntimeSettings::default()),
            last_observation: Mutex::new(None),
            always_allowed_apps: Mutex::new(HashSet::new()),
            pending: Mutex::new(HashMap::new()),
            config: RuntimeConfig::default(),
        }
    }

    // -- genel ------------------------------------------------------------

    pub fn kill_switch(&self) -> Arc<KillSwitch> {
        Arc::clone(&self.kill)
    }

    pub fn permissions(&self) -> Arc<PermissionManager> {
        Arc::clone(&self.permissions)
    }

    pub fn audit(&self) -> Arc<AuditLog> {
        Arc::clone(&self.audit)
    }

    pub fn budget(&self) -> Arc<Budget> {
        Arc::clone(&self.budget)
    }

    pub fn settings(&self) -> RuntimeSettings {
        self.settings.read().map(|s| s.clone()).unwrap_or_default()
    }

    pub fn set_settings(&self, settings: RuntimeSettings) {
        if let Ok(mut s) = self.settings.write() {
            *s = settings;
        }
    }

    pub fn state_snapshot(&self) -> AgentStateSnapshot {
        AgentStateSnapshot {
            state: self.state.read().map(|s| *s).unwrap_or_default(),
            goal: self.goal.read().map(|g| g.clone()).unwrap_or_default(),
            current_step_id: self.current_step.read().ok().and_then(|g| *g),
            kill_active: self.kill.is_active(),
        }
    }

    pub fn emit(&self, event: AgentEvent) {
        let _ = self.events.send(event);
    }

    fn set_state(&self, state: AgentState) {
        if let Ok(mut s) = self.state.write() {
            *s = state;
        }
        self.emit(AgentEvent::State { state });
    }

    fn set_step(&self, step: Option<u32>) {
        if let Ok(mut s) = self.current_step.write() {
            *s = step;
        }
    }

    /// Kill switch'i tetikle (hotkey / tepsiden çağrılır).
    pub fn trigger_kill(&self, source: &str) {
        if self.kill.trigger(source) {
            self.audit.log_kill_switch(source);
            warn!(source, "kill switch tetiklendi");

            // Bekleyen onayları reddet.
            let drained: Vec<_> = self
                .pending
                .lock()
                .map(|mut p| p.drain().collect())
                .unwrap_or_default();
            for (id, tx) in drained {
                let _ = tx.send(ConsentDecision::Reject);
                self.emit(AgentEvent::ConsentResolved {
                    request_id: id,
                    approved: false,
                });
            }

            self.executor.set_kill_switch(true);
            let _ = self.overlay.set_visible(false);
            let _ = self.overlay.hide();
            self.permissions.revoke_session();
            self.set_step(None);
            self.set_state(AgentState::Killed);
            self.emit(AgentEvent::Log {
                level: "error".into(),
                message: "Kill switch: tüm modüller durduruldu.".into(),
            });
        }
    }

    /// Kill switch'i sıfırla (yeniden başlatma).
    pub fn reset_kill(&self) {
        self.kill.reset();
        self.executor.set_kill_switch(false);
        self.set_state(AgentState::Idle);
    }

    // -- onay akışı -------------------------------------------------------

    fn register_pending(&self) -> (String, oneshot::Receiver<ConsentDecision>) {
        let id = uuid::Uuid::new_v4().to_string();
        let (tx, rx) = oneshot::channel();
        if let Ok(mut map) = self.pending.lock() {
            map.insert(id.clone(), tx);
        }
        (id, rx)
    }

    /// UI'dan gelen onay kararını iletir.
    pub fn resolve_consent(&self, request_id: &str, decision: ConsentDecision) -> bool {
        let sender = self
            .pending
            .lock()
            .ok()
            .and_then(|mut m| m.remove(request_id));
        if let Some(tx) = sender {
            let approved = matches!(
                decision,
                ConsentDecision::Approve | ConsentDecision::ApproveAlways
            );
            let _ = tx.send(decision);
            self.emit(AgentEvent::ConsentResolved {
                request_id: request_id.to_string(),
                approved,
            });
            true
        } else {
            false
        }
    }

    async fn await_consent(
        &self,
        request_id: &str,
        rx: oneshot::Receiver<ConsentDecision>,
    ) -> ConsentDecision {
        match tokio::time::timeout(self.config.consent_timeout, rx).await {
            Ok(Ok(decision)) => decision,
            Ok(Err(_)) => ConsentDecision::Reject,
            Err(_) => {
                warn!("onay zaman aşımı: {request_id}");
                ConsentDecision::Reject
            }
        }
    }

    /// Yetenek izni iste (verilmişse doğrudan geç).
    pub async fn ensure_capability(&self, cap: Capability, reason: &str) -> Result<bool> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        if self.permissions.is_granted(cap) {
            return Ok(true);
        }

        let (request_id, rx) = self.register_pending();
        self.set_state(AgentState::AwaitingConsent);
        self.emit(AgentEvent::PermissionRequest {
            request_id: request_id.clone(),
            capability: cap,
            reason: reason.to_string(),
            risk: cap.risk(),
        });
        self.audit.append_lossy(
            AuditEntry::new(
                "permission.request",
                "pending",
                format!("capability={:?} reason={reason}", cap),
            )
            .with_capability(cap),
        );

        let decision = self.await_consent(&request_id, rx).await;
        let granted = matches!(
            decision,
            ConsentDecision::Approve | ConsentDecision::ApproveAlways
        );
        let remember = matches!(decision, ConsentDecision::ApproveAlways);
        if granted {
            let _ = self.permissions.set(cap, true, remember);
        } else {
            self.audit.log_permission(cap, false, false);
        }
        self.set_state(AgentState::Executing);
        Ok(granted)
    }

    // -- gözlem -----------------------------------------------------------

    /// Ekranı yakala + ayrıştır + guard tara. (Senkron; await içinde guard tutulmaz.)
    fn observe_blocking(&self) -> Result<ScreenParseResult> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }

        let (frame, preview_png) = {
            let mut cap = self
                .capture
                .lock()
                .map_err(|_| AgentError::Capture("yakalama kilidi bozuk".into()))?;
            let frame = cap.capture()?;
            let preview = cap.capture_png_preview(480).ok();
            (frame, preview)
        };

        let mut parsed = self.parser.parse(&frame)?;
        if let Some(png) = preview_png {
            parsed.screenshot_png_b64 =
                Some(base64::engine::general_purpose::STANDARD.encode(&png));
        }
        parsed.backend = format!("{}+{}", self.capture_backend_name(), parsed.backend);

        // Guard taraması — engellenen içerik API'ye çıkmaz.
        let verdict = self.guard.scan_observation(&parsed);
        if verdict.blocked {
            self.audit.log_guard(&verdict.matched, "blocked");
            self.emit(AgentEvent::GuardAlert {
                message: "Ekran metninde prompt injection deseni tespit edildi; işlem durduruldu."
                    .into(),
                matched: verdict.matched.clone(),
            });
            return Err(AgentError::GuardBlocked(verdict.matched.join(", ")));
        }
        if !verdict.warnings.is_empty() {
            self.audit.log_guard(&verdict.warnings, "warn");
            self.emit(AgentEvent::GuardAlert {
                message: "Şüpheli içerik uyarısı (eylem engellenmedi).".into(),
                matched: verdict.warnings.clone(),
            });
        }

        if let Ok(mut last) = self.last_observation.lock() {
            *last = Some(parsed.clone());
        }
        Ok(parsed)
    }

    fn capture_backend_name(&self) -> String {
        self.capture
            .lock()
            .map(|c| c.backend_name().to_string())
            .unwrap_or_else(|_| "unknown".into())
    }

    fn last_screenshot_b64(&self) -> Option<String> {
        self.last_observation
            .lock()
            .ok()
            .and_then(|o| o.as_ref().and_then(|o| o.screenshot_png_b64.clone()))
    }

    fn find_element(&self, id: &str) -> Option<ScreenElement> {
        self.last_observation
            .lock()
            .ok()
            .and_then(|o| o.as_ref()?.elements.iter().find(|e| e.id == id).cloned())
    }

    // -- sohbet (streaming) ----------------------------------------------

    /// Basit sohbet akışı — Chat paneli için (plan üretmez).
    pub async fn send_message(&self, text: &str) -> Result<String> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        self.budget.check()?;
        if !self
            .ensure_capability(
                Capability::ApiAccess,
                "Yanıt üretmek için NVIDIA NIM API'sine gönderilir.",
            )
            .await?
        {
            return Err(AgentError::PermissionDenied {
                capability: "api_access".into(),
            });
        }

        let settings = self.settings();
        let request = ChatRequest::new(
            settings.model.clone(),
            vec![
                ChatMessage::system(
                    "Sen Türkçe öncelikli, masaüstü bilgisayar-kullanımı asistanısın. \
Kısa, net ve güvenli yanıtlar ver. Asla parola/anahtar isteme.",
                ),
                ChatMessage::user(text),
            ],
        );

        let mut stream = self.provider.chat_stream(request.clone()).await?;
        let mut full = String::new();
        let mut usage = TokenUsage::default();
        while let Some(chunk) = futures::StreamExt::next(&mut stream).await {
            if self.kill.is_active() {
                self.emit(AgentEvent::Log {
                    level: "warn".into(),
                    message: "Akış kill switch ile kesildi.".into(),
                });
                break;
            }
            match chunk? {
                crate::provider::ProviderChunk::Delta { text } => {
                    full.push_str(&text);
                    self.emit(AgentEvent::Stream { text });
                }
                crate::provider::ProviderChunk::Usage { usage: u } => {
                    usage = usage.saturating_add(&u);
                }
                crate::provider::ProviderChunk::Done { .. } => {}
            }
        }

        self.record_usage(&settings.model, &usage);
        Ok(full)
    }

    fn record_usage(&self, model: &str, usage: &TokenUsage) {
        if usage.total_tokens == 0 {
            return;
        }
        let cost = self.provider.estimate_cost_usd(model, usage);
        if let Err(e) = self.budget.record(usage, cost) {
            self.emit(AgentEvent::Error {
                message: format!("Bütçe: {e}"),
            });
        }
        self.emit(AgentEvent::Usage {
            model: model.to_string(),
            usage: *usage,
            cost_usd: cost,
        });
        self.audit.log_api(model, usage.total_tokens, cost);
    }

    // -- ana döngü --------------------------------------------------------

    /// Görevi uçtan uca yürütür. Özet döndürür.
    pub async fn run_goal(&self, goal: String) -> Result<String> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        self.budget.check()?;

        // API erişimi zorunlu.
        if !self
            .ensure_capability(
                Capability::ApiAccess,
                "Görev planlaması için görev metni NVIDIA NIM API'sine gönderilecek.",
            )
            .await?
        {
            return Err(AgentError::PermissionDenied {
                capability: "api_access".into(),
            });
        }

        if let Ok(mut g) = self.goal.write() {
            *g = goal.clone();
        }
        self.set_step(None);
        self.set_state(AgentState::Planning);

        // İlk gözlem (izinliyse).
        let mut observation_json = None;
        if self.permissions.is_granted(Capability::ScreenCapture) {
            match self.observe_blocking() {
                Ok(obs) => {
                    observation_json = Some(build_observation_payload(
                        &obs,
                        self.config.observation_element_limit,
                    ));
                }
                Err(AgentError::GuardBlocked(_)) => {
                    self.set_state(AgentState::Failed);
                    return Err(AgentError::GuardBlocked(
                        "ilk gözlemde injection tespit edildi".into(),
                    ));
                }
                Err(e) => {
                    warn!("ilk gözlem alınamadı: {e}");
                    self.emit(AgentEvent::Log {
                        level: "warn".into(),
                        message: format!("Ekran gözlemi alınamadı: {e}"),
                    });
                }
            }
        }

        let plan = self
            .build_plan(&goal, observation_json.as_deref(), None)
            .await?;
        self.execute_plan(goal, plan).await
    }

    async fn build_plan(
        &self,
        goal: &str,
        observation_json: Option<&str>,
        prior_status: Option<&str>,
    ) -> Result<Plan> {
        let settings = self.settings();
        let planner = TaskPlanner::new(Arc::clone(&self.provider), settings.model.clone());
        let events = self.events.clone();
        let (plan, raw) = planner
            .plan(goal, observation_json, prior_status, move |delta| {
                let _ = events.send(AgentEvent::Stream { text: delta });
            })
            .await?;

        // Kullanıcı planın JSON'unu da görsün (şeffaflık).
        self.emit(AgentEvent::Stream {
            text: format!("\n\n```json\n{}\n```\n", truncate(&raw, 4000)),
        });
        self.emit(AgentEvent::Plan { plan: plan.clone() });
        Ok(plan)
    }

    async fn execute_plan(&self, goal: String, mut plan: Plan) -> Result<String> {
        let mut replans = plan.replan_count;

        'plan: loop {
            self.set_state(AgentState::Executing);
            let mut idx = 0usize;

            while idx < plan.steps.len() {
                // --- kill & bütçe ---
                if self.kill.is_active() {
                    self.set_state(AgentState::Killed);
                    return Err(AgentError::Killed);
                }
                if let Err(e) = self.budget.check() {
                    self.set_state(AgentState::Failed);
                    self.emit(AgentEvent::Error {
                        message: e.to_string(),
                    });
                    return Err(e);
                }

                let mut step = plan.steps[idx].clone();
                self.set_step(Some(step.id));
                step.status = StepStatus::Running;
                self.emit(AgentEvent::StepStart {
                    step_id: step.id,
                    intent: step.intent.clone(),
                });

                // --- hedef öğe + risk ---
                let target = match &step.action {
                    Action::Click { element_id, .. }
                    | Action::DoubleClick { element_id, .. }
                    | Action::TypeText { element_id, .. } => {
                        element_id.as_deref().and_then(|id| self.find_element(id))
                    }
                    _ => None,
                };
                let classification = self.risk.classify(&step.action, target.as_ref());
                step.risk = classification.level;

                // --- engellenen eylem ---
                if classification.blocked {
                    step.status = StepStatus::Blocked;
                    self.emit(AgentEvent::StepEnd {
                        step_id: step.id,
                        status: step.status,
                        detail: classification.reasons.join(" "),
                    });
                    self.audit.log_action(
                        &step.action.describe_tr(),
                        "blocked",
                        target.as_ref().map(|t| t.app.as_str()),
                    );
                    self.set_state(AgentState::Failed);
                    return Err(AgentError::GuardBlocked(classification.reasons.join(" ")));
                }

                // --- modal onay (riskli eylem) ---
                let app = target.as_ref().map(|t| t.app.clone()).unwrap_or_default();
                let always = self
                    .always_allowed_apps
                    .lock()
                    .map(|s| s.contains(&app) && !app.is_empty())
                    .unwrap_or(false);

                if classification.requires_modal && !always {
                    self.set_state(AgentState::AwaitingConsent);
                    let (request_id, rx) = self.register_pending();
                    self.emit(AgentEvent::ActionRequest {
                        request_id: request_id.clone(),
                        action: step.action.clone(),
                        risk: classification.level,
                        reasons: classification.reasons.clone(),
                        screenshot_png_b64: self.last_screenshot_b64(),
                        app: if app.is_empty() {
                            None
                        } else {
                            Some(app.clone())
                        },
                    });
                    self.audit.append_lossy(
                        AuditEntry::new("action.request", "pending", step.action.describe_tr())
                            .with_target(if app.is_empty() {
                                "bilinmeyen".into()
                            } else {
                                app.clone()
                            }),
                    );

                    let decision = self.await_consent(&request_id, rx).await;
                    match decision {
                        ConsentDecision::Approve => {}
                        ConsentDecision::ApproveAlways => {
                            if !app.is_empty() {
                                if let Ok(mut s) = self.always_allowed_apps.lock() {
                                    s.insert(app.clone());
                                }
                            }
                        }
                        ConsentDecision::Reject => {
                            step.status = StepStatus::Blocked;
                            self.emit(AgentEvent::StepEnd {
                                step_id: step.id,
                                status: step.status,
                                detail: "Kullanıcı eylemi reddetti.".into(),
                            });
                            self.audit
                                .log_action(&step.action.describe_tr(), "denied", Some(&app));
                            self.set_state(AgentState::Failed);
                            return Err(AgentError::PermissionDenied {
                                capability: "risky_action".into(),
                            });
                        }
                    }
                    self.set_state(AgentState::Executing);
                }

                // --- yetenek izni ---
                if let Some(cap) = step.action.required_capability() {
                    let reason = match cap {
                        Capability::Mouse => format!("Fare eylemi: {}", step.action.describe_tr()),
                        Capability::Keyboard => {
                            format!("Klavye eylemi: {}", step.action.describe_tr())
                        }
                        other => format!("{} gerekli", other.label_tr()),
                    };
                    if !self.ensure_capability(cap, &reason).await? {
                        step.status = StepStatus::Blocked;
                        self.emit(AgentEvent::StepEnd {
                            step_id: step.id,
                            status: step.status,
                            detail: format!("{} izni verilmedi.", cap.label_tr()),
                        });
                        self.set_state(AgentState::Failed);
                        return Err(AgentError::PermissionDenied {
                            capability: format!("{cap:?}").to_lowercase(),
                        });
                    }
                }

                // --- overlay geri bildirimi ---
                if self.permissions.is_granted(Capability::Overlay) {
                    let coords = match &step.action {
                        Action::Click { x, y, .. }
                        | Action::DoubleClick { x, y, .. }
                        | Action::RightClick { x, y }
                        | Action::MoveMouse { x, y }
                        | Action::Scroll { x, y, .. } => Some((*x, *y)),
                        _ => None,
                    };
                    if let Some((x, y)) = coords {
                        let _ = self.overlay.move_cursor(x, y);
                        let _ = self.overlay.set_cursor_style(CursorStyle::Ready);
                        if let Some(t) = &target {
                            let _ = self.overlay.highlight(t.bbox, HighlightStyle::Target);
                        }
                        let _ = self.overlay.tooltip(&step.intent, x, y);
                    }
                }

                // --- yürütme ---
                if self.kill.is_active() {
                    self.set_state(AgentState::Killed);
                    return Err(AgentError::Killed);
                }
                let outcome = match self.executor.execute(&step.action).await {
                    Ok(o) => o,
                    Err(e) => {
                        step.status = StepStatus::Failed;
                        self.emit(AgentEvent::StepEnd {
                            step_id: step.id,
                            status: step.status,
                            detail: e.to_string(),
                        });
                        self.audit
                            .log_action(&step.action.describe_tr(), "error", None);
                        return Err(e);
                    }
                };

                step.status = if outcome.success {
                    StepStatus::Done
                } else {
                    StepStatus::Failed
                };
                self.emit(AgentEvent::StepEnd {
                    step_id: step.id,
                    status: step.status,
                    detail: outcome.detail.clone(),
                });
                self.audit.log_action(
                    &step.action.describe_tr(),
                    if outcome.success { "ok" } else { "error" },
                    if app.is_empty() { None } else { Some(&app) },
                );
                plan.steps[idx].status = step.status;
                plan.steps[idx].risk = step.risk;

                // --- terminal eylem ---
                if let Action::Done { summary } = &step.action {
                    self.set_step(None);
                    self.set_state(AgentState::Completed);
                    self.emit(AgentEvent::Done {
                        summary: summary.clone(),
                    });
                    return Ok(summary.clone());
                }
                if let Action::Fail { reason } = &step.action {
                    self.set_step(None);
                    self.set_state(AgentState::Failed);
                    self.emit(AgentEvent::Error {
                        message: reason.clone(),
                    });
                    return Err(AgentError::Other(reason.clone()));
                }

                // --- başarısızlık → replan ---
                if !outcome.success {
                    if replans < self.config.max_replans {
                        replans += 1;
                        let status = self.summarize_plan_status(&plan, idx, &outcome.detail);
                        let obs_json = self
                            .permissions
                            .is_granted(Capability::ScreenCapture)
                            .then(|| self.observe_blocking().ok())
                            .flatten()
                            .map(|o| {
                                build_observation_payload(&o, self.config.observation_element_limit)
                            });
                        self.set_state(AgentState::Planning);
                        let mut new_plan = self
                            .build_plan(&goal, obs_json.as_deref(), Some(&status))
                            .await?;
                        new_plan.replan_count = replans;
                        plan = new_plan;
                        continue 'plan;
                    }
                    self.set_step(None);
                    self.set_state(AgentState::Failed);
                    return Err(AgentError::Action(format!(
                        "adım {} başarısız ve yeniden planlama hakkı tükendi: {}",
                        step.id, outcome.detail
                    )));
                }

                // --- adım arası gözlem ---
                if self.permissions.is_granted(Capability::ScreenCapture) && !self.kill.is_active()
                {
                    self.set_state(AgentState::Observing);
                    match self.observe_blocking() {
                        Ok(_) => {}
                        Err(AgentError::GuardBlocked(m)) => {
                            self.set_state(AgentState::Failed);
                            return Err(AgentError::GuardBlocked(m));
                        }
                        Err(e) => {
                            warn!("adım arası gözlem başarısız: {e}");
                        }
                    }
                    self.set_state(AgentState::Executing);
                }

                idx += 1;
            }

            // Plan bitti ama terminal eylem yok → tamamlandı say.
            let summary = format!(
                "Planın {} adımı tamamlandı (terminal eylem üretilmedi).",
                plan.steps.len()
            );
            self.set_step(None);
            self.set_state(AgentState::Completed);
            self.emit(AgentEvent::Done {
                summary: summary.clone(),
            });
            return Ok(summary);
        }
    }

    fn summarize_plan_status(&self, plan: &Plan, failed_idx: usize, detail: &str) -> String {
        let mut lines = Vec::new();
        for (i, s) in plan.steps.iter().enumerate() {
            let mark = match s.status {
                StepStatus::Done => "tamam",
                StepStatus::Failed => "başarısız",
                StepStatus::Blocked => "engellendi",
                _ => "bekliyor",
            };
            lines.push(format!("{}. [{}] {}", s.id, mark, s.intent));
            if i == failed_idx {
                lines.push(format!("   → hata: {detail}"));
            }
        }
        lines.join("\n")
    }
}

fn truncate(s: &str, max: usize) -> String {
    if s.chars().count() <= max {
        s.to_string()
    } else {
        let cut: String = s.chars().take(max).collect();
        format!("{cut}…")
    }
}
