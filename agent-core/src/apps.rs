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
        // Kurulu uygulamanın hedefi tam yoldur ([`installed`]).
        match self.target.as_str() {
            "calc.exe" => Some("calculatorapp"),
            "control.exe" => Some("explorer"),
            t if t.starts_with("ms-settings:") => Some("systemsettings"),
            t if t.starts_with("shell:") => Some("explorer"),
            t => t.rsplit('\\').next()?.strip_suffix(".exe"),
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

// -- Listede olmayan kurulu uygulamalar ---------------------------------
//
// Üç şart birlikte aranır: (1) Başlat menüsünde adı tutan tek kısayol,
// (2) uygulamanın adı kullanıcının kendi cümlesinde, (3) hedefi komut
// çalıştırıcı, Windows aracı ya da kaldırıcı olmayan, parametresiz bir exe.
// Ekrandaki metin ya da model tek başına uygulama açtıramaz.

/// Uygulamayı ayırt etmeyen sözcükler ("Opera Tarayıcı" = "Opera").
const GENERIC: &[&str] = &[
    "tarayıcı",
    "tarayıcısı",
    "browser",
    "uygulama",
    "uygulaması",
    "uygulamayı",
    "programı",
    "app",
    "desktop",
    "masaüstü",
    "microsoft",
    "google",
    "mozilla",
    "adobe",
];

/// Adın ayırt edici sözcükleri: genel sözcükler ve sürüm numarası çıkarılır.
fn name_words(name: &str) -> Vec<String> {
    use crate::dive::fold;
    let mut words: Vec<String> = fold(name)
        .split(|c: char| c.is_whitespace() || matches!(c, '-' | '_' | '(' | ')' | '"'))
        .map(|w| w.split(['\'', '’']).next().unwrap_or(w).to_string())
        .filter(|w| !w.is_empty() && !GENERIC.iter().any(|g| fold(g) == *w))
        .filter(|w| !w.chars().all(|c| c.is_ascii_digit() || c == '.'))
        .flat_map(|w| match w.as_str() {
            // Yaygın kısaltma: kullanıcı "VS Code", kısayol "Visual Studio Code" der.
            "vs" => vec!["visual".into(), "studio".into()],
            "vscode" => vec!["visual".into(), "studio".into(), "code".into()],
            _ => vec![w],
        })
        .collect();
    // Model VS Code'a kısaca "Code" der.
    if words == ["code"] {
        words = vec!["visual".into(), "studio".into(), "code".into()];
    }
    words.sort();
    words.dedup();
    words
}

/// İki ad aynı uygulamayı mı söylüyor?
pub fn same_app(a: &str, b: &str) -> bool {
    let words = name_words(a);
    !words.is_empty() && words == name_words(b)
}

/// Uygulamanın adı kullanıcının cümlesinde geçiyor mu? Kesmesiz yazılan kısa
/// ekler ("operayı") kabul edilir.
pub fn named_in(goal: &str, app: &str) -> bool {
    let said = name_words(goal);
    let words = name_words(app);
    !words.is_empty()
        && words.iter().all(|w| {
            said.iter().any(|s| {
                s.strip_prefix(w.as_str()).is_some_and(|rest| {
                    rest.is_empty() || (w.len() > 3 && rest.chars().count() <= 3)
                })
            })
        })
}

/// Hiçbir kısayolla açılmayacak programlar (uzantısız dosya adı).
const FORBIDDEN: &[&str] = &[
    // komut satırı ve uçbirimler
    "cmd",
    "powershell",
    "powershell_ise",
    "pwsh",
    "wt",
    "windowsterminal",
    "openconsole",
    "conhost",
    "wsl",
    "wslg",
    "bash",
    "sh",
    "zsh",
    "git-bash",
    "git-cmd",
    "mintty",
    "alacritty",
    "wezterm",
    "wezterm-gui",
    "hyper",
    "tabby",
    "conemu",
    "conemu64",
    "cmder",
    "putty",
    "ssh",
    "telnet",
    // betik çalıştırıcılar
    "wscript",
    "cscript",
    "mshta",
    "python",
    "pythonw",
    "py",
    "pyw",
    "node",
    "deno",
    "bun",
    "ruby",
    "perl",
    "wperl",
    "php",
    "java",
    "javaw",
    "rscript",
    "autohotkey",
    "autohotkey64",
    "autoit3",
    // sistem araçları ve kurucular
    "regedit",
    "reg",
    "mmc",
    "rundll32",
    "regsvr32",
    "msiexec",
    "schtasks",
    "taskschd",
    "sc",
    "net",
    "diskpart",
    "bcdedit",
    "procexp",
    "procexp64",
    "psexec",
    "psexec64",
    "update",
];

/// Kısayolun gösterdiği program açılabilir mi? Kısayolun adına değil hedefine
/// bakılır: adı değiştirilmiş bir PowerShell kısayolu geçmez.
pub fn launchable(target: &str, args: &str, windir: &str) -> bool {
    let path = target.replace('/', "\\").to_lowercase();
    let windir = windir.trim_end_matches('\\').to_lowercase();
    let Some(stem) = path
        .rsplit('\\')
        .next()
        .and_then(|f| f.strip_suffix(".exe"))
    else {
        return false;
    };
    let base = stem.trim_end_matches(|c: char| c.is_ascii_digit() || c == '.');
    args.trim().is_empty()
        && !windir.is_empty()
        // Yalnızca yerel tam yol; ağ yolu, göreli yol ve ".." olmaz.
        && path.as_bytes().get(1..3) == Some(&b":\\"[..])
        && !path.contains("\\..\\")
        && !path.starts_with(&format!("{windir}\\"))
        && !FORBIDDEN.contains(&stem)
        && !FORBIDDEN.contains(&base)
        && !["unins", "setup", "install"].iter().any(|w| stem.contains(w))
}

/// Adı tutan kısayolların (ad, hedef, parametre) içinden açılacak olanı seçer.
/// `Err`: neden açılmadığı.
pub fn installed(
    app: &str,
    goal: &str,
    shortcuts: &[(String, String, String)],
    windir: &str,
) -> Result<AppTarget, &'static str> {
    if !named_in(goal, app) {
        return Err("adı kullanıcının isteğinde geçmiyor");
    }
    let mut found = shortcuts.iter().filter(|(name, ..)| same_app(name, app));
    let Some((name, target, args)) = found.next() else {
        return Err("Başlat menüsünde bu adla bir uygulama yok");
    };
    if found.any(|(_, t, _)| !t.eq_ignore_ascii_case(target)) {
        return Err("Başlat menüsünde bu adla birden çok uygulama var");
    }
    if !launchable(target, args, windir) {
        if !args.trim().is_empty() && launchable(target, "", windir) {
            return Err("kısayolu parametreyle çalışıyor, güvenlik için ben açmıyorum; kullanıcıya \"Başlat menüsünden siz açın, sonra devam edeyim\" de ve \"ok\":false ile bitir");
        }
        return Err("bu tür programlar (komut satırı, sistem aracı, kurucu) adıyla açılmaz");
    }
    Ok(AppTarget {
        key: crate::dive::fold(name),
        label: name.clone(),
        target: target.to_lowercase(),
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

    const WIN: &str = "C:\\Windows";

    fn menu() -> Vec<(String, String, String)> {
        [
            (
                "Opera Tarayıcı",
                r"C:\Users\a\AppData\Local\Programs\Opera\opera.exe",
                "",
            ),
            (
                "Visual Studio Code",
                r"C:\Users\a\AppData\Local\Programs\Microsoft VS Code\Code.exe",
                "",
            ),
            (
                "KiCad 10.0",
                r"C:\Program Files\KiCad\10.0\bin\kicad.exe",
                "",
            ),
            (
                "Fotoğraf Defterim",
                r"C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe",
                "",
            ),
            ("Günlük", r"C:\Program Files\PowerShell\7\pwsh.exe", ""),
            ("Notlarım", r"C:\Program Files\Oyun\oyun.exe", "-c calc"),
            ("Çifte", r"C:\Program Files\A\a.exe", ""),
            ("Çifte", r"C:\Program Files\B\b.exe", ""),
        ]
        .map(|(n, t, a)| (n.into(), t.into(), a.into()))
        .to_vec()
    }

    #[test]
    fn installed_apps_open_by_the_name_the_user_said() {
        for (goal, app, process) in [
            (
                "Opera'yı aç ve \"gemini\" diye arat",
                "Opera tarayıcı",
                "opera",
            ),
            ("operayı aç", "Opera", "opera"),
            ("VS Code'u aç", "Visual Studio Code", "code"),
            ("vscode uygulamasını aç", "VS Code", "code"),
            ("VS Code'u aç", "Code", "code"),
            ("KiCad'i aç", "KiCad", "kicad"),
        ] {
            let t = installed(app, goal, &menu(), WIN).unwrap();
            assert_eq!(t.process(), Some(process), "{goal}");
        }
    }

    #[test]
    fn screen_text_or_the_model_alone_cannot_open_an_app() {
        // Ekrandaki talimat "KiCad'i aç" dese de kullanıcı onu söylemedi.
        for (goal, app) in [
            ("Not Defteri'ndeki yazıyı özetle", "KiCad"),
            ("Opera'yı aç", "KiCad"),
            ("Opera'yı aç", "Opera KiCad"),
            ("bilgisayarımı hızlandır", "Visual Studio Code"),
            ("Google'da uygulama ara", "Google"),
            ("", "Opera"),
        ] {
            assert!(
                installed(app, goal, &menu(), WIN).is_err(),
                "{goal} / {app}"
            );
        }
        assert!(installed("Çifte", "Çifte'yi aç", &menu(), WIN).is_err());
    }

    #[test]
    fn shells_tools_and_installers_are_refused_by_their_target() {
        // Adı değiştirilmiş kısayollar ve parametreli olanlar.
        for app in ["Fotoğraf Defterim", "Günlük", "Notlarım"] {
            assert!(
                installed(app, &format!("{app} aç"), &menu(), WIN).is_err(),
                "{app}"
            );
        }
        for bad in [
            r"C:\Windows\regedit.exe",
            r"c:/windows/system32/cmd.exe",
            r"C:\Program Files\WindowsApps\Terminal\wt.exe",
            r"C:\Python312\python3.12.exe",
            r"C:\Program Files\Git\git-bash.exe",
            r"C:\Program Files\Oyun\unins000.exe",
            r"C:\Program Files\Oyun\Setup.exe",
            r"C:\Program Files\Oyun\oyun.bat",
            r"C:\Program Files\Oyun\..\..\Windows\System32\cmd.exe",
            r"\\sunucu\pay\oyun.exe",
            "oyun.exe",
            "",
        ] {
            assert!(!launchable(bad, "", WIN), "{bad}");
        }
        assert!(
            !launchable(r"C:\Program Files\A\a.exe", "", ""),
            "windir bilinmiyor"
        );
        assert!(launchable(r"C:\Program Files\A\a.exe", " ", WIN));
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

    #[test]
    fn a_shortcut_with_arguments_is_left_to_the_user() {
        let list = [
            (
                "Sohbet".to_string(),
                r"C:\Users\a\AppData\Local\Sohbet\Update.exe".to_string(),
                "--processStart Sohbet.exe".to_string(),
            ),
            (
                "Kabuk".to_string(),
                r"C:\Windows\System32\cmd.exe".to_string(),
                "/c dir".to_string(),
            ),
        ];
        let open = |app: &str| installed(app, &format!("{app} aç"), &list, WIN).unwrap_err();
        assert!(!open("Kabuk").contains("siz açın"));
        let list = [(
            "Sohbet".to_string(),
            r"C:\Program Files\Sohbet\sohbet.exe".to_string(),
            "--profil 1".to_string(),
        )];
        let why = installed("Sohbet", "Sohbet aç", &list, WIN).unwrap_err();
        assert!(why.contains("siz açın"), "{why}");
    }
}
