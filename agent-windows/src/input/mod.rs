//! Girdi enjeksiyonu: tuş adı → VK eşlemesi (platform bağımsız) ve
//! Windows yürütücü.
//!
//! Tuş eşlemesi saflıkta tutulur ki Linux üzerinde de birim testiyle
//! doğrulansın (Türkçe planlayıcı çıktıları dahil).

#[cfg(windows)]
pub mod executor;

#[cfg(windows)]
pub use executor::WindowsExecutor;

/// Windows sanal tuş kodları (VK_*). Windows kütüphanesinden bağımsız
/// tutulmuştur; `executor` bunları `VIRTUAL_KEY(vk)`ye çevirir.
pub mod vk {
    pub const CONTROL: u16 = 0x11;
    pub const SHIFT: u16 = 0x10;
    pub const MENU: u16 = 0x12; // Alt
    pub const LWIN: u16 = 0x5B;
    pub const RETURN: u16 = 0x0D;
    pub const ESCAPE: u16 = 0x1B;
    pub const TAB: u16 = 0x09;
    pub const SPACE: u16 = 0x20;
    pub const BACK: u16 = 0x08;
    pub const DELETE: u16 = 0x2E;
    pub const INSERT: u16 = 0x2D;
    pub const HOME: u16 = 0x24;
    pub const END: u16 = 0x23;
    pub const PRIOR: u16 = 0x21; // Page Up
    pub const NEXT: u16 = 0x22; // Page Down
    pub const LEFT: u16 = 0x25;
    pub const UP: u16 = 0x26;
    pub const RIGHT: u16 = 0x27;
    pub const DOWN: u16 = 0x28;
    pub const CAPITAL: u16 = 0x14; // Caps Lock
    pub const SNAPSHOT: u16 = 0x2C; // Print Screen
    pub const SCROLL: u16 = 0x91;
    pub const PAUSE: u16 = 0x13;
    pub const NUMLOCK: u16 = 0x90;
    pub const APPS: u16 = 0x5D; // Sağ tık menü tuşu
    pub const VOLUME_MUTE: u16 = 0xAD;
    pub const VOLUME_DOWN: u16 = 0xAE;
    pub const VOLUME_UP: u16 = 0xAF;
    pub const MEDIA_PLAY_PAUSE: u16 = 0xB3;
    pub const MEDIA_NEXT_TRACK: u16 = 0xB0;
    pub const MEDIA_PREV_TRACK: u16 = 0xB1;
    pub const F1: u16 = 0x70;
    pub const OEM_1: u16 = 0xBA; // ;:
    pub const OEM_PLUS: u16 = 0xBB; // =+
    pub const OEM_COMMA: u16 = 0xBC; // ,<
    pub const OEM_MINUS: u16 = 0xBD; // -_
    pub const OEM_PERIOD: u16 = 0xBE; // .>
    pub const OEM_2: u16 = 0xBF; // /?
    pub const OEM_3: u16 = 0xC0; // `~
    pub const OEM_4: u16 = 0xDB; // [{
    pub const OEM_5: u16 = 0xDC; // \|
    pub const OEM_6: u16 = 0xDD; // ]}
    pub const OEM_7: u16 = 0xDE; // '"
    pub const NUMPAD0: u16 = 0x60;

    /// Bir VK kodunun modifier (basılı tutulan) tuş olup olmadığı.
    pub fn is_modifier(vk: u16) -> bool {
        matches!(vk, CONTROL | SHIFT | MENU | LWIN)
    }
}

/// Tuş adını VK koduna çevirir. Kabul edilen biçimler:
/// İngilizce (`ctrl`, `enter`, `pageup`, `f5`, `a`, `1`, `;` …) ve
/// planlayıcı için Türkçe takma adlar (`giriş`, `esc`, `yukarı`, `sol` …).
///
/// Bilinmeyen tuş için `None`.
pub fn key_to_vk(key: &str) -> Option<u16> {
    let k = key.trim().to_lowercase();
    // "İ" Türkçe küçük harfi "i" + birleşik nokta (U+0307) üretir; onu at.
    let k: String = k.chars().filter(|c| *c != '\u{307}').collect();
    let k = k.as_str();
    Some(match k {
        "ctrl" | "control" | "kontrol" => vk::CONTROL,
        "shift" | "değiştir" => vk::SHIFT,
        "alt" | "option" => vk::MENU,
        "win" | "meta" | "super" | "windows" | "pencere" => vk::LWIN,
        "enter" | "return" | "ret" | "giriş" | "gonder" => vk::RETURN,
        "esc" | "escape" | "kaç" | "kac" => vk::ESCAPE,
        "tab" | "sekme" => vk::TAB,
        "space" | "boşluk" | "bosluk" => vk::SPACE,
        "backspace" | "geri" | "geri sil" => vk::BACK,
        "delete" | "del" | "sil" => vk::DELETE,
        "insert" | "ins" | "ekle" => vk::INSERT,
        "home" | "başlangıç" | "baslangic" => vk::HOME,
        "end" | "son" => vk::END,
        "pageup" | "pgup" | "yukarı sayfa" | "yukari sayfa" => vk::PRIOR,
        "pagedown" | "pgdn" | "aşağı sayfa" | "asagi sayfa" => vk::NEXT,
        "up" | "yukarı" | "yukari" => vk::UP,
        "down" | "aşağı" | "asagi" => vk::DOWN,
        "left" | "sol" => vk::LEFT,
        "right" | "sağ" | "sag" => vk::RIGHT,
        "capslock" | "caps" | "büyük harf" | "buyuk harf" => vk::CAPITAL,
        "printscreen" | "prtsc" | "print" => vk::SNAPSHOT,
        "scrolllock" | "scroll" => vk::SCROLL,
        "pause" | "break" | "duraklat" => vk::PAUSE,
        "numlock" => vk::NUMLOCK,
        "menu" | "apps" | "context" | "menü" => vk::APPS,
        "volumeup" | "volume_up" | "sesartır" | "ses artır" => vk::VOLUME_UP,
        "volumedown" | "volume_down" | "seskıs" | "ses kıs" => vk::VOLUME_DOWN,
        "volumemute" | "volume_mute" | "mute" | "sessiz" => vk::VOLUME_MUTE,
        "playpause" | "play_pause" | "mediaplaypause" | "oynat" => vk::MEDIA_PLAY_PAUSE,
        "nexttrack" | "next_track" | "medianext" => vk::MEDIA_NEXT_TRACK,
        "prevtrack" | "prev_track" | "mediaprev" => vk::MEDIA_PREV_TRACK,
        _ => {
            if let Some(rest) = k.strip_prefix("f") {
                if let Ok(n) = rest.parse::<u16>() {
                    if (1..=24).contains(&n) {
                        return Some(vk::F1 + n - 1);
                    }
                }
            }
            if let Some(rest) = k.strip_prefix("numpad") {
                if let Ok(n) = rest.parse::<u16>() {
                    if n <= 9 {
                        return Some(vk::NUMPAD0 + n);
                    }
                }
            }
            let chars: Vec<char> = k.chars().collect();
            if chars.len() == 1 {
                let c = chars[0];
                if c.is_ascii_lowercase() {
                    return Some((b'A' + c as u8 - b'a') as u16);
                }
                if c.is_ascii_digit() {
                    return Some((b'0' + c as u8 - b'0') as u16);
                }
                return match c {
                    ';' => Some(vk::OEM_1),
                    '=' => Some(vk::OEM_PLUS),
                    ',' => Some(vk::OEM_COMMA),
                    '-' => Some(vk::OEM_MINUS),
                    '.' => Some(vk::OEM_PERIOD),
                    '/' => Some(vk::OEM_2),
                    '`' => Some(vk::OEM_3),
                    '[' => Some(vk::OEM_4),
                    '\\' => Some(vk::OEM_5),
                    ']' => Some(vk::OEM_6),
                    '\'' => Some(vk::OEM_7),
                    _ => None,
                };
            }
            return None;
        }
    })
}

/// Tuş kombinasyonunu (ör. `["ctrl", "s"]`) modifier/main olarak böler.
/// Modifier'lar girilen sırayla, ana tuşlar sonra basılır.
pub fn split_combo(keys: &[String]) -> Option<(Vec<u16>, Vec<u16>)> {
    if keys.is_empty() {
        return None;
    }
    let mut modifiers = Vec::new();
    let mut mains = Vec::new();
    for key in keys {
        let vk = key_to_vk(key)?;
        if vk::is_modifier(vk) {
            modifiers.push(vk);
        } else {
            mains.push(vk);
        }
    }
    if modifiers.is_empty() && mains.is_empty() {
        return None;
    }
    Some((modifiers, mains))
}

/// Yazma sonrası kontrolün kararı.
#[derive(Debug, PartialEq, Eq)]
pub enum TypeCheck {
    /// Metin alanda görüldü.
    Confirmed,
    /// Alan okunabildi ama metin değişmedi: girdi ulaşmadı.
    NotDelivered,
    /// Gönderilen sayıda karakter geldi ama içerik farklı (Windows 11 Not
    /// Defteri hızlı girdide karakterleri sonuncusuyla değiştirebiliyor).
    Corrupted,
    /// Alan değişti ama metin olduğu gibi görülmedi (otomatik düzeltme,
    /// biçimlendirme…): doğrulanamadı.
    Different,
    /// Odaktaki öğenin metni okunamadı; doğrulanamadı.
    Unknown,
}

/// Karşılaştırma için sadeleştirir: satır sonları, bölünmez boşluk, görünmez
/// karakterler ve düzeltilen tırnak/tire biçimleri fark sayılmaz.
fn normalize_text(s: &str) -> String {
    s.replace("\r\n", "\n")
        .chars()
        .filter(|c| {
            !matches!(c, '\u{200b}'..='\u{200f}' | '\u{2060}' | '\u{feff}' | '\u{202a}'..='\u{202e}')
        })
        .map(|c| match c {
            '\r' | '\u{b}' | '\u{2028}' | '\u{2029}' => '\n',
            '\u{a0}' | '\u{202f}' => ' ',
            '“' | '”' => '"',
            '‘' | '’' => '\'',
            '–' => '-',
            c => c,
        })
        .collect()
}

/// Önce/sonra metinlerine bakarak yazmanın ulaşıp ulaşmadığına karar verir.
pub fn judge_typing(before: Option<&str>, after: Option<&str>, typed: &str) -> TypeCheck {
    let Some(after) = after else {
        return TypeCheck::Unknown;
    };
    let (a, t) = (normalize_text(after), normalize_text(typed));
    // Boşluk ve büyük/küçük harf farkı (otomatik girinti, cümle başı) sorun değil.
    let tight = |s: &str| {
        s.chars()
            .filter(|c| !c.is_whitespace())
            .flat_map(char::to_lowercase)
            .collect::<String>()
    };
    let (at, tt) = (tight(&a), tight(&t));
    let Some(before) = before else {
        return if !tt.is_empty() && at.contains(&tt) {
            TypeCheck::Confirmed
        } else {
            TypeCheck::Unknown
        };
    };
    let b = normalize_text(before);
    let bt = tight(&b);
    if tt.is_empty() {
        // Yalnızca boşluk/Enter: içerik değişmemiş olabilir ama satır sonu
        // farkları okunamayabilir.
        return if a != b {
            TypeCheck::Confirmed
        } else {
            TypeCheck::Unknown
        };
    }
    // Seçili metnin üzerine aynısı yazıldıysa (Çalıştır kutusu, ad değiştirme)
    // alan değişmez ama tam olarak istenen metni taşır.
    if at.matches(&tt).count() > bt.matches(&tt).count() || at == tt {
        return TypeCheck::Confirmed;
    }
    if a == b {
        return TypeCheck::NotDelivered;
    }
    // Bazı düzenleyiciler belge sonuna kendiliğinden satır sonu ekler; hem ham
    // hem de sondaki satır sonu atılmış uzunluğa bakılır.
    let tl = t.chars().count();
    let same_length = |a: &str, b: &str| {
        let (al, bl) = (a.chars().count(), b.chars().count());
        al == tl || al == bl + tl
    };
    let trim = |s: &str| s.trim_end_matches('\n').to_string();
    if same_length(&a, &b) || same_length(&trim(&a), &b) || same_length(&trim(&a), &trim(&b)) {
        TypeCheck::Corrupted
    } else {
        TypeCheck::Different
    }
}

/// Metnin yalnızca başı alana ulaştıysa kaç karakterinin ulaştığı (yavaş
/// açılan uygulama girdinin kalanını düşürebiliyor). Kalan kısım yazılabilir.
pub fn arrived_prefix(before: &str, after: &str, typed: &str) -> Option<usize> {
    let chars = |s: &str| normalize_text(s).chars().collect::<Vec<char>>();
    let (b, a, t) = (chars(before), chars(after), chars(typed));
    let trimmed = |v: &[char]| {
        let n = v.iter().rev().take_while(|c| **c == '\n').count();
        v[..v.len() - n].to_vec()
    };
    // Seçimin üzerine yazıldıysa alanda yalnızca metnin başı vardır.
    let whole = trimmed(&a);
    if !whole.is_empty() && whole.len() < t.len() && t.starts_with(&whole) {
        return Some(whole.len());
    }
    let k = a
        .len()
        .checked_sub(b.len())
        .filter(|k| (1..t.len()).contains(k))?;
    let common = a.iter().zip(&b).take_while(|(x, y)| x == y).count();
    (0..=common)
        .rev()
        .any(|p| a[p..p + k] == t[..k] && a[p + k..] == b[p..])
        .then_some(k)
}

/// Bozuk yazımı geri almak için gereken geri silme sayısı.
pub fn typed_len(typed: &str) -> usize {
    normalize_text(typed).chars().count()
}

/// Genişletilmiş tuşlar: bu bayrak olmadan End/Home/oklar/Delete,
/// NumLock durumuna göre sayısal tuş takımı tuşu olarak yorumlanabilir.
pub fn is_extended_key(code: u16) -> bool {
    matches!(
        code,
        vk::HOME
            | vk::END
            | vk::PRIOR
            | vk::NEXT
            | vk::LEFT
            | vk::RIGHT
            | vk::UP
            | vk::DOWN
            | vk::INSERT
            | vk::DELETE
            | vk::LWIN
            | vk::APPS
            | vk::SNAPSHOT
            | vk::VOLUME_MUTE
            | vk::VOLUME_DOWN
            | vk::VOLUME_UP
            | vk::MEDIA_PLAY_PAUSE
            | vk::MEDIA_NEXT_TRACK
            | vk::MEDIA_PREV_TRACK
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn media_keys() {
        assert_eq!(key_to_vk("volumeup"), Some(vk::VOLUME_UP));
        assert_eq!(key_to_vk("volumedown"), Some(vk::VOLUME_DOWN));
        assert_eq!(key_to_vk("volumemute"), Some(vk::VOLUME_MUTE));
        assert_eq!(key_to_vk("playpause"), Some(vk::MEDIA_PLAY_PAUSE));
        assert!(is_extended_key(vk::VOLUME_UP));
    }

    #[test]
    fn english_aliases() {
        assert_eq!(key_to_vk("ctrl"), Some(vk::CONTROL));
        assert_eq!(key_to_vk("CONTROL"), Some(vk::CONTROL));
        assert_eq!(key_to_vk(" enter "), Some(vk::RETURN));
        assert_eq!(key_to_vk("esc"), Some(vk::ESCAPE));
        assert_eq!(key_to_vk("pageup"), Some(vk::PRIOR));
        assert_eq!(key_to_vk("f1"), Some(vk::F1));
        assert_eq!(key_to_vk("f12"), Some(vk::F1 + 11));
        assert_eq!(key_to_vk("a"), Some(b'A' as u16));
        assert_eq!(key_to_vk("z"), Some(b'Z' as u16));
        assert_eq!(key_to_vk("5"), Some(b'5' as u16));
        assert_eq!(key_to_vk(";"), Some(vk::OEM_1));
        assert_eq!(key_to_vk("numpad7"), Some(vk::NUMPAD0 + 7));
    }

    #[test]
    fn turkish_aliases() {
        assert_eq!(key_to_vk("giriş"), Some(vk::RETURN));
        assert_eq!(key_to_vk("yukarı"), Some(vk::UP));
        assert_eq!(key_to_vk("aşağı"), Some(vk::DOWN));
        assert_eq!(key_to_vk("sol"), Some(vk::LEFT));
        assert_eq!(key_to_vk("sağ"), Some(vk::RIGHT));
        assert_eq!(key_to_vk("boşluk"), Some(vk::SPACE));
        assert_eq!(key_to_vk("sil"), Some(vk::DELETE));
        // "ı" sorunsuz normalize edilir.
        assert_eq!(key_to_vk("GİRİŞ"), Some(vk::RETURN));
    }

    #[test]
    fn unknown_key_is_none() {
        assert_eq!(key_to_vk("hyper"), None);
        assert_eq!(key_to_vk(""), None);
        assert_eq!(key_to_vk("f25"), None);
        assert_eq!(key_to_vk("ab"), None);
    }

    #[test]
    fn modifier_detection() {
        assert!(vk::is_modifier(vk::CONTROL));
        assert!(vk::is_modifier(vk::SHIFT));
        assert!(vk::is_modifier(vk::MENU));
        assert!(vk::is_modifier(vk::LWIN));
        assert!(!vk::is_modifier(vk::RETURN));
    }

    #[test]
    fn combo_split() {
        let keys: Vec<String> = ["ctrl", "shift", "t"]
            .iter()
            .map(|s| s.to_string())
            .collect();
        let (mods, mains) = split_combo(&keys).expect("böl");
        assert_eq!(mods, vec![vk::CONTROL, vk::SHIFT]);
        assert_eq!(mains, vec![b'T' as u16]);

        let single: Vec<String> = vec!["enter".to_string()];
        let (mods, mains) = split_combo(&single).expect("böl");
        assert!(mods.is_empty());
        assert_eq!(mains, vec![vk::RETURN]);

        assert!(split_combo(&[]).is_none());
    }

    #[test]
    fn typing_judgement() {
        // Not Defteri'nde metin değişmedi → ulaşmadı (canlı test T1/T8).
        assert_eq!(
            judge_typing(Some("eski"), Some("eski"), "Merhaba"),
            TypeCheck::NotDelivered
        );
        assert_eq!(
            judge_typing(Some(""), Some("Merhaba"), "Merhaba"),
            TypeCheck::Confirmed
        );
        assert_eq!(
            judge_typing(Some("a\r\nb"), Some("a\r\nb Tamam"), " Tamam"),
            TypeCheck::Confirmed
        );
        // Odak metin alanı değil (sekme, düğme) → bilinmiyor, ama yalan "ok" da yok.
        assert_eq!(judge_typing(None, None, "x"), TypeCheck::Unknown);
        assert_eq!(
            judge_typing(None, Some("Merhaba dünya"), "Merhaba"),
            TypeCheck::Confirmed
        );
        // Yalnızca Enter: satır sonu okunamayabilir → bilinmiyor.
        assert_eq!(judge_typing(Some("a"), Some("a"), "\n"), TypeCheck::Unknown);
        // Seçili metnin üzerine aynısı yazıldı: alan değişmez ama doğrudur.
        assert_eq!(
            judge_typing(Some("calc"), Some("calc"), "calc"),
            TypeCheck::Confirmed
        );
        // Başka yerde aynı sözcük varken yazı ulaşmadıysa başarı sayılmaz.
        assert_eq!(
            judge_typing(Some("elma armut"), Some("elma armut"), "elma"),
            TypeCheck::NotDelivered
        );
        // Windows 11 Not Defteri: karakterler sonuncusuyla değişti.
        for (b, a, t) in [
            ("", "süt,kkkkkk\r", "süt, ekmek"),
            ("eski\r", "eski\rMerhabaaaaaaa", "Merhaba dünya"),
            ("seçili eski", "Merhabaaaaaaa", "Merhaba dünya"),
        ] {
            assert_eq!(
                judge_typing(Some(b), Some(a), t),
                TypeCheck::Corrupted,
                "{a}"
            );
        }
        // Otomatik düzeltme bozulma değildir ama doğrulanmış da sayılmaz.
        assert_eq!(
            judge_typing(Some(""), Some("merhaba dünyalı"), "merhba dünya"),
            TypeCheck::Different
        );
        assert_eq!(
            judge_typing(Some(""), Some("“Selam” – Ali’den"), "\"selam\" - Ali'den"),
            TypeCheck::Confirmed
        );
    }

    #[test]
    fn partly_arrived_text_is_recognised() {
        assert_eq!(
            arrived_prefix("", "Yarın saat", "Yarın saat 10'da"),
            Some(10)
        );
        assert_eq!(arrived_prefix("eski\r", "eski son\r", " sonu"), Some(4));
        assert_eq!(arrived_prefix("aaa", "aaaa", "aab"), Some(1));
        assert_eq!(arrived_prefix("", "Yarın xaat", "Yarın saat 10'da"), None);
        assert_eq!(arrived_prefix("a", "a", "b"), None);
        assert_eq!(arrived_prefix("", "", "b"), None);
        assert_eq!(arrived_prefix("", "tam", "tam"), None);
    }

    #[test]
    fn navigation_keys_are_extended() {
        assert!(is_extended_key(vk::END));
        assert!(is_extended_key(vk::HOME));
        assert!(is_extended_key(vk::LEFT));
        assert!(is_extended_key(vk::DELETE));
        assert!(!is_extended_key(vk::RETURN));
        assert!(!is_extended_key(b'A' as u16));
    }
}
