//! Paylaşılan veri tipleri: eylemler, ekran öğeleri, planlar, olaylar.

use serde::{Deserialize, Serialize};

// ---------------------------------------------------------------------------
// Geometri
// ---------------------------------------------------------------------------

/// Piksel cinsinden dikdörtgen sınır kutusu (sol üst köşe orijinli).
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
pub struct BBox {
    pub x: f64,
    pub y: f64,
    pub w: f64,
    pub h: f64,
}

impl BBox {
    pub fn new(x: f64, y: f64, w: f64, h: f64) -> Self {
        Self { x, y, w, h }
    }

    /// Kutunun merkezi.
    pub fn center(&self) -> (f64, f64) {
        (self.x + self.w / 2.0, self.y + self.h / 2.0)
    }

    /// Nokta kutunun içinde mi?
    pub fn contains(&self, px: f64, py: f64) -> bool {
        px >= self.x && px <= self.x + self.w && py >= self.y && py <= self.y + self.h
    }

    /// Alan (riskli hedef tespiti için).
    pub fn area(&self) -> f64 {
        (self.w * self.h).max(0.0)
    }
}

// ---------------------------------------------------------------------------
// Ekran algılama
// ---------------------------------------------------------------------------

/// UI Automation kontrol türüne karşılık gelen rol.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum ElementRole {
    Button,
    Edit,
    Text,
    Hyperlink,
    Checkbox,
    RadioButton,
    ComboBox,
    ListItem,
    List,
    MenuItem,
    Menu,
    Tab,
    TabItem,
    Tree,
    TreeItem,
    Window,
    Dialog,
    Pane,
    ProgressBar,
    Slider,
    ScrollBar,
    StatusBar,
    ToolBar,
    ToolTip,
    Image,
    Header,
    DataGrid,
    DataItem,
    Document,
    Group,
    TitleBar,
    #[default]
    Unknown,
}

/// Yapılandırılmış ekran öğesi. Planlayıcıya **yalnızca JSON olarak**
/// aktarılır (serbest metin prompt'a yığma yok — prompt injection savunması).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ScreenElement {
    /// Turuncu-unique kısa kimlik (örn. "el-12").
    pub id: String,
    pub bbox: BBox,
    pub role: ElementRole,
    /// Kısa, insan-okur semantik açıklama (OCR/UIA adı).
    pub caption: String,
    /// 0.0..=1.0 güven skoru.
    pub confidence: f32,
    /// Öğenin metni (varsa).
    #[serde(default)]
    pub text: String,
    /// Parola alanı tespiti — bu alanlara yazma engellenir.
    #[serde(default)]
    pub is_password: bool,
    #[serde(default)]
    pub automation_id: String,
    #[serde(default)]
    pub class_name: String,
    /// Uygulama adı (allowlist kontrolü için).
    #[serde(default)]
    pub app: String,
}

impl ScreenElement {
    /// Elementin merkez koordinatı.
    pub fn center(&self) -> (f64, f64) {
        self.bbox.center()
    }
}

/// Bir gözlem turunun (observe) çıktısı.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ScreenParseResult {
    pub elements: Vec<ScreenElement>,
    /// Güvenli metin dökümü (guard model taraması için).
    pub text_dump: String,
    /// Ekran görüntüsü PNG (riskli onay modalı için, base64).
    #[serde(default)]
    pub screenshot_png_b64: Option<String>,
    pub width: u32,
    pub height: u32,
    /// Yakalama arka adı: "dxgi" | "gdi" | "uia" | ...
    pub backend: String,
    pub captured_at_ms: i64,
}

/// Çekirdekten platforma giden ham kare.
#[derive(Debug, Clone, PartialEq)]
pub struct CapturedFrame {
    /// RGBA piksel verisi.
    pub rgba: Vec<u8>,
    pub width: u32,
    pub height: u32,
    pub monitor: u32,
    pub captured_at_ms: i64,
}

// ---------------------------------------------------------------------------
// Yetenekler & risk
// ---------------------------------------------------------------------------

/// Kullanıcı onayı gerektiren yetenekler. **Varsayılan: tümü kapalı.**
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Capability {
    ScreenCapture,
    ApiAccess,
    Mouse,
    Keyboard,
    Overlay,
}

impl Capability {
    /// Gösterim adı (Türkçe arayüz).
    pub fn label_tr(&self) -> &'static str {
        match self {
            Capability::ScreenCapture => "Ekran Görüntüsü",
            Capability::ApiAccess => "API Erişimi",
            Capability::Mouse => "Fare Kontrolü",
            Capability::Keyboard => "Klavye Kontrolü",
            Capability::Overlay => "Overlay (Sanal İmleç)",
        }
    }

    /// Risk rozeti.
    pub fn risk(&self) -> RiskLevel {
        match self {
            Capability::ScreenCapture => RiskLevel::High,
            Capability::ApiAccess => RiskLevel::Medium,
            Capability::Mouse => RiskLevel::Medium,
            Capability::Keyboard => RiskLevel::High,
            Capability::Overlay => RiskLevel::Low,
        }
    }

    /// Kullanıcıya açıklanacak risk metni.
    pub fn risk_description_tr(&self) -> &'static str {
        match self {
            Capability::ScreenCapture => {
                "Ekranınızdaki içerik yapay zekâ API'sine gönderilebilir (PII maskeleme uygulanır)."
            }
            Capability::ApiAccess => {
                "Görev metni ve ekran verisi yapay zekâ servisine (NVIDIA NIM veya Ayarlar'daki yedek servis) aktarılabilir."
            }
            Capability::Mouse => "Fare imleci program tarafından hareket ettirilebilir.",
            Capability::Keyboard => {
                "Klavye girdisi program tarafından gönderilebilir (parola alanları hariç)."
            }
            Capability::Overlay => "Ekranda sanal imleç ve vurgu çizimi gösterilir.",
        }
    }

    pub const ALL: [Capability; 5] = [
        Capability::ScreenCapture,
        Capability::ApiAccess,
        Capability::Mouse,
        Capability::Keyboard,
        Capability::Overlay,
    ];
}

/// Risk seviyesi.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum RiskLevel {
    #[default]
    Low,
    Medium,
    High,
}

impl RiskLevel {
    pub fn label_tr(&self) -> &'static str {
        match self {
            RiskLevel::Low => "Düşük",
            RiskLevel::Medium => "Orta",
            RiskLevel::High => "Yüksek",
        }
    }
}

/// Kullanıcı kararları.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ConsentDecision {
    Approve,
    Reject,
    /// "Bu uygulama için her zaman izin ver" (yalnızca güvenli eylemler).
    ApproveAlways,
}

// ---------------------------------------------------------------------------
// Eylemler
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum MouseButton {
    #[default]
    Left,
    Right,
    Middle,
}

/// Ajanın uygulayabileceği eylemler. Düz JSON şeması olarak şemalanır.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum Action {
    Click {
        x: f64,
        y: f64,
        #[serde(default)]
        button: MouseButton,
        #[serde(default)]
        element_id: Option<String>,
    },
    DoubleClick {
        x: f64,
        y: f64,
        #[serde(default)]
        element_id: Option<String>,
    },
    RightClick {
        x: f64,
        y: f64,
    },
    MoveMouse {
        x: f64,
        y: f64,
    },
    /// Metin yaz (parola alanına yazma risk.safeties tarafından bloklanır).
    TypeText {
        text: String,
        #[serde(default)]
        element_id: Option<String>,
    },
    /// Tuş kombinasyonu, ör. ["ctrl", "s"].
    PressKeys {
        keys: Vec<String>,
    },
    Scroll {
        x: f64,
        y: f64,
        dx: i32,
        dy: i32,
    },
    Wait {
        ms: u64,
    },
    /// İzin listesindeki bir uygulamayı doğrudan aç (`apps::resolve`).
    OpenApp {
        app: String,
    },
    /// Web adresini aç (yalnızca https; `sites::is_safe_url`). `browser`
    /// verilirse o tarayıcıyla (`chrome`, `msedge`), yoksa varsayılanla.
    OpenUrl {
        url: String,
        #[serde(default)]
        browser: Option<String>,
    },
    /// Kullanıcı klasörlerinde dosya işlemi (silme ve üzerine yazma yok).
    File {
        #[serde(flatten)]
        op: crate::files::FileOp,
    },
    /// Klasörü ya da güvenli türde bir belgeyi yolundan aç.
    OpenPath {
        path: String,
    },
    Done {
        summary: String,
    },
    Fail {
        reason: String,
    },
}

impl Action {
    /// Bu eylemin gerektirdiği yetenek (gerekirse).
    pub fn required_capability(&self) -> Option<Capability> {
        match self {
            Action::Click { .. }
            | Action::DoubleClick { .. }
            | Action::RightClick { .. }
            | Action::MoveMouse { .. }
            | Action::Scroll { .. } => Some(Capability::Mouse),
            // Uygulama açmak, Win tuşu + arama ile aynı işi gördüğü için
            // klavye izni kapsamındadır.
            Action::TypeText { .. }
            | Action::PressKeys { .. }
            | Action::OpenApp { .. }
            | Action::OpenUrl { .. }
            | Action::File { .. }
            | Action::OpenPath { .. } => Some(Capability::Keyboard),
            Action::Wait { .. } | Action::Done { .. } | Action::Fail { .. } => None,
        }
    }

    /// Türkçe eylem özeti (onay modalında gösterilir).
    pub fn describe_tr(&self) -> String {
        match self {
            Action::Click { x, y, button, .. } => {
                let b = match button {
                    MouseButton::Left => "sol",
                    MouseButton::Right => "sağ",
                    MouseButton::Middle => "orta",
                };
                format!("({x:.0}, {y:.0}) konumuna {b} tıkla")
            }
            Action::DoubleClick { x, y, .. } => format!("({x:.0}, {y:.0}) konumuna çift tıkla"),
            Action::RightClick { x, y } => format!("({x:.0}, {y:.0}) konumuna sağ tıkla"),
            Action::MoveMouse { x, y } => format!("İmleci ({x:.0}, {y:.0}) konumuna taşı"),
            Action::TypeText { text, .. } => {
                let shown: String = text.chars().take(60).collect();
                if text.chars().count() > 60 {
                    format!("Metin yaz: \"{shown}…\"")
                } else {
                    format!("Metin yaz: \"{shown}\"")
                }
            }
            Action::PressKeys { keys } => format!("Tuş kombinasyonu: {}", keys.join("+")),
            Action::Scroll { x, y, dx, dy } => {
                format!("({x:.0}, {y:.0}) konumunda kaydır (dx={dx}, dy={dy})")
            }
            Action::Wait { ms } => format!("{ms} ms bekle"),
            Action::OpenApp { app } => match crate::apps::resolve(app) {
                Some(t) => format!("Uygulamayı aç: {}", t.label),
                None => format!("Uygulamayı aç: {app} (izin listesinde yok)"),
            },
            Action::OpenUrl { url, .. } => format!("Adresi aç: {url}"),
            Action::File { op } => op.describe_tr(),
            Action::OpenPath { path } => format!("Aç: {path}"),
            Action::Done { summary } => format!("Görev tamamlandı: {summary}"),
            Action::Fail { reason } => format!("Görev başarısız: {reason}"),
        }
    }

    /// Eylem hedefi bir "son" eylemi mi?
    pub fn is_terminal(&self) -> bool {
        matches!(self, Action::Done { .. } | Action::Fail { .. })
    }
}

/// Eylem sonucu.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ActionOutcome {
    pub success: bool,
    #[serde(default)]
    pub detail: String,
}

// ---------------------------------------------------------------------------
// Plan
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum StepStatus {
    #[default]
    Pending,
    Running,
    Done,
    Failed,
    Blocked,
    Skipped,
}

/// Planın bir adımı. `risk`/`status` çalışma zamanı tarafından doldurulur.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct PlanStep {
    pub id: u32,
    /// Kullanıcıya gösterilecek kısa Türkçe niyet.
    pub intent: String,
    pub action: Action,
    #[serde(default)]
    pub risk: RiskLevel,
    #[serde(default)]
    pub status: StepStatus,
}

/// Planlayıcının ürettiği plan.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Plan {
    pub goal: String,
    /// Modelin bu tur için kısa açıklaması (ekranda ne gördüğü, ne yapacağı).
    #[serde(default)]
    pub thought: String,
    pub steps: Vec<PlanStep>,
    pub created_at_ms: i64,
    #[serde(default)]
    pub replan_count: u32,
}

// ---------------------------------------------------------------------------
// Ajan durumu
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum AgentState {
    #[default]
    Idle,
    Planning,
    Executing,
    Observing,
    AwaitingConsent,
    Completed,
    Failed,
    Killed,
}

impl AgentState {
    pub fn label_tr(&self) -> &'static str {
        match self {
            AgentState::Idle => "Boşta",
            AgentState::Planning => "Planlanıyor",
            AgentState::Executing => "Uygulanıyor",
            AgentState::Observing => "Gözlemleniyor",
            AgentState::AwaitingConsent => "Onay Bekleniyor",
            AgentState::Completed => "Tamamlandı",
            AgentState::Failed => "Başarısız",
            AgentState::Killed => "Durduruldu",
        }
    }
}

/// Arayüze gönderilen anlık durum.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AgentStateSnapshot {
    pub state: AgentState,
    pub goal: String,
    pub current_step_id: Option<u32>,
    pub kill_active: bool,
}

// ---------------------------------------------------------------------------
// Token / maliyet
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
pub struct TokenUsage {
    pub prompt_tokens: u64,
    pub completion_tokens: u64,
    pub total_tokens: u64,
}

impl TokenUsage {
    pub fn saturating_add(&self, other: &TokenUsage) -> TokenUsage {
        TokenUsage {
            prompt_tokens: self.prompt_tokens.saturating_add(other.prompt_tokens),
            completion_tokens: self
                .completion_tokens
                .saturating_add(other.completion_tokens),
            total_tokens: self.total_tokens.saturating_add(other.total_tokens),
        }
    }
}

/// Katalogdaki bir model.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ModelInfo {
    pub id: String,
    #[serde(default)]
    pub owned_by: String,
}

// ---------------------------------------------------------------------------
// Ajan olayları (IPC akışı)
// ---------------------------------------------------------------------------

/// Runtime'dan arayüze akan olaylar. Tauri `emit` ile JSON olarak gönderilir.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum AgentEvent {
    State {
        state: AgentState,
    },
    /// Streaming LLM çıktısı parçası.
    Stream {
        text: String,
    },
    Plan {
        plan: Plan,
    },
    StepStart {
        step_id: u32,
        intent: String,
    },
    StepEnd {
        step_id: u32,
        status: StepStatus,
        detail: String,
    },
    /// Riskli eylem onayı isteği.
    ActionRequest {
        request_id: String,
        action: Action,
        risk: RiskLevel,
        reasons: Vec<String>,
        screenshot_png_b64: Option<String>,
        app: Option<String>,
    },
    /// Yetenek izni isteği (onay paneline düşer).
    PermissionRequest {
        request_id: String,
        capability: Capability,
        reason: String,
        risk: RiskLevel,
    },
    ConsentResolved {
        request_id: String,
        approved: bool,
    },
    Usage {
        model: String,
        usage: TokenUsage,
        cost_usd: f64,
    },
    /// Prompt injection / güvenlik uyarısı.
    GuardAlert {
        message: String,
        matched: Vec<String>,
    },
    /// Guard deseni eşleşti: görev durdurulmadan önce kullanıcıya sorulur.
    /// Yanıt `resolve_consent` ile gelir (onay → devam, ret → görev durur).
    GuardConsentRequest {
        request_id: String,
        message: String,
        matched: Vec<String>,
        screenshot_png_b64: Option<String>,
    },
    Log {
        level: String,
        message: String,
    },
    Done {
        summary: String,
    },
    Error {
        message: String,
    },
    /// Ajanın kullanıcıya kısa notu (DeskDive oturumundaki asistan metni).
    Say {
        text: String,
    },
    /// Kullanıcı fareyi oynattı; ajan duraklatıldı (yüzen kutudan sürdürülür).
    Paused {
        reason: String,
    },
    Resumed,
}
