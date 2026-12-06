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
use crate::planner::{Observation, PlannerOptions, TaskPlanner};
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
    /// Modelin "düşünme" modu: daha isabetli ama daha yavaş.
    #[serde(default)]
    pub thinking: bool,
}

/// Varsayılan görsel dil modeli (ekran görüntüsü okuyabilir).
pub const DEFAULT_VISION_MODEL: &str = "nvidia/nemotron-3.5-super-vl-120b-a12b";

impl Default for RuntimeSettings {
    fn default() -> Self {
        Self {
            model: DEFAULT_VISION_MODEL.to_string(),
            guard_llm_enabled: false,
            guard_model: "meta/llama-3.3-70b-instruct".to_string(),
            terminology_enabled: true,
            thinking: false,
        }
    }
}

/// Runtime zaman aşımı ayarları.
#[derive(Debug, Clone)]
pub struct RuntimeConfig {
    /// Onay beklemesi zaman aşımı (varsayılan ret).
    pub consent_timeout: Duration,
    /// Bir görevdeki en fazla gözlem → karar → eylem turu.
    pub max_turns: u32,
    /// Art arda başarısız eylem sınırı (aşılınca görev durur).
    pub max_consecutive_failures: u32,
    /// Gözleme giden maksimum öğe sayısı.
    pub observation_element_limit: usize,
    /// Modele giden ekran görüntüsünün azami genişliği (px).
    pub screenshot_max_width: u32,
    /// Eylemlerden sonra ekranın oturması için bekleme.
    pub settle: Duration,
    /// Sanal imlecin hedefe süzülmesi için eylem öncesi bekleme.
    pub cursor_glide: Duration,
}

impl Default for RuntimeConfig {
    fn default() -> Self {
        Self {
            consent_timeout: Duration::from_secs(180),
            max_turns: 30,
            max_consecutive_failures: 3,
            observation_element_limit: 80,
            screenshot_max_width: 1280,
            settle: Duration::from_millis(700),
            cursor_glide: Duration::from_millis(350),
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
    /// Bir görev çalışıyor mu? (aynı anda tek görev)
    running: AtomicBool,
    /// Sanal imlecin son konumu (klavye eylemlerinde ipucu için).
    last_cursor: Mutex<Option<(f64, f64)>>,
    config: RuntimeConfig,
}

/// Modele giden ekran görüntüsü ve ölçeği.
struct ModelImage {
    png_b64: String,
    /// görüntü_px = ekran_px * scale
    scale: f64,
}

/// Bir gözlem turunun çıktısı.
struct TurnObservation {
    parsed: ScreenParseResult,
    image: Option<ModelImage>,
}

impl TurnObservation {
    fn scale(&self) -> f64 {
        self.image.as_ref().map(|i| i.scale).unwrap_or(1.0)
    }
}

/// Tek adımın sonucu.
enum StepResult {
    /// Eylem uygulandı; ayrıntı geçmişe yazılır.
    Ok(String),
    /// Eylem uygulanamadı (yeniden gözlemle ve yeniden dene).
    Failed(String),
    /// Görev bitti.
    Done(String),
}

impl AgentRuntime {
    pub fn new(deps: RuntimeDeps) -> Self {
        let settings = RuntimeSettings {
            // Varsayılan model sağlayıcıdan gelir (NIM_MODEL ortam değişkeni).
            model: deps.provider.default_model().to_string(),
            ..RuntimeSettings::default()
        };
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
            settings: RwLock::new(settings),
            last_observation: Mutex::new(None),
            always_allowed_apps: Mutex::new(HashSet::new()),
            pending: Mutex::new(HashMap::new()),
            running: AtomicBool::new(false),
            last_cursor: Mutex::new(None),
            config: RuntimeConfig::default(),
        }
    }

    /// Zaman aşımı / tur ayarlarını değiştirir (testler ve gelişmiş kullanım).
    pub fn with_config(mut self, config: RuntimeConfig) -> Self {
        self.config = config;
        self
    }

    /// Sağlayıcıya erişim (API anahtarı güncellemesi vb.).
    pub fn provider(&self) -> Arc<dyn Provider> {
        Arc::clone(&self.provider)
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
        // Görev zaten bitmişse (kill sonrası) durumu boşa al.
        if !self.running.load(Ordering::SeqCst) {
            self.set_state(AgentState::Idle);
        }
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

    /// Ekranı yakala + ayrıştır + guard tara + modele gidecek görüntüyü hazırla.
    /// (Senkron; await içinde kilit tutulmaz.)
    fn observe_blocking(&self) -> Result<TurnObservation> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }

        let (frame, png, backend) = {
            let mut cap = self
                .capture
                .lock()
                .map_err(|_| AgentError::Capture("yakalama kilidi bozuk".into()))?;
            let frame = cap.capture()?;
            // Aynı kare küçültülüp kodlanır; ekran ikinci kez yakalanmaz.
            let png = cap
                .encode_png(&frame, self.config.screenshot_max_width)
                .map_err(|e| warn!("ekran görüntüsü kodlanamadı: {e}"))
                .ok();
            (frame, png, cap.backend_name().to_string())
        };

        let mut parsed = self.parser.parse(&frame)?;
        parsed.backend = format!("{backend}+{}", parsed.backend);

        let image = png.and_then(|bytes| {
            let w = png_width(&bytes)?;
            if frame.width == 0 {
                return None;
            }
            Some(ModelImage {
                png_b64: base64::engine::general_purpose::STANDARD.encode(&bytes),
                scale: w as f64 / frame.width as f64,
            })
        });
        parsed.screenshot_png_b64 = image.as_ref().map(|i| i.png_b64.clone());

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
        Ok(TurnObservation { parsed, image })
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

    /// Ekran noktasını içeren en küçük adlandırılmış öğe (risk kontrolü için).
    fn element_at(&self, x: f64, y: f64) -> Option<ScreenElement> {
        let guard = self.last_observation.lock().ok()?;
        let obs = guard.as_ref()?;
        obs.elements
            .iter()
            .filter(|e| e.bbox.contains(x, y) && !e.caption.trim().is_empty())
            .min_by(|a, b| {
                a.bbox
                    .area()
                    .partial_cmp(&b.bbox.area())
                    .unwrap_or(std::cmp::Ordering::Equal)
            })
            .cloned()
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
        )
        .with_thinking(settings.thinking);

        let mut stream = self.provider.chat_stream(request).await?;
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
            self.emit(AgentEvent::Log {
                level: "warn".into(),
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

    /// Görevi uçtan uca yürütür: her turda ekranı gözlemler, modelden sıradaki
    /// 1-3 eylemi alır, uygular ve tekrar gözlemler. Özet döndürür.
    pub async fn run_goal(&self, goal: String) -> Result<String> {
        let goal = goal.trim().to_string();
        if goal.is_empty() {
            return Err(AgentError::Other("Görev boş olamaz.".into()));
        }
        if self.running.swap(true, Ordering::SeqCst) {
            return Err(AgentError::Other(
                "Zaten çalışan bir görev var; önce onu bitirin veya durdurun.".into(),
            ));
        }

        let result = self.run_goal_inner(&goal).await;

        // Sonuç ne olursa olsun: imleci söndür, adımı temizle, durumu kapat.
        self.set_step(None);
        let _ = self.overlay.hide();
        match &result {
            Ok(summary) => {
                self.set_state(AgentState::Completed);
                self.emit(AgentEvent::Done {
                    summary: summary.clone(),
                });
            }
            Err(AgentError::Killed) => self.set_state(AgentState::Killed),
            Err(e) => {
                if self.kill.is_active() {
                    self.set_state(AgentState::Killed);
                } else {
                    self.set_state(AgentState::Failed);
                    self.emit(AgentEvent::Error {
                        message: e.to_string(),
                    });
                }
            }
        }
        self.running.store(false, Ordering::SeqCst);
        result
    }

    async fn run_goal_inner(&self, goal: &str) -> Result<String> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        self.budget.check()?;
        if !self.provider.has_api_key() {
            return Err(AgentError::provider(
                self.provider.name(),
                "API anahtarı yok — Ayarlar bölümünden NVIDIA NIM anahtarınızı girin",
            ));
        }

        if let Ok(mut g) = self.goal.write() {
            *g = goal.to_string();
        }
        self.set_step(None);

        // Görevin temel izinleri: API + ekran (ajan ekranı görmeden çalışamaz).
        if !self
            .ensure_capability(
                Capability::ApiAccess,
                "Görev metni ve ekran görüntüsü NVIDIA NIM API'sine gönderilecek.",
            )
            .await?
        {
            return Err(AgentError::PermissionDenied {
                capability: "api_access".into(),
            });
        }
        if !self
            .ensure_capability(
                Capability::ScreenCapture,
                "Ajanın ne yapacağına karar verebilmesi için ekranı görmesi gerekiyor.",
            )
            .await?
        {
            return Err(AgentError::PermissionDenied {
                capability: "screen_capture".into(),
            });
        }
        // Sanal imleç isteğe bağlı: reddedilirse görev imleçsiz sürer.
        let _ = self
            .ensure_capability(
                Capability::Overlay,
                "Ajanın ne yaptığını görebilmeniz için ekranda mavi bir yapay zekâ imleci gösterilir.",
            )
            .await?;

        let mut history: Vec<String> = Vec::new();
        let mut failures = 0u32;
        let mut step_counter = 0u32;

        for turn in 1..=self.config.max_turns {
            if self.kill.is_active() {
                return Err(AgentError::Killed);
            }
            self.budget.check()?;

            // --- gözlem ---
            self.set_state(AgentState::Observing);
            let obs = self.observe_blocking()?;

            // --- karar ---
            self.set_state(AgentState::Planning);
            let mut plan = self.build_plan(goal, &history, &obs).await?;
            for step in plan.steps.iter_mut() {
                step_counter += 1;
                step.id = step_counter;
            }
            self.emit(AgentEvent::Plan { plan: plan.clone() });

            // --- eylem ---
            self.set_state(AgentState::Executing);
            let mut acted = false;
            for step in plan.steps.iter_mut() {
                if self.kill.is_active() {
                    return Err(AgentError::Killed);
                }
                let result = self.execute_step(step, &obs).await?;
                match result {
                    StepResult::Done(summary) => return Ok(summary),
                    StepResult::Ok(detail) => {
                        failures = 0;
                        acted |= step.action.required_capability().is_some();
                        history.push(format!("{} → {}", step.intent, detail));
                    }
                    StepResult::Failed(detail) => {
                        failures += 1;
                        history.push(format!("{} → BAŞARISIZ: {}", step.intent, detail));
                        if failures >= self.config.max_consecutive_failures {
                            return Err(AgentError::Action(format!(
                                "art arda {failures} eylem başarısız oldu: {detail}"
                            )));
                        }
                        // Ekranı yeniden gözlemle ve yeniden karar ver.
                        break;
                    }
                }
            }

            if acted {
                tokio::time::sleep(self.config.settle).await;
            }
            tracing::debug!(turn, "tur tamamlandı");
        }

        Err(AgentError::Action(format!(
            "{} tur içinde görev tamamlanamadı",
            self.config.max_turns
        )))
    }

    async fn build_plan(
        &self,
        goal: &str,
        history: &[String],
        obs: &TurnObservation,
    ) -> Result<Plan> {
        let settings = self.settings();
        let planner = TaskPlanner::new(Arc::clone(&self.provider), settings.model.clone())
            .with_options(PlannerOptions {
                thinking: settings.thinking,
                ..PlannerOptions::default()
            });
        let elements_json = build_observation_payload(
            &obs.parsed,
            self.config.observation_element_limit,
            obs.scale(),
        );
        let observation = Observation {
            image_png_b64: obs.image.as_ref().map(|i| i.png_b64.as_str()),
            elements_json: Some(&elements_json),
        };
        let result = planner.plan(goal, history, observation, |_| {}).await;
        let (plan, _raw, usage) = match result {
            Ok(v) => v,
            Err(AgentError::PlanParse(e)) => {
                // Model geçersiz JSON döndürdü: bir kez daha dene.
                warn!("plan çözümlenemedi, yeniden deneniyor: {e}");
                planner.plan(goal, history, observation, |_| {}).await?
            }
            Err(e) => return Err(e),
        };
        self.record_usage(&settings.model, &usage);
        Ok(plan)
    }

    /// Görüntü uzayındaki eylemi ekran koordinatlarına çevirir. `element_id`
    /// verilmiş ve bulunmuşsa öğenin gerçek merkezi kullanılır (daha isabetli).
    fn to_screen_action(&self, action: &Action, scale: f64) -> (Action, Option<ScreenElement>) {
        let s = if scale.is_finite() && scale > 0.0 {
            scale
        } else {
            1.0
        };
        let conv = |x: f64, y: f64| (x / s, y / s);
        let by_id = |id: &Option<String>| id.as_deref().and_then(|id| self.find_element(id));
        match action {
            Action::Click {
                x,
                y,
                button,
                element_id,
            } => {
                let el = by_id(element_id);
                let (sx, sy) = el.as_ref().map(|e| e.center()).unwrap_or(conv(*x, *y));
                let el = el.or_else(|| self.element_at(sx, sy));
                (
                    Action::Click {
                        x: sx,
                        y: sy,
                        button: *button,
                        element_id: element_id.clone(),
                    },
                    el,
                )
            }
            Action::DoubleClick { x, y, element_id } => {
                let el = by_id(element_id);
                let (sx, sy) = el.as_ref().map(|e| e.center()).unwrap_or(conv(*x, *y));
                let el = el.or_else(|| self.element_at(sx, sy));
                (
                    Action::DoubleClick {
                        x: sx,
                        y: sy,
                        element_id: element_id.clone(),
                    },
                    el,
                )
            }
            Action::RightClick { x, y } => {
                let (sx, sy) = conv(*x, *y);
                (Action::RightClick { x: sx, y: sy }, self.element_at(sx, sy))
            }
            Action::MoveMouse { x, y } => {
                let (sx, sy) = conv(*x, *y);
                (Action::MoveMouse { x: sx, y: sy }, None)
            }
            Action::Scroll { x, y, dx, dy } => {
                let (sx, sy) = conv(*x, *y);
                (
                    Action::Scroll {
                        x: sx,
                        y: sy,
                        dx: *dx,
                        dy: *dy,
                    },
                    None,
                )
            }
            Action::TypeText { element_id, .. } => (action.clone(), by_id(element_id)),
            other => (other.clone(), None),
        }
    }

    /// Tek adımı risk/izin/onay katmanlarından geçirip uygular.
    async fn execute_step(&self, step: &mut PlanStep, obs: &TurnObservation) -> Result<StepResult> {
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        self.budget.check()?;

        self.set_step(Some(step.id));
        step.status = StepStatus::Running;
        self.emit(AgentEvent::StepStart {
            step_id: step.id,
            intent: step.intent.clone(),
        });

        // --- terminal eylemler ---
        match &step.action {
            Action::Done { summary } => {
                step.status = StepStatus::Done;
                self.emit(AgentEvent::StepEnd {
                    step_id: step.id,
                    status: step.status,
                    detail: summary.clone(),
                });
                return Ok(StepResult::Done(summary.clone()));
            }
            Action::Fail { reason } => {
                step.status = StepStatus::Failed;
                self.emit(AgentEvent::StepEnd {
                    step_id: step.id,
                    status: step.status,
                    detail: reason.clone(),
                });
                self.audit
                    .log_action(&step.action.describe_tr(), "error", None);
                return Err(AgentError::Other(format!(
                    "Ajan görevi bitiremedi: {reason}"
                )));
            }
            _ => {}
        }

        // --- koordinat dönüşümü + hedef öğe + risk ---
        let (action, target) = self.to_screen_action(&step.action, obs.scale());
        let classification = self.risk.classify(&action, target.as_ref());
        step.risk = classification.level;

        if classification.blocked {
            step.status = StepStatus::Blocked;
            self.emit(AgentEvent::StepEnd {
                step_id: step.id,
                status: step.status,
                detail: classification.reasons.join(" "),
            });
            self.audit.log_action(
                &action.describe_tr(),
                "blocked",
                target.as_ref().map(|t| t.app.as_str()),
            );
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
                action: action.clone(),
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
                AuditEntry::new("action.request", "pending", action.describe_tr()).with_target(
                    if app.is_empty() {
                        "bilinmeyen".into()
                    } else {
                        app.clone()
                    },
                ),
            );

            match self.await_consent(&request_id, rx).await {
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
                        .log_action(&action.describe_tr(), "denied", Some(&app));
                    return Err(AgentError::PermissionDenied {
                        capability: "risky_action".into(),
                    });
                }
            }
            self.set_state(AgentState::Executing);
        }

        // --- yetenek izni ---
        if let Some(cap) = action.required_capability() {
            let reason = match cap {
                Capability::Mouse => format!("Fare eylemi: {}", action.describe_tr()),
                Capability::Keyboard => format!("Klavye eylemi: {}", action.describe_tr()),
                other => format!("{} gerekli", other.label_tr()),
            };
            if !self.ensure_capability(cap, &reason).await? {
                step.status = StepStatus::Blocked;
                self.emit(AgentEvent::StepEnd {
                    step_id: step.id,
                    status: step.status,
                    detail: format!("{} izni verilmedi.", cap.label_tr()),
                });
                return Err(AgentError::PermissionDenied {
                    capability: format!("{cap:?}").to_lowercase(),
                });
            }
        }

        // --- sanal imleç: hedefe süzül, niyeti göster ---
        let overlay_on = self.permissions.is_granted(Capability::Overlay);
        let point = action_point(&action);
        if overlay_on {
            if let Some((x, y)) = point {
                let _ = self.overlay.move_cursor(x, y);
                let _ = self.overlay.set_cursor_style(CursorStyle::Ready);
                match &target {
                    Some(t) => {
                        let _ = self.overlay.highlight(t.bbox, HighlightStyle::Target);
                    }
                    None => {
                        let _ = self.overlay.clear_highlight();
                    }
                }
                let _ = self.overlay.tooltip(&step.intent, x, y);
                if let Ok(mut c) = self.last_cursor.lock() {
                    *c = Some((x, y));
                }
                tokio::time::sleep(self.config.cursor_glide).await;
            } else if action.required_capability().is_some() {
                // Klavye eylemi: imleç olduğu yerde kalır, niyet balonu güncellenir.
                let at = self.last_cursor.lock().ok().and_then(|c| *c);
                if let Some((x, y)) = at {
                    let _ = self.overlay.move_cursor(x, y);
                    let _ = self.overlay.set_cursor_style(CursorStyle::Typing);
                    let _ = self.overlay.tooltip(&step.intent, x, y);
                }
            }
            if matches!(
                action,
                Action::Click { .. } | Action::DoubleClick { .. } | Action::RightClick { .. }
            ) {
                let _ = self.overlay.set_cursor_style(CursorStyle::Clicking);
            }
        }

        // --- yürütme ---
        if self.kill.is_active() {
            return Err(AgentError::Killed);
        }
        let outcome = match self.executor.execute(&action).await {
            Ok(o) => o,
            Err(AgentError::Killed) => return Err(AgentError::Killed),
            Err(e) => ActionOutcome {
                success: false,
                detail: e.to_string(),
            },
        };
        if overlay_on {
            let _ = self.overlay.set_cursor_style(CursorStyle::Ready);
        }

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
            &action.describe_tr(),
            if outcome.success { "ok" } else { "error" },
            if app.is_empty() { None } else { Some(&app) },
        );

        Ok(if outcome.success {
            StepResult::Ok(outcome.detail)
        } else {
            StepResult::Failed(outcome.detail)
        })
    }
}

/// Eylemin ekran üzerindeki hedef noktası (fare eylemleri).
fn action_point(action: &Action) -> Option<(f64, f64)> {
    match action {
        Action::Click { x, y, .. }
        | Action::DoubleClick { x, y, .. }
        | Action::RightClick { x, y }
        | Action::MoveMouse { x, y }
        | Action::Scroll { x, y, .. } => Some((*x, *y)),
        _ => None,
    }
}

/// PNG başlığından (IHDR) genişlik.
fn png_width(png: &[u8]) -> Option<u32> {
    if png.len() < 24 || png[..8] != [137, 80, 78, 71, 13, 10, 26, 10] {
        return None;
    }
    Some(u32::from_be_bytes([png[16], png[17], png[18], png[19]]))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::provider::{ContentPart, ProviderChunk, ProviderStream};
    use async_trait::async_trait;

    /// Sırayla hazır yanıtlar döndüren ve istekleri kaydeden sağlayıcı.
    struct ScriptedProvider {
        replies: Mutex<Vec<String>>,
        requests: Mutex<Vec<ChatRequest>>,
    }

    #[async_trait]
    impl Provider for ScriptedProvider {
        fn name(&self) -> &str {
            "scripted"
        }
        fn default_model(&self) -> &str {
            "test/vision-model"
        }
        async fn chat_stream(&self, request: ChatRequest) -> Result<ProviderStream> {
            self.requests.lock().unwrap().push(request);
            let text = self.replies.lock().unwrap().remove(0);
            let chunks: Vec<Result<ProviderChunk>> = vec![
                Ok(ProviderChunk::Delta { text }),
                Ok(ProviderChunk::Usage {
                    usage: TokenUsage {
                        prompt_tokens: 10,
                        completion_tokens: 5,
                        total_tokens: 15,
                    },
                }),
            ];
            Ok(Box::pin(futures::stream::iter(chunks)))
        }
        async fn list_models(&self) -> Result<Vec<ModelInfo>> {
            Ok(vec![])
        }
    }

    struct FakeCapture;
    impl ScreenCapture for FakeCapture {
        fn capture(&mut self) -> Result<CapturedFrame> {
            Ok(CapturedFrame {
                rgba: vec![0; 4],
                width: 2000,
                height: 1000,
                monitor: 0,
                captured_at_ms: 1,
            })
        }
        fn encode_png(&self, _frame: &CapturedFrame, max_width: u32) -> Result<Vec<u8>> {
            // Yalnızca PNG imzası + IHDR genişliği yeterli.
            let mut png = vec![137, 80, 78, 71, 13, 10, 26, 10, 0, 0, 0, 13, 73, 72, 68, 82];
            png.extend_from_slice(&(max_width.min(1000)).to_be_bytes());
            png.extend_from_slice(&500u32.to_be_bytes());
            Ok(png)
        }
        fn backend_name(&self) -> &str {
            "fake"
        }
        fn set_crop(&mut self, _crop: Option<BBox>) {}
    }

    struct FakeParser;
    impl ScreenParser for FakeParser {
        fn parse(&self, frame: &CapturedFrame) -> Result<ScreenParseResult> {
            Ok(ScreenParseResult {
                elements: vec![ScreenElement {
                    id: "el-1".into(),
                    bbox: BBox::new(1000.0, 400.0, 200.0, 60.0),
                    role: ElementRole::Edit,
                    caption: "Arama".into(),
                    confidence: 0.9,
                    text: String::new(),
                    is_password: false,
                    automation_id: String::new(),
                    class_name: String::new(),
                    app: "notepad".into(),
                }],
                text_dump: "Arama".into(),
                screenshot_png_b64: None,
                width: frame.width,
                height: frame.height,
                backend: "fake".into(),
                captured_at_ms: 1,
            })
        }
        fn backend_name(&self) -> &str {
            "fake"
        }
    }

    #[derive(Default)]
    struct RecordingExecutor {
        actions: Mutex<Vec<Action>>,
    }
    #[async_trait]
    impl ActionExecutor for RecordingExecutor {
        async fn execute(&self, action: &Action) -> Result<ActionOutcome> {
            self.actions.lock().unwrap().push(action.clone());
            Ok(ActionOutcome {
                success: true,
                detail: "ok".into(),
            })
        }
        fn set_kill_switch(&self, _active: bool) {}
    }

    #[derive(Default)]
    struct RecordingOverlay {
        moves: Mutex<Vec<(f64, f64)>>,
        hidden: AtomicBool,
    }
    impl OverlayRenderer for RecordingOverlay {
        fn move_cursor(&self, x: f64, y: f64) -> Result<()> {
            self.moves.lock().unwrap().push((x, y));
            Ok(())
        }
        fn set_cursor_style(&self, _style: CursorStyle) -> Result<()> {
            Ok(())
        }
        fn highlight(&self, _bbox: BBox, _style: HighlightStyle) -> Result<()> {
            Ok(())
        }
        fn tooltip(&self, _text: &str, _x: f64, _y: f64) -> Result<()> {
            Ok(())
        }
        fn hide(&self) -> Result<()> {
            self.hidden.store(true, Ordering::SeqCst);
            Ok(())
        }
        fn set_visible(&self, _visible: bool) -> Result<()> {
            Ok(())
        }
    }

    fn runtime(
        replies: Vec<&str>,
    ) -> (
        AgentRuntime,
        Arc<ScriptedProvider>,
        Arc<RecordingExecutor>,
        Arc<RecordingOverlay>,
    ) {
        let provider = Arc::new(ScriptedProvider {
            replies: Mutex::new(replies.into_iter().map(String::from).collect()),
            requests: Mutex::new(Vec::new()),
        });
        let executor = Arc::new(RecordingExecutor::default());
        let overlay = Arc::new(RecordingOverlay::default());
        let audit = Arc::new(AuditLog::in_memory());
        let permissions = Arc::new(PermissionManager::in_memory((*audit).clone()));
        for cap in Capability::ALL {
            permissions.set(cap, true, false).unwrap();
        }
        let (events, _rx) = mpsc::unbounded_channel();
        let rt = AgentRuntime::new(RuntimeDeps {
            provider: provider.clone(),
            capture: Box::new(FakeCapture),
            parser: Arc::new(FakeParser),
            executor: executor.clone(),
            overlay: overlay.clone(),
            permissions,
            audit,
            guard: Arc::new(GuardModel::default()),
            budget: Arc::new(Budget::in_memory()),
            risk: Arc::new(RiskClassifier::new(Vec::new())),
            events,
        })
        .with_config(RuntimeConfig {
            settle: Duration::from_millis(0),
            cursor_glide: Duration::from_millis(0),
            ..RuntimeConfig::default()
        });
        (rt, provider, executor, overlay)
    }

    #[tokio::test]
    async fn observe_act_observe_loop_completes() {
        let (rt, provider, executor, overlay) = runtime(vec![
            r#"{"thought":"Arama kutusu görünüyor.","steps":[
                {"intent":"Arama kutusuna tıkla","action":{"type":"click","x":550,"y":215,"element_id":"el-1"}},
                {"intent":"Metni yaz","action":{"type":"type_text","text":"merhaba"}}
            ]}"#,
            r#"{"thought":"Metin yazıldı.","steps":[{"intent":"Bitir","action":{"type":"done","summary":"Yazıldı"}}]}"#,
        ]);

        let summary = rt.run_goal("merhaba yaz".into()).await.unwrap();
        assert_eq!(summary, "Yazıldı");
        assert_eq!(rt.state_snapshot().state, AgentState::Completed);

        // element_id verildiği için öğenin gerçek ekran merkezi kullanılır.
        let actions = executor.actions.lock().unwrap().clone();
        assert_eq!(actions.len(), 2);
        match &actions[0] {
            Action::Click { x, y, .. } => assert_eq!((*x, *y), (1100.0, 430.0)),
            other => panic!("beklenmeyen eylem: {other:?}"),
        }
        assert!(matches!(actions[1], Action::TypeText { .. }));

        // Model her turda ekran görüntüsünü aldı (iki tur = iki istek).
        let requests = provider.requests.lock().unwrap();
        assert_eq!(requests.len(), 2);
        for req in requests.iter() {
            assert_eq!(req.model, "test/vision-model");
            assert!(req.messages[1]
                .parts
                .iter()
                .any(|p| matches!(p, ContentPart::Image { .. })));
        }
        // İkinci turda geçmiş modele iletildi.
        assert!(requests[1].messages[1]
            .text()
            .contains("Arama kutusuna tıkla"));

        // Sanal imleç hedefe gitti ve görev sonunda söndü.
        assert!(overlay.moves.lock().unwrap().contains(&(1100.0, 430.0)));
        assert!(overlay.hidden.load(Ordering::SeqCst));
    }

    #[tokio::test]
    async fn coordinates_without_element_are_scaled_to_screen() {
        let (rt, _provider, executor, _overlay) = runtime(vec![
            r#"{"steps":[{"intent":"Tıkla","action":{"type":"click","x":100,"y":50}}]}"#,
            r#"{"steps":[{"intent":"Bitir","action":{"type":"done","summary":"ok"}}]}"#,
        ]);
        rt.run_goal("tıkla".into()).await.unwrap();
        let actions = executor.actions.lock().unwrap().clone();
        // Görüntü 1000 px, ekran 2000 px → ölçek 0.5.
        match &actions[0] {
            Action::Click { x, y, .. } => assert_eq!((*x, *y), (200.0, 100.0)),
            other => panic!("beklenmeyen eylem: {other:?}"),
        }
    }

    #[tokio::test]
    async fn fail_action_ends_task_with_error_state() {
        let (rt, _provider, executor, _overlay) = runtime(vec![
            r#"{"steps":[{"intent":"Vazgeç","action":{"type":"fail","reason":"Uygulama bulunamadı"}}]}"#,
        ]);
        let err = rt
            .run_goal("olmayan uygulamayı aç".into())
            .await
            .unwrap_err();
        assert!(err.to_string().contains("Uygulama bulunamadı"));
        assert_eq!(rt.state_snapshot().state, AgentState::Failed);
        assert!(executor.actions.lock().unwrap().is_empty());
    }

    #[tokio::test]
    async fn second_goal_rejected_while_running() {
        let (rt, _provider, _executor, _overlay) = runtime(vec![]);
        rt.running.store(true, Ordering::SeqCst);
        let err = rt.run_goal("x".into()).await.unwrap_err();
        assert!(err.to_string().contains("Zaten çalışan"));
    }
}
