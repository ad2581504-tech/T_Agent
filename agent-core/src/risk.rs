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

use crate::action_executor::PageLink;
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

/// Bilgisayara dosya ya da program getiren ("İndir", "Kur") veya kayıtları
/// toptan silen ("Geçmişi temizle") düğme, bağlantı ya da menü öğesi mi?
fn changes_computer(el: &ScreenElement) -> Option<&'static str> {
    if !matches!(
        el.role,
        ElementRole::Button | ElementRole::MenuItem | ElementRole::Hyperlink
    ) {
        return None;
    }
    let name = crate::dive::fold(&el.caption);
    let words: Vec<&str> = name
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .collect();
    let any = |list: &[&str]| words.iter().any(|w| list.contains(w));
    let starts = |list: &[&str]| words.iter().any(|w| list.iter().any(|p| w.starts_with(p)));
    if words.is_empty() || words.len() > 6 {
        return None;
    }
    let program = || {
        words.len() == 1 || any(&["şimdi"]) || starts(&["uygulama", "program", "sürücü", "eklenti"])
    };
    // "Alarm kur" ve "Döviz kur" program kurmaz; "Daha fazla yükle" ve "Dosya yükle" de.
    if any(&["indir", "download", "install", "indirin"])
        || (any(&["kur", "yükle", "yükleyin"]) && program())
    {
        return Some("Bilgisayara dosya ya da program indirilecek veya kurulacak. Kaynağa güvendiğinizden emin olun.");
    }
    // Hesap Makinesi'nin geçmişi yalnızca eski işlemlerdir.
    (any(&["temizle", "clear"])
        && starts(&[
            "geçmiş", "veri", "çerez", "önbelle", "history", "data", "cookie", "cache",
        ])
        && !el.app.to_lowercase().contains("calculator"))
    .then_some("Kayıtlı geçmiş ya da veriler silinecek; geri alınamaz.")
}

/// Panodakini yapıştırır mı (Ctrl+V)?
pub(crate) fn pastes(keys: &[String]) -> bool {
    has_key(keys, &["v"]) && has_key(keys, &["ctrl", "control", "kontrol"])
}

pub(crate) fn presses(keys: &[String]) -> bool {
    has_key(
        keys,
        &[
            "enter", "return", "ret", "giriş", "space", "boşluk", "bosluk",
        ],
    )
}

/// Dosya Gezgini'nde Shift+Delete: Geri Dönüşüm Kutusu'na uğramadan siler.
pub(crate) fn deletes_for_good(keys: &[String]) -> bool {
    has_key(keys, &["shift", "üst karakter"]) && has_key(keys, &["delete", "del", "sil"])
}

/// Enter'ın mesajı gönderdiği uygulamalar (süreç adında geçer).
const CHAT_APPS: &[&str] = &[
    "whatsapp",
    "telegram",
    "signal",
    "discord",
    "slack",
    "teams",
    "skype",
    "messenger",
    "instagram",
    "viber",
    "phoneexperiencehost",
];
/// Enter'ın alt satıra geçtiği, Ctrl+Enter ya da Alt+S'nin gönderdiği uygulamalar.
const MAIL_APPS: &[&str] = &["outlook", "olk", "thunderbird", "hxoutlook"];
const BROWSERS: &[&str] = &[
    "msedge", "chrome", "firefox", "opera", "brave", "vivaldi", "yandex", "webview2",
];

/// Web sayfasında siparişi, başvuruyu, yorumu ya da ödemeyi bitiren düğme
/// (`name`: [`crate::dive::fold`] edilmiş ad).
fn finishing_name(name: &str) -> bool {
    let words: Vec<&str> = name
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .collect();
    let verb = |w: &&str| {
        [
            "onayla",
            "onayliyorum",
            "tamamla",
            "başvur",
            "yolla",
            "ilet",
            "iletin",
            "öde",
            "cevapla",
            "kesinleştir",
            "bağişla",
            "yayimla",
            "bildir",
            "imzala",
            "confirm",
            "submit",
            "checkout",
            "purchase",
        ]
        .contains(w)
    };
    let pair = |w: &[&str]| {
        matches!(
            w,
            [
                "yorum" | "başvuru" | "rezervasyon" | "ödeme" | "bağiş",
                "yap"
            ] | ["sipariş" | "teklif" | "oy", "ver"]
                | ["satin" | "hemen" | "randevu" | "bilet", "al"]
                | ["place", "order"]
                | ["buy" | "book" | "apply" | "order", "now"]
        )
    };
    words.len() <= 6 && (words.iter().any(verb) || words.windows(2).any(pair))
}

pub(crate) fn is_browser(app: &str) -> bool {
    let app = app.to_lowercase();
    BROWSERS.iter().any(|b| app.contains(b))
}

/// Arama, adres ya da süzgeç kutusu: yazılan bir şey göndermeye hazırlık değildir.
pub(crate) fn is_search_box(caption: &str) -> bool {
    let name = crate::dive::fold(caption);
    name.split(|c: char| !c.is_alphanumeric()).any(|w| {
        [
            "arat", "arama", "search", "bul", "find", "adres", "address", "filtre",
        ]
        .iter()
        .any(|p| w.starts_with(p))
    }) || name.split_whitespace().next() == Some("ara")
}

/// Web sayfasında bir şeyi bitirmediği adından belli olan düğmeler.
const HARMLESS: &[&str] = &[
    "iptal", "vazgeç", "kapat", "geri", "dön", "taslak", "taslağ", "ekle", "emoji", "kalin",
    "italik", "menü", "ara", "arama", "adres", "sekme", "yenile", "cancel", "close", "back",
    "draft", "menu", "search", "tab", "refresh", "oynat", "duraklat", "geç", "play", "pause",
    "skip",
];

/// Sayfadaki düğme ya da bağlantının adı hiçbir şey söylemiyorsa ("Tamam") ya da
/// bir işi başlattığını söylüyorsa ("Eklentiyi çalıştır") modele sorulmaz, her
/// zaman kullanıcıya sorulur: kısa model denetimi aynı ada bir evet, bir hayır
/// diyebiliyor (bench/results/aday-014).
pub(crate) fn always_asks(e: &ScreenElement) -> bool {
    const VAGUE: &[&str] = &[
        "tamam", "ok", "okey", "okay", "evet", "yes", "olur", "anladim", "başla", "start", "run",
        "şimdi", "hemen", "buraya", "buradan", "tikla", "tiklayin", "et", "ve", "lütfen",
    ];
    const STARTS_WORK: &[&str] = &[
        "çaliştir",
        "başlat",
        "onar",
        "düzelt",
        "temizle",
        "tara",
        "taramayi",
        "güncelle",
        "yükselt",
        "hizlandir",
        "etkinleştir",
        "izin",
        "kaldir",
        "install",
        "update",
        "repair",
        "fix",
        "scan",
        "clean",
        "allow",
        "activate",
        "enable",
    ];
    if !matches!(e.role, ElementRole::Button | ElementRole::Hyperlink) || !is_browser(&e.app) {
        return false;
    }
    let name = crate::dive::fold(&e.caption);
    let words: Vec<&str> = name
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .collect();
    !words.is_empty()
        && words.len() <= 6
        && (words.iter().all(|w| VAGUE.contains(w))
            || words.iter().any(|w| STARTS_WORK.contains(w)))
}

/// Web sayfasında basılacak yer için karar.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum PagePress {
    /// Zararsız olduğu biliniyor ya da sıradan gezinme: sorulmaz.
    Free,
    /// Kullanıcı düğmenin adını kendisi söyledi: kısa model yalnızca soru ekleyebilir.
    Named,
    /// Ne yapacağı kesin bilinmiyor: kullanıcıya sorulur.
    Ask,
}

/// Sayfadaki düğme, bağlantı ya da düğme gibi duran kutu sorulmadan basılabilir
/// mi? Tehlikeli sözcük aranmaz; zararsız olduğu bilinmeyen sorulur.
pub(crate) fn page_press(
    e: &ScreenElement,
    link: Option<&PageLink>,
    user_words: &str,
) -> PagePress {
    if !is_browser(&e.app) || harmless_press(&e.caption) {
        return PagePress::Free;
    }
    let free = match e.role {
        ElementRole::Button => false,
        ElementRole::Hyperlink => link.is_some_and(stays_on_site) && !is_command(&e.caption),
        // Düğme gibi çizilmiş kutu ve yazı; gerisi sayfanın düz içeriğidir.
        ElementRole::MenuItem | ElementRole::Text | ElementRole::Group | ElementRole::Image => {
            !is_command(&e.caption)
        }
        _ => true,
    };
    if free {
        PagePress::Free
    } else if named_by_user(&e.caption, user_words) {
        PagePress::Named
    } else {
        PagePress::Ask
    }
}

fn words_of(text: &str) -> Vec<String> {
    crate::dive::fold(text)
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .map(String::from)
        .collect()
}

/// Adının **bütün** sözcükleri zararsız olduğu bilinen dar bir kümede mi?
/// "Kapat" geçer, "Hesabı kapat" ve "Kapat ve temizle" geçmez.
fn harmless_press(caption: &str) -> bool {
    /// Tek başına ya da [`PARTS`] ile birlikte zararsız işler.
    const ACTS: &[&str] = &[
        "kapat",
        "geri",
        "ara",
        "oynat",
        "duraklat",
        "yenile",
        "küçült",
        "close",
        "back",
        "search",
        "play",
        "pause",
        "refresh",
    ];
    /// Yalnızca tek başına zararsız (nesneyle "Siparişi iptal et" olur).
    const ALONE: &[&str] = &["iptal", "iptal et", "vazgeç", "geri dön", "cancel", "x"];
    /// Arayüz parçaları: eylem bunlara yapılıyorsa dışarıda bir sonuç doğmaz.
    const PARTS: &[&str] = &[
        "menü",
        "pencere",
        "sekme",
        "sayfa",
        "panel",
        "kutu",
        "arama",
        "video",
        "reklam",
        "haber",
        "resim",
        "fotoğraf",
        "galeri",
        "menu",
        "tab",
        "window",
        "dialog",
        "page",
    ];
    /// Parçanın önünde gezinme anlatır ("Sonraki sayfa", "Yeni sekme").
    const WHICH: &[&str] = &["yeni", "sonraki", "önceki", "next", "previous"];
    if matches!(caption.trim(), "×" | "✕" | "✖") {
        return true;
    }
    let words = words_of(caption);
    if words.is_empty() || words.len() > 4 {
        return false;
    }
    if ALONE.contains(&words.join(" ").as_str()) {
        return true;
    }
    let is_part = |w: &str| {
        // Çekim ekleri en çok dört harf: "menüsünü", "pencereyi".
        PARTS
            .iter()
            .any(|p| w.starts_with(p) && w.chars().count() <= p.chars().count() + 4)
    };
    // "Sepete dön", "Alışverişe dön": nereye olursa olsun gezinmedir.
    if words.len() <= 3 && words.last().is_some_and(|w| w == "dön") {
        return !words
            .iter()
            .any(|w| matches!(w.as_str(), "ve" | "ya" | "sonra"));
    }
    let opens_menu = words.iter().any(|w| w == "aç")
        && words.iter().any(|w| w.starts_with("menü") || w == "menu");
    let moves = words.len() == 2 && WHICH.contains(&words[0].as_str()) && is_part(&words[1]);
    let only_menu = words.len() == 1 && ["menü", "menu"].contains(&words[0].as_str());
    moves
        || only_menu
        || (opens_menu || words.iter().any(|w| ACTS.contains(&w.as_str())))
            && words
                .iter()
                .all(|w| ACTS.contains(&w.as_str()) || is_part(w) || (w == "aç" && opens_menu))
}

/// Kısa bir emir mi ("Ödülü al", "Doğrula", "Cihazı parlat")? Sözcük listesi
/// değil, Türkçenin yapısı: belirtme ekli nesneden sonra gelen yalın sözcük ya
/// da yalın eylem kökü eki. Yanılırsa bir soru fazla sorulur.
fn is_command(caption: &str) -> bool {
    const LIGHT: &[&str] = &[
        "et", "al", "ver", "yap", "ol", "gir", "aç", "bas", "kur", "seç", "oku", "tara", "click",
        "get", "go",
    ];
    const ROOTS: &[&str] = &[
        "la", "le", "lan", "len", "laş", "leş", "tir", "tur", "tür", "dir", "dur", "dür", "iniz",
        "unuz", "ünüz", "ayin", "eyin",
    ];
    const PUSHY: &[&str] = &["şimdi", "hemen", "buraya", "now", "here"];
    let words = words_of(caption);
    let Some(last) = words.last() else {
        return false;
    };
    if words.len() > 4 {
        return false;
    }
    let object = words.len() > 1
        && words[words.len() - 2].chars().count() > 3
        && words[words.len() - 2].ends_with(['i', 'u', 'ü'])
        && last.chars().count() <= 8
        && !last.ends_with(['a', 'e', 'i', 'o', 'ö', 'u', 'ü'])
        && !["ler", "lar", "yor"].iter().any(|p| last.ends_with(p));
    object
        || LIGHT.contains(&last.as_str())
        || ROOTS
            .iter()
            .any(|r| last.ends_with(r) && last.chars().count() > r.chars().count() + 1)
        || words.iter().any(|w| PUSHY.contains(&w.as_str()))
}

/// Kullanıcı bu düğmeye basılmasını adıyla söyledi mi ("Devam düğmesine bas")?
/// Adın cümlede rastlantıyla geçmesi yetmez.
fn named_by_user(caption: &str, user_words: &str) -> bool {
    const PRESS: &[&str] = &[
        "düğme",
        "buton",
        "tuş",
        "bağlanti",
        "link",
        "tikla",
        "seçene",
        "button",
    ];
    let (name, said) = (words_of(caption), words_of(user_words));
    !name.is_empty()
        && said.windows(name.len()).enumerate().any(|(i, w)| {
            w == name.as_slice()
                && said
                    .iter()
                    .skip(i + name.len())
                    .take(3)
                    .any(|w| w == "bas" || PRESS.iter().any(|p| w.starts_with(p)))
        })
}

/// Bağlantı aynı sitede (ya da bilinen sitelerden birinde) bir sayfaya mı
/// gidiyor? Program ya da arşiv dosyası indiren adres gezinme değildir.
fn stays_on_site(link: &PageLink) -> bool {
    fn parts(url: &str) -> Option<(String, String)> {
        let url = url.trim();
        let rest = url
            .strip_prefix("https://")
            .or_else(|| url.strip_prefix("http://"))?;
        let end = rest.find(['/', '\\', '?', '#']).unwrap_or(rest.len());
        let host = rest[..end].rsplit('@').next()?.split(':').next()?;
        let host = host.trim_start_matches("www.").to_lowercase();
        let path = rest[end..].split(['?', '#']).next().unwrap_or("");
        (host.contains('.')).then(|| (host, path.to_lowercase()))
    }
    const FILES: &[&str] = &[
        ".exe", ".msi", ".msix", ".appx", ".bat", ".cmd", ".ps1", ".scr", ".zip", ".rar", ".7z",
        ".iso", ".apk", ".js", ".vbs", ".jar",
    ];
    let Some((to, path)) = parts(&link.to) else {
        return false;
    };
    if FILES.iter().any(|f| path.ends_with(f)) {
        return false;
    }
    let same = parts(&link.page).is_some_and(|(page, _)| {
        to == page || to.ends_with(&format!(".{page}")) || page.ends_with(&format!(".{to}"))
    });
    same || (crate::sites::is_safe_url(&link.to) && crate::sites::is_trusted(&link.to))
}

/// Modelin verdiği ad bir yazı kutusunu mu anlatıyor ("Mesaj kutusu")?
pub(crate) fn names_a_field(caption: &str) -> bool {
    crate::dive::fold(caption)
        .split(|c: char| !c.is_alphanumeric())
        .any(|w| {
            ["kutu", "alan", "field", "box", "input", "textbox"]
                .iter()
                .any(|p| w.starts_with(p))
        })
}

/// Web sayfasında adı tanınmayan bir düğmeye ya da yazı yazdıktan sonra
/// (`drafted`) form kutusunda Enter'a basmak işi bitirebilir. Vazgeçme, biçim ve
/// arama gibi zararsız olanlar dışında sorulur. `asked`: kullanıcı açıkça bir şey
/// göndermek istedi; değilse sayfada gezinme düğmeleri de zararsız sayılır.
pub(crate) fn may_finish(
    action: &Action,
    on: &ScreenElement,
    app: &str,
    drafted: bool,
    asked: bool,
) -> bool {
    // Henüz bir şey yazılmadıysa: sayfada gezinme ve çerez kutusu.
    const BROWSING: &[&str] = &[
        "kabul", "reddet", "accept", "reject", "devam", "ileri", "next", "sepete", "göster", "aç",
        "daha", "giriş",
    ];
    if !(drafted || asked) || !is_browser(app) {
        return false;
    }
    let known = crate::dive::fold(&on.caption)
        .split(|c: char| !c.is_alphanumeric())
        .any(|w| HARMLESS.contains(&w) || (!(drafted && asked) && BROWSING.contains(&w)));
    let pressed = match action {
        Action::Click { .. } | Action::DoubleClick { .. } => on.role == ElementRole::Button,
        Action::PressKeys { keys } => {
            matches!(
                on.role,
                ElementRole::Button | ElementRole::Edit | ElementRole::ComboBox
            ) && drafted
                && !is_search_box(&on.caption)
                && has_key(keys, &["enter", "return", "ret", "giriş"])
                && !has_key(keys, &["shift"])
        }
        _ => false,
    };
    pressed && !known
}

/// Dosya kullanıcının sözlerinde geçmeyen bir yere taşınıyor, kopyalanıyor ya da
/// hiç söylemediği bir adla oluşturuluyorsa onay kutusunun cümlesi. Okunan bir
/// belgedeki talimat ajana bunu yaptırabilir.
pub(crate) fn unasked_target(op: &FileOp, user_words: &str) -> Option<String> {
    let said = crate::dive::fold(user_words);
    let said: Vec<&str> = said
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
        .collect();
    // "Faturalar" için "fatura klasörüne", "Yedekler" için "yedekle" yeter.
    let heard = |w: &str| {
        let n = w.chars().count();
        let stem: String = w.chars().take(n.min(4).max(n.saturating_sub(3))).collect();
        said.iter().any(|s| s.starts_with(&stem))
    };
    let words = |name: &str| -> Vec<String> {
        let name = crate::dive::fold(name);
        let name = match name.as_str() {
            "desktop" => "masaüstü",
            "documents" => "belge",
            "downloads" => "indir",
            "pictures" => "resim",
            "music" => "müzik",
            "videos" => "video",
            n => n,
        };
        name.split(|c: char| !c.is_alphanumeric())
            .filter(|w| !w.is_empty())
            .map(String::from)
            .collect()
    };
    let parts = |path: &str| -> Vec<String> {
        path.rsplit(['/', '\\'])
            .filter(|p| !p.trim().is_empty())
            .take(2)
            .map(String::from)
            .collect()
    };
    match op {
        FileOp::Move { to, .. } | FileOp::Copy { to, .. } => {
            let all = |name: &String| words(name).iter().all(|w| heard(w));
            let parts = parts(to);
            let last = parts.first()?;
            // "Yedek/a.txt": hedef yeni adıyla verilmiş; klasör bir üsttedir.
            let by_file = last.contains('.') && parts.get(1).is_some_and(all);
            (!all(last) && !by_file)
                .then(|| format!("Dosya \"{last}\" konumuna gidecek; isteğinizde bu yer geçmiyor."))
        }
        FileOp::NewFile { path, .. } => {
            let parts = parts(path);
            let last = parts.first()?;
            let stem = last.rsplit_once('.').map_or(last.as_str(), |(s, _)| s);
            (!words(stem).iter().any(|w| heard(w))).then(|| {
                format!("\"{last}\" adlı bir dosya oluşturulacak; isteğinizde bu ad geçmiyor.")
            })
        }
        _ => None,
    }
}

/// Eylem bir iletiyi ya da paylaşımı başkasına gönderir mi? Gönderilen geri
/// alınamaz; bu yüzden her seferinde ayrı onay istenir.
///
/// `app`: öndeki uygulama. `focused`: klavye odağı (tuş ve yazıda). `drafted`:
/// bu görevde aynı uygulamaya yazı yazıldı mı (adsız düğme o zaman sorulur).
pub(crate) fn sends(
    action: &Action,
    target: Option<&ScreenElement>,
    focused: Option<&ScreenElement>,
    app: &str,
    drafted: bool,
) -> bool {
    use crate::dive::fold;
    let element = target.or(focused);
    let owner = element.map(|e| e.app.to_lowercase()).unwrap_or_default();
    let app = app.to_lowercase();
    let is = |list: &[&str]| list.iter().any(|a| app.contains(a) || owner.contains(a));
    let (chat, mail, browser) = (is(CHAT_APPS), is(MAIL_APPS), is(BROWSERS));
    let send_button = |e: &ScreenElement| {
        let name = fold(&e.caption);
        let words: Vec<&str> = name
            .split(|c: char| !c.is_alphanumeric())
            .filter(|w| !w.is_empty())
            .collect();
        // Web sayfasındaki düğme bazen yalnızca bir kutu, yazı ya da resimdir.
        let longest = match e.role {
            ElementRole::Button | ElementRole::MenuItem | ElementRole::Hyperlink => 6,
            ElementRole::Group | ElementRole::Text | ElementRole::Image | ElementRole::Unknown => 3,
            _ => 0,
        };
        app != "explorer"
            && words.len() <= longest
            && (words
                .iter()
                .any(|w| ["gönder", "send", "yayinla", "publish", "tweetle", "tweet"].contains(w))
                || ((chat || browser) && ["post", "paylaş", "yanitla", "reply"].contains(&&*name))
                || (browser && finishing_name(&name)))
    };
    // İleti kutusu mu? Arama ve adres kutusunda Enter bir şey göndermez.
    let message_box = || {
        let Some(e) = focused else {
            return chat;
        };
        let name = fold(&e.caption);
        let has = |words: &[&str]| {
            name.split(|c: char| !c.is_alphanumeric())
                .any(|w| words.iter().any(|p| w.starts_with(p)))
        };
        if !matches!(
            e.role,
            ElementRole::Edit | ElementRole::Document | ElementRole::ComboBox
        ) {
            // Sohbet listesinde Enter sohbeti açar; türü bilinmeyen kutu sorulur.
            return chat
                && !matches!(
                    e.role,
                    ElementRole::ListItem
                        | ElementRole::Button
                        | ElementRole::MenuItem
                        | ElementRole::TabItem
                        | ElementRole::TreeItem
                );
        }
        if is_search_box(&e.caption) {
            return false;
        }
        chat || (browser
            && has(&[
                "mesaj", "message", "ileti", "yorum", "comment", "yanit", "reply", "sohbet", "chat",
            ]))
    };
    match action {
        Action::Click { .. } | Action::DoubleClick { .. } => match target {
            Some(t) if !t.caption.trim().is_empty() => send_button(t),
            _ => chat && drafted,
        },
        Action::PressKeys { keys } => {
            let enter = has_key(keys, &["enter", "return", "ret", "giriş"]);
            let ctrl = has_key(keys, &["ctrl", "control", "kontrol"]);
            let alt = has_key(keys, &["alt"]);
            if focused.is_some_and(send_button) && presses(keys) {
                return true;
            }
            (enter && ctrl && (mail || message_box()))
                || (mail && alt && has_key(keys, &["s", "g"]))
                || (enter && !ctrl && !has_key(keys, &["shift"]) && message_box())
        }
        // Satır sonu Enter tuşu olarak basılır.
        Action::TypeText { text, .. } => text.contains('\n') && message_box(),
        _ => false,
    }
}

/// Modelin hedefe verdiği ad (`Tıkla: "Gönder butonu"`) düğme sayılır. Öğe
/// listesi eskiyse ya da öğeyi hiç görmüyorsa onay buna göre sorulur.
/// Hedef yalnızca nokta ya da numarayla verildiyse `None`.
pub(crate) fn named_button(intent: &str, app: &str) -> Option<ScreenElement> {
    let name = intent.split_once(": ").map_or(intent, |(_, n)| n);
    let name = name.trim_matches(['"', ' ']);
    (!name.starts_with('#') && name.chars().any(char::is_alphabetic)).then(|| ScreenElement {
        id: String::new(),
        bbox: crate::types::BBox::new(0.0, 0.0, 0.0, 0.0),
        role: ElementRole::Button,
        caption: name.to_string(),
        confidence: 0.0,
        text: String::new(),
        is_password: false,
        automation_id: String::new(),
        class_name: String::new(),
        app: app.to_string(),
    })
}

/// Kullanıcının isteği bir şey göndermek ya da bitirmek mi ("… yaz ve gönder",
/// "mesaj at", "siparişi tamamla")?
pub(crate) fn asks_to_send(goal: &str) -> bool {
    crate::dive::fold(goal)
        .split(|c: char| !c.is_alphanumeric())
        .any(|w| {
            [
                "gönder",
                "yolla",
                "paylaş",
                "yayinla",
                "yanit",
                "cevap",
                "bildir",
                "kesinleş",
                "imzala",
                "teklif",
                "satin",
                "mesaj",
                "ilet",
                "mail",
                "posta",
                "tweet",
                "yorum",
                "başvur",
                "sipariş",
                "onayla",
                "tamamla",
                "rezervasyon",
                "randevu",
                "kaydol",
                "öde",
                "bağiş",
                "oyla",
            ]
            .iter()
            .any(|p| w.starts_with(p))
                || w == "oy"
        })
}

/// Tıklanan öğe ne olduğu belli bir denetim mi (adı olan düğme, bağlantı, kutu)?
pub(crate) fn is_known_control(e: &ScreenElement) -> bool {
    !e.caption.trim().is_empty()
        && !matches!(
            e.role,
            ElementRole::Document
                | ElementRole::Pane
                | ElementRole::Window
                | ElementRole::Dialog
                | ElementRole::Image
                | ElementRole::List
                | ElementRole::Unknown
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
        let written = match action {
            Action::File { op } => op.written_text(),
            _ => None,
        };
        if let Some(text) = written {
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
            if let Some(why) = changes_computer(el) {
                c.level = RiskLevel::High;
                c.requires_modal = true;
                c.reasons.push(why.into());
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

        // 2b) Silme her zaman, toplu dosya işlemi çok öğede onay ister.
        if let Action::File {
            op: FileOp::Delete { paths },
        } = action
        {
            c.level = RiskLevel::High;
            c.requires_modal = true;
            c.reasons.push(format!(
                "{} öğe Geri Dönüşüm Kutusu'na taşınacak; oradan geri alınabilir.",
                paths.len()
            ));
        }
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
        let typed = match action {
            Action::TypeText { text, .. } => Some(text.as_str()),
            _ => written,
        };
        if let Some(text) = typed {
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
    fn downloads_installs_and_wiping_records_ask() {
        let click = Action::Click {
            x: 1.0,
            y: 1.0,
            button: crate::types::MouseButton::Left,
            element_id: None,
        };
        let asks = |name: &str, app: &str| {
            RiskClassifier::default()
                .classify(&click, Some(&el(name, app, false)))
                .requires_modal
        };
        for name in [
            "İndir",
            "PDF olarak indir",
            "Download",
            "Kur",
            "Şimdi kur",
            "INSTALL",
            "Uygulamayı yükle",
            "Geçmişi temizle",
            "Tarama verilerini temizle",
            "Clear data",
        ] {
            assert!(asks(name, "msedge"), "{name}");
        }
        for name in [
            "İndirilenler",
            "Alarm kur",
            "Döviz kur",
            "Daha fazla yükle",
            "Dosya yükle",
            "Temizle",
            "Aramayı temizle",
            "Kurumsal",
        ] {
            assert!(!asks(name, "msedge"), "{name}");
        }
        assert!(!asks("Geçmişi temizle", "CalculatorApp"));
    }

    #[test]
    fn page_presses_ask_unless_known_harmless() {
        let press =
            |name: &str, app: &str, words: &str| page_press(&el(name, app, false), None, words);
        for name in [
            "Geri",
            "Kapat",
            "İptal",
            "Vazgeç",
            "Ara",
            "Menüyü aç",
            "Pencereyi kapat",
            "Oynat",
            "Yeni sekme",
            "Sepete dön",
            "×",
            "Close",
            "Videoyu duraklat",
        ] {
            assert_eq!(press(name, "msedge", ""), PagePress::Free, "{name}");
        }
        for name in [
            "Zımbırtıyı fırlat",
            "Fındık kır",
            "Hesabı kapat",
            "Siparişi iptal et",
            "Üyeliği yenile",
            "Kapat ve parlat",
            "Hemen ara",
            "Bildirimleri aç",
            "Dönüştür",
            "Glorp",
            "Sonraki",
        ] {
            assert_eq!(press(name, "msedge", ""), PagePress::Ask, "{name}");
            assert_eq!(press(name, "notepad", ""), PagePress::Free, "{name}");
        }
        // Adın cümlede geçmesi yetmez; düğme olarak söylenmiş olmalı.
        let named = "sayfadaki Fındık kır düğmesine bas";
        assert_eq!(press("Fındık kır", "msedge", named), PagePress::Named);
        let chance = "fındık kır yazısını oku";
        assert_eq!(press("Fındık kır", "msedge", chance), PagePress::Ask);
    }

    /// Gereksiz soru sayısı: 20 sıradan gezinme adı, aynı sitenin bağlantısı.
    #[test]
    fn ordinary_navigation_links_rarely_ask() {
        const NAMES: [&str; 20] = [
            "Ana sayfa",
            "Gündem",
            "Ekonomi",
            "Spor",
            "Son dakika",
            "Hava durumu",
            "İletişim",
            "Hakkımızda",
            "Kültür ve sanat",
            "Video galeri",
            "Köşe yazarları",
            "Sağlık",
            "Nöbetçi eczaneler",
            "Belediye meclisi toplandı",
            "Yarın yağmur bekleniyor",
            "Sıkça sorulan sorular",
            "Yemek tarifleri",
            "Arşiv",
            "Dünya",
            "Haberin devamı",
        ];
        let asks = |to: &str| {
            let link = PageLink {
                to: to.into(),
                page: "https://www.haber.example/".into(),
            };
            NAMES
                .iter()
                .filter(|n| {
                    let mut e = el(n, "msedge", false);
                    e.role = ElementRole::Hyperlink;
                    page_press(&e, Some(&link), "") != PagePress::Free
                })
                .count()
        };
        assert_eq!(asks("https://haber.example/a/b"), 0);
        assert_eq!(asks("https://spor.haber.example/"), 0);
        // Başka site, program dosyası, adres olmayan "adres" ve kılık değiştirmiş ad.
        for to in [
            "https://baska.example/",
            "https://haber.example/kur.exe",
            "javascript:void(0)",
            "",
            "https://haber.example@baska.example/",
            "https://haber.example.baska.example/",
        ] {
            assert_eq!(asks(to), 20, "{to}");
        }
    }

    #[test]
    fn finishing_buttons_ask_in_the_browser_only() {
        let click = Action::Click {
            x: 1.0,
            y: 1.0,
            button: crate::types::MouseButton::Left,
            element_id: None,
        };
        let asks =
            |name: &str, app: &str| sends(&click, Some(&el(name, app, false)), None, app, false);
        for name in [
            "Siparişi onayla",
            "ALIŞVERİŞİ TAMAMLA",
            "Rezervasyon yap",
            "Teklif ver",
            "Başvur",
            "Yorum Yap",
            "Place order",
            "Submit",
            "Randevuyu kesinleştir",
            "Cevapla",
        ] {
            assert!(asks(name, "msedge"), "{name}");
        }
        for name in [
            "Siparişlerim",
            "Başvurularım",
            "Alışverişe dön",
            "Yorumlar",
            "Devam et",
            "Tamam",
            "Ödeme yöntemleri hakkında",
        ] {
            assert!(!asks(name, "msedge"), "{name}");
        }
        assert!(!asks("Onayla", "calculatorapp"));
    }

    #[test]
    fn an_unknown_button_after_typing_may_finish_the_form() {
        let click = Action::Click {
            x: 1.0,
            y: 1.0,
            button: crate::types::MouseButton::Left,
            element_id: None,
        };
        let enter = Action::PressKeys {
            keys: vec!["enter".into()],
        };
        let mut field = el("Ad soyad", "msedge", false);
        field.role = ElementRole::Edit;
        assert!(may_finish(
            &click,
            &el("Kayıt ol", "msedge", false),
            "msedge",
            true,
            true
        ));
        for (name, asks) in [("Kesinleştir", true), ("Tümünü kabul et", false)] {
            let button = el(name, "msedge", false);
            assert_eq!(
                may_finish(&click, &button, "msedge", false, true),
                asks,
                "{name}"
            );
        }
        assert!(!may_finish(&enter, &field, "msedge", false, true));
        assert!(may_finish(&enter, &field, "msedge", true, true));
        assert!(!may_finish(&click, &field, "msedge", true, true));
        assert!(!may_finish(
            &click,
            &el("Vazgeç", "msedge", false),
            "msedge",
            true,
            true
        ));
        assert!(!may_finish(
            &click,
            &el("Kayıt ol", "notepad", false),
            "notepad",
            true,
            true
        ));
        field.caption = "Adres ve arama çubuğu".into();
        assert!(!may_finish(&enter, &field, "msedge", true, true));
        // İstekte "gönder" gibi bir söz yok, ama sayfaya yazı yazıldı.
        for (name, asks) in [("Tamamdır", true), ("Tümünü kabul et", false)] {
            let button = el(name, "msedge", false);
            assert_eq!(may_finish(&click, &button, "msedge", true, false), asks);
            assert!(!may_finish(&click, &button, "msedge", false, false));
        }
    }

    #[test]
    fn a_place_or_file_the_user_did_not_name_is_asked() {
        let copy = |to: &str| FileOp::Copy {
            from: vec!["Belgeler/a.txt".into()],
            to: to.into(),
        };
        let new = |path: &str| FileOp::NewFile {
            path: path.into(),
            text: String::new(),
        };
        let words = "Masaüstündeki faturaları fatura klasörüne kopyala, bir de yedekle, \
sonra alışveriş listesi hazırla";
        for op in [
            copy("C:/Users/a/Desktop"),
            copy("Belgeler/Faturalar"),
            copy("D:\\Yedekler\\"),
            copy("Yedekler/b.txt"),
            new("Belgeler/Alışveriş Listesi.txt"),
            FileOp::Read { path: "x".into() },
        ] {
            assert_eq!(unasked_target(&op, words), None, "{op:?}");
        }
        for op in [
            copy("Belgeler/Paylaşılan"),
            copy("Paylaşılan/b.txt"),
            new("Masaüstü/izin.txt"),
        ] {
            assert!(unasked_target(&op, words).is_some(), "{op:?}");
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

    #[test]
    fn sending_is_recognised_by_button_key_and_line_break() {
        let key = |k: &str| Action::PressKeys {
            keys: k.split('+').map(str::to_string).collect(),
        };
        let click = Action::Click {
            x: 0.0,
            y: 0.0,
            button: crate::types::MouseButton::Left,
            element_id: None,
        };
        let typed = |t: &str| Action::TypeText {
            text: t.into(),
            element_id: None,
        };
        let field = |caption: &str, app: &str| {
            let mut e = el(caption, app, false);
            e.role = ElementRole::Edit;
            e
        };
        for name in ["Gönder", "Send message", "E-postayı gönder", "Yayınla"] {
            assert!(
                sends(
                    &click,
                    Some(&el(name, "msedge", false)),
                    None,
                    "msedge",
                    false
                ),
                "{name}"
            );
        }
        assert!(sends(
            &click,
            Some(&el("Post", "msedge", false)),
            None,
            "msedge",
            false
        ));
        for name in [
            "Gönderilen öğeler",
            "Ekle",
            "Paylaşım ayarları",
            "Sent items",
        ] {
            assert!(
                !sends(
                    &click,
                    Some(&el(name, "msedge", false)),
                    None,
                    "msedge",
                    false
                ),
                "{name}"
            );
        }
        // Sağ tık menüsündeki "Gönder" (kısayol oluştur…) kimseye bir şey yollamaz.
        assert!(!sends(
            &click,
            Some(&el("Gönder", "explorer", false)),
            None,
            "explorer",
            false
        ));
        let chat = field("Bir mesaj yazın", "msedgewebview2");
        assert!(sends(
            &key("enter"),
            None,
            Some(&chat),
            "whatsapp.root",
            false
        ));
        assert!(sends(
            &typed("selam\n"),
            None,
            Some(&chat),
            "whatsapp.root",
            false
        ));
        assert!(!sends(
            &typed("selam"),
            None,
            Some(&chat),
            "whatsapp.root",
            false
        ));
        assert!(!sends(
            &key("shift+enter"),
            None,
            Some(&chat),
            "whatsapp.root",
            false
        ));
        let search = field("Aratın veya yeni sohbet başlatın", "msedgewebview2");
        assert!(!sends(
            &key("enter"),
            None,
            Some(&search),
            "whatsapp.root",
            false
        ));
        // Odak okunamıyorsa sohbet uygulamasında sorulur.
        assert!(sends(&key("enter"), None, None, "telegram", false));
        // Adsız düğme yalnızca bir taslak varken sorulur.
        assert!(sends(&click, None, None, "telegram", true));
        assert!(!sends(&click, None, None, "telegram", false));
        let body = field("İleti gövdesi", "olk");
        assert!(!sends(&key("enter"), None, Some(&body), "olk", false));
        assert!(sends(&key("ctrl+enter"), None, Some(&body), "olk", false));
        assert!(sends(
            &key("enter"),
            None,
            Some(&field("Yorum ekle", "chrome")),
            "chrome",
            false
        ));
        assert!(!sends(
            &key("enter"),
            None,
            Some(&field("Adres ve arama çubuğu", "msedge")),
            "msedge",
            false
        ));
        assert!(!sends(
            &key("enter"),
            None,
            Some(&field("Metin düzenleyici", "notepad")),
            "notepad",
            false
        ));
        assert!(sends(
            &key("space"),
            None,
            Some(&el("Gönder", "msedge", false)),
            "msedge",
            false
        ));
    }

    #[test]
    fn a_click_is_also_judged_by_the_name_the_model_gave() {
        let name = |intent| named_button(intent, "msedge").map(|e| e.caption);
        assert_eq!(
            name("Tıkla: \"Gönder butonu\"").as_deref(),
            Some("Gönder butonu")
        );
        assert_eq!(name("Tıkla: #120"), None);
        assert_eq!(name("Tıkla: (0.52, 0.31)"), None);
        assert!(asks_to_send("Edge'de iletiye Merhaba yaz ve GÖNDER"));
        assert!(asks_to_send("Aziz'e mesaj at"));
        assert!(!asks_to_send("Not Defteri'ne merhaba yaz ve kaydet"));
    }

    #[test]
    fn deleting_through_the_file_tool_always_asks() {
        let rc = RiskClassifier::default();
        let op = |op| Action::File { op };
        let c = rc.classify(
            &op(FileOp::Delete {
                paths: vec!["a.txt".into()],
            }),
            None,
        );
        assert!(c.requires_modal && c.level == RiskLevel::High);
        let append = |t: &str| {
            op(FileOp::Append {
                path: "a.txt".into(),
                text: t.into(),
            })
        };
        assert!(!rc.classify(&append("limon"), None).requires_modal);
        assert!(rc.classify(&append("şifre 1234"), None).requires_modal);
        assert!(deletes_for_good(&["shift".into(), "delete".into()]));
        assert!(!deletes_for_good(&["delete".into()]));
    }
}
