//! Bilinen siteler ve arama kalıpları: "e-Devlet'e gir", "Google'da hava
//! durumu ara", "YouTube'da Barış Manço aç" gibi istekler modele sorulmadan
//! doğrudan adres açılarak yapılır.
//!
//! Güvenlik: yalnızca `https://` adresleri açılır; kullanıcı adı/parola
//! içeren (`user@host`) ya da boşluk/denetim karakteri taşıyan adresler
//! reddedilir. Listede olmayan bir alan adı risk sınıflandırıcısında onay
//! ister (bkz. `risk.rs`). Giriş ekranına gelince ajan durur; parolayı
//! kullanıcı kendisi yazar.

use crate::fastpath::normalize;

/// (adlar, adres). Adlar `fastpath::normalize` biçiminde (küçük harf).
pub const SITES: &[(&[&str], &str)] = &[
    (
        &[
            "e-devlet",
            "edevlet",
            "e devlet",
            "türkiye.gov.tr",
            "turkiye.gov.tr",
        ],
        "https://www.turkiye.gov.tr",
    ),
    (
        &["mhrs", "hastane randevu", "hastane randevusu"],
        "https://www.mhrs.gov.tr",
    ),
    (&["e-okul", "eokul", "e okul"], "https://e-okul.meb.gov.tr"),
    (
        &["e-nabız", "enabız", "e-nabiz", "enabiz"],
        "https://enabiz.gov.tr",
    ),
    (&["eba"], "https://www.eba.gov.tr"),
    (&["youtube", "yutup"], "https://www.youtube.com"),
    (&["gmail", "e-posta", "eposta"], "https://mail.google.com"),
    (&["google"], "https://www.google.com"),
    (
        &["google haritalar", "haritalar", "harita"],
        "https://maps.google.com",
    ),
    (&["google drive", "drive"], "https://drive.google.com"),
    (&["outlook", "hotmail"], "https://outlook.live.com"),
    (&["whatsapp web"], "https://web.whatsapp.com"),
    (&["vikipedi", "wikipedia"], "https://tr.wikipedia.org"),
    (&["ptt kargo", "ptt"], "https://www.ptt.gov.tr"),
    (&["meteoroloji", "mgm"], "https://www.mgm.gov.tr"),
];

/// Ek onay istemeden açılabilecek alan adları (alt alan adları dahil).
const TRUSTED_DOMAINS: &[&str] = &[
    "turkiye.gov.tr",
    "mhrs.gov.tr",
    "meb.gov.tr",
    "enabiz.gov.tr",
    "eba.gov.tr",
    "ptt.gov.tr",
    "mgm.gov.tr",
    "youtube.com",
    "google.com",
    "outlook.live.com",
    "whatsapp.com",
    "wikipedia.org",
];

/// Türkçe ad eki ("e-Devlet'e", "YouTube'da") atılmış hâliyle site arar.
pub fn resolve(name: &str) -> Option<&'static str> {
    let norm = normalize(name);
    let base = norm.split('\'').next().unwrap_or(&norm).trim();
    SITES
        .iter()
        .find(|(names, _)| names.contains(&base))
        .map(|(_, url)| *url)
}

/// Adres açılabilir mi: yalnızca https, kimlik bilgisi yok, boşluk yok.
pub fn is_safe_url(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else {
        return false;
    };
    let host = host_of(rest);
    !host.is_empty()
        && !host.contains('@')
        && host
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-' || c == ':')
        && !url
            .chars()
            .any(|c| c.is_whitespace() || c.is_control() || c == '"')
}

/// Alan adı güvenilir listede mi (alt alan adları dahil)?
pub fn is_trusted(url: &str) -> bool {
    let Some(rest) = url.strip_prefix("https://") else {
        return false;
    };
    let host = host_of(rest).to_ascii_lowercase();
    let host = host.split(':').next().unwrap_or("");
    TRUSTED_DOMAINS
        .iter()
        .any(|d| host == *d || host.ends_with(&format!(".{d}")))
}

fn host_of(rest: &str) -> &str {
    rest.split(['/', '?', '#']).next().unwrap_or("")
}

/// Arama motoru: (site adları, arama adresi öneki).
const SEARCH: &[(&[&str], &str)] = &[
    (
        &["google", "internet", "internette", "web"],
        "https://www.google.com/search?q=",
    ),
    (
        &["youtube", "yutup"],
        "https://www.youtube.com/results?search_query=",
    ),
    (
        &["vikipedi", "wikipedia"],
        "https://tr.wikipedia.org/w/index.php?search=",
    ),
    (
        &["haritalar", "harita", "google haritalar"],
        "https://www.google.com/maps/search/",
    ),
];

/// "<site>'da/de/ta/te <sorgu> ara|aç|bul" → arama adresi. Site belirtilmezse
/// ("hava durumu ara") Google kullanılır. `chrome'da` gibi tarayıcı adı
/// başta olabilir; [`browser_in`] ile ayrıca okunur.
pub fn search_url(goal: &str) -> Option<String> {
    let norm = normalize(goal);
    let mut words: Vec<&str> = norm.split(' ').collect();
    let verb = words.pop()?;
    if !["ara", "arat", "bul", "aç", "oynat", "göster"].contains(&verb) {
        return None;
    }
    // Baştaki tarayıcı adını at ("chrome'da", "edge'de").
    let had_browser = words.len() > 1
        && words
            .first()
            .is_some_and(|w| browser_word(w).is_some_and(|b| b != "browser"));
    if had_browser {
        words.remove(0);
    }
    let first = *words.first()?;
    let base = first.split('\'').next().unwrap_or(first);
    let located = first.contains('\'') || strip_locative(first).is_some();
    let engine = SEARCH.iter().find(|(names, _)| {
        names
            .iter()
            .any(|n| *n == base || strip_locative(first) == Some(n))
    });
    let (engine, query_words): (&str, &[&str]) = match engine {
        Some((_, prefix)) if located => (prefix, &words[1..]),
        // Site adı yok: yalnızca tarayıcı açıkça istendiyse Google'da ara
        // ("Aziz'i ara" bir arama sorgusu değildir).
        _ if had_browser && (verb == "ara" || verb == "arat") => (SEARCH[0].1, &words[..]),
        _ => return None,
    };
    // "tübitak diye arat": "diye" sorgunun parçası değil.
    let query_words = match query_words {
        [rest @ .., "diye"] => rest,
        all => all,
    };
    if query_words.is_empty() || query_words.len() > 8 {
        return None;
    }
    // "hava durumu ara ve ilk sonucu aç": arama yalnızca ilk adım, modele gider.
    let then = |w: &[&str]| {
        w[1] == "ve"
            && ["ara", "arat", "bul", "aç", "oynat", "göster", "gir", "git"].contains(&w[0])
    };
    if query_words.windows(2).any(then)
        || query_words
            .iter()
            .any(|w| ["sonra", "ara", "arat", "arayıp", "bulup", "açıp", "girip"].contains(w))
    {
        return None;
    }
    // "Çanakkale Savaşı'nı arat": belirtme eki sorgunun parçası değil.
    let query = query_words.join(" ");
    let query = match query.rsplit_once(['\'', '’']) {
        Some((
            q,
            "ı" | "i" | "u" | "ü" | "yı" | "yi" | "yu" | "yü" | "nı" | "ni" | "nu" | "nü",
        )) => q,
        _ => &query,
    };
    Some(format!("{engine}{}", encode_query(query)))
}

fn strip_locative(word: &str) -> Option<&str> {
    ["da", "de", "ta", "te", "nda", "nde"]
        .iter()
        .find_map(|s| word.strip_suffix(s))
        .filter(|b| !b.is_empty())
}

/// Sözcük bir tarayıcı adı mı ("chrome'da", "tarayıcıda")? `browser` = genel.
pub fn browser_word(word: &str) -> Option<&'static str> {
    let base = word.split('\'').next().unwrap_or(word);
    let base = strip_locative(base).unwrap_or(base);
    match base {
        "chrome" | "google chrome" => Some("chrome"),
        "edge" | "msedge" => Some("msedge"),
        "tarayıcı" | "internet" => Some("browser"),
        _ => None,
    }
}

/// Görevde açıkça bir tarayıcı adı geçiyorsa onun uygulama anahtarı.
pub fn browser_in(goal: &str) -> Option<&'static str> {
    normalize(goal)
        .split(' ')
        .find_map(|w| browser_word(w).filter(|b| *b != "browser"))
}

/// URL sorgu bileşeni için yüzde kodlama (boşluk → `+`).
pub fn encode_query(q: &str) -> String {
    let mut out = String::new();
    for b in q.bytes() {
        match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => {
                out.push(b as char)
            }
            b' ' => out.push('+'),
            _ => out.push_str(&format!("%{b:02X}")),
        }
    }
    out
}

/// Ekranda giriş/oturum açma formu var mı? Varsa ajan burada durur.
pub fn looks_like_login(texts: &[&str]) -> bool {
    let blob = texts.join(" ").to_lowercase();
    let login = [
        "giriş yap",
        "oturum aç",
        "şifre",
        "parola",
        "e-devlet şifresi",
        "sign in",
        "password",
    ];
    login.iter().filter(|w| blob.contains(*w)).count() >= 2
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn resolves_sites_with_turkish_suffixes() {
        assert_eq!(resolve("e-Devlet'e"), Some("https://www.turkiye.gov.tr"));
        assert_eq!(resolve("YouTube"), Some("https://www.youtube.com"));
        assert_eq!(resolve("MHRS"), Some("https://www.mhrs.gov.tr"));
        assert_eq!(resolve("bilinmeyen"), None);
    }

    #[test]
    fn only_plain_https_urls_are_safe() {
        assert!(is_safe_url("https://www.turkiye.gov.tr"));
        assert!(is_safe_url("https://www.google.com/search?q=a+b"));
        assert!(!is_safe_url("http://www.turkiye.gov.tr"));
        assert!(!is_safe_url("file:///C:/Windows"));
        assert!(!is_safe_url("https://user:pw@evil.example"));
        assert!(!is_safe_url("https://a b.com"));
        assert!(!is_safe_url("javascript:alert(1)"));
    }

    #[test]
    fn trusted_domains_include_subdomains_only() {
        assert!(is_trusted("https://giris.turkiye.gov.tr/Giris"));
        assert!(is_trusted("https://www.youtube.com/watch?v=1"));
        assert!(!is_trusted("https://turkiye.gov.tr.evil.example"));
        assert!(!is_trusted("https://evilyoutube.com"));
    }

    #[test]
    fn search_patterns_build_urls() {
        assert_eq!(
            search_url("Google'da Ankara Kalesi'ni arat").as_deref(),
            Some("https://www.google.com/search?q=ankara+kalesi")
        );
        assert_eq!(
            search_url("Google'da hava durumu ara").as_deref(),
            Some("https://www.google.com/search?q=hava+durumu")
        );
        assert_eq!(
            search_url("YouTube'da Barış Manço aç").as_deref(),
            Some("https://www.youtube.com/results?search_query=bar%C4%B1%C5%9F+man%C3%A7o")
        );
        assert_eq!(
            search_url("Chrome'da hava durumu ara").as_deref(),
            Some("https://www.google.com/search?q=hava+durumu")
        );
        assert_eq!(
            search_url("Chrome'da \"hava durumu\" diye arat").as_deref(),
            Some("https://www.google.com/search?q=hava+durumu")
        );
        assert_eq!(search_url("Chrome'da diye ara"), None);
        assert_eq!(search_url("not defterini aç"), None);
        assert_eq!(search_url("Aziz'i ara"), None);
        assert_eq!(search_url("hava durumu ara"), None);
        assert_eq!(search_url("ara"), None);
        for g in [
            "Google'da hava durumu ara ve ilk sonucu aç",
            "YouTube'da Tarkan ara ilk videoyu aç",
            "YouTube'a gir ve Tarkan ara",
        ] {
            assert_eq!(search_url(g), None, "{g}");
        }
    }

    #[test]
    fn browser_name_is_read() {
        assert_eq!(browser_in("Chrome'da e-Devlet'i aç"), Some("chrome"));
        assert_eq!(browser_in("e-Devlet'e gir"), None);
    }

    #[test]
    fn login_screens_are_detected() {
        assert!(looks_like_login(&[
            "T.C. Kimlik No",
            "e-Devlet Şifresi",
            "Giriş Yap"
        ]));
        assert!(!looks_like_login(&["Hava durumu", "Ara"]));
    }
}
