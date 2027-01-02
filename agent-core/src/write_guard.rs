//! Yazıdan önceki denetimler: doğru pencerede miyiz, yazılan metin gerçekten
//! alanda mı, kullanıcının eski yazısı kaydedilirken kayboluyor mu?
//!
//! Alan metni yalnızca bellekte tutulur; diske ve günlüğe yazılmaz.

use std::collections::hash_map::Entry;
use std::collections::{HashMap, HashSet};

use crate::action_executor::{ActionExecutor, FrontWindow};
use crate::dive::{fold, TEXT_LEFTOVER, TEXT_NOT_SEEN};
use crate::types::{Action, ElementRole, ScreenElement};

/// Komut yazılan pencereler: yanlışlıkla giden metin komut olarak çalışırdı.
const TERMINALS: &[&str] = &[
    "cmd",
    "powershell",
    "pwsh",
    "wt",
    "windowsterminal",
    "wsl",
    "wslhost",
    "conhost",
    "openconsole",
    "bash",
    "mintty",
];

/// Öne alma denemesi görev başına bu kadar: pencereler yarışıyorsa dur.
const MAX_RAISES: u32 = 3;

/// Denetimin kararı.
#[derive(Debug, PartialEq, Eq)]
pub enum Gate {
    Go,
    /// Adım uygulanmaz; neden modele söylenir.
    Stop(String),
    /// Kullanıcıya sorulur.
    Ask(String),
}

/// Alanda doğrulanamayan son yazı.
struct Unverified {
    text: String,
    /// Alanda yazıdan önce de metin vardı; tek başına durmalı.
    leftover: bool,
    tries: u32,
}

/// Belgenin T-Agent dokunmadan önceki hâli.
struct Before {
    text: String,
    /// Tümü seçildi, kesildi ya da silindi.
    wiped: bool,
    warned: bool,
}

#[derive(Default)]
pub struct WriteGuard {
    /// Çalışılan pencere.
    work: Option<FrontWindow>,
    /// Son adım yeni pencere açmış olabilir; öne gelen benimsenir.
    may_open: bool,
    raises: u32,
    before: HashMap<isize, Before>,
    unverified: Option<Unverified>,
    /// Bu görevde açılan pencereler ve (pencere başına) sekme sayısı.
    opened: HashSet<isize>,
    tabs: HashMap<isize, u32>,
    /// Bu görevde çalışılan uygulamalar.
    apps: HashSet<String>,
    /// Açma adımından önce var olan pencereler.
    existing: HashSet<isize>,
}

fn words(text: &str) -> Vec<String> {
    fold(text)
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .map(String::from)
        .collect()
}

/// `["ctrl","s"]` ve `["ctrl+s"]` → `ctrl+s`.
fn chord(keys: &[String]) -> String {
    let joined = keys.join("+").to_lowercase().replace(' ', "");
    joined
        .replace("control", "ctrl")
        .replace("return", "enter")
        .replace("escape", "esc")
}

/// Kullanıcı eldeki yazının değişmesini istiyor mu? `None`: belli değil
/// ("formu doldur" boş yerleri değiştirir, kalan satırları değil).
pub fn asks_to_change(user_words: &str) -> Option<bool> {
    const CHANGE: &[&str] = &[
        "değiş",
        "düzelt",
        "düzenle",
        "güncelle",
        "çevir",
        "sirala",
        "taşi",
        "kaldir",
        "temizle",
        "yerine",
        "çikar",
        "yeniden",
        "baştan",
        "boşalt",
        "kisalt",
        "delete",
        "replace",
    ];
    const ERASE: &[&str] = &[
        "sil",
        "silip",
        "siler",
        "silsene",
        "silerek",
        "silinsin",
        "silinecek",
    ];
    let said = words(user_words);
    let has = |list: &[&str]| said.iter().any(|w| list.iter().any(|c| w.starts_with(c)));
    if has(CHANGE) || said.iter().any(|w| ERASE.contains(&w.as_str())) {
        Some(true)
    } else if has(&["doldur", "tamamla"]) {
        None
    } else {
        Some(false)
    }
}

/// Eski metinde olup yenisinde kalmayan satırlar. Devamına yazılan satır
/// kaybolmuş sayılmaz; aynı satır iki kezse ikisi de aranır.
pub fn lost_lines(before: &str, now: &str) -> Vec<String> {
    let lines = |t: &str| -> Vec<String> {
        t.replace('\r', "\n")
            .split('\n')
            .map(|l| l.split_whitespace().collect::<Vec<_>>().join(" "))
            .filter(|l| !l.is_empty())
            .collect()
    };
    let (old, new) = (lines(before), lines(now));
    let mut lost: Vec<String> = Vec::new();
    for line in &old {
        let had = old.iter().filter(|l| *l == line).count();
        let has = new.iter().filter(|l| l.contains(line.as_str())).count();
        if has < had && !lost.contains(line) {
            lost.push(line.clone());
        }
    }
    lost
}

/// Kullanıcı komut penceresini kendisi istedi mi?
fn asks_for_terminal(user_words: &str) -> bool {
    words(user_words).iter().any(|w| {
        ["terminal", "komut", "konsol", "powershell", "ubuntu"]
            .iter()
            .any(|t| w.starts_with(t))
            || ["cmd", "pwsh", "wsl", "bash"].contains(&w.as_str())
    }) || fold(user_words).contains("uç birim")
}

/// Yalnızca bilgi mi isteniyor? Değişiklik fiili geçen istek bilgi sorusu değildir.
pub fn only_asks(user_words: &str) -> bool {
    const ASKS: &[&str] = &[
        "ne", "nedir", "neler", "kaç", "kaçta", "kaçinci", "hangi", "hangisi", "nasil", "nerede",
        "kim", "söyle", "mi", "mu", "mü", "midir", "what", "which", "how",
    ];
    const ACTS: &[&str] = &[
        "aç",
        "kapat",
        "yap",
        "değiş",
        "yaz",
        "kaydet",
        "sil",
        "oluştur",
        "ekle",
        "ayarla",
        "gönder",
        "indir",
        "kur",
        "yükle",
        "başlat",
        "çaliştir",
        "artir",
        "azalt",
        "yükselt",
        "düşür",
        "taşi",
        "kopyala",
        "düzelt",
        "düzenle",
        "güncelle",
        "temizle",
        "kaldir",
        "etkinleştir",
        "devre",
        "çevir",
        "sirala",
        "doldur",
        "seç",
        "işaretle",
        "al",
        "ver",
        "koy",
        "getir",
        "paylaş",
        "yolla",
        "tamamla",
        "geç",
        "bağla",
        "eşle",
    ];
    /// "aç" ile başlayan ama açmak olmayan, "al" ile başlayan ad gibi sözcükler.
    const NOT_ACTS: &[&str] = &["açik", "alan", "verilen", "veri", "kurulu", "yapi", "geçen"];
    let said = words(user_words);
    said.iter().any(|w| ASKS.contains(&w.as_str()))
        && !said.iter().any(|w| {
            ACTS.iter().any(|a| w.starts_with(a)) && !NOT_ACTS.iter().any(|n| w.starts_with(n))
        })
}

/// Basılınca bir ayarı değiştiren denetim mi?
fn is_switch(e: &ScreenElement) -> bool {
    let class = e.class_name.to_lowercase();
    matches!(
        e.role,
        ElementRole::Checkbox | ElementRole::RadioButton | ElementRole::Slider
    ) || class.contains("toggle")
}

fn is_button(caption: Option<&str>, names: &[&str]) -> bool {
    caption.is_some_and(|c| {
        let c = fold(c);
        names.contains(&c.trim())
    })
}

/// Öğe bir pencereyi ya da sekmeyi mi kapatıyor? Web sayfasının kendi "Kapat"
/// düğmesi pencere kapatmaz.
fn closes_window(e: &ScreenElement) -> bool {
    let (name, class) = (fold(&e.caption), e.class_name.to_lowercase());
    let id = e.automation_id.to_lowercase();
    match name.trim() {
        "sekmeyi kapat" | "close tab" | "pencereyi kapat" | "close window" => true,
        "kapat" | "close" => {
            class.contains("caption")
                || class.contains("tabclose")
                || (!crate::risk::is_browser(&e.app) && id == "close")
        }
        _ => false,
    }
}

impl WriteGuard {
    /// Adımdan önce. `item`: fareyle basılan öğe.
    pub fn before_step(
        &mut self,
        action: &Action,
        item: Option<&ScreenElement>,
        user_words: &str,
        ex: &dyn ActionExecutor,
    ) -> Gate {
        let keys = match action {
            Action::PressKeys { keys } => chord(keys),
            _ => String::new(),
        };
        let typing = matches!(action, Action::TypeText { .. });
        let caption = item.map(|e| e.caption.as_str());
        let enter = keys == "enter" || keys == "ctrl+enter";
        let edits = typing
            || matches!(
                keys.as_str(),
                "ctrl+a" | "ctrl+x" | "ctrl+v" | "ctrl+z" | "delete" | "del" | "backspace"
            );
        let saves = keys == "ctrl+s" || is_button(caption, &["kaydet", "save"]);
        let sends = saves || enter || is_button(caption, &["gönder", "send"]);
        let closing = matches!(
            keys.as_str(),
            "alt+f4" | "ctrl+w" | "ctrl+f4" | "ctrl+shift+w"
        ) || item.is_some_and(closes_window);
        if matches!(action, Action::OpenApp { .. } | Action::OpenPath { .. }) {
            self.existing = ex.windows().iter().map(|w| w.handle).collect();
        }
        // --- bilgi sorusunda değişiklik ---
        let changes = item.is_some_and(is_switch)
            || saves
            || closing
            || matches!(keys.as_str(), "delete" | "del")
            || matches!(action, Action::File { op } if !op.read_only());
        if changes && only_asks(user_words) {
            return Gate::Ask(
                "Yalnızca bir bilgi istemiştiniz; bu adım bir şeyi değiştirir. Yine de \
uygulayayım mı?"
                    .into(),
            );
        }
        if !(edits || sends || closing) {
            return Gate::Go;
        }
        let mut front = ex.front_window();

        // --- yanlış pencere ---
        let by_key = edits || enter || keys == "ctrl+s";
        if let (true, Some(now), Some(work)) = (by_key, &front, &self.work) {
            if now.handle != work.handle {
                if now.app == work.app || self.may_open {
                    self.work = front.clone();
                } else {
                    let (now, work) = (now.clone(), work.clone());
                    let raised = if self.raises < MAX_RAISES {
                        self.raises += 1;
                        ex.raise_window(work.handle)
                    } else {
                        Some(false)
                    };
                    match raised {
                        Some(true) => front = Some(work),
                        Some(false) => {
                            return Gate::Stop(format!(
                                "önde \"{}\" penceresi var, çalıştığın pencere \"{}\" idi; \
önce doğru pencereye tıkla",
                                now.app, work.app
                            ))
                        }
                        None => {
                            self.work = None;
                            return Gate::Stop(format!(
                                "çalıştığın \"{}\" penceresi kapanmış, önde \"{}\" var; ekrana bak",
                                work.app, now.app
                            ));
                        }
                    }
                }
            }
        }
        let app = match &front {
            Some(w) => w.app.clone(),
            None => ex.foreground_app().unwrap_or_default(),
        };
        let handle = front.as_ref().map_or(0, |w| w.handle);

        // --- uç birim ---
        if (typing || enter || keys == "ctrl+v" || keys == "shift+insert")
            && TERMINALS.contains(&app.to_lowercase().as_str())
            && !asks_for_terminal(user_words)
        {
            return Gate::Stop(
                "önde komut penceresi var ve kullanıcı oraya yazılmasını istemedi; doğru \
pencereye tıkla"
                    .into(),
            );
        }

        // --- kullanıcının açık penceresini kapatma ---
        if closing {
            let said = words(user_words).iter().any(|w| {
                ["kapat", "kapan", "close"].iter().any(|c| w.starts_with(c)) || w == "çik"
            });
            let tab = keys == "ctrl+w"
                || keys == "ctrl+f4"
                || caption.is_some_and(|c| fold(c).contains("sekme"));
            let ours = self.opened.contains(&handle)
                || (tab && self.tabs.get(&handle).is_some_and(|n| *n > 0));
            if !said && !ours {
                return Gate::Ask(
                    "Bu pencereyi ya da sekmeyi bu görevde ben açmadım. Kapatayım mı?".into(),
                );
            }
        }

        // --- doğrulanmamış yazı ---
        if sends && !app.eq_ignore_ascii_case("calculatorapp") {
            if let Some(u) = &mut self.unverified {
                let now = ex.focused_text();
                let tidy = |t: &str| t.split_whitespace().collect::<Vec<_>>().join(" ");
                let want = tidy(&u.text);
                let arrived = now.as_deref().map(tidy).is_some_and(|n| {
                    if u.leftover {
                        n == want
                    } else {
                        n.contains(&want)
                    }
                });
                if arrived {
                    self.unverified = None;
                } else {
                    u.tries += 1;
                    if u.tries > 1 {
                        return Gate::Ask(
                            "Yazdığım metnin alanda doğru durduğunu göremedim. Yine de devam \
edeyim mi?"
                                .into(),
                        );
                    }
                    return Gate::Stop(
                        if now.is_some() {
                            "yazdığın metin alanda tam ve tek başına görünmüyor; önce ekrana bak \
ve yazıyı düzelt"
                        } else {
                            "yazdığın metin alanda okunamadı; önce görüntüye bak, yazı eksikse düzelt"
                        }
                        .into(),
                    );
                }
            }
        }

        // --- belgenin eski hâli ---
        if edits && !crate::risk::is_browser(&app) {
            if let Entry::Vacant(slot) = self.before.entry(handle) {
                if let Some(text) = document_text(ex) {
                    slot.insert(Before {
                        text,
                        wiped: false,
                        warned: false,
                    });
                }
            }
            if matches!(keys.as_str(), "ctrl+a" | "ctrl+x" | "delete" | "del") {
                if let Some(b) = self.before.get_mut(&handle) {
                    b.wiped = true;
                }
            }
        }
        if saves {
            let change = asks_to_change(user_words);
            if let Some(b) = self
                .before
                .get_mut(&handle)
                .filter(|_| change != Some(true))
            {
                const ASK: &str = "Belgedeki eski yazı silinecek. Kaydedeyim mi?";
                let Some(now) = document_text(ex) else {
                    return if b.wiped {
                        Gate::Ask(ASK.into())
                    } else {
                        Gate::Go
                    };
                };
                let lost = lost_lines(&b.text, &now);
                if !lost.is_empty() {
                    if b.warned || change.is_none() {
                        return Gate::Ask(ASK.into());
                    }
                    b.warned = true;
                    let shown: Vec<String> = lost
                        .iter()
                        .take(3)
                        .map(|l| {
                            let l = crate::redaction::mask_text(l);
                            format!("\"{}\"", l.chars().take(60).collect::<String>())
                        })
                        .collect();
                    return Gate::Stop(format!(
                        "kaydedilmedi; kullanıcının {} satırı kayboldu: {}. ctrl+z ile geri al ve \
eski satırları koru ya da yeni bir adla kaydet",
                        lost.len(),
                        shown.join(", ")
                    ));
                }
            }
        }
        Gate::Go
    }

    /// Başarıyla uygulanan adımdan sonra. `asked`: kullanıcı onayladı.
    pub fn after_step(
        &mut self,
        action: &Action,
        item: Option<&ScreenElement>,
        detail: &str,
        asked: bool,
        ex: &dyn ActionExecutor,
    ) {
        let keys = match action {
            Action::PressKeys { keys } => chord(keys),
            _ => String::new(),
        };
        if asked {
            self.unverified = None;
            let caption = item.map(|e| e.caption.as_str());
            if keys == "ctrl+s" || is_button(caption, &["kaydet", "save"]) {
                self.before.clear();
            }
        }
        let opens = matches!(
            action,
            Action::OpenApp { .. } | Action::OpenPath { .. } | Action::OpenUrl { .. }
        );
        let new_tab = matches!(keys.as_str(), "ctrl+n" | "ctrl+t")
            || matches!(action, Action::OpenUrl { .. });
        let switches = opens
            || new_tab
            || matches!(
                keys.as_str(),
                "ctrl+o" | "ctrl+tab" | "ctrl+shift+tab" | "ctrl+w" | "ctrl+f4"
            )
            || item.is_some_and(|e| e.role == ElementRole::TabItem);
        if switches {
            self.before.clear();
            self.unverified = None;
        }
        match action {
            Action::TypeText { text, .. } => {
                let leftover = detail.contains(TEXT_LEFTOVER);
                self.unverified =
                    (leftover || detail.contains(TEXT_NOT_SEEN)).then(|| Unverified {
                        text: text.clone(),
                        leftover,
                        tries: 0,
                    });
                if self.work.is_none() {
                    self.work = ex.front_window();
                }
                self.may_open = false;
            }
            Action::PressKeys { .. } => {
                // Yerinde kalan tuşlar; ötekiler pencere açabilir ya da değiştirebilir.
                let steady = matches!(
                    keys.as_str(),
                    "ctrl+a"
                        | "ctrl+c"
                        | "ctrl+x"
                        | "ctrl+v"
                        | "ctrl+z"
                        | "ctrl+y"
                        | "ctrl+end"
                        | "ctrl+home"
                ) || (!keys.contains('+')
                    && !matches!(keys.as_str(), "enter" | "win" | "space")
                    && !(keys.starts_with('f') && keys.len() > 1));
                self.may_open |= !steady;
                if matches!(keys.as_str(), "ctrl+w" | "ctrl+f4") {
                    if let Some(n) = ex.front_window().and_then(|w| self.tabs.get_mut(&w.handle)) {
                        *n = n.saturating_sub(1);
                    }
                }
            }
            Action::Click { .. } | Action::DoubleClick { .. } => {
                self.work = ex.front_window();
                self.may_open = !item
                    .is_some_and(|e| matches!(e.role, ElementRole::Edit | ElementRole::Document));
            }
            _ if opens => {
                self.work = ex.front_window();
                // Uygulama adı bilinirken başka pencere benimsenmez.
                self.may_open = match (action, &self.work) {
                    (Action::OpenApp { app }, Some(w)) => crate::apps::resolve(app)
                        .and_then(|t| t.process().map(|p| !w.app.eq_ignore_ascii_case(p)))
                        .unwrap_or(true),
                    _ => true,
                };
                if let Some(w) = &self.work {
                    if !self.may_open || !matches!(action, Action::OpenApp { .. }) {
                        if !self.existing.is_empty() && !self.existing.contains(&w.handle) {
                            self.opened.insert(w.handle);
                        } else if matches!(action, Action::OpenPath { .. }) {
                            *self.tabs.entry(w.handle).or_insert(0) += 1;
                        }
                    }
                }
            }
            _ => {}
        }
        if let Some(w) = &self.work {
            self.apps.insert(w.app.clone());
        }
        if new_tab {
            if let Some(w) = ex.front_window() {
                *self.tabs.entry(w.handle).or_insert(0) += 1;
            }
        }
    }

    pub fn apps_used(&self) -> usize {
        self.apps.len()
    }

    /// Çalışılan pencere (talimat denetimi hangi yazının görevle ilgili
    /// olduğunu buradan bilir).
    pub fn work_window(&self) -> Option<&FrontWindow> {
        self.work.as_ref()
    }
}

/// Odaktaki belgenin metni. Tek satırlık kutular (arama, dosya adı) belge
/// değildir.
fn document_text(ex: &dyn ActionExecutor) -> Option<String> {
    let role = ex.focused()?.role;
    if !matches!(role, ElementRole::Document | ElementRole::Edit) {
        return None;
    }
    ex.focused_text()
        .filter(|t| role == ElementRole::Document || t.trim().contains(['\n', '\r']))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn requests_that_change_old_text_are_told_apart() {
        for yes in [
            "hepsini sil, şunu yaz: merhaba",
            "ikinci satırı düzelt",
            "elma yerine armut yaz",
            "listeyi alfabetik sırala",
        ] {
            assert_eq!(asks_to_change(yes), Some(true), "{yes}");
        }
        for no in [
            "listeye süt ekle",
            "listeye silgi ekle",
            "plan şablonundan haftalık plan oluştur",
        ] {
            assert_eq!(asks_to_change(no), Some(false), "{no}");
        }
        assert_eq!(asks_to_change("formu doldur"), None);
    }

    #[test]
    fn lost_lines_ignore_additions_and_count_twins() {
        assert!(lost_lines("süt\r\nekmek", "süt\rekmek 2 tane\rçay").is_empty());
        assert_eq!(lost_lines("süt\nekmek", "çay"), ["süt", "ekmek"]);
        assert_eq!(lost_lines("-\n-\na", "-\na"), ["-"]);
        assert!(lost_lines("", "yeni").is_empty());
    }

    #[test]
    fn chords_are_read_in_both_forms() {
        let k = |v: &[&str]| chord(&v.iter().map(|s| s.to_string()).collect::<Vec<_>>());
        assert_eq!(k(&["Ctrl", "S"]), "ctrl+s");
        assert_eq!(k(&["control+a"]), "ctrl+a");
    }

    #[test]
    fn questions_are_told_from_requests_to_change() {
        for yes in [
            "Ekran çözünürlüğüm kaç?",
            "açık olan uygulama hangisi",
            "bilgisayarımda ne kadar boş yer var, söyle",
        ] {
            assert!(only_asks(yes), "{yes}");
        }
        for no in [
            "karanlık modu aç",
            "bana ne hazırlanacağını yaz",
            "pil kaç, 20 altındaysa tasarrufu aç",
            "listeyi kaydet",
        ] {
            assert!(!only_asks(no), "{no}");
        }
    }
}
