//! Doğrudan API kısayolları: bilinen uygulamaları fare/klavye taklidi
//! yerine işletim sistemiyle (Windows'ta `ShellExecuteW`) açmak için izin
//! listesi.
//!
//! Model yalnızca bir **anahtar** (örn. `"notepad"`, `"hesap makinesi"`,
//! `"settings:display"`) verir; çalıştırılacak hedef her zaman bu tablodan
//! gelir. Böylece model rastgele bir yol, komut satırı veya URL çalıştıramaz.

/// Açılabilecek bir uygulama.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AppTarget {
    /// Kanonik anahtar (denetim kaydı ve tekrar algılama için).
    pub key: String,
    /// Arayüzde gösterilen ad.
    pub label: String,
    /// `ShellExecuteW`'ya verilecek hedef (exe adı veya `ms-settings:` URI'si).
    pub target: String,
}

impl AppTarget {
    /// Açılınca ön plana gelen sürecin adı (küçük harf, uzantısız). `calc.exe`
    /// gibi başlatıcılar başka bir süreç açar. Bilinmiyorsa `None`.
    pub fn process(&self) -> Option<&str> {
        match self.target.as_str() {
            "calc.exe" => Some("calculatorapp"),
            "control.exe" => Some("explorer"),
            t if t.starts_with("ms-settings:") => Some("systemsettings"),
            t if t.starts_with("shell:") => Some("explorer"),
            t => t.strip_suffix(".exe"),
        }
    }
}

/// (anahtar, gösterim adı, hedef, takma adlar)
const APPS: &[(&str, &str, &str, &[&str])] = &[
    (
        "notepad",
        "Not Defteri",
        "notepad.exe",
        &["not defteri", "notdefteri", "notepad.exe"],
    ),
    (
        "calculator",
        "Hesap Makinesi",
        "calc.exe",
        &["hesap makinesi", "hesapmakinesi", "calc", "calc.exe"],
    ),
    (
        "explorer",
        "Dosya Gezgini",
        "explorer.exe",
        &["dosya gezgini", "file explorer", "gezgin", "explorer.exe"],
    ),
    (
        "edge",
        "Microsoft Edge",
        "msedge.exe",
        &[
            "microsoft edge",
            "msedge",
            "tarayıcı",
            "browser",
            "msedge.exe",
        ],
    ),
    ("paint", "Paint", "mspaint.exe", &["mspaint", "mspaint.exe"]),
    (
        "settings",
        "Ayarlar",
        "ms-settings:",
        &["ayarlar", "windows ayarları", "windows settings"],
    ),
    (
        "word",
        "Microsoft Word",
        "winword.exe",
        &["microsoft word", "winword", "winword.exe"],
    ),
    (
        "excel",
        "Microsoft Excel",
        "excel.exe",
        &["microsoft excel", "excel.exe"],
    ),
    (
        "chrome",
        "Google Chrome",
        "chrome.exe",
        &["google chrome", "chrome.exe"],
    ),
    // Mağaza uygulamaları ve klasörler: sabit URI / shell: hedefleri.
    ("whatsapp", "WhatsApp", "whatsapp:", &["whatsapp", "vatsap"]),
    (
        "camera",
        "Kamera",
        "microsoft.windows.camera:",
        &["kamera", "camera"],
    ),
    (
        "photos",
        "Fotoğraflar",
        "ms-photos:",
        &["fotoğraflar", "fotoğraf uygulaması", "photos"],
    ),
    (
        "clock",
        "Saat",
        "ms-clock:",
        &["saat", "alarm", "alarmlar", "saat uygulaması", "kronometre"],
    ),
    (
        "calendar",
        "Takvim",
        "outlookcal:",
        &["takvim", "ajanda", "takvim uygulaması"],
    ),
    (
        "weather",
        "Hava Durumu",
        "msnweather:",
        &["hava durumu", "hava durumu uygulaması"],
    ),
    (
        "maps",
        "Haritalar",
        "bingmaps:",
        &["harita", "haritalar", "harita uygulaması"],
    ),
    (
        "taskmgr",
        "Görev Yöneticisi",
        "taskmgr.exe",
        &["görev yöneticisi", "task manager", "taskmgr"],
    ),
    (
        "snip",
        "Ekran Alıntısı Aracı",
        "ms-screenclip:",
        &[
            "ekran alıntısı",
            "ekran alıntısı aracı",
            "ekran kırpma aracı",
        ],
    ),
    (
        "store",
        "Microsoft Store",
        "ms-windows-store:",
        &["microsoft store", "mağaza", "store"],
    ),
    (
        "downloads",
        "İndirilenler klasörü",
        "shell:Downloads",
        &[
            "indirilenler",
            "indirilenler klasörü",
            "indirmeler",
            "downloads",
        ],
    ),
    (
        "documents",
        "Belgeler klasörü",
        "shell:Personal",
        &["belgeler", "belgelerim", "belgeler klasörü", "documents"],
    ),
    (
        "pictures",
        "Resimler klasörü",
        "shell:My Pictures",
        &["resimler", "resimlerim", "resimler klasörü", "pictures"],
    ),
    (
        "music",
        "Müzik klasörü",
        "shell:My Music",
        &["müzik klasörü", "müziklerim"],
    ),
    (
        "videos",
        "Videolar klasörü",
        "shell:My Video",
        &["videolar", "videolarım", "videolar klasörü"],
    ),
    (
        "recycle_bin",
        "Geri Dönüşüm Kutusu",
        "shell:RecycleBinFolder",
        &["geri dönüşüm kutusu", "çöp kutusu"],
    ),
    (
        "control_panel",
        "Denetim Masası",
        "control.exe",
        &["denetim masası", "kontrol paneli", "control panel"],
    ),
    (
        "osk",
        "Ekran Klavyesi",
        "osk.exe",
        &["ekran klavyesi", "dokunmatik klavye"],
    ),
    (
        "magnifier",
        "Büyüteç",
        "magnify.exe",
        &["büyüteç", "büyüteci", "ekran büyüteci", "magnifier"],
    ),
];

fn normalize(s: &str) -> String {
    // 'İ' küçülünce iki karaktere ("i̇") ayrılır; "İndirilenler" tanınmazdı.
    s.trim()
        .replace('İ', "i")
        .to_lowercase()
        .split_whitespace()
        .collect::<Vec<_>>()
        .join(" ")
}

/// Model anahtarını izin listesindeki hedefe çözer; listede yoksa `None`.
///
/// Ayarlar sayfaları `settings:<sayfa>` biçiminde verilebilir
/// (örn. `settings:display` → `ms-settings:display`); sayfa adı yalnızca
/// küçük harf, rakam ve `-` içerebilir.
pub fn resolve(app: &str) -> Option<AppTarget> {
    let key = normalize(app);
    if let Some(page) = key
        .strip_prefix("settings:")
        .or_else(|| key.strip_prefix("ms-settings:"))
        .or_else(|| key.strip_prefix("ayarlar:"))
    {
        let ok = !page.is_empty()
            && page.len() <= 48
            && page
                .bytes()
                .all(|b| b.is_ascii_lowercase() || b.is_ascii_digit() || b == b'-');
        return ok.then(|| AppTarget {
            key: format!("settings:{page}"),
            label: format!("Ayarlar ({page})"),
            target: format!("ms-settings:{page}"),
        });
    }
    APPS.iter()
        .find(|(k, _, _, aliases)| *k == key || aliases.contains(&key.as_str()))
        .map(|(k, label, target, _)| AppTarget {
            key: (*k).to_string(),
            label: (*label).to_string(),
            target: (*target).to_string(),
        })
}

/// Planlayıcı istemi için anahtar listesi.
pub fn known_keys() -> String {
    APPS.iter().map(|(k, ..)| *k).collect::<Vec<_>>().join(", ")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn resolves_keys_and_turkish_aliases() {
        assert_eq!(resolve("notepad").unwrap().target, "notepad.exe");
        assert_eq!(resolve("  Not   Defteri ").unwrap().key, "notepad");
        assert_eq!(resolve("Hesap Makinesi").unwrap().key, "calculator");
        assert_eq!(resolve("hesap makinesi").unwrap().target, "calc.exe");
        assert_eq!(resolve("Ayarlar").unwrap().target, "ms-settings:");
        for (name, process) in [
            ("hesap makinesi", Some("calculatorapp")),
            ("not defteri", Some("notepad")),
            ("settings:display", Some("systemsettings")),
            ("downloads", Some("explorer")),
            ("camera", None),
        ] {
            assert_eq!(resolve(name).unwrap().process(), process, "{name}");
        }
    }

    #[test]
    fn settings_pages_are_validated() {
        assert_eq!(
            resolve("settings:display").unwrap().target,
            "ms-settings:display"
        );
        assert_eq!(
            resolve("ms-settings:nightlight").unwrap().key,
            "settings:nightlight"
        );
        assert!(resolve("settings:").is_none());
        assert!(resolve("settings:../x").is_none());
        assert!(resolve("settings:a b").is_none());
        assert!(resolve("settings:x&calc").is_none());
    }

    #[test]
    fn arbitrary_paths_and_commands_are_rejected() {
        for bad in [
            "cmd.exe",
            "powershell",
            "C:\\Windows\\System32\\notepad.exe",
            "notepad.exe /p secret.txt",
            "https://example.com",
            "",
        ] {
            assert!(resolve(bad).is_none(), "{bad}");
        }
    }
}
