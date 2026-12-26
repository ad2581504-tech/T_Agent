//! Risk sınıflandırıcı — hangi eylemlerin onay modalı gerektireceğini,
//! hangilerinin tamamen engelleneceğini belirler.
//!
//! Kurallar (MVP):
//! - Parola/credential alanına yazma → **engelle** (ikinci savunma hattı).
//! - Finans, silme, yönetici/sistem ayarları → **High** (modal onay).
//! - Uygulama allowlist'i dışındaki uygulama → **Medium** (bilgi notu).
//! - Diğer tıklama/yazma/kaydırma → **Low** (doğrudan yürüt).

use std::collections::HashSet;

use regex::Regex;
use serde::{Deserialize, Serialize};
use std::sync::OnceLock;

use crate::files::FileOp;
use crate::types::{Action, ElementRole, RiskLevel, ScreenElement};

/// Sınıflandırma sonucu.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct RiskClassification {
    pub level: RiskLevel,
    pub reasons: Vec<String>,
    /// Modal onay gerekli mi?
    pub requires_modal: bool,
    /// Tamamen engellendi mi (yürütülmez)?
    pub blocked: bool,
}

impl RiskClassification {
    fn low() -> Self {
        Self {
            level: RiskLevel::Low,
            reasons: Vec::new(),
            requires_modal: false,
            blocked: false,
        }
    }
}

fn finance_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)(ödeme|satın\s+al|sipariş\s+ver|transfer|iban|kredi\s+kart[ıi]|3d\s+secure|pay\b|checkout|purchase|wire\s+transfer|fatura\s+öde)",
        )
        .expect("geçerli desen")
    })
}

fn destructive_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^\s*(sil|kaldır|delete|del|erase|rm|rmdir|remove|biçimlendir|format|sıfırla|reset|discard|purge|kalıcı\s+olarak\s+sil|geri\s+dönüşüm\s+kutusunu\s+boşalt|empty\s+recycle\s+bin)\b")
            .expect("geçerli desen")
    })
}

/// Komut satırına ya da Çalıştır kutusuna yazılan yıkıcı komutlar, cümlenin
/// neresinde olursa olsun ("cmd /c del /q …").
fn shell_destructive_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)(\b(del|erase|rd|rmdir)\s+/|\bremove-item\b|\brm\s+-|\bformat\s+[a-z]:|\bdiskpart\b|\breg\s+delete\b)",
        )
        .expect("geçerli desen")
    })
}

fn admin_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)(yönetici\s+olarak\s+çalıştır|run\s+as\s+administrator|registry|kayıt\s+defteri|grup\s+politikası|group\s+policy|servis\s+yöneticisi|disk\s+biçimlendir|firewall\s+kural)",
        )
        .expect("geçerli desen")
    })
}

fn credential_word_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)(password|passwd|parola|şifre|kimlik\s+bilgisi|credential|api\s*key|token)",
        )
        .expect("geçerli desen")
    })
}

/// Bu sayıdan çok dosyayı birden taşımak/kopyalamak onay ister.
const MAX_FILES_WITHOUT_ASKING: usize = 10;

fn has_key(keys: &[String], names: &[&str]) -> bool {
    keys.iter()
        .any(|k| names.contains(&k.trim().to_lowercase().as_str()))
}

/// Tuşlar seçili öğeyi siler mi? (Dosya Gezgini'nde Ctrl+D de siler.)
pub(crate) fn deletes(keys: &[String], app: &str) -> bool {
    has_key(keys, &["delete", "del", "sil"])
        || (app == "explorer"
            && keys.len() == 2
            && has_key(keys, &["d"])
            && has_key(keys, &["ctrl", "control", "kontrol"]))
}

/// "Sil" düğmesi ya da menü öğesi mi?
pub(crate) fn delete_button(el: &ScreenElement) -> bool {
    let name = crate::dive::fold(&el.caption);
    matches!(el.role, ElementRole::Button | ElementRole::MenuItem)
        && ["sil", "delete"]
            .iter()
            .any(|w| name.split_whitespace().next() == Some(w))
}

/// Panodakini yapıştırır mı (Ctrl+V)?
pub(crate) fn pastes(keys: &[String]) -> bool {
    has_key(keys, &["v"]) && has_key(keys, &["ctrl", "control", "kontrol"])
}

fn presses(keys: &[String]) -> bool {
    has_key(
        keys,
        &[
            "enter", "return", "ret", "giriş", "space", "boşluk", "bosluk",
        ],
    )
}

/// Kullanıcı tanımlı uygulama allowlist'i ile risk sınıflandırıcısı.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct RiskClassifier {
    /// Küçük harfe çevrilmiş uygulama adları. Boşsa "her şey orta risk".
    pub allowlist: HashSet<String>,
}

impl RiskClassifier {
    pub fn new(allowlist: Vec<String>) -> Self {
        Self {
            allowlist: allowlist.into_iter().map(|s| s.to_lowercase()).collect(),
        }
    }

    /// Bir eylemi sınıflandırır. `element`: eylemin hedeflediği ekran öğesi.
    pub fn classify(&self, action: &Action, element: Option<&ScreenElement>) -> RiskClassification {
        let mut c = RiskClassification::low();

        // 1) Parola alanına yazma — koşulsuz engel.
        if let Action::TypeText { text, element_id } = action {
            if let Some(el) = element {
                if el.is_password
                    || credential_word_re().is_match(&el.caption)
                    || credential_word_re().is_match(&el.text)
                {
                    c.blocked = true;
                    c.level = RiskLevel::High;
                    c.requires_modal = false;
                    c.reasons.push(
                        "Parola/credential alanına yazma güvenlik nedeniyle engellendi.".into(),
                    );
                    return c;
                }
            }
            if element_id.is_none() && credential_word_re().is_match(text) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Yazılan metin credential benzeri içeriyor.".into());
            }
        }
        if let Action::File {
            op: FileOp::NewFile { text, .. },
        } = action
        {
            if credential_word_re().is_match(text) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Dosyaya yazılacak metin credential benzeri içeriyor.".into());
            }
        }

        // 1a) Klavye: silme tuşu metin alanı dışında öğe siler; odaktaki
        // düğmeye Enter/Boşluk ile basmak tıklamakla aynıdır.
        let element = if let Action::PressKeys { keys } = action {
            let role = element.map(|e| e.role);
            let in_text = matches!(
                role,
                Some(ElementRole::Edit | ElementRole::Document | ElementRole::ComboBox)
            );
            let app = element.map(|e| e.app.to_lowercase()).unwrap_or_default();
            // Hesap Makinesi'nde Delete yalnızca girilen sayıyı temizler.
            if deletes(keys, &app) && !in_text && app != "calculatorapp" {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons.push(match element {
                    Some(e) if !e.caption.trim().is_empty() => {
                        format!(
                            "Seçili öğe(ler) silinecek. Odaktaki: \"{}\"",
                            e.caption.trim()
                        )
                    }
                    _ => "Seçili öğe(ler) silinecek.".into(),
                });
                return c;
            }
            element.filter(|_| {
                presses(keys)
                    && matches!(
                        role,
                        Some(ElementRole::Button | ElementRole::MenuItem | ElementRole::Hyperlink)
                    )
            })
        } else {
            element
        };

        // 1b) Web adresi: yalnızca https; listede olmayan alan adı onay ister.
        if let Action::OpenUrl { url, .. } = action {
            if !crate::sites::is_safe_url(url) {
                c.blocked = true;
                c.level = RiskLevel::High;
                c.reasons
                    .push("Yalnızca https:// ile başlayan düz web adresleri açılır.".into());
                return c;
            }
            if !crate::sites::is_trusted(url) {
                c.level = RiskLevel::Medium;
                c.requires_modal = true;
                c.reasons
                    .push("Bilinen siteler listesinde olmayan bir adres açılacak.".into());
            }
        }

        // 2) Hedef öğe üzerinden kurallar.
        if let Some(el) = element {
            let caption_blob = format!("{} {}", el.caption, el.text);

            if finance_re().is_match(&caption_blob) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Finansal işlem hedefi tespit edildi.".into());
            }
            if destructive_re().is_match(&el.caption) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Geri alınamaz silme/biçimlendirme hedefi.".into());
            }
            if admin_re().is_match(&caption_blob) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons.push("Yönetici/sistem ayarı hedefi.".into());
            }

            // Allowlist dışı uygulama.
            if !el.app.is_empty() && !self.allowlist.is_empty() {
                let app = el.app.to_lowercase();
                let allowed = self.allowlist.iter().any(|a| app.contains(a.as_str()));
                if !allowed && c.level == RiskLevel::Low {
                    c.level = RiskLevel::Medium;
                    c.reasons
                        .push(format!("Hedef uygulama allowlist dışı: {}", el.app));
                }
            }
        }

        // 2b) Toplu dosya işlemi onay ister.
        if let Action::File {
            op: FileOp::Move { from, .. } | FileOp::Copy { from, .. },
        } = action
        {
            if from.len() > MAX_FILES_WITHOUT_ASKING {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push(format!("{} öğe birden taşınacak/kopyalanacak.", from.len()));
            }
        }

        // 3) Yazılan metin (alana ya da yeni dosyaya) üzerinden finans kontrolü.
        if let Action::TypeText { text, .. }
        | Action::File {
            op: FileOp::NewFile { text, .. },
        } = action
        {
            if finance_re().is_match(text) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Yazılan metin finansal içerik barındırıyor.".into());
            }
            if destructive_re().is_match(text) || shell_destructive_re().is_match(text) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons
                    .push("Yazılan metin geri alınamaz işlem içeriyor.".into());
            }
        }

        c
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::types::{BBox, ElementRole};

    fn el(caption: &str, app: &str, password: bool) -> ScreenElement {
        ScreenElement {
            id: "el-1".into(),
            bbox: BBox::new(10.0, 10.0, 100.0, 30.0),
            role: ElementRole::Button,
            caption: caption.into(),
            confidence: 0.9,
            text: String::new(),
            is_password: password,
            automation_id: String::new(),
            class_name: String::new(),
            app: app.into(),
        }
    }

    #[test]
    fn urls_are_https_only_and_unknown_domains_ask() {
        let rc = RiskClassifier::default();
        let open = |u: &str| Action::OpenUrl {
            url: u.into(),
            browser: None,
        };
        let known = rc.classify(&open("https://www.turkiye.gov.tr"), None);
        assert!(!known.blocked && !known.requires_modal);
        assert!(
            rc.classify(&open("http://www.turkiye.gov.tr"), None)
                .blocked
        );
        assert!(rc.classify(&open("file:///C:/x"), None).blocked);
        let unknown = rc.classify(&open("https://example.org"), None);
        assert!(!unknown.blocked && unknown.requires_modal);
    }

    #[test]
    fn password_field_typing_blocked() {
        let rc = RiskClassifier::default();
        let action = Action::TypeText {
            text: "gizli".into(),
            element_id: Some("el-1".into()),
        };
        let target = el("Parola", "Chrome", true);
        let c = rc.classify(&action, Some(&target));
        assert!(c.blocked);
        assert_eq!(c.level, RiskLevel::High);
    }

    #[test]
    fn financial_click_requires_modal() {
        let rc = RiskClassifier::default();
        let action = Action::Click {
            x: 1.0,
            y: 2.0,
            button: Default::default(),
            element_id: None,
        };
        let target = el("Ödemeyi Onayla", "Banka", false);
        let c = rc.classify(&action, Some(&target));
        assert!(c.requires_modal);
        assert_eq!(c.level, RiskLevel::High);
    }

    #[test]
    fn delete_button_high_risk() {
        let rc = RiskClassifier::default();
        let action = Action::Click {
            x: 1.0,
            y: 2.0,
            button: Default::default(),
            element_id: None,
        };
        let c = rc.classify(&action, Some(&el("Sil", "Outlook", false)));
        assert_eq!(c.level, RiskLevel::High);
    }

    #[test]
    fn keyboard_deletes_ask_like_clicks_do() {
        let rc = RiskClassifier::default();
        let keys = |k: &str| Action::PressKeys {
            keys: k.split('+').map(String::from).collect(),
        };
        let on = |role: ElementRole, caption: &str, app: &str| ScreenElement {
            role,
            ..el(caption, app, false)
        };
        let file = on(ElementRole::ListItem, "rapor.txt", "explorer");
        for k in ["delete", "shift+delete", "Sil", "ctrl+d"] {
            let c = rc.classify(&keys(k), Some(&file));
            assert!(
                c.requires_modal && c.reasons[0].contains("rapor.txt"),
                "{k}"
            );
        }
        assert!(rc.classify(&keys("delete"), None).requires_modal);
        // Metin düzenlerken ve Hesap Makinesi'nde silme tuşu serbest.
        let edit = on(ElementRole::Edit, "Metin", "notepad");
        let calc = on(ElementRole::Window, "Hesap Makinesi", "CalculatorApp");
        assert!(!rc.classify(&keys("delete"), Some(&edit)).requires_modal);
        assert!(!rc.classify(&keys("delete"), Some(&calc)).requires_modal);
        assert!(!rc.classify(&keys("ctrl+d"), Some(&edit)).requires_modal);
        // Odaktaki "Sil" düğmesine Enter ile basmak tıklamakla aynı.
        let button = on(ElementRole::Button, "Sil", "Outlook");
        assert!(rc.classify(&keys("enter"), Some(&button)).requires_modal);
        assert!(!rc.classify(&keys("tab"), Some(&button)).requires_modal);
        assert!(!rc.classify(&keys("enter"), Some(&file)).requires_modal);
    }

    #[test]
    fn file_tool_follows_the_typing_rules_and_bulk_moves_ask() {
        let rc = RiskClassifier::default();
        let new = |text: &str| Action::File {
            op: FileOp::NewFile {
                path: "Masaüstü\\a.txt".into(),
                text: text.into(),
            },
        };
        let mv = |n: usize| Action::File {
            op: FileOp::Move {
                from: vec!["a".into(); n],
                to: "b".into(),
            },
        };
        assert!(!rc.classify(&new("süt, ekmek"), None).requires_modal);
        assert!(rc.classify(&new("banka şifrem 1234"), None).requires_modal);
        let typed = |t: &str| Action::TypeText {
            text: t.into(),
            element_id: None,
        };
        assert!(
            rc.classify(&typed("cmd /c del /q C:\\x\\*"), None)
                .requires_modal
        );
        assert!(
            !rc.classify(&typed("Model formatı ve delta"), None)
                .requires_modal
        );
        assert!(!rc.classify(&mv(10), None).requires_modal);
        assert!(rc.classify(&mv(11), None).requires_modal);
    }

    #[test]
    fn ordinary_click_is_low() {
        let rc = RiskClassifier::new(vec!["notepad".into()]);
        let action = Action::Click {
            x: 1.0,
            y: 2.0,
            button: Default::default(),
            element_id: None,
        };
        let c = rc.classify(&action, Some(&el("Kaydet", "Notepad", false)));
        assert_eq!(c.level, RiskLevel::Low);
        assert!(!c.requires_modal);
        assert!(!c.blocked);
    }

    #[test]
    fn non_allowlisted_app_medium() {
        let rc = RiskClassifier::new(vec!["notepad".into()]);
        let action = Action::Click {
            x: 1.0,
            y: 2.0,
            button: Default::default(),
            element_id: None,
        };
        let c = rc.classify(&action, Some(&el("Tamam", "MysteryApp", false)));
        assert_eq!(c.level, RiskLevel::Medium);
    }
}
