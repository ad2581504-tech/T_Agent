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
}

/// Eşleşen hızlı komut.
#[derive(Debug, Clone, PartialEq)]
pub struct FastCommand {
    /// Kararlı kimlik (denetim kaydı ve değerlendirme için), ör. `open:notepad`.
    pub id: String,
    pub steps: Vec<FastStep>,
    /// Başarıda gösterilecek özet.
    pub summary: String,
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
    // Uzun metinler (ör. birden fazla cümle) hiçbir zaman hızlı komut değildir.
    if goal.chars().count() > 60 || goal.contains(['\n', ',']) {
        return None;
    }
    let (object, verb) = split(goal)?;
    let verb = verb.as_str();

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
                }],
                summary: (*summary).to_string(),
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

fn open_command(target: apps::AppTarget) -> FastCommand {
    FastCommand {
        id: format!("open:{}", target.key),
        steps: vec![FastStep {
            intent: format!("{} uygulamasını aç", target.label),
            action: Action::OpenApp {
                app: target.key.clone(),
            },
            repeat: 1,
        }],
        summary: format!("{} açıldı.", target.label),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn id(goal: &str) -> Option<String> {
        match_goal(goal).map(|c| c.id)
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
            "Not Defteri'ni aç ve merhaba yaz",
            "not defterini aç, merhaba yaz",
            "hesap makinesinde 2+2 hesapla",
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
    fn every_settings_page_resolves() {
        for (name, page) in SETTINGS_PAGES {
            assert!(
                apps::resolve(&format!("settings:{page}")).is_some(),
                "{name}"
            );
        }
    }
}
