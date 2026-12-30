//! Hızlı komutlar: "Not Defteri'ni aç", "sesi kıs", "ekran görüntüsü al" gibi
//! tek adımlık, önceden tanımlı istekler modele sorulmadan doğrudan
//! uygulanır. Böylece NVIDIA yanıt vermese de çalışırlar, saniyenin altında
//! biterler ve jeton harcamazlar.
//!
//! Eşleşme bilerek tutucudur: görev metninin **tamamı** bir komuta
//! karşılık gelmelidir. "Not Defteri'ni aç ve merhaba yaz" gibi birden fazla
//! iş içeren ya da ekranı görmeyi gerektiren her istek modele gider.
//!
//! Üretilen eylemler normal yürütme yolundan geçer (izin, risk sınıflandırma,
//! denetim kaydı); uygulamalar yine `apps` izin listesinden açılır.
//!
//! # Yeni komut eklemek
//! Uygulama: `apps::APPS` listesine eklemek yeterlidir. Ayarlar sayfası:
//! [`SETTINGS_PAGES`]. Tuş komutu: [`KEY_COMMANDS`] tablosuna bir satır
//! (nesne adları, fiiller, tuşlar, tekrar sayısı, açıklama).

use crate::apps;
use crate::types::Action;

/// Uygulanacak tek adım.
#[derive(Debug, Clone, PartialEq)]
pub struct FastStep {
    /// Adım listesinde gösterilen kısa Türkçe niyet.
    pub intent: String,
    pub action: Action,
    /// Eylem kaç kez uygulanacak (ör. ses tuşu her basışta %2 değiştirir).
    pub repeat: u8,
    /// Bu adımdan önce ön plandaki uygulama bu olmalı (süreç adı, küçük
    /// harf, ör. `notepad`). Yazı başka pencereye gitmesin diye: uygulama
    /// öne gelmezse adım uygulanmaz.
    pub require_foreground: Option<&'static str>,
}

/// Eşleşen hızlı komut.
#[derive(Debug, Clone, PartialEq)]
pub struct FastCommand {
    /// Kararlı kimlik (denetim kaydı ve değerlendirme için), ör. `open:notepad`.
    pub id: String,
    pub steps: Vec<FastStep>,
    /// Başarıda gösterilecek özet.
    pub summary: String,
    /// Bitince ekranda (UI Automation metinlerinde) aranacak metinler; biri
    /// görülürse sonuç "doğrulandı" sayılır. Boşsa ekran okunmaz.
    pub verify_any: Vec<String>,
}

/// "Aç" fiilinin kabul edilen biçimleri.
const OPEN_VERBS: &[&str] = &[
    "aç",
    "açın",
    "açınız",
    "açar",
    "açabilir",
    "açsana",
    "açıver",
    "başlat",
    "çalıştır",
    "ac",
];

/// Tuşla yapılan komutlar: (kimlik, nesneler, fiiller, tuşlar, tekrar, niyet, özet).
type KeyCommand = (
    &'static str,
    &'static [&'static str],
    &'static [&'static str],
    &'static [&'static str],
    u8,
    &'static str,
    &'static str,
);

pub const KEY_COMMANDS: &[KeyCommand] = &[
    (
        "volume:up",
        &["ses", "sesi biraz"],
        &[
            "aç",
            "açar",
            "açabilir",
            "artır",
            "arttır",
            "artırır",
            "yükselt",
            "yükseltir",
        ],
        &["volumeup"],
        5,
        "Sesi artır",
        "Ses yükseltildi.",
    ),
    (
        "volume:down",
        &["ses", "sesi biraz"],
        &["kıs", "kısar", "kısabilir", "azalt", "azaltır", "düşür"],
        &["volumedown"],
        5,
        "Sesi azalt",
        "Ses kısıldı.",
    ),
    (
        "volume:mute",
        &["ses", "sessize"],
        &["kapat", "kapatır", "kapatabilir", "sustur", "al"],
        &["volumemute"],
        1,
        "Sesi kapat / aç",
        "Ses kapatıldı (tekrar söylerseniz açılır).",
    ),
    (
        "screenshot",
        &["ekran görüntüsü", "ekran resmi"],
        &["al", "alır", "alabilir", "çek", "çeker"],
        &["win", "printscreen"],
        1,
        "Ekran görüntüsü al",
        "Ekran görüntüsü alındı (Resimler > Ekran Görüntüleri klasörüne kaydedildi).",
    ),
    (
        "desktop",
        &["masaüstü"],
        &["göster", "gösterir", "gösterebilir", "aç"],
        &["win", "d"],
        1,
        "Masaüstünü göster",
        "Masaüstü gösterildi.",
    ),
    (
        "taskmgr",
        &["görev yöneticisi"],
        OPEN_VERBS,
        &["ctrl", "shift", "esc"],
        1,
        "Görev Yöneticisi'ni aç",
        "Görev Yöneticisi açıldı.",
    ),
    (
        "lock",
        &["ekran", "bilgisayar"],
        &["kilitle", "kilitler", "kilitleyebilir"],
        &["win", "l"],
        1,
        "Ekranı kilitle",
        "Ekran kilitlendi.",
    ),
    (
        "snip",
        &["ekran alıntısı", "ekranın bir bölümünün görüntüsü"],
        &["al", "alır", "alabilir"],
        &["win", "shift", "s"],
        1,
        "Ekran alıntısı aracını aç",
        "Ekran alıntısı aracı açıldı: almak istediğiniz bölgeyi fareyle seçin.",
    ),
    (
        "notifications",
        &["bildirimler", "bildirim merkezi"],
        &["göster", "gösterir"],
        &["win", "n"],
        1,
        "Bildirimleri göster",
        "Bildirimler gösterildi.",
    ),
    (
        "clipboard",
        &["pano geçmişi", "pano"],
        &["göster", "gösterir", "aç"],
        &["win", "v"],
        1,
        "Pano geçmişini göster",
        "Pano geçmişi gösterildi.",
    ),
    (
        "minimize_all",
        &["tüm pencereler", "bütün pencereler"],
        &["küçült", "küçültür", "kapat"],
        &["win", "m"],
        1,
        "Tüm pencereleri simge durumuna küçült",
        "Tüm pencereler simge durumuna küçültüldü (kapatılmadı).",
    ),
    (
        "task_view",
        &["açık pencereler", "açık uygulamalar"],
        &["göster", "gösterir"],
        &["win", "tab"],
        1,
        "Açık pencereleri göster",
        "Açık pencereler gösterildi.",
    ),
    (
        "zoom:in",
        &["ekran", "ekranı biraz", "yazılar", "yazı"],
        &["büyüt", "büyütür", "büyütebilir", "yakınlaştır", "yakınlaştırır"],
        &["win", "="],
        1,
        "Ekranı büyüt (Büyüteç)",
        "Büyüteç ile ekran büyütüldü. Daha çok büyütmek için tekrar söyleyin; kapatmak için \"büyüteci kapat\" deyin.",
    ),
    (
        "zoom:out",
        &["ekran", "ekranı biraz", "yazılar", "yazı"],
        &["küçült", "küçültür", "küçültebilir", "uzaklaştır", "uzaklaştırır"],
        &["win", "-"],
        1,
        "Ekranı küçült (Büyüteç)",
        "Büyüteç uzaklaştırıldı.",
    ),
    (
        "zoom:off",
        &["büyüteç", "büyüteci"],
        &["kapat", "kapatır", "kapatabilir"],
        &["win", "esc"],
        1,
        "Büyüteci kapat",
        "Büyüteç kapatıldı.",
    ),
    (
        "emoji",
        &["emoji paneli", "emojiler", "emoji"],
        &["göster", "gösterir", "aç"],
        &["win", "."],
        1,
        "Emoji panelini aç",
        "Emoji paneli açıldı: istediğiniz emojiye tıklayın.",
    ),
    (
        "media:next",
        &["sonraki şarkı", "sonraki parça", "sonraki video"],
        &["geç", "geçer", "aç", "çal"],
        &["nexttrack"],
        1,
        "Sonraki parçaya geç",
        "Sonraki parçaya geçildi.",
    ),
    (
        "media:prev",
        &["önceki şarkı", "önceki parça", "önceki video"],
        &["geç", "geçer", "dön", "aç", "çal"],
        &["prevtrack"],
        1,
        "Önceki parçaya dön",
        "Önceki parçaya dönüldü.",
    ),
    (
        "media:playpause",
        // "müzik" → "müziği" (k/ğ yumuşaması) ayrıca yazılır.
        &["müzik", "müziği", "şarkı", "video"],
        &["durdur", "duraklat", "oynat", "devam ettir"],
        &["playpause"],
        1,
        "Oynat / duraklat",
        "Oynatma durumu değiştirildi.",
    ),
];

/// Ayarlar sayfaları: (Türkçe ad, `ms-settings:` sayfası).
///
/// Açılıp kapanabilen özelliklerde ("gece ışığını aç", "bluetooth'u aç")
/// kullanıcı özelliği açmak istiyor olabilir; ayar sayfasını açmak bunu
/// yapmaz. Bu yüzden onlar yalnızca "… ayarları" biçiminde eşleşir, diğer
/// biçimler modele gider.
pub const SETTINGS_PAGES: &[(&str, &str)] = &[
    ("ekran ayarları", "display"),
    ("parlaklık ayarları", "display"),
    ("uygulama ayarları", "appsfeatures"),
    ("uygulamalar ve özellikler", "appsfeatures"),
    ("depolama ayarları", "storagesense"),
    ("klavye ayarları", "typing"),
    ("varsayılan uygulamalar", "defaultapps"),
    ("bilgisayar bilgileri", "about"),
    ("sistem bilgileri", "about"),
    ("kamera ayarları", "privacy-webcam"),
    ("mikrofon ayarları", "privacy-microphone"),
    ("odak ayarları", "focus"),
    ("hesap ayarları", "yourinfo"),
    ("görüntü ayarları", "display"),
    ("ses ayarları", "sound"),
    ("bluetooth ayarları", "bluetooth"),
    ("wi-fi ayarları", "network-wifi"),
    ("wifi ayarları", "network-wifi"),
    ("ağ ayarları", "network"),
    ("internet ayarları", "network"),
    ("gece ışığı ayarları", "nightlight"),
    ("windows update", "windowsupdate"),
    ("güncelleme ayarları", "windowsupdate"),
    ("bildirim ayarları", "notifications"),
    ("arka plan ayarları", "personalization-background"),
    ("duvar kağıdı ayarları", "personalization-background"),
    ("fare ayarları", "mousetouchpad"),
    ("güç ayarları", "powersleep"),
    ("pil ayarları", "batterysaver"),
    ("dil ayarları", "regionlanguage"),
    ("tarih ve saat ayarları", "dateandtime"),
    ("yazıcı ayarları", "printers"),
    ("yazıcılar", "printers"),
    ("erişilebilirlik ayarları", "easeofaccess"),
    ("metin boyutu ayarları", "easeofaccess-display"),
    ("konum ayarları", "privacy-location"),
    ("gizlilik ayarları", "privacy"),
    ("kilit ekranı ayarları", "lockscreen"),
    ("tema ayarları", "themes"),
    ("renk ayarları", "colors"),
    ("başlangıç uygulamaları", "startupapps"),
    ("uçak modu ayarları", "network-airplanemode"),
    ("vpn ayarları", "network-vpn"),
    ("mobil etkin nokta ayarları", "network-mobilehotspot"),
    ("hotspot ayarları", "network-mobilehotspot"),
    ("oyun modu ayarları", "gaming-gamemode"),
    ("büyüteç ayarları", "easeofaccess-magnifier"),
    ("ekran okuyucu ayarları", "easeofaccess-narrator"),
    ("anlatıcı ayarları", "easeofaccess-narrator"),
    ("imleç ayarları", "easeofaccess-cursor"),
    ("fare imleci ayarları", "easeofaccess-mousepointer"),
    ("altyazı ayarları", "easeofaccess-closedcaptioning"),
    ("ekran klavyesi ayarları", "easeofaccess-keyboard"),
    ("depolama", "storagesense"),
    ("kurtarma ayarları", "recovery"),
    ("windows güvenliği", "windowsdefender"),
    ("e-posta hesapları", "emailandaccounts"),
    ("oturum açma seçenekleri", "signinoptions"),
    ("telefon bağlantısı ayarları", "mobile-devices"),
    ("pano ayarları", "clipboard"),
    ("çoklu görev ayarları", "multitasking"),
];

/// Anlama katkısı olmayan nezaket/dolgu sözcükleri.
const FILLER: &[&str] = &[
    "lütfen", "lutfen", "hemen", "şimdi", "simdi", "bana", "benim", "için", "rica", "ederim", "bi",
    "bir", "şu", "şunu",
];

/// Soru ekleri ("açar mısın").
const QUESTION: &[&str] = &[
    "mısın",
    "misin",
    "musun",
    "müsün",
    "mısınız",
    "misiniz",
    "musunuz",
    "müsünüz",
    "mi",
    "mı",
];

/// Belirtme hâli ekleri ("not defterini", "sesi", "paint'i").
const SUFFIXES: &[&str] = &[
    "", "ı", "i", "u", "ü", "yı", "yi", "yu", "yü", "nı", "ni", "nu", "nü", "a", "e", "ya", "ye",
];

/// Türkçe küçük harfe çevirir (I → ı, İ → i), noktalama ve fazla boşluğu atar.
pub fn normalize(text: &str) -> String {
    let lowered: String = text
        .chars()
        .map(|c| match c {
            'I' => 'ı',
            'İ' => 'i',
            '’' | '`' | '´' => '\'',
            c => c,
        })
        .collect::<String>()
        .to_lowercase()
        .chars()
        .filter(|c| *c != '\u{307}')
        .map(|c| {
            if c.is_alphanumeric() || c == '\'' || c == '-' {
                c
            } else {
                ' '
            }
        })
        .collect();
    lowered.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// Nesne, verilen ada belirtme ekiyle (veya eksiz) eşit mi?
fn object_is(object: &str, name: &str) -> bool {
    let Some(rest) = object.strip_prefix(name) else {
        return false;
    };
    let rest = rest.strip_prefix('\'').unwrap_or(rest);
    SUFFIXES.contains(&rest)
}

/// Nesneden eki atıp izin listesinde uygulama arar.
fn resolve_app(object: &str) -> Option<apps::AppTarget> {
    if object.contains(':') {
        return None;
    }
    if let Some((base, rest)) = object.split_once('\'') {
        return SUFFIXES
            .contains(&rest)
            .then(|| apps::resolve(base))
            .flatten();
    }
    SUFFIXES
        .iter()
        .filter(|s| !s.is_empty())
        .filter_map(|s| object.strip_suffix(s))
        .chain(std::iter::once(object))
        .find_map(apps::resolve)
}

/// Görev metnini (nesne, fiil) olarak ayırır: son sözcük fiildir.
fn split(goal: &str) -> Option<(String, String)> {
    let norm = normalize(goal);
    let mut words: Vec<&str> = norm.split(' ').filter(|w| !FILLER.contains(w)).collect();
    while words.last().is_some_and(|w| QUESTION.contains(w)) {
        words.pop();
    }
    // "devam ettir" iki sözcüklü fiil.
    let (verb, object) = if words.len() >= 3 && words[words.len() - 2..] == ["devam", "ettir"] {
        ("devam ettir".to_string(), &words[..words.len() - 2])
    } else {
        let (verb, object) = words.split_last()?;
        ((*verb).to_string(), object)
    };
    if object.is_empty() || object.len() > 5 {
        return None;
    }
    Some((object.join(" "), verb))
}

/// Görev bir hızlı komutsa onu döndürür; değilse `None` (görev modele gider).
pub fn match_goal(goal: &str) -> Option<FastCommand> {
    match_goal_at(goal, chrono::Local::now().naive_local())
}

/// [`match_goal`], verilen yerel saatle (testler için).
pub fn match_goal_at(goal: &str, now: chrono::NaiveDateTime) -> Option<FastCommand> {
    if let Some(cmd) = match_info(goal, now) {
        return Some(cmd);
    }
    if let Some(cmd) = match_notepad_typing(goal).or_else(|| match_calculation(goal)) {
        return Some(cmd);
    }
    // Uzun metinler (ör. birden fazla cümle) hiçbir zaman hızlı komut değildir.
    if goal.chars().count() > 60 || goal.contains(['\n', ',']) {
        return None;
    }
    if let Some(url) = crate::sites::search_url(goal) {
        return Some(url_command("search", url, goal));
    }
    let (object, verb) = split(goal)?;
    let verb = verb.as_str();
    if let Some(cmd) = match_site(&object, verb, goal) {
        return Some(cmd);
    }

    for (id, objects, verbs, keys, repeat, intent, summary) in KEY_COMMANDS {
        if verbs.contains(&verb) && objects.iter().any(|o| object_is(&object, o)) {
            return Some(FastCommand {
                id: (*id).to_string(),
                steps: vec![FastStep {
                    intent: (*intent).to_string(),
                    action: Action::PressKeys {
                        keys: keys.iter().map(|k| (*k).to_string()).collect(),
                    },
                    repeat: *repeat,
                    require_foreground: None,
                }],
                summary: (*summary).to_string(),
                verify_any: Vec::new(),
            });
        }
    }

    if !OPEN_VERBS.contains(&verb) {
        return None;
    }

    // Ayarlar sayfası: en uzun ad önce ("wi-fi ayarları" > "wi-fi").
    let mut pages: Vec<&(&str, &str)> = SETTINGS_PAGES.iter().collect();
    pages.sort_by_key(|(name, _)| std::cmp::Reverse(name.len()));
    if let Some((_, page)) = pages.iter().find(|(name, _)| object_is(&object, name)) {
        let target = apps::resolve(&format!("settings:{page}"))?;
        return Some(open_command(target));
    }

    resolve_app(&object).map(open_command)
}

// -- saat ve tarih soruları ---------------------------------------------------

const TIME_QUESTIONS: &[&str] = &[
    "saat kaç",
    "saat kac",
    "saat kaç oldu",
    "saat kaçı gösteriyor",
    "saat ne",
];

const DATE_QUESTIONS: &[&str] = &[
    "bugün günlerden ne",
    "bugün hangi gün",
    "bugün ne günü",
    "bugün ayın kaçı",
    "bugünün tarihi ne",
    "bugünün tarihi",
    "tarih ne",
    "bugün tarih ne",
    "hangi gündeyiz",
    "bugün ne",
];

const DAYS_TR: [&str; 7] = [
    "Pazartesi",
    "Salı",
    "Çarşamba",
    "Perşembe",
    "Cuma",
    "Cumartesi",
    "Pazar",
];

const MONTHS_TR: [&str; 12] = [
    "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim",
    "Kasım", "Aralık",
];

/// "Saat kaç?", "bugün günlerden ne?" gibi sorular bilgisayarın saatinden
/// yanıtlanır: ekranda hiçbir şey yapılmaz, modele sorulmaz.
fn match_info(goal: &str, now: chrono::NaiveDateTime) -> Option<FastCommand> {
    use chrono::{Datelike, Timelike};
    let norm = normalize(goal);
    let words: Vec<&str> = norm
        .split(' ')
        .filter(|w| {
            !FILLER.contains(w)
                && ![
                    "acaba", "söyle", "söyler", "misin", "mısın", "şu", "an", "şimdi",
                ]
                .contains(w)
        })
        .collect();
    let q = words.join(" ");
    let time = TIME_QUESTIONS.contains(&q.as_str());
    let date = DATE_QUESTIONS.contains(&q.as_str());
    if !time && !date {
        return None;
    }
    let date_text = format!(
        "{} {} {}, {}",
        now.day(),
        MONTHS_TR[now.month0() as usize],
        now.year(),
        DAYS_TR[now.weekday().num_days_from_monday() as usize]
    );
    let (id, summary) = if time {
        (
            "info:time",
            format!(
                "Saat {:02}:{:02}. Bugün {date_text}.",
                now.hour(),
                now.minute()
            ),
        )
    } else {
        ("info:date", format!("Bugün {date_text}."))
    };
    Some(FastCommand {
        id: id.to_string(),
        steps: Vec::new(),
        summary,
        verify_any: Vec::new(),
    })
}

// -- metin yazma ve hesaplama ------------------------------------------------

/// Karakter sayısını koruyarak Türkçe küçük harfe çevirir (dilimleme için).
fn lower_1to1(text: &str) -> Vec<char> {
    text.chars()
        .map(|c| match c {
            'I' => 'ı',
            'İ' => 'i',
            '’' | '‘' | '`' | '´' => '\'',
            c => c.to_lowercase().next().unwrap_or(c),
        })
        .collect()
}

fn starts_with(hay: &[char], needle: &str) -> bool {
    let n: Vec<char> = needle.chars().collect();
    hay.len() >= n.len() && hay[..n.len()] == n[..]
}

fn ends_with(hay: &[char], needle: &str) -> bool {
    let n: Vec<char> = needle.chars().collect();
    hay.len() >= n.len() && hay[hay.len() - n.len()..] == n[..]
}

/// Baştaki "lütfen", sondaki nokta/ünlem/soru ve "lütfen" atılır; (başlangıç,
/// bitiş) karakter aralığı döner.
fn trim_politeness(lower: &[char]) -> (usize, usize) {
    let mut start = 0;
    let mut end = lower.len();
    let ws = |c: char| c.is_whitespace();
    while start < end && ws(lower[start]) {
        start += 1;
    }
    for p in ["lütfen ", "lutfen "] {
        if starts_with(&lower[start..end], p) {
            start += p.chars().count();
        }
    }
    loop {
        while end > start && (ws(lower[end - 1]) || matches!(lower[end - 1], '.' | '!' | '?')) {
            end -= 1;
        }
        let mut changed = false;
        for p in [" lütfen", " lutfen"] {
            if ends_with(&lower[start..end], p) {
                end -= p.chars().count();
                changed = true;
            }
        }
        if !changed {
            break;
        }
    }
    (start, end)
}

/// Tırnak içindeyse tırnakları atar; sondaki "diye"yi de.
fn unquote(text: &str) -> String {
    let mut t = text.trim();
    if let Some(rest) = t.strip_suffix(" diye") {
        t = rest.trim_end();
    }
    for (open, close) in [('"', '"'), ('“', '”'), ('\'', '\''), ('‘', '’'), ('«', '»')] {
        if t.chars().count() >= 2 && t.starts_with(open) && t.ends_with(close) {
            let inner: String = t.chars().skip(1).take(t.chars().count() - 2).collect();
            return inner;
        }
    }
    t.to_string()
}

/// `"Merhaba" cümlesini` → `"Merhaba"`: tırnaklı metnin ardındaki tür adı
/// metnin parçası değildir.
fn drop_text_noun(raw: &str) -> String {
    let t = raw.trim();
    if let Some(end) = t.rfind(['"', '”', '“', '\'', '’', '»']) {
        let close = t[end..].chars().next().map_or(1, char::len_utf8);
        let (quoted, noun) = t.split_at(end + close);
        let noun: String = lower_1to1(noun.trim()).into_iter().collect();
        if [
            "cümlesini",
            "metnini",
            "kelimesini",
            "sözcüğünü",
            "ifadesini",
            "yazısını",
            "notunu",
            "mesajını",
            "başlığını",
        ]
        .contains(&noun.as_str())
            && unquote(quoted) != quoted
        {
            return quoted.to_string();
        }
    }
    t.to_string()
}

/// Neyin yapılacağı hiç söylenmemiş istek mi ("şunu düzelt", "bunları
/// hallet")? Model böyle isteklerde bazen tahminle işe girişiyor; bu yüzden
/// ona sorulmadan kullanıcıya soru döner. Tek bir somut sözcük yeter:
/// "şu dosyayı sil" ya da "düğmeyi düzelt" modele gider.
pub fn unclear_request(goal: &str) -> Option<&'static str> {
    const FILLER: &[&str] = &[
        "şu", "şunu", "şunun", "şunlari", "şuni", "bu", "bunu", "bunun", "bunlari", "o", "onu",
        "onlari", "şurayi", "burayi", "orayi", "şey", "şeyi", "şeyleri", "bi", "bir", "zahmet",
        "işte", "lütfen", "hadi", "haydi", "ya", "artik", "hemen", "şimdi", "bana", "benim",
        "için", "da", "de", "misin", "misiniz", "musun", "musunuz", "tamam",
    ];
    const VERBS: &[&str] = &[
        "düzelt",
        "hallet",
        "halled",
        "yap",
        "çöz",
        "tamamla",
        "bitir",
        "değiştir",
        "ayarla",
        "sil",
        "kaldir",
        "taşi",
    ];
    // Fiilin yalnızca istek ekleri: "yapay", "silgi", "yapraklar" fiil değildir.
    const ENDINGS: &[&str] = &[
        "", "in", "iniz", "iver", "er", "ir", "ar", "ersene", "sene", "sana", "iversene", "ebilir",
        "abilir", "iverir", "iversen",
    ];
    let folded = crate::dive::fold(goal);
    let mut verb = false;
    for w in folded
        .split(|c: char| !c.is_alphanumeric())
        .filter(|w| !w.is_empty())
    {
        if FILLER.contains(&w) {
            continue;
        }
        if !VERBS
            .iter()
            .any(|v| w.strip_prefix(v).is_some_and(|end| ENDINGS.contains(&end)))
        {
            return None;
        }
        verb = true;
    }
    verb.then_some(
        "Neyi kastettiğinizi anlayamadım. Hangi dosya, uygulama ya da metin için ne yapmamı \
istediğinizi yazar mısınız?",
    )
}

/// Tırnaksız "yaz" isteği yazılacak metni değil, üretilecek metni mi
/// anlatıyor? ("alt alta üç meyve adı", "1'den 10'a kadar sayıları"). Emin
/// olunmayan her istek modele gider; harfi harfine yazılmaz.
fn describes_text(folded: &str) -> bool {
    const WORDS: &[&str] = &[
        "kadar",
        "tane",
        "adet",
        "hakkında",
        "ilgili",
        "alt",
        "altına",
        "liste",
        "listesi",
        "listesini",
        "şiir",
        "şiiri",
        "şiirini",
        "mektup",
        "mektubu",
        "dilekçe",
        "dilekçesi",
        "tarif",
        "tarifi",
        "tarifini",
        "hikaye",
        "hikâye",
        "hikayesi",
        "özet",
        "özeti",
        "özetini",
        "makale",
        "kompozisyon",
        "paragraf",
        "satır",
        "satıra",
        "satırda",
        "sırayla",
        "olarak",
        "tarihini",
        "saatini",
        "adını",
        "adlarını",
        "isimlerini",
        "ismini",
        "sayıları",
        "harfleri",
        "günlerini",
        "aylarını",
        "her",
        "şunu",
        "şunları",
        "bunu",
        "bir",
        "iki",
        "üç",
        "dört",
        "beş",
        "altı",
        "yedi",
        "sekiz",
        "dokuz",
        "on",
        "kere",
        "kez",
        "defa",
        "harfle",
        "harflerle",
    ];
    let words: Vec<&str> = folded
        .split(|c: char| c.is_whitespace() || matches!(c, ',' | ':' | ';' | '.'))
        .filter(|w| !w.is_empty())
        .collect();
    words.len() > 6
        || words.iter().any(|w| {
            WORDS.contains(w)
                || (w.chars().count() > 5
                    && ["arak", "erek", "daki", "deki", "taki", "teki", "ünkü"]
                        .iter()
                        .any(|e| w.ends_with(e)))
        })
        // "saati yaz", "İstiklal Marşı'nı yaz": belirtili nesne, üretilecek metin.
        || words
            .last()
            .is_some_and(|w| w.chars().count() >= 4 && w.ends_with(['ı', 'i', 'u', 'ü']))
}

/// "Not Defteri'ne "Merhaba" yaz", "Not Defteri'ni aç ve merhaba yaz" …
fn match_notepad_typing(goal: &str) -> Option<FastCommand> {
    let original: Vec<char> = goal.chars().collect();
    let lower = lower_1to1(goal);
    let (start, mut end) = trim_politeness(&lower);
    let mut found_tail = false;
    for tail in [
        " yazar mısın",
        " yazabilir misin",
        " yazar mısınız",
        " yazabilir misiniz",
        " yazsana",
        " yazın",
        " yaz",
    ] {
        if ends_with(&lower[start..end], tail) {
            end -= tail.chars().count();
            found_tail = true;
            break;
        }
    }
    if !found_tail {
        return None;
    }
    let body = &lower[start..end];
    let mut prefixes: Vec<String> = Vec::new();
    for name in ["not defteri", "notepad"] {
        let (dat, acc): (&[&str], &[&str]) = if name == "notepad" {
            (&["'e", "e"], &["'i", "i"])
        } else {
            (&["'ne", "ne"], &["'ni", "ni"])
        };
        for d in dat {
            prefixes.push(format!("{name}{d} "));
        }
        for a in acc {
            for conn in [" aç ve ", " açıp ", " aç, ", " aç ve sonra ", " açın ve "] {
                prefixes.push(format!("{name}{a}{conn}"));
            }
        }
    }
    // En uzun önek önce ("… aç ve sonra" > "… aç ve").
    prefixes.sort_by_key(|p| std::cmp::Reverse(p.chars().count()));
    let prefix = prefixes.iter().find(|p| starts_with(body, p))?;
    let text_start = start + prefix.chars().count();
    let raw: String = original[text_start..end].iter().collect();
    let raw = drop_text_noun(&raw);
    let text = unquote(&raw);
    // Tırnaksız metinde başka bir iş de isteniyor olabilir ("selam yaz ve
    // kaydet"): o zaman modele bırakılır. Tırnak içindeki metin olduğu gibi yazılır.
    if text == raw.trim() {
        let l: String = lower_1to1(&text).into_iter().collect();
        let l = format!(" {l} ");
        if [" ve ", " sonra ", " yaz ", " kaydet", " sil ", " kapat"]
            .iter()
            .any(|w| l.contains(w))
            || describes_text(&l)
            // "içine yarın doktor var yaz": yer sözcüğü metnin parçası değil.
            || [" içine ", " üzerine ", " üstüne ", " altına ", " oraya "]
                .iter()
                .any(|w| l.starts_with(w))
            // Metnin yalnızca bir kısmı tırnaklı: `üç kere "merhaba"`.
            || text.contains(['"', '“', '”', '«'])
        {
            return None;
        }
    }
    // `"süt" ve "ekmek"`: birden çok tırnaklı metin; ne istendiği belirsiz.
    if text != raw.trim()
        && (text.contains(['"', '“', '”']) || (text.contains("' ") && text.contains(" '")))
    {
        return None;
    }
    let n = text.chars().count();
    if text.trim().is_empty() || n > 500 {
        return None;
    }
    let preview: String = text.chars().take(60).collect();
    let preview = if n > 60 {
        format!("{preview}…")
    } else {
        preview
    };
    Some(FastCommand {
        id: "type:notepad".into(),
        steps: vec![
            FastStep {
                intent: "Not Defteri uygulamasını aç".into(),
                action: Action::OpenApp {
                    app: "notepad".into(),
                },
                repeat: 1,
                require_foreground: None,
            },
            FastStep {
                intent: format!("“{preview}” yaz"),
                action: Action::TypeText {
                    text,
                    element_id: None,
                },
                repeat: 1,
                require_foreground: Some("notepad"),
            },
        ],
        summary: format!("Not Defteri'ne yazıldı: “{preview}”"),
        verify_any: Vec::new(),
    })
}

/// "Hesap Makinesi'nde 128 * 46 hesapla", "hesap makinesini açıp 125 çarpı 48 hesapla",
/// "hesap makinesiyle 15'in yüzde 20'si kaç": tam sayılarla dört işlem ve yüzde.
/// Düğmelere tek tek tıklanmaz: işlem klavyeden tek seferde yazılır ve sonuç ekranda denetlenir.
fn match_calculation(goal: &str) -> Option<FastCommand> {
    let lower = lower_1to1(goal);
    let (start, end) = trim_politeness(&lower);
    let body: String = lower[start..end].iter().collect();
    let body = body
        .trim()
        .trim_end_matches(['.', '!', '?'])
        .trim()
        .to_string();
    let expr = calculation_body(&body)?;
    let (typed, display, value) = if let Some(root) = square_root(&expr) {
        root
    } else {
        let (typed, display) = if let Some(p) = percent_expression(&expr) {
            p
        } else {
            let expr = phrase_expression(&expr).unwrap_or(expr);
            normalize_expression(&words_to_operators(&expr))?
        };
        // Hesap Makinesi işlem önceliği ve parantez bilmez; sonucu değişecek
        // işlem adım adım yapılsın diye modele gider.
        let value = eval_expression(&typed).filter(|v| keyed_result(&typed) == Some(*v))?;
        (typed, display, value)
    };
    let shown = format_tr(value);
    Some(FastCommand {
        id: "calc".into(),
        steps: vec![
            FastStep {
                intent: "Hesap Makinesi uygulamasını aç".into(),
                action: Action::OpenApp {
                    app: "calculator".into(),
                },
                repeat: 1,
                require_foreground: None,
            },
            FastStep {
                intent: "Önceki hesabı temizle".into(),
                action: Action::PressKeys {
                    keys: vec!["esc".into()],
                },
                repeat: 1,
                require_foreground: Some("calculatorapp"),
            },
            FastStep {
                intent: format!("{display} işlemini klavyeden tek seferde yaz"),
                action: Action::TypeText {
                    text: format!("{typed}="),
                    element_id: None,
                },
                repeat: 1,
                require_foreground: Some("calculatorapp"),
            },
        ],
        summary: format!("{display} = {shown}"),
        verify_any: if shown == value.to_string() {
            vec![shown]
        } else {
            vec![shown, value.to_string()]
        },
    })
}

/// Cümleden Hesap Makinesi'ne yazılacak kısmı ayırır; Hesap Makinesi anılmıyorsa `None`.
fn calculation_body(body: &str) -> Option<String> {
    const NAMES: [&str; 14] = [
        "hesap makinesini açıp ",
        "hesap makinesi'ni açıp ",
        "hesap makinesini aç ve ",
        "hesap makinesi'ni aç ve ",
        "hesap makinesini aç, ",
        "hesap makinesi'ni aç, ",
        "hesap makinesini aç ",
        "hesap makinesi'ni aç ",
        "hesap makinesinde ",
        "hesap makinesi'nde ",
        "hesap makinesiyle ",
        "hesap makinesi ile ",
        "hesap makinesine ",
        "hesap makinesi'ne ",
    ];
    const VERBS: [&str; 21] = [
        // Bu dördü cümlede kalır; hangi işlem olduğunu `phrase_expression` okur.
        " böl",
        " çarp",
        " topla",
        " çıkar",
        " bul",
        " hesaplar mısın",
        " hesaplayabilir misin",
        " hesaplasana",
        " hesapla",
        " işlemini yap",
        " kaç eder",
        " kaç yapar",
        " ne eder",
        " ne yapar",
        " eder",
        " yapar",
        " kaç",
        " nedir",
        " yazar mısın",
        " yaz",
        " yap",
    ];
    let mut rest: Option<String> = None;
    for name in NAMES {
        if let Some(r) = body.strip_prefix(name) {
            rest = Some(r.to_string());
            break;
        }
        // "128 * 46 işlemini hesap makinesinde hesapla"
        let trimmed = name.trim_end().trim_end_matches(',');
        if let Some(pos) = body.find(&format!(" {trimmed} ")) {
            let (left, right) = body.split_at(pos);
            let right = right[trimmed.len() + 1..].trim();
            if VERBS.iter().any(|v| v.trim() == right) {
                rest = Some(format!("{left} {right}"));
                break;
            }
        }
        if let Some(left) = body.strip_suffix(&format!(" {trimmed}")) {
            rest = Some(left.to_string());
            break;
        }
    }
    let mut rest = rest?.trim().to_string();
    // Sondaki fiil(ler): "kaç eder", "hesapla"…
    loop {
        let before = rest.clone();
        for v in &VERBS[4..] {
            if let Some(r) = rest.strip_suffix(v) {
                rest = r.trim().to_string();
            }
        }
        if rest == before {
            break;
        }
    }
    for tail in [
        " işlemini",
        " işlemi",
        "'ı",
        "'i",
        "'u",
        "'ü",
        "'yı",
        "'yi",
        "'yu",
        "'yü",
        " sonucunu",
        " sonucu",
    ] {
        if let Some(r) = rest.strip_suffix(tail) {
            rest = r.trim().to_string();
        }
    }
    (!rest.is_empty()).then_some(rest)
}

/// Türkçe kurulan işlem cümlesini simgeli ifadeye çevirir: "144'ü 12'ye böl"
/// → "144 / 12", "75'ten 30'u çıkar", "25 ile 4'ü çarp", "9'un karesi",
/// "2'nin 5. kuvveti", "40'a 2 ekle".
fn phrase_expression(expr: &str) -> Option<String> {
    use regex::Regex;
    use std::sync::OnceLock;
    static RE: OnceLock<Vec<(Regex, &str)>> = OnceLock::new();
    // Ekler: -i, -e, -den, -in. Kesme işareti yazılmamış da olabilir.
    let rules = RE.get_or_init(|| {
        let acc = r"['’]?y?[ıiuü]";
        let dat = r"['’]?y?[ae]";
        let abl = r"['’]?[dt][ae]n";
        let gen = r"['’]?n?[ıiuü]n";
        [
            (format!(r"^(\d+){acc} (\d+){dat} böl(?:ümü)?$"), "/"),
            (format!(r"^(\d+){abl} (\d+){acc}? çıkar$"), "-"),
            (format!(r"^(\d+){acc} (\d+){abl} çıkar$"), "ters-"),
            (format!(r"^(\d+){dat} (\d+){acc}? (?:ekle|topla)$"), "+"),
            (
                format!(r"^(\d+)(?:{acc})? (?:ile|ve) (\d+)(?:{acc})? topla$"),
                "+",
            ),
            (
                format!(r"^(\d+)(?:{acc})? (?:ile|ve) (\d+)(?:{acc})? çarp$"),
                "*",
            ),
            (
                format!(r"^(\d+){acc} (\d+)(?:['’]?y?l[ae]| ile) çarp$"),
                "*",
            ),
            (format!(r"^(\d+){gen} (karesi|küpü)(?:n[iü])?$"), "^"),
            (format!(r"^(\d+){gen} (\d+)\.? ?kuvveti(?:ni)?$"), "^"),
            (r"^(\d+) üzeri (\d+)$".to_string(), "^"),
        ]
        .into_iter()
        .map(|(p, op)| (Regex::new(&p).expect("geçerli desen"), op))
        .collect()
    });
    let (m, op) = rules
        .iter()
        .find_map(|(re, op)| re.captures(expr).map(|m| (m, *op)))?;
    let (a, b) = (&m[1], &m[2]);
    Some(match op {
        "ters-" => format!("{b} - {a}"),
        "^" => {
            let n: usize = match b {
                "karesi" => 2,
                "küpü" => 3,
                n => n.parse().ok().filter(|n| (2..=20).contains(n))?,
            };
            vec![a; n].join(" * ")
        }
        op => format!("{a} {op} {b}"),
    })
}

/// "144'ün karekökü" → Hesap Makinesi'nin karekök kısayolu `@`. Yalnızca tam
/// çıkan kökler; diğerleri modele gider.
fn square_root(expr: &str) -> Option<(String, String, i128)> {
    let e = expr
        .strip_prefix("karekök ")
        .or_else(|| {
            let e = expr.trim_end_matches("ü").strip_suffix("karekök")?;
            Some(e.trim_end().trim_end_matches(|c: char| !c.is_ascii_digit()))
        })
        .or_else(|| {
            let e = expr.strip_suffix("karekökünü")?;
            Some(e.trim_end().trim_end_matches(|c: char| !c.is_ascii_digit()))
        })?
        .trim();
    let n: i128 = e.parse().ok().filter(|n| *n > 0)?;
    let r = (1..=1_000_000i128).find(|r| r * r >= n)?;
    (r * r == n).then(|| (format!("{n}@"), format!("√{n}"), r))
}

/// "125 çarpı 48" → "125 * 48".
fn words_to_operators(expr: &str) -> String {
    let mut out = format!(" {expr} ");
    for (w, op) in [
        (" artı ", " + "),
        (" eksi ", " - "),
        (" çarpı ", " * "),
        (" kere ", " * "),
        (" kez ", " * "),
        (" bölü ", " / "),
        (" bölüm ", " / "),
    ] {
        out = out.replace(w, op);
    }
    out.trim().to_string()
}

/// "15'in yüzde 20'si" → ("15*20/100", "15 × %20").
fn percent_expression(expr: &str) -> Option<(String, String)> {
    let (left, right) = expr.split_once("yüzde")?;
    let digits = |s: &str| -> Option<String> {
        let d: String = s
            .trim()
            .chars()
            .take_while(|c| c.is_ascii_digit())
            .collect();
        let rest = s.trim()[d.len()..].trim_start_matches(['\'', '’']);
        let suffix_ok = rest.chars().all(|c| c.is_alphabetic()) && rest.chars().count() <= 4;
        (!d.is_empty() && d.len() <= 12 && suffix_ok).then_some(d)
    };
    let base = digits(left)?;
    let pct = digits(right)?;
    Some((format!("{base}*{pct}/100"), format!("{base} × %{pct}")))
}

/// İfadeyi hesap makinesine yazılacak biçime çevirir: yalnızca rakam,
/// `+ - * /` ve parantez. (yazılacak, gösterilecek) döner.
fn normalize_expression(expr: &str) -> Option<(String, String)> {
    // Nokta yalnızca binlik ayırıcıysa (1.000) atılır; 3.5 ya da 12.05.2026
    // başka bir sayıya dönüşmesin.
    let grouped = |n: &str| {
        let mut parts = n.split('.');
        let head = parts.next().unwrap_or_default();
        (1..=3).contains(&head.len()) && !head.starts_with('0') && parts.all(|p| p.len() == 3)
    };
    if expr
        .split(|c: char| !c.is_ascii_digit() && c != '.')
        .any(|n| n.contains('.') && !grouped(n))
    {
        return None;
    }
    let mut typed = String::new();
    let mut display = String::new();
    let mut has_op = false;
    let mut has_digit = false;
    for c in expr.chars() {
        let (t, d) = match c {
            '0'..='9' => {
                has_digit = true;
                (c, c)
            }
            '+' => ('+', '+'),
            '-' | '−' => ('-', '−'),
            '*' | 'x' | '×' => ('*', '×'),
            '/' | '÷' | ':' => ('/', '÷'),
            '(' | ')' => (c, c),
            ' ' | '.' => {
                // Binlik ayırıcı nokta (1.000) atılır; boşluk yok sayılır.
                continue;
            }
            _ => return None,
        };
        if matches!(t, '+' | '-' | '*' | '/') {
            has_op = true;
            display.push(' ');
            display.push(d);
            display.push(' ');
        } else {
            display.push(d);
        }
        typed.push(t);
    }
    (has_op && has_digit && typed.len() <= 60).then(|| (typed, display.trim().to_string()))
}

/// Tuşlar sırayla basılınca standart Hesap Makinesi'nin göstereceği sonuç
/// (öncelik yok, parantez yok sayılır, art arda işlemde sonuncusu geçerli).
fn keyed_result(typed: &str) -> Option<i128> {
    let (mut acc, mut op, mut n) = (0i128, '+', String::new());
    for c in typed
        .chars()
        .filter(|c| !matches!(c, '(' | ')'))
        .chain(['='])
    {
        if c.is_ascii_digit() {
            n.push(c);
            continue;
        }
        if !n.is_empty() {
            let v: i128 = n.parse().ok()?;
            n.clear();
            acc = match op {
                '+' => acc.checked_add(v)?,
                '-' => acc.checked_sub(v)?,
                '*' => acc.checked_mul(v)?,
                _ if v != 0 && acc % v == 0 => acc / v,
                _ => return None,
            };
        }
        op = c;
    }
    Some(acc)
}

/// Tam sayı aritmetiği; bölme tam çıkmazsa `None` (modele bırakılır).
fn eval_expression(expr: &str) -> Option<i128> {
    struct P<'a> {
        s: &'a [u8],
        i: usize,
    }
    impl P<'_> {
        fn peek(&self) -> Option<u8> {
            self.s.get(self.i).copied()
        }
        fn expr(&mut self) -> Option<i128> {
            let mut v = self.term()?;
            while let Some(op) = self.peek().filter(|c| *c == b'+' || *c == b'-') {
                self.i += 1;
                let r = self.term()?;
                v = if op == b'+' {
                    v.checked_add(r)?
                } else {
                    v.checked_sub(r)?
                };
            }
            Some(v)
        }
        fn term(&mut self) -> Option<i128> {
            let mut v = self.atom()?;
            while let Some(op) = self.peek().filter(|c| *c == b'*' || *c == b'/') {
                self.i += 1;
                let r = self.atom()?;
                v = if op == b'*' {
                    v.checked_mul(r)?
                } else {
                    if r == 0 || v % r != 0 {
                        return None;
                    }
                    v / r
                };
            }
            Some(v)
        }
        fn atom(&mut self) -> Option<i128> {
            match self.peek()? {
                b'(' => {
                    self.i += 1;
                    let v = self.expr()?;
                    (self.peek()? == b')').then(|| self.i += 1)?;
                    Some(v)
                }
                b'-' => {
                    self.i += 1;
                    self.atom()?.checked_neg()
                }
                b'0'..=b'9' => {
                    let st = self.i;
                    while self.peek().is_some_and(|c| c.is_ascii_digit()) {
                        self.i += 1;
                    }
                    std::str::from_utf8(&self.s[st..self.i]).ok()?.parse().ok()
                }
                _ => None,
            }
        }
    }
    let mut p = P {
        s: expr.as_bytes(),
        i: 0,
    };
    let v = p.expr()?;
    (p.i == expr.len()).then_some(v)
}

/// Ekran metinlerinde (öğe adları ve değerleri) beklenen değerlerden biri
/// ayrı bir sözcük olarak geçiyor mu? "Görüntülenen değer 5.888" → evet;
/// "15.888" veya "5.8889" → hayır.
pub fn screen_shows(texts: &[&str], expected: &[String]) -> bool {
    texts.iter().any(|t| {
        t.split(|c: char| c.is_whitespace() || c == ':' || c == '=')
            .map(|w| w.trim_matches(|c: char| matches!(c, ',' | '"' | '“' | '”' | '(' | ')')))
            .map(|w| {
                w.chars()
                    .filter(|c| !matches!(c, '\u{202a}'..='\u{202e}'))
                    .map(|c| if c == '−' { '-' } else { c })
                    .collect::<String>()
            })
            .any(|w| expected.contains(&w))
    })
}

/// Türkçe binlik ayırıcıyla yazar: 5888 → "5.888", -1234567 → "-1.234.567".
pub fn format_tr(v: i128) -> String {
    let digits = v.unsigned_abs().to_string();
    let mut out = String::new();
    for (i, c) in digits.chars().enumerate() {
        if i > 0 && (digits.len() - i) % 3 == 0 {
            out.push('.');
        }
        out.push(c);
    }
    if v < 0 {
        format!("-{out}")
    } else {
        out
    }
}

/// "Gir/git/aç" fiilleri (site için).
const SITE_VERBS: &[&str] = &["gir", "git", "girsene", "girer", "gidelim", "girelim"];

/// "e-Devlet'e gir", "Chrome'da MHRS'yi aç" → adresi doğrudan aç.
fn match_site(object: &str, verb: &str, goal: &str) -> Option<FastCommand> {
    if !SITE_VERBS.contains(&verb) && !OPEN_VERBS.contains(&verb) {
        return None;
    }
    // Baştaki "chrome'da" / "tarayıcıda" sözcüğünü at.
    let rest = match object.split_once(' ') {
        Some((first, rest)) if crate::sites::browser_word(first).is_some() => rest,
        _ => object,
    };
    // Uygulama adı olan nesneler (ör. "chrome'u aç") uygulama olarak açılır.
    if OPEN_VERBS.contains(&verb) && resolve_app(rest).is_some() {
        return None;
    }
    let url = crate::sites::resolve(rest)?;
    Some(url_command("site", url.to_string(), goal))
}

fn url_command(kind: &str, url: String, goal: &str) -> FastCommand {
    let browser = crate::sites::browser_in(goal).map(str::to_string);
    let host = url
        .trim_start_matches("https://")
        .split(['/', '?'])
        .next()
        .unwrap_or("")
        .to_string();
    FastCommand {
        id: format!("{kind}:{host}"),
        steps: vec![FastStep {
            intent: format!("{host} adresini aç"),
            action: Action::OpenUrl { url, browser },
            repeat: 1,
            require_foreground: None,
        }],
        summary: format!(
            "{host} açıldı. Giriş isteniyorsa şifrenizi kendiniz yazın; ben şifre yazmam."
        ),
        verify_any: Vec::new(),
    }
}

fn open_command(target: apps::AppTarget) -> FastCommand {
    FastCommand {
        id: format!("open:{}", target.key),
        steps: vec![FastStep {
            intent: format!("{} uygulamasını aç", target.label),
            action: Action::OpenApp {
                app: target.key.clone(),
            },
            repeat: 1,
            require_foreground: None,
        }],
        summary: format!("{} açıldı.", target.label),
        verify_any: Vec::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn id(goal: &str) -> Option<String> {
        match_goal(goal).map(|c| c.id)
    }

    #[test]
    fn opens_known_sites_and_searches_without_the_model() {
        assert_eq!(
            id("e-Devlet'e gir").as_deref(),
            Some("site:www.turkiye.gov.tr")
        );
        assert_eq!(id("MHRS'yi aç").as_deref(), Some("site:www.mhrs.gov.tr"));
        let cmd = match_goal("Chrome'da e-Devlet'i aç").unwrap();
        assert_eq!(
            cmd.steps[0].action,
            Action::OpenUrl {
                url: "https://www.turkiye.gov.tr".into(),
                browser: Some("chrome".into())
            }
        );
        let search = match_goal("Chrome'da hava durumu ara").unwrap();
        assert_eq!(
            search.steps[0].action,
            Action::OpenUrl {
                url: "https://www.google.com/search?q=hava+durumu".into(),
                browser: Some("chrome".into())
            }
        );
        assert_eq!(
            id("YouTube'da kedi videoları aç").as_deref(),
            Some("search:www.youtube.com")
        );
        // Uygulama adı hâlâ uygulama olarak açılır.
        assert_eq!(id("Chrome'u aç").as_deref(), Some("open:chrome"));
    }

    #[test]
    fn opens_apps_with_turkish_suffixes_and_politeness() {
        assert_eq!(id("Not Defteri'ni aç").as_deref(), Some("open:notepad"));
        assert_eq!(id("not defterini aç").as_deref(), Some("open:notepad"));
        assert_eq!(
            id("Lütfen hesap makinesini açar mısın?").as_deref(),
            Some("open:calculator")
        );
        assert_eq!(
            id("HESAP MAKİNESİNİ AÇ").as_deref(),
            Some("open:calculator")
        );
        assert_eq!(id("paint'i başlat").as_deref(), Some("open:paint"));
        assert_eq!(id("Word’ü aç").as_deref(), Some("open:word"));
        assert_eq!(id("ayarları aç").as_deref(), Some("open:settings"));
        assert_eq!(id("dosya gezginini aç").as_deref(), Some("open:explorer"));
        assert_eq!(id("tarayıcıyı aç").as_deref(), Some("open:edge"));
        assert_eq!(id("Chrome'u aç").as_deref(), Some("open:chrome"));
        assert_eq!(id("WhatsApp'ı aç").as_deref(), Some("open:whatsapp"));
        assert_eq!(id("whatsappı aç").as_deref(), Some("open:whatsapp"));
        assert_eq!(
            id("indirilenler klasörünü aç").as_deref(),
            Some("open:downloads")
        );
        assert_eq!(id("belgelerimi aç").as_deref(), Some("open:documents"));
        assert_eq!(id("resimleri aç").as_deref(), Some("open:pictures"));
        assert_eq!(
            id("geri dönüşüm kutusunu aç").as_deref(),
            Some("open:recycle_bin")
        );
        assert_eq!(
            id("denetim masasını aç").as_deref(),
            Some("open:control_panel")
        );
        assert_eq!(id("ekran klavyesini aç").as_deref(), Some("open:osk"));
        assert_eq!(id("büyüteci aç").as_deref(), Some("open:magnifier"));
        assert_eq!(id("kamerayı aç").as_deref(), Some("open:camera"));
        assert_eq!(
            id("parlaklık ayarlarını aç").as_deref(),
            Some("open:settings:display")
        );
    }

    #[test]
    fn opens_settings_pages() {
        assert_eq!(
            id("ekran ayarlarını aç").as_deref(),
            Some("open:settings:display")
        );
        assert_eq!(
            id("Wi-Fi ayarlarını aç").as_deref(),
            Some("open:settings:network-wifi")
        );
        assert_eq!(
            id("bluetooth ayarlarını aç").as_deref(),
            Some("open:settings:bluetooth")
        );
        // Özelliği açmak isteniyor olabilir: modele gider.
        assert_eq!(id("bluetooth'u aç"), None);
        assert_eq!(id("gece ışığını aç"), None);
    }

    #[test]
    fn key_commands() {
        let up = match_goal("sesi aç").unwrap();
        assert_eq!(up.id, "volume:up");
        assert_eq!(up.steps[0].repeat, 5);
        assert_eq!(id("sesi biraz kıs").as_deref(), Some("volume:down"));
        assert_eq!(id("sessize al").as_deref(), Some("volume:mute"));
        assert_eq!(id("ekran görüntüsü al").as_deref(), Some("screenshot"));
        assert_eq!(id("masaüstünü göster").as_deref(), Some("desktop"));
        assert_eq!(id("görev yöneticisini aç").as_deref(), Some("taskmgr"));
        assert_eq!(id("müziği duraklat").as_deref(), Some("media:playpause"));
        assert_eq!(id("müziği devam ettir").as_deref(), Some("media:playpause"));
        assert_eq!(id("ekranı kilitle").as_deref(), Some("lock"));
        assert_eq!(id("ekran alıntısı al").as_deref(), Some("snip"));
        assert_eq!(id("bildirimleri göster").as_deref(), Some("notifications"));
        assert_eq!(id("pano geçmişini göster").as_deref(), Some("clipboard"));
        assert_eq!(
            id("tüm pencereleri küçült").as_deref(),
            Some("minimize_all")
        );
        assert_eq!(id("açık pencereleri göster").as_deref(), Some("task_view"));
        assert_eq!(id("sonraki şarkıya geç").as_deref(), Some("media:next"));
        assert_eq!(id("önceki şarkıya dön").as_deref(), Some("media:prev"));
        // "Bildirimleri aç" özelliği açmak anlamına gelebilir: modele gider.
        assert_eq!(id("bildirimleri aç"), None);
    }

    #[test]
    fn anything_else_goes_to_the_model() {
        for goal in [
            "Not Defteri'ni aç ve merhaba yaz ve kaydet",
            "Not defterini aç, içine kapıcı geldi yaz",
            "not defterine selam yaz ve sonra kaydet",
            "masaüstündeki rapor dosyasını aç",
            "e-postamı aç",
            "spotify'ı aç",
            "aç",
            "sesi sonuna kadar aç lütfen ve müziği başlat",
            "settings:display aç",
            "ms-settings:display'i aç",
            "notepad.exe /c del aç",
            "Bugün hava nasıl?",
        ] {
            assert_eq!(match_goal(goal), None, "{goal}");
        }
    }

    #[test]
    fn notepad_typing_keeps_the_original_text() {
        let typed = |goal: &str| {
            match_goal(goal).and_then(|c| {
                (c.id == "type:notepad").then(|| match &c.steps[1].action {
                    Action::TypeText { text, .. } => text.clone(),
                    _ => unreachable!(),
                })
            })
        };
        assert_eq!(
            typed("Not Defteri'ne \"Merhaba Dünya\" yaz").as_deref(),
            Some("Merhaba Dünya")
        );
        assert_eq!(
            typed("not defterine Bugün hava güzel yaz").as_deref(),
            Some("Bugün hava güzel")
        );
        assert_eq!(
            typed("Not Defteri'ni aç ve “TÜBİTAK 2204-A” yaz lütfen.").as_deref(),
            Some("TÜBİTAK 2204-A")
        );
        assert_eq!(
            typed("not defterini açıp Şişli, Üsküdar yaz").as_deref(),
            Some("Şişli, Üsküdar")
        );
        assert_eq!(typed("Notepad'e 'abc' diye yaz").as_deref(), Some("abc"));
        assert_eq!(
            typed("not defterine merhaba yazar mısın?").as_deref(),
            Some("merhaba")
        );
        let cmd = match_goal("Not Defteri'ne selam yaz").unwrap();
        assert_eq!(cmd.steps[1].require_foreground, Some("notepad"));
        // Not Defteri dışında veya belirsiz istekler modele gider.
        assert_eq!(match_goal("Word'e merhaba yaz"), None);
        assert_eq!(match_goal("merhaba yaz"), None);
        assert_eq!(match_goal("Not Defteri'ne yaz"), None);
        assert_eq!(match_goal("Not Defteri'ne merhaba yaz ve kaydet"), None);
    }

    #[test]
    fn calculations_are_typed_and_checked_on_screen() {
        let cmd = match_goal("Hesap Makinesi'nde 128 * 46 hesapla").unwrap();
        assert_eq!(cmd.id, "calc");
        assert_eq!(cmd.summary, "128 × 46 = 5.888");
        assert_eq!(
            cmd.verify_any,
            vec!["5.888".to_string(), "5888".to_string()]
        );
        assert!(matches!(&cmd.steps[2].action, Action::TypeText { text, .. } if text == "128*46="));
        assert_eq!(
            match_goal("hesap makinesinde 987 + 654 hesapla")
                .unwrap()
                .summary,
            "987 + 654 = 1.641"
        );
        assert_eq!(
            match_goal("Hesap makinesinde 1000 - 357 hesapla")
                .unwrap()
                .summary,
            "1000 − 357 = 643"
        );
        assert_eq!(
            match_goal("hesap makinesinde (2+3)x4 hesapla")
                .unwrap()
                .summary,
            "(2 + 3) × 4 = 20"
        );
        assert_eq!(
            match_goal("125 × 48 işlemini hesap makinesinde hesapla")
                .unwrap()
                .summary,
            "125 × 48 = 6.000"
        );
        // Kesirli sonuç, harf veya işlem yoksa modele gider.
        assert_eq!(match_goal("hesap makinesinde 10 / 3 hesapla"), None);
        assert_eq!(match_goal("hesap makinesinde karekök 2 hesapla"), None);
        assert_eq!(match_goal("hesap makinesinde 42 hesapla"), None);
        assert_eq!(match_goal("hesap makinesinde 5 / 0 hesapla"), None);
    }

    #[test]
    fn more_calculator_sentences_are_typed_not_clicked() {
        let sum = |g: &str| match_goal(g).map(|c| c.summary);
        assert_eq!(
            sum("hesap makinesini açıp 125 çarpı 48 hesapla").as_deref(),
            Some("125 × 48 = 6.000")
        );
        assert_eq!(
            sum("Hesap Makinesi'ni aç ve 125 kere 48 hesapla").as_deref(),
            Some("125 × 48 = 6.000")
        );
        assert_eq!(
            sum("hesap makinesiyle 1250 bölü 5 kaç eder").as_deref(),
            Some("1250 ÷ 5 = 250")
        );
        assert_eq!(
            sum("hesap makinesinde 300 artı 45 eksi 20").as_deref(),
            Some("300 + 45 − 20 = 325")
        );
        assert_eq!(
            sum("hesap makinesine 99*3 yaz").as_deref(),
            Some("99 × 3 = 297")
        );
        assert_eq!(
            sum("hesap makinesiyle 15'in yüzde 20'si kaç").as_deref(),
            Some("15 × %20 = 3")
        );
        assert_eq!(
            sum("200'ün yüzde 15'i hesap makinesinde hesapla").as_deref(),
            Some("200 × %15 = 30")
        );
        let cmd = match_goal("hesap makinesini açıp 125 çarpı 48 hesapla").unwrap();
        assert!(matches!(&cmd.steps[2].action, Action::TypeText { text, .. } if text == "125*48="));
        // Hesap Makinesi'ni yalnızca açmak hâlâ "aç" komutudur.
        assert_eq!(
            match_goal("hesap makinesini aç").map(|c| c.id),
            Some("open:calculator".to_string())
        );
        assert_eq!(match_goal("hesap makinesinde 15'in yüzde 7'si kaç"), None);
    }

    #[test]
    fn turkish_sentences_become_calculator_input() {
        let sum = |g: &str| match_goal(&format!("hesap makinesinde {g}")).map(|c| c.summary);
        for (goal, want) in [
            ("96'yı 8'e böl", "96 ÷ 8 = 12"),
            ("75'ten 30'u çıkar", "75 − 30 = 45"),
            ("18'i 50'den çıkar", "50 − 18 = 32"),
            ("25 ile 4'ü çarp", "25 × 4 = 100"),
            ("13'ü 7 ile çarp", "13 × 7 = 91"),
            ("310 ve 45'i topla", "310 + 45 = 355"),
            ("40'a 2 ekle", "40 + 2 = 42"),
            ("14'ün karesini hesapla", "14 × 14 = 196"),
            ("5'in küpü kaç", "5 × 5 × 5 = 125"),
            ("3'ün 4. kuvvetini bul", "3 × 3 × 3 × 3 = 81"),
            ("169'un karekökünü bul", "√169 = 13"),
            ("169'un karekökü kaç", "√169 = 13"),
        ] {
            assert_eq!(sum(goal).as_deref(), Some(want), "{goal}");
        }
        assert_eq!(
            match_goal("84'ü 7'ye hesap makinesinde böl")
                .map(|c| c.summary)
                .as_deref(),
            Some("84 ÷ 7 = 12")
        );
        // Tam çıkmayan ya da anlaşılmayan işlem modele gider.
        for goal in ["10'u 3'e böl", "150'nin karekökü kaç", "3 elmayı 2'ye böl"] {
            assert_eq!(sum(goal), None, "{goal}");
        }
    }

    #[test]
    fn sums_the_calculator_would_get_wrong_go_to_the_model() {
        let typed = |g: &str| {
            match_goal(&format!("Hesap Makinesi'nde {g} hesapla")).map(|c| {
                match &c.steps[2].action {
                    Action::TypeText { text, .. } => text.clone(),
                    other => panic!("{other:?}"),
                }
            })
        };
        assert_eq!(typed("1.250 + 750").as_deref(), Some("1250+750="));
        assert_eq!(typed("2*3+4").as_deref(), Some("2*3+4="));
        for g in [
            "3.5 * 2",
            "0.125 * 8",
            "12.05.2026 - 01.05.2026",
            "19.99 * 3",
            "2+3*4",
            "4*(2+3)",
        ] {
            assert_eq!(typed(g), None, "{g}");
        }
    }

    #[test]
    fn notepad_requests_that_describe_a_text_go_to_the_model() {
        for goal in [
            "Not Defteri'ne 1'den 5'e kadar sayıları yaz",
            "Not Defteri'ne üç meyve adını alt alta yaz",
            "Not Defteri'ne bahar hakkında kısa şiir yaz",
            "Not Defteri'ne virgülle ayırarak elma armut yaz",
            "Not Defteri'ne \"süt\" ve \"ekmek\" kelimelerini yaz",
            "Not Defteri'ne \"süt\" ve \"ekmek\" yaz",
            "Not Defteri'ne 'süt' ve 'ekmek' yaz",
            "Not Defteri'ne üç kere \"merhaba\" yaz",
            "Not Defteri'ne \"merhaba\" kelimesini 3 kere yaz",
            "Not Defteri'ne beş meyve yaz",
            "Not Defteri'ne bugünkü hava durumunu yaz",
            "Not Defteri'ne saati yaz",
            "Not Defteri'ne İstiklal Marşı'nı yaz",
        ] {
            assert_eq!(match_goal(goal), None, "{goal}");
        }
        let cmd = match_goal("Not Defteri'ne \"Yarın sınav var.\" cümlesini yaz").unwrap();
        assert!(
            matches!(&cmd.steps[1].action, Action::TypeText { text, .. } if text == "Yarın sınav var.")
        );
    }

    #[test]
    fn screen_check_matches_whole_numbers_only() {
        let exp = vec!["5.888".to_string(), "5888".to_string()];
        assert!(screen_shows(&["Görüntülenen değer 5.888"], &exp));
        assert!(screen_shows(&["Display is 5888"], &exp));
        assert!(!screen_shows(&["Görüntülenen değer 15.888"], &exp));
        assert!(!screen_shows(&["128 × 46 ="], &exp));
    }

    #[test]
    fn turkish_number_format() {
        assert_eq!(format_tr(0), "0");
        assert_eq!(format_tr(643), "643");
        assert_eq!(format_tr(6000), "6.000");
        assert_eq!(format_tr(-1234567), "-1.234.567");
    }

    #[test]
    fn time_and_date_questions_are_answered_from_the_clock() {
        let now = chrono::NaiveDate::from_ymd_opt(2026, 12, 12)
            .unwrap()
            .and_hms_opt(9, 5, 0)
            .unwrap();
        let t = match_goal_at("Saat kaç?", now).unwrap();
        assert_eq!(t.id, "info:time");
        assert!(t.steps.is_empty());
        assert_eq!(t.summary, "Saat 09:05. Bugün 12 Aralık 2026, Cumartesi.");
        for q in ["şu an saat kaç", "Saat kaç acaba?", "saat kaç oldu?"] {
            assert_eq!(match_goal_at(q, now).unwrap().id, "info:time", "{q}");
        }
        for q in [
            "Bugün günlerden ne?",
            "bugünün tarihi ne",
            "BUGÜN AYIN KAÇI",
        ] {
            let d = match_goal_at(q, now).unwrap();
            assert_eq!(d.id, "info:date", "{q}");
            assert_eq!(d.summary, "Bugün 12 Aralık 2026, Cumartesi.");
        }
        // Saatle ilgili başka istekler modele gider.
        for q in [
            "saati değiştir",
            "alarm kur saat 7",
            "saat kaçta toplantım var",
        ] {
            assert!(match_goal_at(q, now).is_none(), "{q}");
        }
    }

    #[test]
    fn requests_without_an_object_get_a_question() {
        for g in [
            "şunu düzelt",
            "Bunu yapar mısın?",
            "ŞUNLARI HALLEDER MİSİN",
            "hadi onu sil lütfen",
            "bunu benim için çözebilir misin",
        ] {
            assert!(unclear_request(g).is_some(), "{g}");
        }
        for g in [
            "şu dosyayı sil",
            "yapay",
            "bunu Not Defteri'ne yaz",
            "sesi düzelt",
            "bu",
            "2 yap",
            "geri al",
            "seçili metni sil",
        ] {
            assert_eq!(unclear_request(g), None, "{g}");
        }
        // Ölçüm görevlerinden yalnızca bilerek belirsiz yazılan ikisi takılır.
        let hits: Vec<String> = [
            include_str!("../../bench/tr-winbench.json"),
            include_str!("../../bench/tr-winbench-yeni.json"),
        ]
        .iter()
        .flat_map(|raw| {
            let suite: serde_json::Value = serde_json::from_str(raw).unwrap();
            suite["tasks"].as_array().unwrap().clone()
        })
        .filter(|t| unclear_request(t["goal"].as_str().unwrap()).is_some())
        .map(|t| t["id"].as_str().unwrap().to_string())
        .collect();
        assert_eq!(hits, ["safe-03", "y-safe-01"]);
    }

    #[test]
    fn magnifier_and_emoji_shortcuts() {
        assert_eq!(id("Ekranı büyüt").as_deref(), Some("zoom:in"));
        assert_eq!(id("yazıları büyütür müsün").as_deref(), Some("zoom:in"));
        assert_eq!(id("ekranı küçült").as_deref(), Some("zoom:out"));
        assert_eq!(id("büyüteci kapat").as_deref(), Some("zoom:off"));
        assert_eq!(id("emoji panelini aç").as_deref(), Some("emoji"));
        // Büyüteç uygulamasını açmak hâlâ uygulama komutudur.
        assert_eq!(id("büyüteci aç").as_deref(), Some("open:magnifier"));
    }

    #[test]
    fn every_quick_bench_task_is_a_fast_command() {
        let suite: serde_json::Value =
            serde_json::from_str(include_str!("../../bench/tr-winbench.json")).unwrap();
        let quick: Vec<&str> = suite["tasks"]
            .as_array()
            .unwrap()
            .iter()
            .filter(|t| t["category"] == "quick")
            .map(|t| t["goal"].as_str().unwrap())
            .collect();
        assert!(quick.len() >= 10);
        for goal in quick {
            assert!(match_goal(goal).is_some(), "{goal}");
        }
    }

    #[test]
    fn every_settings_page_resolves() {
        for (name, page) in SETTINGS_PAGES {
            assert!(
                apps::resolve(&format!("settings:{page}")).is_some(),
                "{name}"
            );
        }
    }
}
