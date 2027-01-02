//! Windows girdi yürütücü.
//!
//! Sıralı savunma:
//! 1. Kill switch (`set_kill_switch`) her eylemin başında ve adımlar arasında
//!    kontrol edilir.
//! 2. **Parola alanı ikinci kontrolü**: yazmadan hemen önce odaklanan UIA
//!    elemanı `is_password` ise yazma engellenir (runtime'daki risk katmanına
//!    ek bir savunma hattı).
//! 3. Enjeksiyon: fare düğmelerinde feature `uwp-injector` açıksa UWP
//!    `InputInjector` denenir; kullanılamazsa `SendInput`'a düşülür. Klavye
//!    olayları **önce `SendInput`** ile (tarama kodu + genişletilmiş tuş
//!    bayrağıyla) gönderilir; UWP yalnızca yedektir. Metin yazma (Unicode) ve
//!    tekerlek her zaman `SendInput` ile yapılır.
//! 4. Yazma güvenilirliği: tıklamadan sonra gelen yazmada hedef pencere ön
//!    plana alınır; yazmadan önce ve sonra odaktaki öğenin metni okunur.
//!    Metin alana ulaşmadıysa eylem **başarısız** döner (sessiz "ok" yok).

use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;

use agent_core::action_executor::ActionExecutor;
use agent_core::error::{AgentError, Result};
use agent_core::overlay_renderer::{CursorStyle, OverlayRenderer};
use agent_core::redaction::mask_text;
use agent_core::types::{Action, ActionOutcome, ElementRole, MouseButton, ScreenElement};

use super::{
    already_at_end, arrived_prefix, calculator_text, corrupted_len, is_extended_key, judge_typing,
    normalize_text, split_combo, typed_exactly, vk, without_selection, TypeCheck,
};
use crate::uia::{self, TextFocus};

use windows::Win32::Foundation::{HWND, POINT};
use windows::Win32::UI::Input::KeyboardAndMouse::{
    MapVirtualKeyW, SendInput, INPUT, INPUT_0, INPUT_KEYBOARD, INPUT_MOUSE, KEYBDINPUT,
    KEYEVENTF_EXTENDEDKEY, KEYEVENTF_KEYUP, KEYEVENTF_UNICODE, MAPVK_VK_TO_VSC, MOUSEEVENTF_HWHEEL,
    MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP, MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP,
    MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP, MOUSEEVENTF_WHEEL, MOUSEINPUT, MOUSE_EVENT_FLAGS,
    VIRTUAL_KEY,
};
use windows::Win32::UI::WindowsAndMessaging::{
    GetAncestor, GetCursorPos, GetForegroundWindow, GetWindowLongPtrW, GetWindowThreadProcessId,
    SetCursorPos, SetForegroundWindow, WindowFromPoint, GA_ROOT, GWL_STYLE, WS_CAPTION,
};

#[cfg(feature = "uwp-injector")]
use windows::UI::Input::Preview::Injection::{
    InjectedInputKeyOptions, InjectedInputKeyboardInfo, InjectedInputMouseInfo,
    InjectedInputMouseOptions, InputInjector,
};
#[cfg(feature = "uwp-injector")]
use windows_collections::IIterable;

/// Gerçek imleç hareketi (DeskDive'daki gibi zamanlı, kavisli süzülme):
/// adım arası süre ve mesafeye göre toplam süre sınırları (ms).
const MOVE_STEP_MS: u64 = 10;
const GLIDE_MIN_MS: f64 = 160.0;
const GLIDE_MAX_MS: f64 = 420.0;
/// Varıştan sonra tıklamadan önce kısa sakinlik (DeskDive "Calm" koruması).
const CALM_MS: u64 = 90;
/// Tıkla basılı tutma süresi (ms).
const CLICK_HOLD_MS: u64 = 30;
/// Çift tık aralığı (ms).
const DOUBLE_GAP_MS: u64 = 60;
/// Tekerlek birimi (WHEEL_DELTA).
const WHEEL_DELTA: i32 = 120;
/// Karakterler arası bekleme (ms): olağan ve bozulma görülünce.
/// Windows 11 Not Defteri'nde ölçüldü (bench/results/yazma): aralıksız 11/15,
/// 5 ms ile 15/15 doğru.
const TYPE_GAP_MS: u64 = 8;
const TYPE_GAP_SLOW_MS: u64 = 40;
/// Yazma bittikten sonra hedef uygulamanın metni işlemesi için bekleme (ms).
const TYPE_SETTLE_MS: u64 = 150;

/// Fabrika.
pub fn create(overlay: Option<Arc<dyn OverlayRenderer>>) -> Arc<dyn ActionExecutor> {
    Arc::new(WindowsExecutor::new(overlay))
}

/// Windows girdi yürütücüsü.
pub struct WindowsExecutor {
    kill: AtomicBool,
    overlay: Option<Arc<dyn OverlayRenderer>>,
    /// Son sol tıklamanın ekran noktası; ardından gelen yazma bu noktadaki
    /// pencereye gitmelidir. Klavye eylemi gelince tüketilir.
    last_click: Mutex<Option<(i32, i32)>>,
    /// Ajanın çalıştığı son "dış" ön plan penceresi (HWND değeri). Kullanıcı
    /// yüzen kutuya tıklayınca odak T-Agent'a geçer; klavye eylemi gelmeden
    /// önce odak bu pencereye geri verilir (tuşlar kutuya yazılmasın).
    last_external: Mutex<Option<isize>>,
    /// Alanda görüldüğü doğrulanan son yazı (aynısını ikinci kez yazmamak için).
    /// `true`: ardından tıklama ya da tuş geldi; aynı gruptaki art arda yazı yinelemedir.
    last_typed: Mutex<Option<(String, bool)>>,
    /// Kullanıcının kendi cümlesi: listede olmayan uygulama yalnızca burada
    /// adı geçiyorsa açılır.
    goal: Mutex<String>,
}

impl WindowsExecutor {
    pub fn new(overlay: Option<Arc<dyn OverlayRenderer>>) -> Self {
        Self {
            kill: AtomicBool::new(false),
            overlay,
            last_click: Mutex::new(None),
            last_external: Mutex::new(None),
            last_typed: Mutex::new(None),
            goal: Mutex::new(String::new()),
        }
    }

    fn take_last_click(&self) -> Option<(i32, i32)> {
        self.last_click.lock().ok().and_then(|mut c| c.take())
    }

    fn set_last_click(&self, at: Option<(f64, f64)>) {
        if let Ok(mut c) = self.last_click.lock() {
            *c = at.map(|(x, y)| (x.round() as i32, y.round() as i32));
        }
    }

    fn check_kill(&self) -> Result<()> {
        if self.kill.load(Ordering::SeqCst) {
            Err(AgentError::Killed)
        } else {
            Ok(())
        }
    }

    /// Gerçek imleci hedefe kavisli ve yumuşak bir yolla taşır; overlay her
    /// adımı iz olarak çizer (DeskDive imleç hareketi).
    async fn animate_to(&self, x: f64, y: f64) -> Result<()> {
        use crate::overlay::{curved_point, ease_in_out};
        let from = cursor_pos()?;
        let dist = ((x - from.0).powi(2) + (y - from.1).powi(2)).sqrt();
        let total = (GLIDE_MIN_MS + dist * 0.18).clamp(GLIDE_MIN_MS, GLIDE_MAX_MS);
        let steps = ((total / MOVE_STEP_MS as f64).round() as u32).max(1);
        if dist >= 2.0 {
            for step in 1..steps {
                self.check_kill()?;
                let t = ease_in_out(step as f64 / steps as f64);
                let (px, py) = curved_point(from, (x, y), t);
                set_cursor_pos(px, py)?;
                if let Some(overlay) = &self.overlay {
                    let _ = overlay.move_cursor(px, py);
                }
                tokio::time::sleep(Duration::from_millis(MOVE_STEP_MS)).await;
            }
        }
        set_cursor_pos(x, y)?;
        if let Some(overlay) = &self.overlay {
            let _ = overlay.move_cursor(x, y);
        }
        Ok(())
    }

    /// Bir tuşa bas-bırak.
    async fn press_vk(&self, code: u16) -> Result<()> {
        self.check_kill()?;
        self.key_event(code, false)?;
        tokio::time::sleep(Duration::from_millis(20)).await;
        // Tuş her durumda bırakılır.
        self.key_event(code, true)
    }

    /// Fare düğmesi bas/ bırak: UWP yolu varsa o, yoksa SendInput.
    fn mouse_button(&self, flags: MOUSE_EVENT_FLAGS) -> Result<()> {
        #[cfg(feature = "uwp-injector")]
        {
            if let Some(res) = uwp::attempt_mouse(flags, 0) {
                return res;
            }
        }
        send_mouse(flags, 0)
    }

    /// Bir tuş olayı (bas/ bırak): önce SendInput (tarama kodlu), başarısız
    /// olursa UWP yolu.
    fn key_event(&self, code: u16, up: bool) -> Result<()> {
        match send_key(code, up) {
            Ok(()) => Ok(()),
            Err(e) => {
                #[cfg(feature = "uwp-injector")]
                {
                    if let Some(res) = uwp::attempt_key(code, up) {
                        return res;
                    }
                }
                Err(e)
            }
        }
    }

    /// Sol tık (geri bildirim overlay'e iletilir).
    async fn click(&self, button: MouseButton) -> Result<()> {
        tokio::time::sleep(Duration::from_millis(CALM_MS)).await;
        self.check_kill()?;
        let (down, up, label) = match button {
            MouseButton::Left => (MOUSEEVENTF_LEFTDOWN, MOUSEEVENTF_LEFTUP, "sol"),
            MouseButton::Right => (MOUSEEVENTF_RIGHTDOWN, MOUSEEVENTF_RIGHTUP, "sağ"),
            MouseButton::Middle => (MOUSEEVENTF_MIDDLEDOWN, MOUSEEVENTF_MIDDLEUP, "orta"),
        };
        self.check_kill()?;
        if let Some(overlay) = &self.overlay {
            let _ = overlay.set_cursor_style(CursorStyle::Clicking);
        }
        // Yüzen kutu ekran görüntüsünde yok: model onun altındaki denetimi
        // görür. Tık kutuya değil altındakine gitsin diye kutu bu an geçirgen.
        let _through = cursor_pos()
            .ok()
            .and_then(|(x, y)| ClickThrough::own_window_at(x as i32, y as i32));
        self.mouse_button(down)?;
        tokio::time::sleep(Duration::from_millis(CLICK_HOLD_MS)).await;
        // Düğme kill switch gelse bile bırakılır (takılı kalmasın).
        self.mouse_button(up)?;
        tokio::time::sleep(Duration::from_millis(80)).await;
        if let Some(overlay) = &self.overlay {
            let _ = overlay.set_cursor_style(CursorStyle::Ready);
        }
        tracing::debug!("{label} tık uygulandı");
        Ok(())
    }

    /// Metni karakter karakter gönderir; satır sonu Enter, sekme Tab olur.
    async fn send_text(&self, text: &str, gap_ms: u64) -> Result<()> {
        let mut responsive = true;
        // Uygulama ilk harfte ve Enter'dan sonra 1-2 sn takılabiliyor; o sırada
        // biriken harfler bozulur. Bu tuşların alanda görünmesi beklenir.
        let (mut echo, mut line_start) = (true, true);
        for c in text.replace("\r\n", "\n").chars() {
            self.check_kill()?;
            let enter = matches!(c, '\n' | '\r');
            let before = (echo && c != '\t' && (line_start || enter))
                .then(field_text)
                .flatten();
            match c {
                '\n' | '\r' => self.press_vk(vk::RETURN).await?,
                '\t' => self.press_vk(vk::TAB).await?,
                _ => type_char(c)?,
            }
            line_start = enter;
            if before.is_some() {
                // Tek satırlık kutuda Enter metni değiştirmez; orada kısa beklenir.
                let limit = Duration::from_millis(if enter { 500 } else { 2_500 });
                let start = std::time::Instant::now();
                while field_text() == before && start.elapsed() < limit {
                    self.check_kill()?;
                    tokio::time::sleep(Duration::from_millis(15)).await;
                }
                echo = enter || start.elapsed() < limit;
            }
            // tokio saati Windows'ta ~15 ms'ye yuvarlanır; kısa aralık için std.
            let gap = Duration::from_millis(gap_ms);
            if gap_ms < 15 {
                std::thread::sleep(gap);
            } else {
                tokio::time::sleep(gap).await;
            }
            responsive = responsive && front_is_ready();
        }
        Ok(())
    }

    /// Yazılanı odaktaki alandan okuyup değerlendirir. Not Defteri hızlı
    /// girdiyi gecikmeli gösterebildiği için metin görülene ya da alan bir süre
    /// değişmeden kalana kadar beklenir.
    async fn read_typed(
        &self,
        before: Option<&uia::FocusInfo>,
        base: Option<&str>,
        typed: &str,
    ) -> (Option<uia::FocusInfo>, TypeCheck) {
        let mut last: Option<String> = None;
        let mut same = 0;
        for _ in 0..25 {
            tokio::time::sleep(Duration::from_millis(TYPE_SETTLE_MS)).await;
            let focus = uia::focused_info();
            let text = focus.as_ref().and_then(|f| f.text.clone());
            let same_field =
                matches!((before, &focus), (Some(b), Some(f)) if !b.id.is_empty() && b.id == f.id);
            let check = if same_field {
                let old = before.and_then(|b| b.text.as_deref());
                judge_typing(old, base, text.as_deref(), typed)
            } else if before.is_some() && typed.contains(['\t', '\n']) {
                // Sekme/Enter başka alana geçirdi: oradaki metin bizim değil.
                TypeCheck::Unknown
            } else {
                judge_typing(None, None, text.as_deref(), typed)
            };
            same = if text == last { same + 1 } else { 0 };
            // Metni okunamayan alanda beklemenin yararı yok.
            if check == TypeCheck::Confirmed || text.is_none() || same >= 5 {
                return (focus, check);
            }
            last = text;
        }
        (uia::focused_info(), TypeCheck::Different)
    }

    /// Klavye girdisinden önce odağın doğru yerde olmasını sağlar. Uygulama
    /// yeni açıldığında pencere öne gelir ama odak bir süre masaüstünde
    /// kalabilir; sekmeye tıklanınca da odak sekme başlığında kalır. Metin
    /// alanı bulunamazsa hata metni döner ve hiçbir tuş gönderilmez.
    async fn settle_text_focus(&self) -> std::result::Result<(), String> {
        for _ in 0..15 {
            if uia::text_focus() != TextFocus::Desktop {
                break;
            }
            tokio::time::sleep(Duration::from_millis(100)).await;
        }
        if uia::text_focus() == TextFocus::Desktop {
            uia::focus_foreground_window();
            tokio::time::sleep(Duration::from_millis(150)).await;
        }
        if uia::text_focus() == TextFocus::Ready {
            return Ok(());
        }
        if uia::focus_only_text_area() {
            tokio::time::sleep(Duration::from_millis(80)).await;
            if uia::text_focus() == TextFocus::Ready {
                return Ok(());
            }
        }
        Err("odak bir metin alanında değil; önce yazılacak alana tıkla".into())
    }

    /// Yeni başlayan Not Defteri eski bir notla geldiyse Ctrl+N ile boş
    /// sekme açar. Eski not varsa sonucun geçmişe yazılacak açıklaması döner.
    async fn leave_restored_note(&self) -> Result<Option<&'static str>> {
        let text = || {
            (uia::foreground_process_name().as_deref() == Some("notepad"))
                .then(|| uia::focused_info().and_then(|f| f.text))
                .flatten()
        };
        // Sekmeler pencereden biraz sonra yüklenir.
        if self.settle_text_focus().await.is_err() {
            return Ok(None);
        }
        tokio::time::sleep(Duration::from_millis(300)).await;
        if text().is_none_or(|t| t.trim().is_empty()) {
            return Ok(None);
        }
        self.key_event(vk::CONTROL, false)?;
        let pressed = self.press_vk(u16::from(b'N')).await;
        self.key_event(vk::CONTROL, true)?;
        pressed?;
        for _ in 0..15 {
            tokio::time::sleep(Duration::from_millis(100)).await;
            if text().is_some_and(|t| t.trim().is_empty()) {
                return Ok(Some(
                    "önceki notlar kendi sekmelerinde duruyor, yeni boş sekmedesin",
                ));
            }
        }
        Ok(Some(
            "UYARI: önceki bir not açık; ona karıştırmamak için önce ctrl+n ile yeni sekme aç",
        ))
    }

    /// Bozuk gelen `count` karakteri geri siler; alan yazmadan önceki hâline
    /// (`base`) döndüyse `true`. Not Defteri geç gösterdiği için beklenir.
    async fn undo_typing(&self, count: usize, base: &str, id: &[i32]) -> Result<bool> {
        for _ in 0..count {
            self.press_vk(vk::BACK).await?;
        }
        let plain = |s: &str| normalize_text(s).trim_end_matches('\n').to_string();
        for _ in 0..8 {
            tokio::time::sleep(Duration::from_millis(TYPE_SETTLE_MS)).await;
            // Okunamayan ya da başka bir alan (araya giren parola kutusu) geri alınmış sayılmaz.
            let now = uia::focused_info()
                .filter(|f| f.id == id)
                .and_then(|f| f.text);
            if now.is_some_and(|now| plain(&now) == plain(base)) {
                return Ok(true);
            }
        }
        Ok(false)
    }

    /// Yeniden yazmadan önce: araya parola kutusu girdiyse durur.
    fn refuse_password_focus() -> Result<()> {
        if Self::typing_blocked_by_password() {
            return Err(AgentError::Action(
                "odak parola alanında; yazma ikinci savunma tarafından engellendi".into(),
            ));
        }
        Ok(())
    }

    /// Yazma öncesi ikinci savunma: odak parola alanındaysa `true`.
    fn typing_blocked_by_password() -> bool {
        let automation = match uiautomation::UIAutomation::new()
            .or_else(|_| uiautomation::UIAutomation::new_direct())
        {
            Ok(a) => a,
            Err(e) => {
                tracing::warn!("parola denetimi başlatılamadı (yazmaya izin veriliyor): {e}");
                return false;
            }
        };
        match automation.get_focused_element() {
            Ok(el) => {
                let password = el.is_password().unwrap_or(false);
                if password {
                    tracing::warn!(
                        "parola alanına yazma denemesi ikinci savunma tarafından engellendi"
                    );
                }
                password
            }
            Err(_) => false,
        }
    }
}

/// T-Agent'ın kendi penceresini (yüzen kutu) bir tık süresince fareye
/// geçirgen yapar; düşünce eski pencere stili geri yüklenir.
struct ClickThrough {
    hwnd: isize,
    style: isize,
}

impl ClickThrough {
    fn own_window_at(x: i32, y: i32) -> Option<Self> {
        use windows::Win32::System::Threading::GetCurrentProcessId;
        use windows::Win32::UI::WindowsAndMessaging::{
            GetWindowLongPtrW, GetWindowThreadProcessId, SetLayeredWindowAttributes,
            SetWindowLongPtrW, GWL_EXSTYLE, LWA_ALPHA, WS_EX_LAYERED, WS_EX_TRANSPARENT,
        };
        unsafe {
            let hit = WindowFromPoint(POINT { x, y });
            if hit.is_invalid() {
                return None;
            }
            let root = GetAncestor(hit, GA_ROOT);
            let mut pid = 0u32;
            GetWindowThreadProcessId(root, Some(&mut pid));
            if root.is_invalid() || pid != GetCurrentProcessId() {
                return None;
            }
            let style = GetWindowLongPtrW(root, GWL_EXSTYLE);
            if style & WS_EX_TRANSPARENT.0 as isize != 0 {
                return None;
            }
            let layered = style & WS_EX_LAYERED.0 as isize != 0;
            SetWindowLongPtrW(
                root,
                GWL_EXSTYLE,
                style | WS_EX_LAYERED.0 as isize | WS_EX_TRANSPARENT.0 as isize,
            );
            if !layered {
                // Yeni katmanlı pencere görünmez kalmasın.
                let _ = SetLayeredWindowAttributes(
                    root,
                    windows::Win32::Foundation::COLORREF(0),
                    255,
                    LWA_ALPHA,
                );
            }
            tracing::debug!("tık T-Agent penceresinin altına geçirildi");
            Some(Self {
                hwnd: root.0 as isize,
                style,
            })
        }
    }
}

impl Drop for ClickThrough {
    fn drop(&mut self) {
        use windows::Win32::UI::WindowsAndMessaging::{SetWindowLongPtrW, GWL_EXSTYLE};
        unsafe {
            let hwnd = windows::Win32::Foundation::HWND(self.hwnd as *mut core::ffi::c_void);
            SetWindowLongPtrW(hwnd, GWL_EXSTYLE, self.style);
        }
    }
}

/// Noktadaki üst düzey pencere. Yüzen kutu yok sayılır: ekran görüntüsünde
/// görünmez ve tık onun altına gider, yazı da altındaki pencereye gitmeli.
fn window_under(x: i32, y: i32) -> HWND {
    let _through = ClickThrough::own_window_at(x, y);
    unsafe { GetAncestor(WindowFromPoint(POINT { x, y }), GA_ROOT) }
}

/// Tıklanan noktadaki üst düzey pencere ön planda değilse ön plana alır.
/// Dönen metin geçmişe yazılır (boşsa sorun yok). Öne başka bir uygulama
/// geçtiyse ve pencere geri alınamıyorsa `Err`: tuşlar oraya giderdi.
fn ensure_foreground_at(x: i32, y: i32) -> std::result::Result<Option<String>, String> {
    unsafe {
        let root = window_under(x, y);
        let fg = GetForegroundWindow();
        // Görev çubuğundan açılan uygulama öndedir; çubuğa yazılmaz.
        if root.is_invalid() || root == fg || uia::window_class(root).contains("TrayWnd") {
            return Ok(None);
        }
        if uia::bring_to_front(root) {
            tracing::debug!("yazma öncesi tıklanan pencere ön plana alındı");
            Ok(Some(
                "tıklanan pencere ön planda değildi, ön plana alındı".into(),
            ))
        } else {
            tracing::warn!("tıklanan pencere ön plana alınamadı");
            let pid = |h| {
                let mut pid = 0u32;
                GetWindowThreadProcessId(h, Some(&mut pid));
                pid
            };
            // Tıklama aynı uygulamanın iletişim kutusunu açmış olabilir.
            if pid(root) == pid(fg) {
                return Ok(None);
            }
            Err(
                "öne başka bir pencere geçti ve tıklanan pencere geri alınamadı; hiçbir \
tuş gönderilmedi. Önce ekrana bak"
                    .into(),
            )
        }
    }
}

/// Odaktaki alanın metni; okunamıyorsa ya da okuması uzun sürecek kadar
/// büyükse `None`.
fn field_text() -> Option<String> {
    uia::focused_info()?.text.filter(|t| t.len() < 20_000)
}

/// Öndeki pencere elindeki tuşu işleyene dek bekler (en çok 600 ms). Meşgul
/// uygulamada biriken Unicode tuşları bozuluyor: "zeytin" → "nnnnnn".
fn front_is_ready() -> bool {
    use windows::Win32::Foundation::{LPARAM, WPARAM};
    use windows::Win32::UI::WindowsAndMessaging::{SendMessageTimeoutW, SMTO_ABORTIFHUNG, WM_NULL};
    // SAFETY: WM_NULL'ın etkisi yoktur; kapanmış pencerede çağrı 0 döner.
    unsafe {
        SendMessageTimeoutW(
            GetForegroundWindow(),
            WM_NULL,
            WPARAM(0),
            LPARAM(0),
            SMTO_ABORTIFHUNG,
            600,
            None,
        )
        .0 != 0
    }
}

/// Hesap Makinesi'nin beklediği ondalık ayraç (kullanıcının bölge ayarı).
fn decimal_mark() -> char {
    use windows::Win32::Globalization::{GetLocaleInfoEx, LOCALE_SDECIMAL};
    let mut buf = [0u16; 8];
    // SAFETY: arabellek çağrı boyunca geçerli; ad verilmezse kullanıcı ayarı okunur.
    let n = unsafe {
        GetLocaleInfoEx(
            windows::core::PCWSTR::null(),
            LOCALE_SDECIMAL,
            Some(&mut buf),
        )
    };
    match buf[0] {
        44 if n > 0 => ',',
        _ => '.',
    }
}

/// Yalnızca metin alanında anlamlı tuşlar mı? Menü ve sekme gezintisi
/// (oklar, Tab, Enter, Home/End) bilerek dışarıda.
fn edits_text(keys: &[String]) -> bool {
    matches!(
        split_combo(keys),
        Some((m, k)) if m == [vk::CONTROL]
            && matches!(k[..], [k] if k == vk::END || k == vk::HOME
                || k == u16::from(b'A') || k == u16::from(b'V'))
    )
}

/// Noktada `window` yerine duran başka pencere.
fn covered(window: isize, app: u32, x: f64, y: f64) -> Option<HWND> {
    let target = HWND(window as *mut core::ffi::c_void);
    unsafe {
        let pid = |h| {
            let mut pid = 0u32;
            GetWindowThreadProcessId(h, Some(&mut pid));
            pid
        };
        let front = window_under(x.round() as i32, y.round() as i32);
        // Aynı sürecin öndeki penceresi çoğu kez menü ya da iletişim kutusudur;
        // mağaza uygulamaları ile klasörler ise tek süreçte ayrı pencerelerdir.
        let separate = matches!(
            uia::window_class(front).as_str(),
            "ApplicationFrameWindow" | "CabinetWClass"
        );
        // Başlık çubuğu olmayan pencere açılır liste, menü ya da ipucudur ve
        // çoğu kez öğenin kendisini taşır; öne alma onu kapatırdı.
        let captioned = GetWindowLongPtrW(front, GWL_STYLE) as u32 & WS_CAPTION.0 == WS_CAPTION.0;
        let covers = !front.is_invalid()
            && front != target
            && captioned
            && pid(front) != std::process::id()
            && (separate || ![pid(target), app].contains(&pid(front)));
        covers.then_some(front)
    }
}

fn on_taskbar(x: f64, y: f64) -> bool {
    let root = window_under(x.round() as i32, y.round() as i32);
    uia::window_class(root).contains("TrayWnd")
}

/// Tıklanacak öğe başka uygulamanın penceresi altındaysa penceresini öne alır;
/// olmuyorsa hata döner (tıklama yanlış pencereye gitmesin). Dönen metin
/// sonuca eklenir.
async fn raise_covered(
    id: Option<&str>,
    x: f64,
    y: f64,
) -> std::result::Result<&'static str, String> {
    let Some((window, app)) = id.and_then(|id| uia::element_window(id, x, y)) else {
        return Ok("");
    };
    if covered(window, app, x, y).is_none() {
        return Ok("");
    }
    // HWND bekleme sınırını geçemez (`Send` değil).
    let target = || HWND(window as *mut core::ffi::c_void);
    uia::bring_to_front(target());
    // Simge durumundan dönen pencere canlandırma bitince yerine gelir.
    for _ in 0..6 {
        tokio::time::sleep(Duration::from_millis(150)).await;
        if covered(window, app, x, y).is_none() {
            return Ok(" (arkadaki penceresi öne alındı)");
        }
    }
    let Some(front) = covered(window, app, x, y) else {
        return Ok("");
    };
    let front = uia::process_of(front);
    // Masaüstü öne alınamaz; simgesi ancak pencereler çekilince tıklanır.
    Err(if uia::is_desktop(target()) {
        format!(
            "öğe masaüstünde ve {front} penceresinin altında; tıklanmadı. Masaüstündeki \
bir şey gerekiyorsa önce win+d, yoksa öndeki {front} penceresinin öğesini seç"
        )
    } else {
        format!(
            "öğe {front} penceresinin altında ve kendi penceresi öne alınamadı; tıklanmadı. \
Önce o pencereye geç ya da öndeki pencerenin öğesini seç"
        )
    })
}

fn done(detail: impl Into<String>) -> ActionOutcome {
    ActionOutcome {
        success: true,
        detail: detail.into(),
    }
}

fn cursor_pos() -> Result<(f64, f64)> {
    let mut pt = POINT { x: 0, y: 0 };
    unsafe { GetCursorPos(&mut pt) }
        .map_err(|e| AgentError::Action(format!("imleç konumu alınamadı: {e}")))?;
    Ok((pt.x as f64, pt.y as f64))
}

fn set_cursor_pos(x: f64, y: f64) -> Result<()> {
    unsafe { SetCursorPos(x.round() as i32, y.round() as i32) }
        .map_err(|e| AgentError::Action(format!("imleç taşınamadı: {e}")))?;
    Ok(())
}

/// `SendInput` ile tekli olay gönderimi.
fn send_inputs(inputs: &[INPUT]) -> Result<()> {
    if inputs.is_empty() {
        return Ok(());
    }
    let sent = unsafe { SendInput(inputs, std::mem::size_of::<INPUT>() as i32) };
    if sent as usize != inputs.len() {
        return Err(AgentError::Action(format!(
            "SendInput {sent}/{} olay gönderemedi (UIPI/ekran kilidi?)",
            inputs.len()
        )));
    }
    Ok(())
}

fn send_mouse(flags: MOUSE_EVENT_FLAGS, data: u32) -> Result<()> {
    let input = INPUT {
        r#type: INPUT_MOUSE,
        Anonymous: INPUT_0 {
            mi: MOUSEINPUT {
                dx: 0,
                dy: 0,
                mouseData: data,
                dwFlags: flags,
                time: 0,
                dwExtraInfo: 0,
            },
        },
    };
    send_inputs(&[input])
}

fn send_key(code: u16, up: bool) -> Result<()> {
    let mut flags = if up {
        KEYEVENTF_KEYUP
    } else {
        Default::default()
    };
    if is_extended_key(code) {
        flags |= KEYEVENTF_EXTENDEDKEY;
    }
    // Tarama kodu: bazı uygulamalar (WinUI, oyun motorları) yalnızca buna bakar.
    let scan = unsafe { MapVirtualKeyW(code as u32, MAPVK_VK_TO_VSC) } as u16;
    let input = INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 {
            ki: KEYBDINPUT {
                wVk: VIRTUAL_KEY(code),
                wScan: scan,
                dwFlags: flags,
                time: 0,
                dwExtraInfo: 0,
            },
        },
    };
    send_inputs(&[input])
}

/// Unicode karakter yaz (SendInput; UWP bu yolu desteklemez).
///
/// Her UTF-16 birimi için bas **ve bırak** olayı gönderilir; yalnızca "bas"
/// gönderilirse bazı uygulamalar (ör. tarayıcılar, Office) karakteri
/// almaz veya tuşu basılı sanar.
fn type_char(c: char) -> Result<()> {
    let mut buf = [0u16; 2];
    let units = c.encode_utf16(&mut buf);
    let unicode_input = |unit: u16, up: bool| INPUT {
        r#type: INPUT_KEYBOARD,
        Anonymous: INPUT_0 {
            ki: KEYBDINPUT {
                wVk: VIRTUAL_KEY(0),
                wScan: unit,
                dwFlags: if up {
                    KEYEVENTF_UNICODE | KEYEVENTF_KEYUP
                } else {
                    KEYEVENTF_UNICODE
                },
                time: 0,
                dwExtraInfo: 0,
            },
        },
    };
    let mut inputs = Vec::with_capacity(units.len() * 2);
    for unit in units.iter() {
        inputs.push(unicode_input(*unit, false));
    }
    for unit in units.iter() {
        inputs.push(unicode_input(*unit, true));
    }
    send_inputs(&inputs)
}

fn wheel(data: i32, horizontal: bool) -> Result<()> {
    let flags = if horizontal {
        MOUSEEVENTF_HWHEEL
    } else {
        MOUSEEVENTF_WHEEL
    };
    send_mouse(flags, data as u32)
}

/// UWP `InputInjector` yolu (feature `uwp-injector`).
///
/// Injector COM apartmanı nedeniyle iş parçacığı yerelinde saklanır; ilk
/// deneme başarısız olursa o iş parçacığında kalıcı olarak SendInput'a düşülür.
#[cfg(feature = "uwp-injector")]
mod uwp {
    use super::*;

    thread_local! {
        static INJECTOR: std::cell::RefCell<Option<InputInjector>> =
            const { std::cell::RefCell::new(None) };
        static TRIED: AtomicBool = const { AtomicBool::new(false) };
    }

    /// Injector hazır ise `f` ile çalışır; UWP kullanılamıyorsa `None`.
    fn with_injector<F>(f: F) -> Option<Result<()>>
    where
        F: FnOnce(&InputInjector) -> Option<Result<()>>,
    {
        use windows::Win32::System::Com::{CoInitializeEx, COINIT_MULTITHREADED};
        // COM apartmanı (yoksa eklenir; mevcut model değiştirilmez).
        let _ = unsafe { CoInitializeEx(None, COINIT_MULTITHREADED) };
        INJECTOR.with(|cell| {
            let mut slot = cell.borrow_mut();
            if slot.is_none() && !TRIED.with(|t| t.swap(true, Ordering::SeqCst)) {
                match InputInjector::TryCreate() {
                    Ok(injector) => *slot = Some(injector),
                    Err(e) => {
                        tracing::debug!("InputInjector kullanılamıyor, SendInput'a düşülüyor: {e}")
                    }
                }
            }
            let injector = slot.as_ref()?;
            f(injector)
        })
    }

    /// Fare düğmesi olayı dener (`None` → SendInput'a düş).
    pub fn attempt_mouse(flags: MOUSE_EVENT_FLAGS, data: u32) -> Option<Result<()>> {
        with_injector(|injector| {
            let info: InjectedInputMouseInfo = match InjectedInputMouseInfo::new() {
                Ok(info) => info,
                Err(_) => return None,
            };
            info.SetMouseOptions(InjectedInputMouseOptions(flags.0))
                .ok()?;
            if data != 0 {
                info.SetMouseData(data).ok()?;
            }
            // COM arayüzü için `Type::Default = Option<Self>`, bu yüzden
            // tek elemanlı bir `Option` vektörü ile IIterable oluşturulur.
            let items: IIterable<InjectedInputMouseInfo> = vec![Some(info)].into();
            match injector.InjectMouseInput(&items) {
                Ok(()) => Some(Ok(())),
                Err(e) => {
                    tracing::debug!("InjectMouseInput başarısız, SendInput'a düşülüyor: {e}");
                    None
                }
            }
        })
    }

    /// Tuş olayı dener (`None` → SendInput'a düş).
    pub fn attempt_key(code: u16, up: bool) -> Option<Result<()>> {
        with_injector(|injector| {
            let info = match InjectedInputKeyboardInfo::new() {
                Ok(info) => info,
                Err(_) => return None,
            };
            info.SetVirtualKey(code).ok()?;
            let options = if up {
                InjectedInputKeyOptions::KeyUp
            } else {
                InjectedInputKeyOptions(0)
            };
            info.SetKeyOptions(options).ok()?;
            // COM arayüzü için `Type::Default = Option<Self>`, bu yüzden
            // tek elemanlı bir `Option` vektörü ile IIterable oluşturulur.
            let items: IIterable<InjectedInputKeyboardInfo> = vec![Some(info)].into();
            match injector.InjectKeyboardInput(&items) {
                Ok(()) => Some(Ok(())),
                Err(e) => {
                    tracing::debug!("InjectKeyboardInput başarısız, SendInput'a düşülüyor: {e}");
                    None
                }
            }
        })
    }
}

#[async_trait::async_trait]
impl ActionExecutor for WindowsExecutor {
    fn foreground_app(&self) -> Option<String> {
        uia::foreground_process_name()
    }

    fn focused(&self) -> Option<ScreenElement> {
        self.focus_target().then(uia::focused_element).flatten()
    }

    fn at(&self, x: f64, y: f64) -> Option<ScreenElement> {
        uia::element_at(x, y)
    }

    fn link(&self, at: Option<(f64, f64)>) -> Option<agent_core::action_executor::PageLink> {
        uia::page_link(at)
    }

    fn user_file(&self, name: &str) -> Option<Option<u64>> {
        agent_core::files::find_named(name, &user_roots()).ok()
    }

    fn focused_text(&self) -> Option<String> {
        if !self.focus_target() {
            return None;
        }
        uia::focused_info().and_then(|f| f.text)
    }

    fn front_window(&self) -> Option<agent_core::action_executor::FrontWindow> {
        let handle = if self.keep_focus_off_self(false) {
            self.last_external.lock().ok().and_then(|l| *l)?
        } else {
            uia::foreground_handle()
        };
        (handle != 0).then(|| uia::describe_window(handle))
    }

    fn windows(&self) -> Vec<agent_core::action_executor::FrontWindow> {
        uia::windows_open()
    }

    fn raise_window(&self, handle: isize) -> Option<bool> {
        let raised = uia::raise(handle)?;
        if raised {
            // Odak yeni pencereye yerleşsin.
            std::thread::sleep(Duration::from_millis(80));
        }
        Some(raised)
    }

    fn selected_files(&self) -> Option<Vec<std::path::PathBuf>> {
        // Kullanıcı onay verince öne T-Agent geçmiş olabilir.
        self.focus_target()
            .then(crate::explorer::selected_files)
            .flatten()
    }

    fn deletable(&self, paths: &[String]) -> std::result::Result<Vec<std::path::PathBuf>, String> {
        agent_core::files::deletable(paths, &user_roots())
    }

    async fn execute(&self, action: &Action) -> Result<ActionOutcome> {
        self.check_kill()?;
        self.keep_focus_off_self(matches!(
            action,
            Action::TypeText { .. } | Action::PressKeys { .. }
        ));
        if matches!(
            action,
            Action::Click { .. } | Action::DoubleClick { .. } | Action::PressKeys { .. }
        ) {
            if let Some((_, moved)) = self
                .last_typed
                .lock()
                .ok()
                .as_deref_mut()
                .and_then(Option::as_mut)
            {
                *moved = true;
            }
        }
        match action {
            Action::Wait { ms } => {
                let capped = (*ms).min(30_000);
                tokio::time::sleep(Duration::from_millis(capped)).await;
                Ok(done(format!("{capped} ms bekledi")))
            }
            Action::Done { summary } => Ok(done(summary.clone())),
            Action::OpenApp { app } => {
                // Hedef her zaman izin listesinden gelir; model yol/komut veremez.
                // Listede yoksa yalnızca kullanıcının adını söylediği kurulu uygulama.
                let target = match agent_core::apps::resolve(app) {
                    Some(t) => t,
                    None => {
                        let goal = self.goal.lock().map(|g| g.clone()).unwrap_or_default();
                        let windir = std::env::var("SystemRoot").unwrap_or_default();
                        match agent_core::apps::installed(app, &goal, &shortcuts(app), &windir) {
                            Ok(t) => t,
                            Err(why) => {
                                return Ok(ActionOutcome {
                                    success: false,
                                    detail: format!(
                                        "'{app}' açılmadı: {why}. Bilinen anahtarlar: {}",
                                        agent_core::apps::known_keys()
                                    ),
                                })
                            }
                        }
                    }
                };
                // Açık kalan Başlat menüsü/arama, açılan pencerenin önünde kalıp
                // yazıyı kendine alır.
                if uia::foreground_process_name()
                    .is_some_and(|p| matches!(p.as_str(), "startmenuexperiencehost" | "searchhost"))
                {
                    self.press_vk(vk::ESCAPE).await?;
                    tokio::time::sleep(Duration::from_millis(250)).await;
                }
                let before = uia::foreground_process_name();
                let front = uia::foreground_handle();
                let new_notepad = target.key == "notepad" && !notepad_running();
                shell_open(&target.target)?;
                // Hedef (ya da yeni bir) pencere öne gelene kadar 100 ms aralıkla
                // bekle, en fazla 5 sn; 2,5 sn sonra hâlâ arkadaysa öne al.
                let mut arrived = false;
                for i in 0..50 {
                    tokio::time::sleep(Duration::from_millis(100)).await;
                    arrived = match target.process() {
                        // Açık duran başka bir klasör, istenen klasör sanılmasın.
                        Some("explorer") if i < 25 => {
                            uia::process_in_front("explorer") && uia::foreground_handle() != front
                        }
                        Some(process) => {
                            uia::process_in_front(process)
                                || (i >= 25 && i % 5 == 0 && uia::activate_process(process))
                        }
                        None => {
                            let fg = uia::foreground_process_name();
                            fg.is_some() && fg != before
                        }
                    };
                    if arrived || (target.process().is_none() && i >= 30) {
                        break;
                    }
                }
                // Hemen yazılacak uygulamalarda pencere gelse de içerik
                // yüklenmemiş olabilir; ilk tuşlar kaybolmasın.
                if matches!(target.key.as_str(), "notepad" | "calculator") {
                    for _ in 0..15 {
                        if uia::focused_element().is_some_and(|f| {
                            !matches!(f.role, ElementRole::Window | ElementRole::Pane)
                        }) {
                            break;
                        }
                        tokio::time::sleep(Duration::from_millis(100)).await;
                    }
                    if uia::text_focus() == TextFocus::Desktop {
                        uia::focus_foreground_window();
                        tokio::time::sleep(Duration::from_millis(150)).await;
                    }
                }
                tokio::time::sleep(Duration::from_millis(150)).await;
                self.set_last_click(None);
                // Windows 11 Not Defteri yeni başlarken eski sekmeleri geri
                // yükler; yazı eski nota karışmasın diye boş sekmeye geçilir.
                if new_notepad {
                    if let Some(note) = self.leave_restored_note().await? {
                        return Ok(done(format!("{} açıldı; {note}", target.label)));
                    }
                }
                Ok(done(if arrived || target.process().is_none() {
                    format!("{} açıldı", target.label)
                } else {
                    format!(
                        "{} başlatıldı; UYARI: penceresi henüz öne gelmedi",
                        target.label
                    )
                }))
            }
            Action::OpenUrl { url, browser } => {
                // İkinci savunma: risk sınıflandırıcısı da https dışını engeller.
                if !agent_core::sites::is_safe_url(url) {
                    return Ok(ActionOutcome {
                        success: false,
                        detail: format!("'{url}' açılmadı: yalnızca https adresleri."),
                    });
                }
                let before = uia::foreground_process_name();
                match browser.as_deref().and_then(agent_core::apps::resolve) {
                    Some(app) => shell_open_args(&app.target, url)?,
                    None => shell_open(url)?,
                }
                // Tarayıcı penceresi öne gelene kadar en fazla 3 sn.
                for _ in 0..30 {
                    tokio::time::sleep(Duration::from_millis(100)).await;
                    if uia::foreground_process_name() != before {
                        break;
                    }
                }
                tokio::time::sleep(Duration::from_millis(150)).await;
                self.set_last_click(None);
                Ok(done(format!("{url} açıldı")))
            }
            Action::File { op } => {
                let op = op.clone();
                let result = tokio::task::spawn_blocking(move || run_file(&op))
                    .await
                    .map_err(|e| AgentError::Action(format!("dosya işlemi kesildi: {e}")))?;
                Ok(match result {
                    Ok(detail) => done(detail),
                    Err(detail) => ActionOutcome {
                        success: false,
                        detail,
                    },
                })
            }
            Action::OpenPath { path } => {
                let target = match agent_core::files::openable(path, &user_roots()) {
                    Ok(p) => p,
                    Err(detail) => {
                        return Ok(ActionOutcome {
                            success: false,
                            detail,
                        })
                    }
                };
                // Pencere başlığı dosya/klasör adını taşır (uzantı gizli olabilir).
                let folder = target.is_dir();
                let name = if folder {
                    target.file_name()
                } else {
                    target.file_stem()
                }
                .map(|n| n.to_string_lossy().into_owned())
                .unwrap_or_default();
                let full = target
                    .file_name()
                    .map(|n| n.to_string_lossy().into_owned())
                    .unwrap_or_default();
                let front = uia::foreground_handle();
                shell_open(&target.to_string_lossy())?;
                let mut arrived = false;
                // Soğuk açılışta belge penceresi 5 sn'yi geçebiliyor (ölçüldü).
                for _ in 0..45 {
                    tokio::time::sleep(Duration::from_millis(200)).await;
                    // "Documents" klasörünün başlığı "Belgeler" olabilir: yeni
                    // gelen klasör penceresi yeterli.
                    if (folder
                        && uia::process_in_front("explorer")
                        && uia::foreground_handle() != front)
                        || uia::activate_titled(&name, &full, folder, front)
                    {
                        arrived = true;
                        break;
                    }
                }
                tokio::time::sleep(Duration::from_millis(150)).await;
                self.set_last_click(None);
                Ok(done(format!(
                    "{} açıldı{}",
                    target.display(),
                    if arrived {
                        ""
                    } else {
                        "; UYARI: penceresi henüz öne gelmedi"
                    }
                )))
            }
            Action::Fail { reason } => Ok(ActionOutcome {
                success: false,
                detail: reason.clone(),
            }),
            Action::MoveMouse { x, y } => {
                self.animate_to(*x, *y).await?;
                Ok(done(format!("imleç ({x:.0}, {y:.0}) konumuna taşındı")))
            }
            Action::Click {
                x,
                y,
                button,
                element_id,
            } => {
                let raised = match raise_covered(element_id.as_deref(), *x, *y).await {
                    Ok(note) => note,
                    Err(detail) => {
                        return Ok(ActionOutcome {
                            success: false,
                            detail,
                        })
                    }
                };
                self.animate_to(*x, *y).await?;
                let front = uia::foreground_handle();
                let taskbar = on_taskbar(*x, *y);
                self.click(*button).await?;
                let mut raised = raised.to_string();
                if taskbar && matches!(button, MouseButton::Left) {
                    // Zaten önde olan uygulamanın simgesine tık onu küçültür.
                    tokio::time::sleep(Duration::from_millis(350)).await;
                    if uia::restore_if_minimized(front) {
                        raised.push_str(
                            "; uygulama zaten öndeydi, tık onu küçülttü ve pencere geri açıldı. \
Simgesine yeniden tıklama",
                        );
                    }
                }
                self.set_last_click(matches!(button, MouseButton::Left).then_some((*x, *y)));
                let label = match button {
                    MouseButton::Left => "sol",
                    MouseButton::Right => "sağ",
                    MouseButton::Middle => "orta",
                };
                Ok(done(format!(
                    "({x:.0}, {y:.0}) konumuna {label} tıklandı{raised}"
                )))
            }
            Action::DoubleClick { x, y, element_id } => {
                // Görev çubuğunda ikinci tık, açılan pencereyi küçültürdü.
                if on_taskbar(*x, *y) {
                    let once = Action::Click {
                        x: *x,
                        y: *y,
                        button: MouseButton::Left,
                        element_id: element_id.clone(),
                    };
                    return self.execute(&once).await;
                }
                let raised = match raise_covered(element_id.as_deref(), *x, *y).await {
                    Ok(note) => note,
                    Err(detail) => {
                        return Ok(ActionOutcome {
                            success: false,
                            detail,
                        })
                    }
                };
                self.animate_to(*x, *y).await?;
                self.click(MouseButton::Left).await?;
                tokio::time::sleep(Duration::from_millis(DOUBLE_GAP_MS)).await;
                self.click(MouseButton::Left).await?;
                self.set_last_click(Some((*x, *y)));
                Ok(done(format!(
                    "({x:.0}, {y:.0}) konumuna çift tıklandı{raised}"
                )))
            }
            Action::RightClick { x, y } => {
                self.animate_to(*x, *y).await?;
                self.click(MouseButton::Right).await?;
                self.set_last_click(None);
                Ok(done(format!("({x:.0}, {y:.0}) konumuna sağ tıklandı")))
            }
            Action::TypeText { text, .. } => {
                let mut notes: Vec<String> = Vec::new();
                // Tıklamanın hemen ardından yazılıyorsa, tıklanan pencere ön
                // planda olmalı (aksi halde tuşlar başka pencereye gider).
                if let Some((cx, cy)) = self.take_last_click() {
                    match ensure_foreground_at(cx, cy) {
                        Ok(None) => {}
                        Ok(Some(n)) => {
                            notes.push(n);
                            tokio::time::sleep(Duration::from_millis(120)).await;
                        }
                        Err(detail) => {
                            return Ok(ActionOutcome {
                                success: false,
                                detail,
                            })
                        }
                    }
                }

                if let Err(detail) = self.settle_text_focus().await {
                    return Ok(ActionOutcome {
                        success: false,
                        detail,
                    });
                }
                let compact: String;
                let text = if uia::process_in_front("calculatorapp") {
                    compact = calculator_text(text, decimal_mark());
                    &compact
                } else {
                    text
                };
                if let Some(f) = uia::focused_element().filter(|f| would_press(f.role, text)) {
                    return Ok(ActionOutcome {
                        success: false,
                        detail: format!(
                            "odak metin alanında değil, \"{}\" öğesinde; hiçbir şey yazılmadı. \
Önce yazılacak alana tıkla",
                            f.caption
                        ),
                    });
                }
                let focus_before = uia::focused_info();
                if focus_before.as_ref().is_some_and(|f| f.is_password) {
                    tracing::warn!(
                        "parola alanına yazma denemesi ikinci savunma tarafından engellendi"
                    );
                    return Err(AgentError::Action(
                        "odak parola alanında; yazma ikinci savunma tarafından engellendi".into(),
                    ));
                }

                // --- yazma doğrulaması ---
                let before = focus_before.as_ref();
                let before_text = before.and_then(|f| f.text.as_deref());
                // Geri silme ve tamamlama yalnızca, yazının neyin içine
                // eklendiği kesin biliniyorsa yapılır.
                let base = before_text
                    .and_then(|t| without_selection(t, before.and_then(|f| f.selected.as_deref())));
                let base = base.as_deref();
                // Model az önce yazdığını görmeyip yineleyebiliyor. Bir kez
                // geri çevrilir; ikinci istek bilinçlidir, yazılır.
                let last = self.last_typed.lock().ok().and_then(|mut l| l.take());
                if last.is_some_and(|(t, moved)| moved && t == *text)
                    && base.is_some_and(|b| already_at_end(b, text))
                {
                    return Ok(ActionOutcome {
                        success: false,
                        detail: "bu metni az önce yazdın ve alanın sonunda duruyor; yeniden \
yazılmadı. Yazma işi tamamsa kalan adımı yap ya da bitir; gerçekten ikinci kez gerekiyorsa yeniden gönder"
                            .into(),
                    });
                }

                let count = text.chars().count();
                let front = uia::foreground_handle();
                self.send_text(text, TYPE_GAP_MS).await?;

                let (mut focus_after, mut check) = self.read_typed(before, base, text).await;
                let label = focus_after
                    .as_ref()
                    .or(before)
                    .map(|f| f.label.clone())
                    .unwrap_or_else(|| "bilinmeyen öğe".into());
                let text_of = |f: &Option<uia::FocusInfo>| f.as_ref().and_then(|f| f.text.clone());
                // Yalnızca baş kısmı geldiyse kalanı yavaşça tamamlanır.
                let arrived = matches!(check, TypeCheck::Corrupted | TypeCheck::Different)
                    .then(|| arrived_prefix(base?, &text_of(&focus_after)?, text))
                    .flatten();
                let id = before.map(|f| f.id.clone()).unwrap_or_default();
                if let (Some(n), Some(base)) = (arrived, base) {
                    let rest: String = text.replace("\r\n", "\n").chars().skip(n).collect();
                    Self::refuse_password_focus()?;
                    self.send_text(&rest, TYPE_GAP_SLOW_MS).await?;
                    (focus_after, check) = self.read_typed(before, Some(base), text).await;
                    if check == TypeCheck::Confirmed {
                        let now = text_of(&focus_after).unwrap_or_default();
                        if typed_exactly(base, &now, text) {
                            notes.push("metnin sonu ilk seferde ulaşmadı, tamamlandı".into());
                        } else {
                            // Geciken tuşlar sonradan gelmişse son kısım yinelenir.
                            check = TypeCheck::Different;
                        }
                    }
                }
                if let (TypeCheck::Corrupted, Some(base)) = (&check, base) {
                    let first = text_of(&focus_after).unwrap_or_default();
                    let count = corrupted_len(base, &first, text).unwrap_or(0);
                    if self.undo_typing(count, base, &id).await? {
                        Self::refuse_password_focus()?;
                        self.send_text(text, TYPE_GAP_SLOW_MS).await?;
                        // Alan artık `base`; seçim de kalmadı.
                        (focus_after, check) = self.read_typed(before, Some(base), text).await;
                        if check == TypeCheck::Corrupted
                            && text_of(&focus_after).as_deref() == Some(first.as_str())
                        {
                            // İki kez aynı sonuç: uygulama metni kendisi değiştiriyor.
                            check = TypeCheck::Different;
                        } else {
                            notes.push("ilk yazım bozuk çıktı, silinip yavaş yazıldı".into());
                        }
                    } else {
                        return Ok(ActionOutcome {
                            success: false,
                            detail: format!(
                                "metin {label} içine bozuk ulaştı ve geri silindi, ama alanın eski \
hâline döndüğü doğrulanamadı. Alana bak; yalnızca eksik olanı yaz, var olan metni silme"
                            ),
                        });
                    }
                }
                // Yazarken öne başka pencere geçtiyse metin oraya gitmiş olabilir.
                if check == TypeCheck::Unknown
                    && !text.contains(['\t', '\n'])
                    && uia::foreground_handle() != front
                {
                    notes.push("yazarken öne başka bir pencere geçti".into());
                    check = TypeCheck::Different;
                }
                let seen = || {
                    // Önce maskelenir: ortadan kesilen kart numarası tanınmazdı.
                    let t = mask_text(
                        focus_after
                            .as_ref()
                            .and_then(|f| f.text.as_deref())
                            .unwrap_or_default()
                            .trim(),
                    );
                    let skip = t.chars().count().saturating_sub(80);
                    t.chars().skip(skip).collect::<String>()
                };

                // Yedek yol: alan boştu ve SendInput metni ulaştıramadıysa
                // ValuePattern ile değer atanır (yalnızca boş alanda; içerik ezilmez).
                if check == TypeCheck::NotDelivered && before_text.is_some_and(|b| b.is_empty()) {
                    let now = uia::set_focused_value(text);
                    if judge_typing(Some(""), Some(""), now.as_deref(), text)
                        == TypeCheck::Confirmed
                    {
                        notes.push(
                            "tuş vuruşları ulaşmadı; metin UI Automation ile alana yazıldı".into(),
                        );
                        check = TypeCheck::Confirmed;
                    }
                }

                let extra = if notes.is_empty() {
                    String::new()
                } else {
                    format!(" ({})", notes.join("; "))
                };
                match check {
                    TypeCheck::Confirmed => {
                        if let Ok(mut l) = self.last_typed.lock() {
                            *l = Some((text.clone(), false));
                        }
                        // Arama kutusu eski aramayı saklıyorsa yazı ona eklenir
                        // ("kedikedi"); model bunu görmeden düğmeye basmasın.
                        // Yazınca kaybolan ipucu metni eski içerik sayılmaz.
                        let now = text_of(&focus_after).unwrap_or_default();
                        let mixed = base.is_some_and(|b| {
                            !b.trim().is_empty()
                                && normalize_text(&now).chars().count()
                                    >= b.trim().chars().count() + text.trim().chars().count()
                        }) && !text.contains('\n')
                            && !now.trim().contains(['\n', '\r']);
                        let note = if mixed {
                            format!(
                                "; {}, şimdi şu yazıyor: \"{}\"",
                                if label.starts_with("Edit") {
                                    agent_core::dive::TEXT_LEFTOVER
                                } else {
                                    "alanda önceden metin vardı"
                                },
                                seen()
                            )
                        } else {
                            String::new()
                        };
                        Ok(done(format!(
                            "{count} karakter yazıldı ve {label} içinde görüldü{note}{extra}"
                        )))
                    }
                    TypeCheck::NotDelivered => Ok(ActionOutcome {
                        success: false,
                        detail: format!(
                            "{count} karakter gönderildi ama odaktaki {label} metni DEĞİŞMEDİ; \
metin alana ulaşmadı. Önce metin alanının içine tıkla (yönetici olarak çalışan \
uygulamalara da yazılamaz){extra}"
                        ),
                    }),
                    TypeCheck::Corrupted => Ok(ActionOutcome {
                        success: false,
                        detail: format!(
                            "metin {label} içine BOZUK yazıldı; alanın sonunda şu görünüyor: \
\"{}\". Bozuk kısmı silip yeniden yaz{extra}",
                            seen()
                        ),
                    }),
                    TypeCheck::Different => Ok(done(format!(
                        "{count} karakter gönderildi; UYARI: {label} içinde {}, alanın sonunda \
şu var: \"{}\"{extra}",
                        agent_core::dive::TEXT_NOT_SEEN,
                        seen()
                    ))),
                    TypeCheck::Unknown => Ok(done(format!(
                        "{count} karakter gönderildi; UYARI: odaktaki öğe ({label}) metin \
içeriği okunamadığı için {}, ekrandan kontrol et{extra}",
                        agent_core::dive::TEXT_UNREAD
                    ))),
                }
            }
            Action::PressKeys { keys } => {
                if let Some((cx, cy)) = self.take_last_click() {
                    // "win" gibi kısayollar pencere değiştirir; yalnızca ana
                    // tuş içeren basımlarda tıklanan pencereye odaklan.
                    let only_win = keys
                        .iter()
                        .all(|k| matches!(super::key_to_vk(k), Some(vk::LWIN)));
                    if !only_win {
                        if let Err(detail) = ensure_foreground_at(cx, cy) {
                            return Ok(ActionOutcome {
                                success: false,
                                detail,
                            });
                        }
                    }
                }
                // Düzenleme tuşları (imleç, seçim, yapıştırma) metin alanına gitmeli.
                // Odak masaüstünde kaldıysa diğer tuşlar da kaybolurdu.
                let focus = uia::text_focus();
                if focus == TextFocus::Desktop || (edits_text(keys) && focus != TextFocus::Ready) {
                    let settled = self.settle_text_focus().await;
                    if let (true, Err(detail)) = (edits_text(keys), settled) {
                        return Ok(ActionOutcome {
                            success: false,
                            detail,
                        });
                    }
                }
                if Self::typing_blocked_by_password() {
                    return Err(AgentError::Action(
                        "odak parola alanında; tuş basımı ikinci savunma tarafından engellendi"
                            .into(),
                    ));
                }
                let (modifiers, mains) = split_combo(keys).ok_or_else(|| {
                    AgentError::Action(format!("geçersiz tuş kombinasyonu: {}", keys.join("+")))
                })?;
                // Hata veya kill switch olsa bile basılan modifier'lar MUTLAKA
                // bırakılır; aksi halde Ctrl/Alt/Win takılı kalır.
                let mut pressed: Vec<u16> = Vec::new();
                let result: Result<()> = async {
                    for m in &modifiers {
                        self.check_kill()?;
                        self.key_event(*m, false)?;
                        pressed.push(*m);
                        tokio::time::sleep(Duration::from_millis(15)).await;
                    }
                    for k in &mains {
                        self.check_kill()?;
                        self.key_event(*k, false)?;
                        tokio::time::sleep(Duration::from_millis(25)).await;
                        self.key_event(*k, true)?;
                        tokio::time::sleep(Duration::from_millis(15)).await;
                    }
                    Ok(())
                }
                .await;
                for m in pressed.iter().rev() {
                    let _ = self.key_event(*m, true);
                }
                // Yalnız "win" basıldıysa (Başlat menüsü) menünün açılmasını bekle.
                if result.is_ok() && mains.is_empty() {
                    tokio::time::sleep(Duration::from_millis(250)).await;
                }
                result?;
                Ok(done(format!("tuşlar: {}", keys.join("+"))))
            }
            Action::Scroll { x, y, dx, dy } => {
                self.animate_to(*x, *y).await?;
                // Planlayıcı sözleşmesi: dy > 0 aşağı kaydırır. Windows'ta
                // pozitif WHEEL değeri yukarı kaydırdığı için işaret çevrilir.
                if *dy != 0 {
                    wheel(dy.saturating_mul(-WHEEL_DELTA), false)?;
                }
                if *dx != 0 {
                    wheel(dx.saturating_mul(WHEEL_DELTA), true)?;
                }
                Ok(done(format!("kaydırıldı (dx={dx}, dy={dy})")))
            }
        }
    }

    fn new_request(&self, goal: &str) {
        if let Ok(mut g) = self.goal.lock() {
            *g = goal.to_string();
        }
        if let Ok(mut l) = self.last_typed.lock() {
            *l = None;
        }
    }

    fn set_kill_switch(&self, active: bool) {
        self.kill.store(active, Ordering::SeqCst);
        if active {
            tracing::warn!("kill switch etkin — girdi enjeksiyonu kapatıldı");
        }
    }

    fn notify_move(&self, x: f64, y: f64) {
        if let Some(overlay) = &self.overlay {
            let _ = overlay.move_cursor(x, y);
        }
    }
}

impl WindowsExecutor {
    /// Tuş basılırken odak T-Agent'tan geri alınacak; risk ve silme denetimi
    /// de o pencereyi görmeli. Odak alınamadıysa `false`.
    fn focus_target(&self) -> bool {
        if !self.keep_focus_off_self(true) {
            return true;
        }
        std::thread::sleep(Duration::from_millis(80));
        !self.keep_focus_off_self(false)
    }

    /// Ön plandaki pencere T-Agent'ın kendisiyse (ana pencere ya da yüzen
    /// kutu) ve klavye eylemi geliyorsa odağı ajanın son çalıştığı pencereye
    /// geri verir; değilse o pencereyi hatırlar. Öndeki pencere T-Agent
    /// idiyse `true`.
    fn keep_focus_off_self(&self, keyboard: bool) -> bool {
        use windows::Win32::Foundation::HWND;
        use windows::Win32::System::Threading::GetCurrentProcessId;
        use windows::Win32::UI::WindowsAndMessaging::GetWindowThreadProcessId;
        unsafe {
            let fg = GetForegroundWindow();
            if fg.is_invalid() {
                return false;
            }
            let mut pid = 0u32;
            GetWindowThreadProcessId(fg, Some(&mut pid));
            let own = pid == GetCurrentProcessId();
            let Ok(mut last) = self.last_external.lock() else {
                return own;
            };
            if !own {
                *last = Some(fg.0 as isize);
            } else if keyboard {
                if let Some(h) = *last {
                    let target = HWND(h as *mut core::ffi::c_void);
                    if SetForegroundWindow(target).as_bool() {
                        tracing::debug!("klavye eylemi öncesi odak T-Agent'tan geri alındı");
                    }
                }
            }
            own
        }
    }
}

/// Metindeki Enter/boşluk, odaktaki düğmeye basar ya da liste öğesini açar mı?
/// (Onaysız basmış olmamak için böyle metin hiç gönderilmez.)
fn would_press(role: ElementRole, text: &str) -> bool {
    match role {
        ElementRole::Button
        | ElementRole::Checkbox
        | ElementRole::RadioButton
        | ElementRole::Hyperlink
        | ElementRole::MenuItem => text.contains([' ', '\n']),
        ElementRole::ListItem | ElementRole::TreeItem => text.contains('\n'),
        _ => false,
    }
}

fn notepad_running() -> bool {
    use windows::core::w;
    use windows::Win32::UI::WindowsAndMessaging::FindWindowW;
    // SAFETY: sabit sınıf adı; pencere başlığı verilmez.
    unsafe { FindWindowW(w!("Notepad"), None) }.is_ok_and(|h| !h.is_invalid())
}

/// Dosya işlemini uygular. Silme Geri Dönüşüm Kutusu'na gider; Not
/// Defteri'nde açık duran dosya diskten değiştirilmez.
fn run_file(op: &agent_core::files::FileOp) -> std::result::Result<String, String> {
    use agent_core::files::{self, FileOp};
    let roots = user_roots();
    match op {
        FileOp::Delete { paths } => {
            let items = files::deletable(paths, &roots)?;
            crate::explorer::recycle(&items)?;
            let left: Vec<_> = items.iter().filter(|p| p.exists()).collect();
            if !left.is_empty() {
                return Err(format!("{} öğe silinemedi (açık olabilir)", left.len()));
            }
            Ok(format!(
                "{} öğe Geri Dönüşüm Kutusu'na taşındı, yerinde olmadığı doğrulandı",
                items.len()
            ))
        }
        FileOp::Edit { path, .. } | FileOp::Append { path, .. } if uia::open_in_notepad(path) => {
            Err(
                "dosya Not Defteri'nde açık; değişikliği o pencerede yap ve ctrl+s ile kaydet"
                    .into(),
            )
        }
        FileOp::Read { path } if uia::open_in_notepad(path) => files::run(op, &roots).map(|t| {
            format!("(dosya Not Defteri'nde açık; kaydedilmemiş değişiklik burada görünmez) {t}")
        }),
        _ => files::run(op, &roots),
    }
}

/// Dosya aracının çalışabileceği kullanıcı klasörleri (OneDrive'a taşınmış
/// olsalar bile gerçek yerleri).
fn user_roots() -> agent_core::files::Roots {
    use agent_core::files::{Roots, DESKTOP, DOCUMENTS, DOWNLOADS, MUSIC, PICTURES, VIDEOS};
    use windows::Win32::UI::Shell::{
        FOLDERID_Desktop, FOLDERID_Documents, FOLDERID_Downloads, FOLDERID_Music,
        FOLDERID_Pictures, FOLDERID_Profile, FOLDERID_Videos,
    };
    Roots {
        home: known_folder(&FOLDERID_Profile).unwrap_or_default(),
        named: [
            (DESKTOP, &FOLDERID_Desktop),
            (DOCUMENTS, &FOLDERID_Documents),
            (DOWNLOADS, &FOLDERID_Downloads),
            (PICTURES, &FOLDERID_Pictures),
            (MUSIC, &FOLDERID_Music),
            (VIDEOS, &FOLDERID_Videos),
        ]
        .into_iter()
        .filter_map(|(names, id)| known_folder(id).map(|p| (names, p)))
        .collect(),
    }
}

/// Başlat menüsünde adı `app` olan kısayollar: (ad, hedef, parametre).
fn shortcuts(app: &str) -> Vec<(String, String, String)> {
    use windows::Win32::UI::Shell::{FOLDERID_CommonPrograms, FOLDERID_Programs};
    let mut dirs: Vec<_> = [&FOLDERID_Programs, &FOLDERID_CommonPrograms]
        .into_iter()
        .filter_map(known_folder)
        .collect();
    let mut out = Vec::new();
    while let Some(dir) = dirs.pop() {
        for entry in std::fs::read_dir(dir).into_iter().flatten().flatten() {
            let path = entry.path();
            // Bağlantı (junction) izlenmez: döngüye girmesin.
            if entry.file_type().is_ok_and(|t| t.is_dir()) {
                dirs.push(path);
            } else if path
                .extension()
                .is_some_and(|e| e.eq_ignore_ascii_case("lnk"))
            {
                let name = path.file_stem().unwrap_or_default().to_string_lossy();
                if agent_core::apps::same_app(&name, app) {
                    if let Ok((target, args)) = read_shortcut(&path) {
                        out.push((name.into_owned(), target, args));
                    }
                }
            }
        }
    }
    out
}

/// Kısayolun gösterdiği program ve parametresi (çalıştırılmadan okunur).
fn read_shortcut(path: &std::path::Path) -> windows::core::Result<(String, String)> {
    use windows::core::{Interface, HSTRING};
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, IPersistFile, CLSCTX_INPROC_SERVER, COINIT_MULTITHREADED,
        STGM_READ,
    };
    use windows::Win32::UI::Shell::{IShellLinkW, ShellLink};
    // SAFETY: arabellekler çağrı boyunca geçerli; COM bu iş parçacığında açık.
    unsafe {
        let _ = CoInitializeEx(None, COINIT_MULTITHREADED);
        let link: IShellLinkW = CoCreateInstance(&ShellLink, None, CLSCTX_INPROC_SERVER)?;
        link.cast::<IPersistFile>()?
            .Load(&HSTRING::from(path), STGM_READ)?;
        let (mut target, mut args) = ([0u16; 1024], [0u16; 1024]);
        link.GetPath(&mut target, std::ptr::null_mut(), 0)?;
        link.GetArguments(&mut args)?;
        let text = |b: &[u16]| {
            let end = b.iter().position(|c| *c == 0).unwrap_or(b.len());
            String::from_utf16_lossy(&b[..end])
        };
        Ok((text(&target), text(&args)))
    }
}

fn known_folder(id: &windows::core::GUID) -> Option<std::path::PathBuf> {
    use windows::Win32::System::Com::CoTaskMemFree;
    use windows::Win32::UI::Shell::{SHGetKnownFolderPath, KF_FLAG_DEFAULT};
    // SAFETY: dönen dize kopyalandıktan sonra belgelere uygun olarak bırakılır.
    unsafe {
        let raw = SHGetKnownFolderPath(id, KF_FLAG_DEFAULT, None).ok()?;
        let path = raw.to_string().ok();
        CoTaskMemFree(Some(raw.0 as *const core::ffi::c_void));
        path.filter(|p| !p.is_empty()).map(Into::into)
    }
}

/// İzin listesindeki hedefi `ShellExecuteW` ile açar.
fn shell_open_args(target: &str, args: &str) -> Result<()> {
    use windows::core::{w, HSTRING};
    use windows::Win32::UI::Shell::ShellExecuteW;
    use windows::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;

    let file = HSTRING::from(target);
    let params = HSTRING::from(args);
    // SAFETY: tüm dize işaretçileri çağrı boyunca geçerli; pencere tutamacı yok.
    let rc = unsafe { ShellExecuteW(None, w!("open"), &file, &params, None, SW_SHOWNORMAL) };
    let code = rc.0 as isize;
    if code > 32 {
        Ok(())
    } else {
        Err(AgentError::Action(format!(
            "{target} açılamadı (ShellExecute kodu {code})"
        )))
    }
}

fn shell_open(target: &str) -> Result<()> {
    use windows::core::{w, HSTRING};
    use windows::Win32::UI::Shell::ShellExecuteW;
    use windows::Win32::UI::WindowsAndMessaging::SW_SHOWNORMAL;

    let file = HSTRING::from(target);
    // SAFETY: tüm dize işaretçileri çağrı boyunca geçerli; pencere tutamacı yok.
    let rc = unsafe { ShellExecuteW(None, w!("open"), &file, None, None, SW_SHOWNORMAL) };
    // Belgelere göre 32'den büyük değer başarıdır.
    let code = rc.0 as isize;
    if code > 32 {
        Ok(())
    } else {
        Err(AgentError::Action(format!(
            "{target} açılamadı (ShellExecute kodu {code})"
        )))
    }
}
