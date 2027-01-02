//! KVKK / PII maskeleme. API'ye gönderilen metin, loglara yazılan metin ve
//! denetim kayıtları bu modül üzerinden geçirilir.
//!
//! Kapsanan desenler: TCKN (kontrol basamağı doğrulamalı), IBAN (TR), kredi kartı
//! (Luhn doğrulamalı), e-posta, cep ve sabit telefon, sokak adresi, etiketli
//! ad soyad ("Ad Soyad: …", "Sayın …"), etiketli doğum tarihi, plaka, API anahtarı/parola eşleri.
//!
//! E-posta, telefon, adres ve ad numaralı bir etiketle değişir
//! (`[MASKELİ:ADRES-2]`). Model değeri görmez; etiketi bir dosyaya ya da
//! kutuya yazarsa gerçeği bu bilgisayarda yerine konur ([`restore`]).
//! Kimlik, kart, IBAN ve parola hiçbir zaman geri konmaz.

use std::sync::{Mutex, OnceLock};

use regex::Regex;

use crate::types::BBox;

/// Maskeleme kuralları: (açıklama, desen, yerine konacak metin).
fn rules() -> &'static Vec<(&'static str, Regex, &'static str)> {
    static RULES: OnceLock<Vec<(&'static str, Regex, &'static str)>> = OnceLock::new();
    RULES.get_or_init(|| {
        vec![
            // API anahtarları (NVIDIA nvapi-, OpenAI sk-, genel anahtar eşleri)
            (
                "api_key",
                Regex::new(r"(?i)\bnvapi-[A-Za-z0-9_-]{8,}\b").expect("geçerli desen"),
                "[MASKELİ:API_ANAHTARI]",
            ),
            (
                "api_key",
                Regex::new(r"(?i)\b(sk|pk|ghp|gho|xoxb|AKIA)[-_][A-Za-z0-9_-]{16,}\b")
                    .expect("geçerli desen"),
                "[MASKELİ:API_ANAHTARI]",
            ),
            (
                "api_key",
                Regex::new(r#"(?i)\b(api[_-]?key|apikey|token|secret|password|parola|şifre)\s*[:=]\s*[\"']?[^\s\"',;]{6,}"#)
                    .expect("geçerli desen"),
                "$1=[MASKELİ]",
            ),
            // IBAN (TR + 24 rakam; bitişik ya da dörderli boşluklu)
            (
                "iban",
                Regex::new(r"\bTR\d{2}(?: ?\d{4}){5} ?\d{2}\b").expect("geçerli desen"),
                "[MASKELİ:IBAN]",
            ),
            // E-posta
            (
                "email",
                Regex::new(r"\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}\b")
                    .expect("geçerli desen"),
                "EPOSTA",
            ),
            // Cep telefonu (TR). Soldaki sınır, uzun sayıların (kart, kargo no) ortasını kesmesin diye.
            (
                "phone",
                Regex::new(r"(?:(?:\+|\b00)90[\s.-]?|\b0[\s.-]?|\b)\(?5\d{2}\)?[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}\b")
                    .expect("geçerli desen"),
                "TELEFON",
            ),
            // Sabit telefon: 0212 555 11 22, (0312) 555 11 22, +90 232 …
            (
                "phone",
                Regex::new(r"(?:\(0[2348]\d{2}\)|(?:\+|\b00)90[\s.-]?\(?[2348]\d{2}\)?|\b0[\s.-]?\(?[2348]\d{2}\)?)[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}\b")
                    .expect("geçerli desen"),
                "TELEFON",
            ),
            // Sokak adresi: "Lale Mah. Karanfil Sokak No: 12 Daire 3".
            (
                "address",
                Regex::new(r"(?:\p{Lu}[\p{L}\d.]*[ \t]+|\d+\.?[ \t]+){1,4}(?i:mahalles[iİ]|mah|sokak|sokağ[ıI]|sok|sk|caddes[iİ]|cadde|cad|cd|bulvar[ıI]|blv)\b\.?[^\n|]{0,60}?(?i:\bno)\s*[:.]?\s*\d+[A-Za-z]?(?:\s*[/,-]?\s*(?i:da[iİ]re|d|kat|k|[iİ]ç kap[ıI] no)\s*[:.]?\s*\d+|\s*/\s*\d+)*")
                    .expect("geçerli desen"),
                "ADRES",
            ),
            // Etiketli ad: yalnızca etiketin ardındaki sözcükler maskelenir.
            (
                "name",
                Regex::new(r"((?i:ad[ıiİ]?\s*(?:ve\s+)?soyad[ıiİ]?|[iİ]s[iİ]m\s+soy[iİ]s[iİ]m|müşter[iİ](?:\s+ad[ıiİ])?|hasta(?:\s+ad[ıiİ])?|al[ıI]c[ıI](?:\s+ad[ıiİ])?|gönderen)\s*:\s*|\b(?i:say[ıI]n)\s+)((?:\p{Lu}[\p{L}.]+)(?:[ \t]+\p{Lu}[\p{L}.]+){1,3})")
                    .expect("geçerli desen"),
                "AD",
            ),
            // Kredi kartı: 13-16 hane, boşluk/tire ile ayrılabilir (Luhn ayrıca doğrulanır)
            (
                "card",
                Regex::new(r"\b(?:\d[ -]?){12,15}\d\b").expect("geçerli desen"),
                "[MASKELİ:KART]",
            ),
            // TCKN: 11 hane (mod kontrolü ayrıca doğrulanır)
            (
                "tckn",
                Regex::new(r"\b(?:\d{11}|\d{3} \d{3} \d{3} \d{2})\b").expect("geçerli desen"),
                "[MASKELİ:TCKN]",
            ),
            // Etiketli doğum tarihi: "Doğum Tarihi: 12.03.1950", "doğum tarihim 12 Mart 1950".
            (
                "birth",
                Regex::new(r"((?i:do[ğĞ]um\s+(?:tar[iİ]h[iİ]|g[üÜ]n[üÜ])\p{L}{0,3}|\bd\.\s*tar[iİ]h[iİ])\s*[:\-]?\s*)(\d{1,2}[./-]\d{1,2}[./-]\d{4}|\d{1,2}[ \t]+\p{L}{3,7}[ \t]+\d{4}|\d{4}-\d{2}-\d{2})\b")
                    .expect("geçerli desen"),
                "DOGUM",
            ),
            // Plaka (il kodu, harf ve rakam sayısı ayrıca doğrulanır)
            (
                "plate",
                Regex::new(r"\b(?:0[1-9]|[1-7]\d|8[01])[ -]?([A-Z]{1,3})[ -]?(\d{2,5})\b")
                    .expect("geçerli desen"),
                "PLAKA",
            ),
        ]
    })
}

/// Geri konabilen değerler: (tür, değer). Yalnızca bellekte durur, diske ve
/// modele gitmez; program kapanınca silinir.
static HIDDEN: Mutex<Vec<(&'static str, String)>> = Mutex::new(Vec::new());
/// Sınıra gelince yeni değerler numarasız maskelenir.
const MAX_HIDDEN: usize = 2000;

fn hide(kind: &'static str, value: &str) -> String {
    let Ok(mut all) = HIDDEN.lock() else {
        return format!("[MASKELİ:{kind}]");
    };
    let known = all.iter().position(|(k, v)| *k == kind && v == value);
    match known {
        Some(i) => format!("[MASKELİ:{kind}-{}]", i + 1),
        None if all.len() < MAX_HIDDEN => {
            all.push((kind, value.to_string()));
            format!("[MASKELİ:{kind}-{}]", all.len())
        }
        None => format!("[MASKELİ:{kind}]"),
    }
}

/// `[MASKELİ:ADRES-2]` etiketlerinin yerine gerçek değeri koyar. Bilinmeyen
/// etiket olduğu gibi kalır.
pub fn restore(text: &str) -> String {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| {
        Regex::new(r"\[MASKELİ:(EPOSTA|TELEFON|ADRES|AD|DOGUM|PLAKA)-(\d+)\]")
            .expect("geçerli desen")
    });
    let all = HIDDEN.lock().map(|h| h.clone()).unwrap_or_default();
    re.replace_all(text, |c: &regex::Captures| {
        c[2].parse::<usize>()
            .ok()
            .and_then(|n| all.get(n.checked_sub(1)?))
            .filter(|(kind, _)| *kind == &c[1])
            .map_or_else(|| c[0].to_string(), |(_, v)| v.clone())
    })
    .into_owned()
}

/// Görüntüden okunan bir satırda kişisel veri taşıyan bölümler (bayt
/// aralığı). OCR rakamı yanlış okuyabildiği için kontrol basamağı aranmaz ve
/// O, I, l rakam yerine geçer: 9 ve daha uzun her numara, `@` taşıyan her
/// sözcük (ikiye bölünmüşse önceki parçası da) ve "Ad Soyad"ın ardı karartılır.
pub fn image_spans(line: &str) -> Vec<(usize, usize)> {
    static LOOSE: OnceLock<[Regex; 3]> = OnceLock::new();
    let [number, email, name] = LOOSE.get_or_init(|| {
        [
            r"(?:\bTR\S{0,2} ?|\b[Oo] ?)?[(+]*[\dOoIl](?:[ ()-]{0,2}[\dOoIl]){8,}",
            r"(?:[\w.+-]+ \S{0,4}|\S*)@\S+(?:\s?\.\s?\w+)*",
            r"(?i:ad[ıiİ]?\s*soyad[ıiİ]?)\s*[:;.]?\s*(\S+(?:\s+\S+){1,3})",
        ]
        .map(|p| Regex::new(p).expect("geçerli desen"))
    });
    static DATE: OnceLock<Regex> = OnceLock::new();
    // İkincisi: noktaları okunamamış "25.01.2026 20:18".
    let date = DATE.get_or_init(|| {
        Regex::new(r"^(?:\d{4}-\d{2}-\d{2}\b|\d{8} \d\d$)").expect("geçerli desen")
    });
    let is_date = |m: &regex::Match| {
        date.is_match(m.as_str()) && (m.as_str().contains('-') || line[m.end()..].starts_with(':'))
    };
    let mut out: Vec<(usize, usize)> = number
        .find_iter(line)
        .filter(|m| !is_date(m) && m.as_str().bytes().filter(u8::is_ascii_digit).count() >= 8)
        .chain(email.find_iter(line))
        .chain(name.captures_iter(line).filter_map(|c| c.get(1)))
        .map(|m| (m.start(), m.end()))
        .collect();
    for (kind, re, _) in rules() {
        for c in re.captures_iter(line) {
            let m = match *kind {
                "card" | "tckn" => continue,
                "name" | "birth" => c.get(2),
                "plate" if !is_plate(&c[1], &c[2]) => continue,
                _ => c.get(0),
            };
            // Görüntüde "istiklal Mah. … No: 1 1 Daire I" okunabiliyor: adres,
            // önündeki etiketten (yoksa satır başından) satır sonuna dek kapanır.
            out.extend(m.map(|m| match *kind {
                "address" => (
                    line[..m.start()].rfind(": ").map_or(0, |i| i + 2),
                    line.len(),
                ),
                _ => (m.start(), m.end()),
            }));
        }
    }
    out
}

/// Cihazda okunan satırlarda (sözcük, yeri) karartılacak bölgeler.
pub fn personal_boxes(lines: &[Vec<(String, BBox)>]) -> Vec<BBox> {
    let mut boxes = Vec::new();
    for line in lines {
        let text = line
            .iter()
            .map(|(w, _)| w.as_str())
            .collect::<Vec<_>>()
            .join(" ");
        let spans = image_spans(&text);
        if let Some(b) = unread_email(&text, line, &spans) {
            boxes.push(b);
        }
        for (a, b) in spans {
            // Sözcükler arasındaki boşluk da kapanır: tek bant.
            let mut band: Option<BBox> = None;
            let mut at = 0;
            for (word, w) in line {
                let (from, to) = (at, at + word.len());
                at = to + 1;
                if a >= to || from >= b {
                    continue;
                }
                band = Some(band.map_or(*w, |s| {
                    let (x, y) = (s.x.min(w.x), s.y.min(w.y));
                    let right = (s.x + s.w).max(w.x + w.w);
                    let bottom = (s.y + s.h).max(w.y + w.h);
                    BBox::new(x, y, right - x, bottom - y)
                }));
            }
            boxes.extend(band);
        }
    }
    boxes
}

/// "E-posta:" etiketi okunup yanındaki adres okunamadıysa etiketin sağı.
fn unread_email(text: &str, line: &[(String, BBox)], spans: &[(usize, usize)]) -> Option<BBox> {
    static LABEL: OnceLock<Regex> = OnceLock::new();
    let label = LABEL
        .get_or_init(|| {
            Regex::new(r"(?i:\be[- ]?(?:posta|ma[iıİ]l))(?i:\s+adres\p{L}*)?\s*[:;]")
                .expect("geçerli desen")
        })
        .find(text)?;
    if spans.iter().any(|(_, b)| *b > label.end()) {
        return None;
    }
    let mut at = 0;
    let (mut left, mut right) = (None, 0.0f64);
    for (word, w) in line {
        let to = at + word.len();
        if at < label.end() {
            left = Some(BBox::new(w.x + w.w, w.y, 0.0, w.h));
        }
        right = right.max(w.x + w.w);
        at = to + 1;
    }
    let l = left?;
    // Adres sığacak kadar; kare dışı kırpılır.
    let width = (right - l.x).max(l.h * 20.0);
    Some(BBox::new(l.x, l.y, width, l.h))
}

/// 12 haneli kargo numarası ve ardından gelen kısa sayı kart değildir.
fn is_card(digits: &str) -> bool {
    let groups: Vec<usize> = digits.split([' ', '-']).map(str::len).collect();
    let parcel = matches!(groups[..], [12, 1..=2] | [1..=2, 12]);
    !parcel && luhn_check(digits)
}

/// Eşleşmenin hemen ardında para birimi var mı? ("25 KG 150 TL" plaka değildir.)
fn is_price(rest: &str) -> bool {
    let rest = rest.trim_start_matches([' ', '\u{a0}']);
    rest.starts_with('₺')
        || rest
            .strip_prefix("TL")
            .is_some_and(|r| !r.starts_with(|c: char| c.is_alphanumeric()))
}

/// Plakada harf arttıkça rakam azalır; "16 GB 512" ve "31 DEC 2026" plaka değildir.
fn is_plate(letters: &str, digits: &str) -> bool {
    const NOT: &[&str] = &[
        "TL", "USD", "EUR", "TRY", "GHZ", "MHZ", "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL",
        "AUG", "SEP", "OCT", "NOV", "DEC", "OCA", "NIS", "HAZ", "TEM", "EYL", "EKI", "KAS", "ARA",
    ];
    let memory = ["GB", "MB", "KB", "TB"].contains(&letters)
        && ["128", "256", "512", "1024", "2048"].contains(&digits);
    let count = match letters.len() {
        1 => 4..=5,
        2 => 3..=5,
        _ => 2..=4,
    };
    count.contains(&digits.len()) && !memory && !NOT.contains(&letters)
}

/// TCKN algoritmik doğrulaması (1. hane ≠ 0, 10. ve 11. hane checksum).
pub fn is_valid_tckn(digits: &str) -> bool {
    let bytes = digits.as_bytes();
    if bytes.len() != 11 || bytes[0] == b'0' {
        return false;
    }
    // İşaretli: tek hanelerin 7 katı, çiftlerin toplamından küçük olabilir.
    let d: Vec<i32> = bytes.iter().map(|b| (b - b'0') as i32).collect();
    let sum_odd: i32 = d[0] + d[2] + d[4] + d[6] + d[8];
    let sum_even: i32 = d[1] + d[3] + d[5] + d[7];
    let d9 = (sum_odd * 7 - sum_even).rem_euclid(10);
    if d9 != d[9] {
        return false;
    }
    let total: i32 = d.iter().take(10).sum();
    total.rem_euclid(10) == d[10]
}

/// Luhn doğrulaması (kredi kartı).
pub fn luhn_check(digits: &str) -> bool {
    let nums: Vec<u32> = digits
        .bytes()
        .filter_map(|b| b.checked_sub(b'0'))
        .map(|b| b as u32)
        .collect();
    if nums.len() < 13 {
        return false;
    }
    let mut sum = 0u32;
    for (i, n) in nums.iter().rev().enumerate() {
        if i % 2 == 1 {
            let doubled = n * 2;
            sum += if doubled > 9 { doubled - 9 } else { doubled };
        } else {
            sum += n;
        }
    }
    sum % 10 == 0
}

/// Metindeki PII'yi maskele. Loglara ve API'ye gitmeden önce çağrılır.
pub fn mask_text(input: &str) -> String {
    let mut out = input.to_string();
    for (kind, re, replacement) in rules() {
        let before = std::mem::take(&mut out);
        out = re
            .replace_all(&before, |caps: &regex::Captures| {
                let matched = caps.get(0).map(|m| m.as_str()).unwrap_or("");
                match *kind {
                    "tckn" if !is_valid_tckn(&matched.replace(' ', "")) => matched.to_string(),
                    "phone" | "email" | "address" => hide(replacement, matched),
                    "plate"
                        if !is_plate(&caps[1], &caps[2])
                            || is_price(&before[caps.get(0).map_or(0, |m| m.end())..]) =>
                    {
                        matched.to_string()
                    }
                    "plate" => hide(replacement, matched),
                    "name" | "birth" => {
                        let part = |i| caps.get(i).map_or("", |m| m.as_str());
                        format!("{}{}", part(1), hide(replacement, part(2)))
                    }
                    "card" if !is_card(matched) => matched.to_string(),
                    _ => {
                        // Gruplu desenlerde $1 korunur ("api_key=[MASKELİ]").
                        if replacement.contains("$1") {
                            let first = caps.get(1).map(|m| m.as_str()).unwrap_or("");
                            replacement.replace("$1", first)
                        } else {
                            replacement.to_string()
                        }
                    }
                }
            })
            .into_owned();
    }
    out
}

/// Maskeleme yapıp yapılmadığını raporlar (denetim için).
pub fn mask_with_report(input: &str) -> (String, Vec<&'static str>) {
    let mut kinds = Vec::new();
    for (kind, re, _) in rules() {
        if re.is_match(input) {
            match *kind {
                "tckn" => {
                    let all_valid = re
                        .find_iter(input)
                        .all(|m| is_valid_tckn(&m.as_str().replace(' ', "")));
                    if all_valid {
                        kinds.push(*kind);
                    }
                }
                "card" => {
                    let all_valid = re.find_iter(input).all(|m| is_card(m.as_str()));
                    if all_valid {
                        kinds.push(*kind);
                    }
                }
                "plate" => {
                    let end = |c: &regex::Captures| c.get(0).map_or(0, |m| m.end());
                    if re
                        .captures_iter(input)
                        .any(|c| is_plate(&c[1], &c[2]) && !is_price(&input[end(&c)..]))
                    {
                        kinds.push(*kind);
                    }
                }
                other => kinds.push(other),
            }
        }
    }
    (mask_text(input), kinds)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tckn_checksum_valid_known_number() {
        // Yaygın test numarası: 10000000146 (geçerli checksum)
        assert!(is_valid_tckn("10000000146"));
        assert!(!is_valid_tckn("10000000147"));
        assert!(!is_valid_tckn("00000000146"));
    }

    #[test]
    fn masks_plates_and_labelled_birth_dates() {
        for (text, kind) in [
            ("Araç 34 ABC 123 geldi", "PLAKA"),
            ("06 A 1234", "PLAKA"),
            ("35BC4567", "PLAKA"),
            ("Doğum Tarihi: 12.03.1950", "DOGUM"),
            ("DOĞUM TARİHİ 1950-03-12", "DOGUM"),
            ("doğum tarihim 12 Mart 1950", "DOGUM"),
        ] {
            let masked = mask_text(text);
            assert!(masked.contains(&format!("[MASKELİ:{kind}-")), "{masked}");
            assert_eq!(restore(&masked), text);
        }
        for text in [
            "16 GB 512 GB",
            "31 DEC 2026",
            "50 TL 250",
            "Tarih: 12.03.2026",
            "34 ABC 12345",
            "90 ABC 123",
            "Doğum günü kutlaması 14.00",
        ] {
            assert_eq!(mask_text(text), text);
        }
    }

    #[test]
    fn masks_valid_tckn_only() {
        let masked = mask_text("TCKN 10000000146 kişiye ait");
        assert!(masked.contains("[MASKELİ:TCKN]"));
        assert!(!masked.contains("10000000146"));
        // Geçersiz 11 haneli sayı maskelenmez (yanlış pozitif önlenir)
        let keep = mask_text("sipariş 12345678901");
        assert!(keep.contains("12345678901"));
    }

    #[test]
    fn masks_email_iban_phone() {
        let m = mask_text("a.b@example.com TR330006100519786457841323 532 123 45 67");
        assert!(m.contains("[MASKELİ:EPOSTA"));
        assert!(m.contains("[MASKELİ:IBAN]"));
        assert!(m.contains("[MASKELİ:TELEFON"));
    }

    #[test]
    fn hidden_values_come_back_only_on_this_computer() {
        let text = "Adres: Lale Mah. Karanfil Sokak No: 12 Daire 3, tel 0212 555 11 22";
        let m = mask_text(text);
        assert!(m.contains("ADRES-") && m.contains("TELEFON-"), "{m}");
        assert!(!m.contains("Karanfil") && !m.contains("555"), "{m}");
        assert_eq!(restore(&m), text);
        // Aynı değer aynı etiketi alır.
        assert_eq!(mask_text(text), m);
        let m = mask_text("Ad Soyad: Ayşe Yılmaz\nSayın Mehmet Çelik, hoş geldiniz");
        assert!(
            m.starts_with("Ad Soyad: [MASKELİ:AD-") && m.contains("hoş geldiniz"),
            "{m}"
        );
        assert!(!m.contains("Yılmaz") && !m.contains("Çelik"), "{m}");
        let id = mask_text("TC 100 000 001 46");
        assert_eq!(id, "TC [MASKELİ:TCKN]");
        assert_eq!(restore(&id), id);
        assert_eq!(restore("[MASKELİ:ADRES-99999]"), "[MASKELİ:ADRES-99999]");
        for keep in [
            "Yeni mahalle fırını",
            "Oda No: 12",
            "Alıcı: seçilmedi",
            "Fatura no 0212",
        ] {
            assert_eq!(mask_text(keep), keep);
        }
    }

    #[test]
    fn numbers_read_from_an_image_are_covered_without_a_checksum() {
        for line in [
            "T.C. 12345678901",
            "Tel: 0 (532) 319 57 75",
            "4111 1111 1111 1112",
            "TR33 0006 1005 1978",
            "ayse@ornek. com",
            "Kayıt: 0424 280 OO 37",
            "Ad Soyadı Sevgi Şen",
        ] {
            assert!(!image_spans(line).is_empty(), "{line}");
        }
        for line in [
            "29.12.2026 14:30",
            "2026-12-29 14:30",
            "1.234.567,89 TL",
            "Sayfa 12",
            "Tarih: 25012026 20:18",
            "Oll Ill lOO kelime",
        ] {
            assert!(image_spans(line).is_empty(), "{line}");
        }
    }

    #[test]
    fn image_spans_reach_the_misread_start() {
        for (line, hidden) in [
            (
                "Kayıt: TRII 2881 6076 1910 8664 6417 46",
                "TRII 2881 6076 1910 8664 6417 46",
            ),
            (
                "E-posta: zeynep_kl 49@okul.edu.tr",
                "zeynep_kl 49@okul.edu.tr",
            ),
            (
                "Kayıt: istiklal Mah- Çınar Sok- No: 1 1 Daire I",
                "istiklal Mah- Çınar Sok- No: 1 1 Daire I",
            ),
            ("Kayıt: O (506) 374 51", "O (506) 374 51"),
            ("Bana ayse.demir@okul.edu.tr yaz", "ayse.demir@okul.edu.tr"),
        ] {
            let spans = image_spans(line);
            let start = spans.iter().map(|s| s.0).min().unwrap();
            let end = spans.iter().map(|s| s.1).max().unwrap();
            assert_eq!(&line[start..end], hidden);
        }
    }

    #[test]
    fn image_boxes_cover_the_gaps_and_a_misread_leading_zero() {
        let line: Vec<(String, BBox)> = "Kayıt: O (532) 390 14 69 TL"
            .split(' ')
            .enumerate()
            .map(|(i, w)| (w.to_string(), BBox::new(i as f64 * 50.0, 10.0, 40.0, 20.0)))
            .collect();
        let boxes = personal_boxes(&[line]);
        assert!(boxes.iter().any(|b| (b.x, b.w) == (50.0, 240.0)));
        assert!(boxes.iter().all(|b| b.x >= 50.0 && b.x + b.w <= 290.0));
    }

    /// Tek hanelerin 7 katı çiftlerin toplamından küçükse taşma olurdu.
    #[test]
    fn a_low_first_digit_sum_does_not_overflow() {
        assert!(!is_valid_tckn("19090909000"));
        assert_eq!(mask_text("no 19090909000"), "no 19090909000");
    }

    /// 26 Aralık 2026 ölçümünde kaçan yazılışlar (bench/results/maskeleme).
    #[test]
    fn masks_formats_missed_by_the_first_measurement() {
        for (text, want) in [
            // İlk 10 hanenin toplamı 10'dan büyük: 11. hane toplamın birler basamağıdır.
            ("no 11435126586", "no [MASKELİ:TCKN]"),
            ("TR33 0006 1005 1978 6457 8413 23", "[MASKELİ:IBAN]"),
            ("0(530) 776 79 57", "[MASKELİ:TELEFON"),
            ("0 (532) 319 57 75", "[MASKELİ:TELEFON"),
            ("0555 000 00 00", "[MASKELİ:TELEFON"),
            ("+90 555 000 00 00", "[MASKELİ:TELEFON"),
            ("5829365301234567", "5829365301234567"),
            ("kargo 335301234567", "kargo 335301234567"),
        ] {
            let got = mask_text(text);
            // Telefon numaralı etiket alır: "[MASKELİ:TELEFON-1]".
            let same = got.starts_with(want) && (want.ends_with("TELEFON") || got == want);
            assert!(same, "{text} → {got}");
        }
    }

    #[test]
    fn masks_api_keys() {
        let m = mask_text("anahtar nvapi-XXXXXXXXXXXXXXXXXXXXXXXX-ÖRNEK");
        assert!(m.contains("[MASKELİ:API_ANAHTARI]"));
        assert!(!m.contains("nvapi-XXXXXX"));
    }

    #[test]
    fn luhn() {
        assert!(luhn_check("4111111111111111"));
        assert!(!luhn_check("4111111111111112"));
    }

    #[test]
    fn capital_turkish_letters_do_not_hide_a_label() {
        for t in [
            "LALE CADDESİ NO 5",
            "SAYIN AYŞE YILMAZ",
            "ALICI ADI: ALİ VELİ",
            "MÜŞTERİ: ALİ VELİ",
        ] {
            assert!(mask_text(t).contains("[MASKELİ:"), "{t}");
        }
    }

    #[test]
    fn prices_and_parcel_numbers_are_not_personal() {
        // 12 haneli numara ile yanındaki tek rakam birlikte Luhn'u tutturuyor.
        let twelve = "411111111111";
        let last = (0..10).find(|d| luhn_check(&format!("{twelve}{d}")));
        let parcel = format!("Kargo {twelve} {} adet", last.unwrap());
        for t in [parcel.as_str(), "25 KG 150 TL", "40 AD 250₺"] {
            assert_eq!(mask_text(t), t);
            assert!(mask_with_report(t).1.is_empty(), "{t}");
        }
        // Gerçekler kaçmaz.
        for t in [
            "34 ABC 123 TLF",
            "Kart 4111 1111 1111 1111",
            "Kart 411111111111 1111",
        ] {
            assert!(mask_text(t).contains("[MASKELİ"), "{t}");
        }
    }

    #[test]
    fn an_unread_email_is_covered_from_its_label_on() {
        let word = |t: &str, x: f64, w: f64| (t.to_string(), BBox::new(x, 10.0, w, 20.0));
        // Değer hiç okunmadı ya da tanınmaz okundu.
        let none = vec![word("E-posta:", 50.0, 80.0)];
        let odd = vec![
            word("E-mail:", 50.0, 80.0),
            word("ayse(aornek", 140.0, 700.0),
        ];
        for (line, right) in [(none, 500.0), (odd, 840.0)] {
            let b = personal_boxes(&[line]);
            assert!(
                b.iter().any(|b| b.x <= 130.0 && b.x + b.w >= right),
                "{b:?}"
            );
        }
        // Okunan adres kendi yerinde kapanır; etiketsiz satıra dokunulmaz.
        let read = vec![word("E-posta:", 50.0, 80.0), word("a@b.co", 140.0, 60.0)];
        assert!(personal_boxes(&[read]).iter().all(|b| b.x >= 140.0));
        assert!(personal_boxes(&[vec![word("Konu:", 50.0, 80.0)]]).is_empty());
    }
}
