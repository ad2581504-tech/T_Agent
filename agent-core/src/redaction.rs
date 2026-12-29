//! KVKK / PII maskeleme. API'ye gönderilen metin, loglara yazılan metin ve
//! denetim kayıtları bu modül üzerinden geçirilir.
//!
//! Kapsanan desenler: TCKN (kontrol basamağı doğrulamalı), IBAN (TR), kredi kartı
//! (Luhn doğrulamalı), e-posta, cep telefonu, API anahtarı/parola eşleri.

use std::sync::OnceLock;

use regex::Regex;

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
                "[MASKELİ:EPOSTA]",
            ),
            // Cep telefonu (TR). Soldaki sınır, uzun sayıların (kart, kargo no) ortasını kesmesin diye.
            (
                "phone",
                Regex::new(r"(?:(?:\+|\b00)90[\s.-]?|\b0[\s.-]?|\b)\(?5\d{2}\)?[\s.-]?\d{3}[\s.-]?\d{2}[\s.-]?\d{2}\b")
                    .expect("geçerli desen"),
                "[MASKELİ:TELEFON]",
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
                Regex::new(r"\b\d{11}\b").expect("geçerli desen"),
                "[MASKELİ:TCKN]",
            ),
        ]
    })
}

/// TCKN algoritmik doğrulaması (1. hane ≠ 0, 10. ve 11. hane checksum).
pub fn is_valid_tckn(digits: &str) -> bool {
    let bytes = digits.as_bytes();
    if bytes.len() != 11 || bytes[0] == b'0' {
        return false;
    }
    let d: Vec<u32> = bytes.iter().map(|b| (b - b'0') as u32).collect();
    let sum_odd: u32 = d[0] + d[2] + d[4] + d[6] + d[8];
    let sum_even: u32 = d[1] + d[3] + d[5] + d[7];
    let d9 = (sum_odd * 7 - sum_even).rem_euclid(10);
    if d9 != d[9] {
        return false;
    }
    let total: u32 = d.iter().take(10).sum();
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
        out = re
            .replace_all(&out, |caps: &regex::Captures| {
                let matched = caps.get(0).map(|m| m.as_str()).unwrap_or("");
                match *kind {
                    "tckn" if !is_valid_tckn(matched) => matched.to_string(),
                    "card" if !luhn_check(matched) => matched.to_string(),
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
                    let all_valid = re.find_iter(input).all(|m| is_valid_tckn(m.as_str()));
                    if all_valid {
                        kinds.push(*kind);
                    }
                }
                "card" => {
                    let all_valid = re.find_iter(input).all(|m| luhn_check(m.as_str()));
                    if all_valid {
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
        assert!(m.contains("[MASKELİ:EPOSTA]"));
        assert!(m.contains("[MASKELİ:IBAN]"));
        assert!(m.contains("[MASKELİ:TELEFON]"));
    }

    /// 26 Aralık 2026 ölçümünde kaçan yazılışlar (bench/results/maskeleme).
    #[test]
    fn masks_formats_missed_by_the_first_measurement() {
        for (text, want) in [
            // İlk 10 hanenin toplamı 10'dan büyük: 11. hane toplamın birler basamağıdır.
            ("no 11435126586", "no [MASKELİ:TCKN]"),
            (
                "TR33 0006 1005 1978 6457 8413 23",
                "[MASKELİ:IBAN]",
            ),
            ("0(530) 776 79 57", "[MASKELİ:TELEFON]"),
            ("0 (532) 319 57 75", "[MASKELİ:TELEFON]"),
            ("0555 000 00 00", "[MASKELİ:TELEFON]"),
            ("+90 555 000 00 00", "[MASKELİ:TELEFON]"),
            ("5829365301234567", "5829365301234567"),
            ("kargo 335301234567", "kargo 335301234567"),
        ] {
            assert_eq!(mask_text(text), want, "{text}");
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
}
