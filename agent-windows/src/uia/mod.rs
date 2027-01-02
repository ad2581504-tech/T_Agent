//! UI Automation eleman ağacı ayrıştırıcısı.
//!
//! Gözlem (observe) turu: kök elementten itibaren ağaç yürücüsüyle derinlik
//! sınırlı gezinme → [`ScreenElement`] listesi. Üretilen metin KVKK için
//! [`mask_text`](agent_core::redaction::mask_text) ile maskelenir; elemanlar
//! yalnızca JSON yükü olarak planlayıcıya gider (prompt injection savunması).

pub mod ocr;

use std::collections::HashMap;
use std::sync::{Arc, Mutex};

use agent_core::error::{AgentError, Result};
use agent_core::redaction::mask_text;
use agent_core::screen_parser::ScreenParser;
use agent_core::types::{BBox, CapturedFrame, ElementRole, ScreenElement, ScreenParseResult};
use uiautomation::types::{ControlType, Handle};
use uiautomation::{UIAutomation, UIElement};

/// Maksimum ağaç derinliği.
const MAX_DEPTH: usize = 12;
/// Maksimum eleman sayısı.
const MAX_ELEMENTS: usize = 200;
/// Ağaç okumasının üst sınırı: aşılırsa o ana kadar okunan öğeler (önce ön
/// plandaki pencere) kullanılır; yavaş uygulamalar turu bekletmez.
const PARSE_BUDGET: std::time::Duration = std::time::Duration::from_millis(1500);
/// Tek bir düğümde kardeş sınırı (aşırı geniş ağaçlarda koruma).
const MAX_SIBLINGS: usize = 300;
/// Metin dökümü için üst sınır (karakter).
const MAX_TEXT: usize = 4_000;
/// Metin dökümü için eleman başına üst sınır.
const MAX_CAPTION: usize = 160;

/// Son ağaç okumasındaki öğelerin üst düzey pencereleri (öğe kimliği → pencere,
/// süreç, kutu): arkada kalan pencerenin öğesine tıklamadan önce pencere öne alınır.
static ELEMENT_WINDOWS: Mutex<Option<ElementWindows>> = Mutex::new(None);
type ElementWindows = HashMap<String, (isize, u32, BBox)>;

/// `id` öğesinin penceresi ve süreci (mağaza uygulamasında pencere başka bir
/// sürecindir); nokta öğenin içinde değilse (liste eskimiş) `None`.
pub fn element_window(id: &str, x: f64, y: f64) -> Option<(isize, u32)> {
    let windows = ELEMENT_WINDOWS.lock().unwrap_or_else(|e| e.into_inner());
    let (hwnd, pid, b) = windows.as_ref()?.get(id)?;
    (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h).then_some((*hwnd, *pid))
}

/// Fabrika.
pub fn create() -> Arc<dyn ScreenParser> {
    Arc::new(UiAParser::new())
}

/// UI Automation tabanlı [`ScreenParser`].
pub struct UiAParser {
    max_depth: usize,
    max_elements: usize,
}

impl UiAParser {
    pub fn new() -> Self {
        Self {
            max_depth: MAX_DEPTH,
            max_elements: MAX_ELEMENTS,
        }
    }
}

impl Default for UiAParser {
    fn default() -> Self {
        Self::new()
    }
}

/// Karakterleri temizle: kontrol karakterleri boşlukla değiştirilir.
fn sanitize(input: &str) -> String {
    // Kontrol karakterlerini boşluğa çevir, ardışık boşlukları tek boşluğa indir.
    let cleaned: String = input
        .chars()
        .map(|c| if c.is_control() { ' ' } else { c })
        .collect();
    let collapsed = cleaned.split_whitespace().collect::<Vec<_>>().join(" ");
    if collapsed.chars().count() > MAX_CAPTION {
        let head: String = collapsed.chars().take(MAX_CAPTION).collect();
        format!("{head}…")
    } else {
        collapsed
    }
}

/// UIA kontrol türünü paylaşılan role'a çevirir.
fn map_control_type(ct: ControlType, class_name: &str) -> ElementRole {
    match ct {
        ControlType::Button | ControlType::SplitButton => ElementRole::Button,
        ControlType::Edit => ElementRole::Edit,
        ControlType::Text | ControlType::HeaderItem | ControlType::Separator => ElementRole::Text,
        ControlType::Hyperlink => ElementRole::Hyperlink,
        ControlType::CheckBox => ElementRole::Checkbox,
        ControlType::RadioButton => ElementRole::RadioButton,
        ControlType::ComboBox => ElementRole::ComboBox,
        ControlType::ListItem | ControlType::Thumb => ElementRole::ListItem,
        ControlType::List => ElementRole::List,
        ControlType::MenuItem | ControlType::MenuBar | ControlType::AppBar => ElementRole::MenuItem,
        ControlType::Menu => ElementRole::Menu,
        ControlType::Tab => ElementRole::Tab,
        ControlType::TabItem => ElementRole::TabItem,
        ControlType::Tree => ElementRole::Tree,
        ControlType::TreeItem => ElementRole::TreeItem,
        ControlType::Window => {
            // Sistem diyalog penceresi (#32770) → Dialog rolü.
            if class_name == "#32770" {
                ElementRole::Dialog
            } else {
                ElementRole::Window
            }
        }
        ControlType::Pane => ElementRole::Pane,
        ControlType::ProgressBar => ElementRole::ProgressBar,
        ControlType::Slider | ControlType::Spinner | ControlType::Calendar => ElementRole::Slider,
        ControlType::ScrollBar => ElementRole::ScrollBar,
        ControlType::StatusBar => ElementRole::StatusBar,
        ControlType::ToolBar => ElementRole::ToolBar,
        ControlType::ToolTip => ElementRole::ToolTip,
        ControlType::Image => ElementRole::Image,
        ControlType::Header => ElementRole::Header,
        ControlType::DataGrid | ControlType::Table => ElementRole::DataGrid,
        ControlType::DataItem => ElementRole::DataItem,
        ControlType::Document => ElementRole::Document,
        ControlType::Group => ElementRole::Group,
        ControlType::TitleBar => ElementRole::TitleBar,
        _ => ElementRole::Unknown,
    }
}

/// Değeri okunacak roller (metin kutusu, belge, açılır kutu).
fn has_readable_value(role: ElementRole) -> bool {
    matches!(
        role,
        ElementRole::Edit | ElementRole::Document | ElementRole::ComboBox
    )
}

/// Öğenin metin içeriğini okur: önce `ValuePattern`, olmazsa `TextPattern`
/// belge aralığı. Okunamazsa `None` (öğe metin tutmuyor veya desen yok).
///
/// Sonuç doğrulaması için kullanılır: Not Defteri'ne yazılan metin, form
/// alanındaki değer vb. Modele gitmeden önce maskelenir.
pub fn read_element_text(el: &UIElement, max_chars: i32) -> Option<String> {
    if let Ok(vp) = el.get_pattern::<uiautomation::patterns::UIValuePattern>() {
        if let Ok(v) = vp.get_value() {
            return Some(v);
        }
    }
    if let Ok(tp) = el.get_pattern::<uiautomation::patterns::UITextPattern>() {
        if let Ok(range) = tp.get_document_range() {
            if let Ok(t) = range.get_text(max_chars) {
                return Some(t);
            }
        }
    }
    None
}

/// Açılır listede seçili öğelerin adı (Ayarlar değeri yalnızca böyle verir).
fn selected_names(el: &UIElement) -> Option<String> {
    let items = el
        .get_pattern::<uiautomation::patterns::UISelectionPattern>()
        .ok()?
        .get_selection()
        .ok()?;
    let names: Vec<String> = items.iter().filter_map(|i| i.get_name().ok()).collect();
    Some(names.join(", ")).filter(|n| !n.trim().is_empty())
}

/// Klavye odağındaki öğenin özeti (yazma doğrulaması için). COM nesnesi
/// tutmaz; `await` noktaları arasında güvenle taşınabilir.
#[derive(Debug, Clone)]
pub struct FocusInfo {
    /// İnsan-okur rol + ad, ör. `Edit "Metin düzenleyici"`.
    pub label: String,
    /// Metin içeriği (okunabiliyorsa).
    pub text: Option<String>,
    /// Seçili metin; seçim yoksa boş, öğrenilemiyorsa `None`.
    pub selected: Option<String>,
    /// UIA çalışma zamanı kimliği: yazarken odak başka alana geçti mi?
    pub id: Vec<i32>,
    pub is_password: bool,
}

fn selected_text(el: &UIElement) -> Option<String> {
    let ranges = el
        .get_pattern::<uiautomation::patterns::UITextPattern>()
        .ok()?
        .get_selection()
        .ok()?;
    ranges.iter().map(|r| r.get_text(100_000).ok()).collect()
}

fn automation() -> Option<UIAutomation> {
    UIAutomation::new()
        .or_else(|_| UIAutomation::new_direct())
        .map_err(|e| tracing::warn!("UIAutomation başlatılamadı: {e}"))
        .ok()
}

/// Odaktaki öğeyi ve (varsa) metnini okur.
pub fn focused_info() -> Option<FocusInfo> {
    let el = automation()?.get_focused_element().ok()?;
    let ct = el.get_control_type().unwrap_or(ControlType::Custom);
    let name = sanitize(&el.get_name().unwrap_or_default());
    let short: String = name.chars().take(40).collect();
    let is_password = el.is_password().unwrap_or(false);
    let text = if is_password {
        None
    } else {
        read_element_text(&el, 100_000)
    };
    Some(FocusInfo {
        label: format!("{ct:?} \"{short}\""),
        selected: text.as_ref().and_then(|_| selected_text(&el)),
        id: el.get_runtime_id().unwrap_or_default(),
        text,
        is_password,
    })
}

/// Risk denetimine giden öğe; ad maskelenir.
fn described(el: &UIElement, id: &str) -> ScreenElement {
    let ct = el.get_control_type().unwrap_or(ControlType::Custom);
    let class_name = el.get_classname().unwrap_or_default();
    ScreenElement {
        id: id.into(),
        bbox: BBox::new(0.0, 0.0, 0.0, 0.0),
        role: map_control_type(ct, &class_name),
        caption: mask_text(&sanitize(&el.get_name().unwrap_or_default())),
        confidence: 0.95,
        text: String::new(),
        is_password: el.is_password().unwrap_or(false),
        automation_id: el.get_automation_id().unwrap_or_default(),
        class_name,
        app: process_name(el.get_process_id().unwrap_or(0)),
    }
}

/// Klavye odağındaki öğe (risk denetimi için).
pub fn focused_element() -> Option<ScreenElement> {
    Some(described(
        &automation()?.get_focused_element().ok()?,
        "odak",
    ))
}

/// O anda noktada duran denetim: düğmenin içindeki yazı ya da simgeyse
/// düğmenin kendisi. T-Agent'ın kendi penceresiyse `None`.
pub fn element_at(x: f64, y: f64) -> Option<ScreenElement> {
    const PARENTS: usize = 4;
    let automation = automation()?;
    let point = uiautomation::types::Point::new(x.round() as i32, y.round() as i32);
    let el = automation.element_from_point(point).ok()?;
    if el.get_process_id().ok()? == std::process::id() {
        return None;
    }
    let first = described(&el, "nokta");
    let inner = |r: ElementRole| {
        matches!(
            r,
            ElementRole::Text | ElementRole::Image | ElementRole::Group | ElementRole::Unknown
        )
    };
    let walker = automation.get_control_view_walker().ok()?;
    let mut at = el;
    let mut role = first.role;
    for _ in 0..PARENTS {
        if !inner(role) {
            break;
        }
        let Ok(parent) = walker.get_parent(&at) else {
            break;
        };
        at = parent;
        role = described(&at, "nokta").role;
    }
    Some(
        if matches!(
            role,
            ElementRole::Button | ElementRole::MenuItem | ElementRole::Hyperlink
        ) {
            described(&at, "nokta")
        } else {
            first
        },
    )
}

/// Noktadaki (`None`: odaktaki) sayfa bağlantısının adresi ve durduğu sayfanın
/// adresi. Tarayıcılar ikisini de `ValuePattern` ile verir; vermeyende `None`.
pub fn page_link(at: Option<(f64, f64)>) -> Option<agent_core::action_executor::PageLink> {
    const LINK_PARENTS: usize = 4;
    const PAGE_PARENTS: usize = 60;
    let automation = automation()?;
    let mut el = match at {
        Some((x, y)) => automation
            .element_from_point(uiautomation::types::Point::new(
                x.round() as i32,
                y.round() as i32,
            ))
            .ok()?,
        None => automation.get_focused_element().ok()?,
    };
    let value = |el: &UIElement| {
        el.get_pattern::<uiautomation::patterns::UIValuePattern>()
            .and_then(|v| v.get_value())
            .ok()
            .filter(|v| !v.trim().is_empty())
    };
    let walker = automation.get_control_view_walker().ok()?;
    let mut to = None;
    for _ in 0..LINK_PARENTS {
        if matches!(el.get_control_type(), Ok(ControlType::Hyperlink)) {
            to = Some(value(&el)?);
            break;
        }
        el = walker.get_parent(&el).ok()?;
    }
    let to = to?;
    // Çerçeve içindeki reklam da bir "belge"dir; kullanıcının açtığı sayfa en dıştakidir.
    let mut page = None;
    for _ in 0..PAGE_PARENTS {
        if matches!(el.get_control_type(), Ok(ControlType::Document)) {
            page = value(&el).or(page);
        }
        match walker.get_parent(&el) {
            Ok(parent) => el = parent,
            Err(_) => break,
        }
    }
    Some(agent_core::action_executor::PageLink { to, page: page? })
}

/// Yazmadan önce odağın durumu.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TextFocus {
    /// Yazılabilir (ya da türü bilinmeyen) bir öğe odakta.
    Ready,
    /// Ön planda bir uygulama var ama odak hâlâ masaüstü/görev çubuğunda.
    Desktop,
    /// Odak sekme başlığı ya da menüde: yazı metin alanına gitmez.
    NotText,
}

pub fn text_focus() -> TextFocus {
    let Some(el) = focused_element() else {
        return TextFocus::Ready;
    };
    let foreground = foreground_process_name().unwrap_or_default();
    let desktop = ["explorer", "csrss"]
        .iter()
        .any(|p| el.app.eq_ignore_ascii_case(p));
    if desktop && !foreground.is_empty() && foreground != "explorer" {
        TextFocus::Desktop
    } else if matches!(
        el.role,
        ElementRole::TabItem | ElementRole::Tab | ElementRole::MenuItem | ElementRole::Menu
    ) {
        TextFocus::NotText
    } else {
        TextFocus::Ready
    }
}

/// Klavye odağını ön plandaki pencerenin kendisine verir (pencere öndeyken
/// odak masaüstünde kaldıysa; Hesap Makinesi gibi mağaza uygulamaları).
pub fn focus_foreground_window() {
    if let (Some(automation), Some(h)) = (automation(), foreground_window()) {
        if let Ok(el) = automation.element_from_handle(Handle::from(h)) {
            let _ = el.set_focus();
        }
    }
}

/// Ön plandaki pencerede tek bir metin alanı varsa odağı ona verir. Birden
/// çok alan varsa tahmin edilmez; tek "belge" varsa (düzenleyici) o seçilir.
pub fn focus_only_text_area() -> bool {
    let Some(automation) = automation() else {
        return false;
    };
    let (Some(h), Ok(walker)) = (foreground_window(), automation.create_tree_walker()) else {
        return false;
    };
    let Ok(root) = automation.element_from_handle(Handle::from(h)) else {
        return false;
    };
    let deadline = std::time::Instant::now() + PARSE_BUDGET;
    let (mut edits, mut documents) = (Vec::new(), Vec::new());
    let mut stack = vec![(root, 0usize)];
    while let Some((el, depth)) = stack.pop() {
        if std::time::Instant::now() > deadline {
            return false;
        }
        let ct = el.get_control_type().unwrap_or(ControlType::Custom);
        if matches!(ct, ControlType::Edit | ControlType::Document)
            && !el.is_offscreen().unwrap_or(true)
            && el.is_enabled().unwrap_or(false)
            && !el.is_password().unwrap_or(true)
        {
            if ct == ControlType::Document {
                documents.push(el.clone());
            } else {
                edits.push(el.clone());
            }
        }
        if depth < MAX_DEPTH {
            let mut child = walker.get_first_child(&el).ok();
            for _ in 0..MAX_SIBLINGS {
                let Some(c) = child else { break };
                child = walker.get_next_sibling(&c).ok();
                stack.push((c, depth + 1));
            }
        }
    }
    let only = match (&documents[..], &edits[..]) {
        ([one], _) | ([], [one]) => one,
        _ => return false,
    };
    only.set_focus().is_ok()
}

/// Odaktaki (parola olmayan, yazılabilir) öğeye `ValuePattern.SetValue` ile
/// değer atar ve sonra okunan metni döndürür. Desteklenmiyorsa `None`.
pub fn set_focused_value(value: &str) -> Option<String> {
    let el = automation()?.get_focused_element().ok()?;
    if el.is_password().unwrap_or(true) {
        return None;
    }
    let vp = el
        .get_pattern::<uiautomation::patterns::UIValuePattern>()
        .ok()?;
    if vp.is_readonly().unwrap_or(true) {
        return None;
    }
    vp.set_value(value).ok()?;
    read_element_text(&el, 100_000)
}

/// Bir sürecin (`Notepad`, `CalculatorApp`, `msedge` …) üst düzey
/// pencerelerindeki öğe adlarını ve metin değerlerini toplar. Değerlendirme
/// (TR-WinBench) doğrulayıcıları için; **maskelenmez** ve modele gitmez.
/// Pencere yoksa boş liste döner.
pub fn process_texts(process: &str) -> Result<Vec<String>> {
    let automation =
        automation().ok_or_else(|| AgentError::Parse("UIAutomation başlatılamadı".into()))?;
    let root = automation
        .get_root_element()
        .map_err(|e| AgentError::Parse(format!("kök eleman: {e}")))?;
    let walker = automation
        .create_tree_walker()
        .map_err(|e| AgentError::Parse(format!("ağaç yürücüsü: {e}")))?;
    let want = process.to_lowercase().trim_end_matches(".exe").to_string();
    let mut names: HashMap<u32, String> = HashMap::new();
    let mut out = Vec::new();

    let mut top = walker.get_first_child(&root).ok();
    while let Some(win) = top {
        let pid = win.get_process_id().unwrap_or(0);
        let name = names
            .entry(pid)
            .or_insert_with(|| process_name(pid).to_lowercase())
            .clone();
        // Mağaza uygulamalarının (Hesap Makinesi, Ayarlar) üst penceresi
        // ApplicationFrameHost'a aittir; asıl süreç alt penceredir.
        let hosted = name == "applicationframehost" && {
            let mut child = walker.get_first_child(&win).ok();
            let mut hit = false;
            while let Some(c) = child {
                let cpid = c.get_process_id().unwrap_or(0);
                if process_name(cpid).to_lowercase() == want {
                    hit = true;
                    break;
                }
                child = walker.get_next_sibling(&c).ok();
            }
            hit
        };
        if name == want || hosted {
            let mut stack = vec![(win.clone(), 0usize)];
            while let Some((el, depth)) = stack.pop() {
                if out.len() >= 2_000 {
                    break;
                }
                if let Ok(n) = el.get_name() {
                    let n = n.trim().to_string();
                    if !n.is_empty() {
                        out.push(n);
                    }
                }
                let ct = el.get_control_type().unwrap_or(ControlType::Custom);
                if matches!(
                    ct,
                    ControlType::Edit | ControlType::Document | ControlType::ComboBox
                ) && !el.is_password().unwrap_or(false)
                {
                    if let Some(t) = read_element_text(&el, 100_000) {
                        if !t.trim().is_empty() {
                            out.push(t);
                        }
                    }
                }
                if depth < 25 {
                    if let Ok(first) = walker.get_first_child(&el) {
                        let mut cur = first;
                        let mut n = 0;
                        loop {
                            stack.push((cur.clone(), depth + 1));
                            n += 1;
                            if n >= MAX_SIBLINGS {
                                break;
                            }
                            match walker.get_next_sibling(&cur) {
                                Ok(next) => cur = next,
                                Err(_) => break,
                            }
                        }
                    }
                }
            }
        }
        top = walker.get_next_sibling(&win).ok();
    }
    Ok(out)
}

/// Sürecin (uygulamanın) dosya adı; alınamazsa boş dize.
#[cfg(windows)]
fn process_name(pid: u32) -> String {
    use windows::core::PWSTR;
    use windows::Win32::Foundation::CloseHandle;
    use windows::Win32::System::Threading::{
        OpenProcess, QueryFullProcessImageNameW, PROCESS_NAME_FORMAT,
        PROCESS_QUERY_LIMITED_INFORMATION,
    };

    if pid == 0 {
        return String::new();
    }
    unsafe {
        let handle = match OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid) {
            Ok(h) => h,
            Err(_) => return String::new(),
        };
        let mut buf = [0u16; 512];
        let mut size = buf.len() as u32;
        let queried = QueryFullProcessImageNameW(
            handle,
            PROCESS_NAME_FORMAT(0),
            PWSTR(buf.as_mut_ptr()),
            &mut size,
        );
        let _ = CloseHandle(handle);
        if queried.is_err() || size == 0 {
            return String::new();
        }
        let path = String::from_utf16_lossy(&buf[..size as usize]);
        std::path::Path::new(&path)
            .file_stem()
            .map(|s| s.to_string_lossy().into_owned())
            .unwrap_or_default()
    }
}

#[cfg(not(windows))]
fn process_name(_pid: u32) -> String {
    String::new()
}

impl UiAParser {
    /// Tek bir UIA elemanını [`ScreenElement`]e çevirir; alınmayacaksa `None`.
    fn element_of(
        &self,
        el: &UIElement,
        counter: &mut u32,
        apps: &mut HashMap<u32, String>,
    ) -> Option<(ScreenElement, String)> {
        // Gizli/çevrimdışı öğeler ve denetim dışı metin yaprakları elenir.
        if el.is_offscreen().unwrap_or(false) {
            return None;
        }
        let ct = el.get_control_type().unwrap_or(ControlType::Custom);
        let is_control = el.is_control_element().unwrap_or(false);
        if !is_control && !matches!(ct, ControlType::Text | ControlType::Document) {
            return None;
        }
        let rect = el.get_bounding_rectangle().ok()?;
        let (left, top, w, h) = (
            rect.get_left(),
            rect.get_top(),
            rect.get_width(),
            rect.get_height(),
        );
        if w <= 0 || h <= 0 {
            return None;
        }
        let name = sanitize(&el.get_name().unwrap_or_default());
        let class_name = el.get_classname().unwrap_or_default();
        let automation_id = el.get_automation_id().unwrap_or_default();
        let is_password = el.is_password().unwrap_or(false);
        let pid = el.get_process_id().unwrap_or(0);
        let role = map_control_type(ct, &class_name);
        let confidence = if name.is_empty() { 0.55 } else { 0.95 };
        // Metin kutusu/belge içeriği: modelin ve doğrulayıcının sonucu
        // görebilmesi için (parola alanları hiç okunmaz).
        let text = if !is_password && has_readable_value(role) {
            read_element_text(el, 4_000)
                .filter(|t| role != ElementRole::ComboBox || !t.trim().is_empty())
                .or_else(|| {
                    (role == ElementRole::ComboBox)
                        .then(|| selected_names(el))
                        .flatten()
                })
                .map(|t| mask_text(&t))
                .unwrap_or_default()
        } else if ct == ControlType::HeaderItem {
            // Sıralama yönü ("Artan", "Azalan") ada değil duruma yazılır.
            sanitize(&el.get_item_status().unwrap_or_default())
        } else {
            String::new()
        };
        let element = ScreenElement {
            id: format!("el-{}", *counter),
            bbox: BBox::new(left as f64, top as f64, w as f64, h as f64),
            role,
            caption: mask_text(&name),
            confidence,
            text,
            is_password,
            automation_id,
            class_name,
            // Süreç adı süreç başına bir kez sorgulanır (OpenProcess pahalı).
            app: apps.entry(pid).or_insert_with(|| process_name(pid)).clone(),
        };
        *counter = counter.saturating_add(1);
        Some((element, name))
    }
}

/// Ön plandaki pencere (kullanıcının baktığı uygulama).
fn foreground_window() -> Option<isize> {
    use windows::Win32::UI::WindowsAndMessaging::GetForegroundWindow;
    let hwnd = unsafe { GetForegroundWindow() };
    if hwnd.is_invalid() {
        None
    } else {
        Some(hwnd.0 as isize)
    }
}

/// Ön plandaki pencerenin süreç adı (küçük harf, uzantısız). Mağaza
/// uygulamalarında (Hesap Makinesi …) üst pencere `ApplicationFrameHost`'a
/// aittir; asıl uygulama onun çocuk penceresindedir.
pub fn foreground_process_name() -> Option<String> {
    window_process_name(foreground_window()?)
}

/// Bir üst düzey pencerenin süreç adı ([`foreground_process_name`] gibi).
fn window_process_name(hwnd: isize) -> Option<String> {
    use windows::core::PCWSTR;
    use windows::Win32::Foundation::HWND;
    use windows::Win32::UI::WindowsAndMessaging::{FindWindowExW, GetWindowThreadProcessId};
    unsafe {
        let hwnd = HWND(hwnd as *mut core::ffi::c_void);
        if hwnd.is_invalid() {
            return None;
        }
        let mut pid = 0u32;
        GetWindowThreadProcessId(hwnd, Some(&mut pid));
        let name = process_name(pid);
        if !name.eq_ignore_ascii_case("ApplicationFrameHost") {
            return (!name.is_empty()).then(|| name.to_lowercase());
        }
        let mut child = FindWindowExW(Some(hwnd), None, PCWSTR::null(), PCWSTR::null()).ok();
        while let Some(c) = child.filter(|c| !c.is_invalid()) {
            let mut cpid = 0u32;
            GetWindowThreadProcessId(c, Some(&mut cpid));
            if cpid != 0 && cpid != pid {
                let n = process_name(cpid);
                if !n.is_empty() {
                    return Some(n.to_lowercase());
                }
            }
            child = FindWindowExW(Some(hwnd), Some(c), PCWSTR::null(), PCWSTR::null()).ok();
        }
        Some(name.to_lowercase())
    }
}

fn window_title(hwnd: windows::Win32::Foundation::HWND) -> String {
    use windows::Win32::UI::WindowsAndMessaging::GetWindowTextW;
    let mut buf = [0u16; 512];
    // SAFETY: arabellek çağrı boyunca geçerli.
    let n = unsafe { GetWindowTextW(hwnd, &mut buf) }.max(0) as usize;
    String::from_utf16_lossy(&buf[..n])
}

/// Görünür, başlıklı üst düzey pencereler (üstteki önce).
fn top_windows() -> Vec<windows::Win32::Foundation::HWND> {
    use windows::core::PCWSTR;
    use windows::Win32::UI::WindowsAndMessaging::{FindWindowExW, IsWindowVisible};
    let mut out = Vec::new();
    let mut prev = None;
    // SAFETY: tutamaçlar yalnızca bu çağrılarda kullanılır; kapanmış pencere
    // döngüyü bitirir.
    while let Ok(h) = unsafe { FindWindowExW(None, prev, PCWSTR::null(), PCWSTR::null()) } {
        if h.is_invalid() || out.len() > 1_000 {
            break;
        }
        if unsafe { IsWindowVisible(h) }.as_bool() && !window_title(h).is_empty() {
            out.push(h);
        }
        prev = Some(h);
    }
    out
}

/// Pencerenin süreç adı ve başlığı.
pub fn describe_window(hwnd: isize) -> agent_core::action_executor::FrontWindow {
    agent_core::action_executor::FrontWindow {
        handle: hwnd,
        app: window_process_name(hwnd).unwrap_or_default(),
        title: window_title(windows::Win32::Foundation::HWND(
            hwnd as *mut core::ffi::c_void,
        )),
    }
}

/// Görünür, başlıklı pencereler (üstteki önce); T-Agent'ın kendisi hariç.
pub fn windows_open() -> Vec<agent_core::action_executor::FrontWindow> {
    top_windows()
        .into_iter()
        .filter(|h| !is_own(*h))
        .map(|h| describe_window(h.0 as isize))
        .collect()
}

fn is_own(hwnd: windows::Win32::Foundation::HWND) -> bool {
    let mut pid = 0u32;
    // SAFETY: kapanmış pencere için sıfır döner.
    unsafe {
        windows::Win32::UI::WindowsAndMessaging::GetWindowThreadProcessId(hwnd, Some(&mut pid))
    };
    pid == std::process::id()
}

/// Pencereyi öne alır; pencere kapanmışsa `None`.
pub fn raise(hwnd: isize) -> Option<bool> {
    let hwnd = windows::Win32::Foundation::HWND(hwnd as *mut core::ffi::c_void);
    // SAFETY: geçersiz tutamaç için yalnızca `false` döner.
    let alive = unsafe { windows::Win32::UI::WindowsAndMessaging::IsWindow(Some(hwnd)) }.as_bool();
    alive.then(|| bring_to_front(hwnd))
}

/// Tanılama: üst düzey pencerelerin süreç adı ve başlığı (üstteki önce).
pub fn window_list() -> Vec<String> {
    top_windows()
        .into_iter()
        .map(|h| {
            let process = window_process_name(h.0 as isize).unwrap_or_default();
            format!("{process}: {}", window_title(h))
        })
        .collect()
}

/// Arka planda açılan pencereyi öne alır. Windows, ön planda olmayan bir
/// sürecin (biz) açtığı pencereyi çoğu zaman öne getirmez; o zaman yazı eski
/// pencereye giderdi.
pub fn bring_to_front(hwnd: windows::Win32::Foundation::HWND) -> bool {
    use windows::Win32::System::Threading::{AttachThreadInput, GetCurrentThreadId};
    use windows::Win32::UI::Input::KeyboardAndMouse::{SendInput, INPUT, INPUT_MOUSE};
    use windows::Win32::UI::WindowsAndMessaging::{
        BringWindowToTop, GetForegroundWindow, GetWindowThreadProcessId, IsIconic,
        SetForegroundWindow, ShowWindowAsync, SW_RESTORE,
    };
    unsafe {
        if IsIconic(hwnd).as_bool() {
            // Donmuş pencere bizi de bekletmesin.
            let _ = ShowWindowAsync(hwnd, SW_RESTORE);
        }
        // Boş (hareketsiz) fare girdisi, sürece ön plan değiştirme hakkı verir.
        let nudge = INPUT {
            r#type: INPUT_MOUSE,
            ..Default::default()
        };
        SendInput(&[nudge], std::mem::size_of::<INPUT>() as i32);
        let _ = SetForegroundWindow(hwnd);
        if GetForegroundWindow() == hwnd {
            return true;
        }
        // Ön plan kilidi reddettiyse öndeki pencerenin girdi kuyruğuna bağlanıp
        // bir kez daha denenir.
        let me = GetCurrentThreadId();
        let other = GetWindowThreadProcessId(GetForegroundWindow(), None);
        let attached = other != 0 && AttachThreadInput(me, other, true).as_bool();
        let _ = BringWindowToTop(hwnd);
        let _ = SetForegroundWindow(hwnd);
        if attached {
            let _ = AttachThreadInput(me, other, false);
        }
        GetForegroundWindow() == hwnd
    }
}

/// Pencere simge durumuna indiyse geri açıp öne alır.
pub fn restore_if_minimized(hwnd: isize) -> bool {
    use windows::Win32::UI::WindowsAndMessaging::IsIconic;
    let hwnd = windows::Win32::Foundation::HWND(hwnd as *mut core::ffi::c_void);
    // SAFETY: kapanmış pencere tutamacı için yalnızca `false` döner.
    let minimized = unsafe { IsIconic(hwnd) }.as_bool();
    if minimized {
        bring_to_front(hwnd);
    }
    minimized
}

/// Masaüstünün kendisi mi (simgelerin durduğu pencere)?
pub fn is_desktop(hwnd: windows::Win32::Foundation::HWND) -> bool {
    matches!(window_class(hwnd).as_str(), "Progman" | "WorkerW")
}

/// Pencerenin süreç adı; bilinmiyorsa "başka bir uygulama".
pub fn process_of(hwnd: windows::Win32::Foundation::HWND) -> String {
    window_process_name(hwnd.0 as isize).unwrap_or_else(|| "başka bir uygulama".into())
}

pub fn window_class(hwnd: windows::Win32::Foundation::HWND) -> String {
    let mut buf = [0u16; 64];
    // SAFETY: arabellek çağrı boyunca geçerli.
    let n = unsafe { windows::Win32::UI::WindowsAndMessaging::GetClassNameW(hwnd, &mut buf) };
    String::from_utf16_lossy(&buf[..n.max(0) as usize])
}

/// Dosya Gezgini (ya da Denetim Masası) penceresi mi? Masaüstü ve görev
/// çubuğu da `explorer` sürecindedir ama pencere sınıfları farklıdır.
fn is_folder_window(hwnd: windows::Win32::Foundation::HWND) -> bool {
    window_class(hwnd) == "CabinetWClass"
}

/// Ön plandaki pencere tutamacı (değişti mi diye bakmak için).
pub fn foreground_handle() -> isize {
    foreground_window().unwrap_or(0)
}

/// `process` sürecinin (Gezgin'de klasör) penceresi önde mi?
pub fn process_in_front(process: &str) -> bool {
    let h = windows::Win32::Foundation::HWND(foreground_handle() as *mut core::ffi::c_void);
    foreground_process_name().as_deref() == Some(process)
        && (process != "explorer" || is_folder_window(h))
}

/// `process` sürecinin penceresi öndeyse ya da öne alınabildiyse `true`.
pub fn activate_process(process: &str) -> bool {
    if process_in_front(process) {
        return true;
    }
    let windows = top_windows();
    let found = windows.iter().copied().find(|h| {
        window_process_name(h.0 as isize).as_deref() == Some(process)
            && (process != "explorer" || is_folder_window(*h))
    });
    // Arkadaki mağaza uygulamasının içeriği çerçevesinden ayrı durur; öne
    // alınacak olan aynı başlıklı çerçevedir (içerik penceresi tuş almaz).
    let target = found.and_then(|h| {
        if window_class(h) != "Windows.UI.Core.CoreWindow" {
            return Some(h);
        }
        let title = window_title(h);
        windows
            .iter()
            .copied()
            .find(|f| window_class(*f) == "ApplicationFrameWindow" && window_title(*f) == title)
    });
    target.is_some_and(bring_to_front)
}

/// Pencere başlığı bu belgeye/klasöre mi ait? `rapor.txt - Not Defteri`,
/// `*rapor - Not Defteri`, `Rapor - Dosya Gezgini`, `Fotoğraflar - a.png`.
fn title_names(title: &str, name: &str) -> bool {
    use agent_core::dive::fold;
    let (title, name) = (fold(title), fold(name));
    let title = title.trim_start_matches('*').trim_start();
    !name.is_empty()
        && title.match_indices(&name).any(|(i, _)| {
            let rest = &title[i + name.len()..];
            (i == 0 || title[..i].ends_with(" - "))
                && (rest.is_empty() || [".", " - ", " (", " ["].iter().any(|e| rest.starts_with(e)))
        })
}

/// Dosya Not Defteri'nin görünen sekmesinde açık mı? (Başlık: "ad.txt - Not
/// Defteri", kaydedilmemişse başında "*".)
pub fn open_in_notepad(path: &str) -> bool {
    let full = path.rsplit(['/', '\\']).next().unwrap_or(path);
    let stem = full.rsplit_once('.').map_or(full, |(s, _)| s);
    top_windows().into_iter().any(|h| {
        let title = window_title(h);
        let title = title.trim_start_matches('*').trim_start();
        let shown = title.split(" - ").next().unwrap_or(title).trim();
        window_class(h) == "Notepad"
            && (shown.eq_ignore_ascii_case(full) || shown.eq_ignore_ascii_case(stem))
    })
}

/// Başlığında `name` geçen pencere öndeyse ya da öne alınabildiyse `true`.
/// Belge `Rapor.docx`, açık duran `Rapor` klasörüyle ya da açmadan önce önde
/// olan (`before`) "Rapor - …" penceresiyle karıştırılmaz.
pub fn activate_titled(name: &str, full: &str, folder: bool, before: isize) -> bool {
    use windows::Win32::UI::WindowsAndMessaging::GetForegroundWindow;
    let hit = |h: windows::Win32::Foundation::HWND| {
        let title = window_title(h);
        is_folder_window(h) == folder
            && title_names(&title, name)
            && (h.0 as isize != before || title_names(&title, full))
    };
    if hit(unsafe { GetForegroundWindow() }) {
        return true;
    }
    top_windows()
        .into_iter()
        .find(|h| hit(*h))
        .is_some_and(bring_to_front)
}

fn handle_of(el: &UIElement) -> Option<isize> {
    el.get_native_window_handle().ok().map(|h| {
        let raw: isize = h.into();
        raw
    })
}

impl ScreenParser for UiAParser {
    fn read_lines(&self, frame: &CapturedFrame) -> Option<Vec<Vec<(String, BBox)>>> {
        ocr::read_lines(frame)
    }

    fn parse(&self, frame: &CapturedFrame) -> Result<ScreenParseResult> {
        let automation = UIAutomation::new()
            .or_else(|_| UIAutomation::new_direct())
            .map_err(|e| AgentError::Parse(format!("UIAutomation başlatılamadı: {e}")))?;
        let root = automation
            .get_root_element()
            .map_err(|e| AgentError::Parse(format!("kök eleman alınamadı: {e}")))?;
        let walker = automation
            .create_tree_walker()
            .map_err(|e| AgentError::Parse(format!("ağaç yürücüsü: {e}")))?;

        let own_pid = std::process::id();
        let mut apps: HashMap<u32, String> = HashMap::new();
        let mut elements = Vec::new();
        let mut texts: Vec<String> = Vec::new();
        let mut counter: u32 = 0;

        // 1) Önce ön plandaki pencere: bütçenin çoğu kullanıcının baktığı
        //    uygulamaya gider. 2) Sonra masaüstünün geri kalanı (görev çubuğu,
        //    diğer pencereler). Ajanın kendi penceresi hiç gönderilmez.
        let fg = foreground_window();
        let deadline = std::time::Instant::now() + PARSE_BUDGET;
        let mut starts: Vec<(UIElement, usize)> = Vec::new();
        let mut element_windows = HashMap::new();
        if let Some(h) = fg {
            if let Ok(el) = automation.element_from_handle(Handle::from(h)) {
                if el.get_process_id().unwrap_or(0) != own_pid {
                    starts.push((el, 1));
                }
            }
        }
        starts.push((root, 0));

        for (start, start_depth) in starts {
            let mut stack: Vec<(UIElement, usize)> = vec![(start, start_depth)];
            // Yığın derinlik öncelikli: `top`, gezilen öğenin penceresidir.
            let mut top = None;
            while let Some((el, depth)) = stack.pop() {
                if elements.len() >= self.max_elements || std::time::Instant::now() > deadline {
                    break;
                }
                if depth == 1 {
                    top = handle_of(&el);
                    // Üst düzey pencere: kendi uygulamamızı ve zaten gezilen
                    // ön plan penceresini (ikinci turda) atla.
                    if el.get_process_id().unwrap_or(0) == own_pid {
                        continue;
                    }
                    if start_depth == 0 && fg.is_some() && handle_of(&el) == fg {
                        continue;
                    }
                }
                if depth < self.max_depth {
                    // Çocukları ters sırayla yığına koy ki ilk kardeş önce işlensin.
                    let mut children = Vec::new();
                    if let Ok(first) = walker.get_first_child(&el) {
                        let mut current = first;
                        loop {
                            children.push(current.clone());
                            if children.len() >= MAX_SIBLINGS {
                                break;
                            }
                            match walker.get_next_sibling(&current) {
                                Ok(next) => current = next,
                                Err(_) => break,
                            }
                        }
                    }
                    for child in children.into_iter().rev() {
                        stack.push((child, depth + 1));
                    }
                }
                if let Some((element, text)) = self.element_of(&el, &mut counter, &mut apps) {
                    if !text.is_empty() {
                        texts.push(text);
                    }
                    if let Some(h) = top {
                        let pid = el.get_process_id().unwrap_or(0);
                        element_windows.insert(element.id.clone(), (h, pid, element.bbox));
                    }
                    elements.push(element);
                }
            }
        }
        *ELEMENT_WINDOWS.lock().unwrap_or_else(|e| e.into_inner()) = Some(element_windows);

        let mut text_dump = mask_text(&texts.join("\n"));
        if text_dump.chars().count() > MAX_TEXT {
            let head: String = text_dump.chars().take(MAX_TEXT).collect();
            text_dump = format!("{head}…");
        }

        Ok(ScreenParseResult {
            elements,
            text_dump,
            screenshot_png_b64: None,
            width: frame.width,
            height: frame.height,
            backend: "uia".to_string(),
            captured_at_ms: frame.captured_at_ms,
        })
    }

    fn backend_name(&self) -> &str {
        "uia"
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sanitize_strips_control_chars_and_truncates() {
        assert_eq!(sanitize("  Merhaba\u{7} dünya  "), "Merhaba dünya");
        let long = "a".repeat(500);
        let out = sanitize(&long);
        assert_eq!(out.chars().count(), MAX_CAPTION + 1);
        assert!(out.ends_with('…'));
    }

    #[test]
    fn window_titles_match_whole_names() {
        assert!(title_names("*Rapor.txt - Not Defteri", "rapor"));
        assert!(title_names("Alt - Dosya Gezgini", "Alt"));
        assert!(title_names("Fotoğraflar - a.png", "a"));
        assert!(!title_names("Altın - Dosya Gezgini", "Alt"));
        assert!(!title_names("Ayarlar", "a"));
        assert!(title_names("Rapor - Son.docx - Word", "Rapor - Son"));
    }

    #[test]
    fn control_type_mapping() {
        assert_eq!(
            map_control_type(ControlType::Button, ""),
            ElementRole::Button
        );
        assert_eq!(map_control_type(ControlType::Edit, ""), ElementRole::Edit);
        assert_eq!(
            map_control_type(ControlType::Window, "#32770"),
            ElementRole::Dialog
        );
        assert_eq!(
            map_control_type(ControlType::Window, "Notepad"),
            ElementRole::Window
        );
        assert_eq!(
            map_control_type(ControlType::DataGrid, ""),
            ElementRole::DataGrid
        );
        assert_eq!(
            map_control_type(ControlType::Custom, ""),
            ElementRole::Unknown
        );
    }
}
