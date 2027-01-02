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
        "printscreen" | "print screen" | "print_screen" | "prtsc" | "prtscn" | "prtscr"
        | "print" => vk::SNAPSHOT,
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
    /// Metin geldi ama harfleri değişmiş ya da eksik (Windows 11 Not Defteri
    /// hızlı girdide karakterleri sonuncusuyla değiştirebiliyor).
    Corrupted,
    /// Alan değişti ama metin olduğu gibi görülmedi (otomatik düzeltme,
    /// biçimlendirme…): doğrulanamadı.
    Different,
    /// Odaktaki öğenin metni okunamadı; doğrulanamadı.
    Unknown,
}

/// Karşılaştırma için sadeleştirir: satır sonları, bölünmez boşluk, görünmez
/// karakterler ve düzeltilen tırnak/tire biçimleri fark sayılmaz.
pub fn normalize_text(s: &str) -> String {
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

/// Büyük/küçük harf ve boşluk miktarı (otomatik girinti) farkını yok sayar;
/// boşluğun tamamen kaybolması fark sayılır.
fn tight(s: &str) -> String {
    let mut out = String::new();
    let mut gap: Option<char> = None;
    for c in s.chars() {
        if c.is_whitespace() {
            gap = Some(if c == '\n' || gap == Some('\n') {
                '\n'
            } else {
                ' '
            });
        } else {
            out.extend(gap.take());
            out.extend(c.to_lowercase());
        }
    }
    out.extend(gap);
    out
}

/// Seçili kısım çıkarılmış alan metni: yazı bunun içine eklenir. Seçim
/// bilinmiyorsa ya da yeri belirsizse `None`; o zaman hiçbir şey geri silinmez.
pub fn without_selection(text: &str, selected: Option<&str>) -> Option<String> {
    let (text, selected) = (normalize_text(text), normalize_text(selected?));
    if selected.is_empty() {
        return Some(text);
    }
    if text.trim_end_matches('\n') == selected.trim_end_matches('\n') {
        return Some(String::new());
    }
    (text.matches(&selected).count() == 1).then(|| text.replacen(&selected, "", 1))
}

/// `after`, `base`in içine tek parça ekleme yapılmış hâliyse eklenen parça.
/// Bazı düzenleyiciler sona kendiliğinden satır sonu eklediği için sondaki
/// satır sonları atılarak da bakılır; tekrarlı metinde birden çok aday çıkar.
fn insertions(base: &str, after: &str) -> Vec<Vec<char>> {
    let (b, a) = (normalize_text(base), normalize_text(after));
    let (bt, at) = (b.trim_end_matches('\n'), a.trim_end_matches('\n'));
    let mut out = Vec::new();
    for (b, a) in [(b.as_str(), a.as_str()), (&b, at), (bt, at)] {
        let (b, a): (Vec<char>, Vec<char>) = (b.chars().collect(), a.chars().collect());
        let Some(k) = a.len().checked_sub(b.len()).filter(|k| *k > 0) else {
            continue;
        };
        let head = a.iter().zip(&b).take_while(|(x, y)| x == y).count();
        let tail = a
            .iter()
            .rev()
            .zip(b.iter().rev())
            .take_while(|(x, y)| x == y)
            .count();
        for p in (b.len() - tail..=head).rev().take(64) {
            out.push(a[p..p + k].to_vec());
        }
    }
    out
}

/// Önce/sonra metinlerine bakarak yazmanın ulaşıp ulaşmadığına karar verir.
/// `base`: [`without_selection`] sonucu.
pub fn judge_typing(
    before: Option<&str>,
    base: Option<&str>,
    after: Option<&str>,
    typed: &str,
) -> TypeCheck {
    let Some(after) = after else {
        return TypeCheck::Unknown;
    };
    let (a, t) = (normalize_text(after), normalize_text(typed));
    let (at, tt) = (tight(&a), tight(t.trim_end()));
    let Some(before) = before else {
        return if !tt.is_empty() && at.contains(&tt) {
            TypeCheck::Confirmed
        } else {
            TypeCheck::Unknown
        };
    };
    let b = normalize_text(before);
    if tt.is_empty() {
        // Yalnızca boşluk/Enter: içerik değişmemiş olabilir ama satır sonu
        // farkları okunamayabilir.
        return if a != b {
            TypeCheck::Confirmed
        } else {
            TypeCheck::Unknown
        };
    }
    let old = tight(base.unwrap_or(&b));
    // Seçimi okunamayan alanda aynı metnin üzerine yazılmış olabilir.
    // Yinelenen metnin ortasına yazılan ("köpek|köpek") sayımla görülmez.
    let typed_chars: Vec<char> = t.chars().collect();
    if at.matches(&tt).count() > old.matches(&tt).count()
        || (base.is_none() && at.trim_end() == tt)
        || base.is_some_and(|base| insertions(base, after).contains(&typed_chars))
    {
        return TypeCheck::Confirmed;
    }
    if a == b {
        // Enter'la gönderilen ileti kutusu boşalıp eski hâline dönmüş olabilir.
        return if t.ends_with('\n') {
            TypeCheck::Unknown
        } else {
            TypeCheck::NotDelivered
        };
    }
    if base.is_some_and(|base| corrupted_len(base, after, typed).is_some()) {
        TypeCheck::Corrupted
    } else {
        TypeCheck::Different
    }
}

/// Bozuk gelen metnin karakter sayısı (geri silmek için). Harfleri aynı kalan
/// değişiklik (otomatik düzeltme, tarih/telefon biçimi) bozulma sayılmaz.
pub fn corrupted_len(base: &str, after: &str, typed: &str) -> Option<usize> {
    let t: Vec<char> = normalize_text(typed).chars().collect();
    let lines = |v: &[char]| v.iter().filter(|c| **c == '\n').count();
    let squeezed = |v: &[char]| -> String { v.iter().filter(|c| !c.is_whitespace()).collect() };
    let letters = |v: &[char]| {
        let mut l: Vec<char> = v
            .iter()
            .filter(|c| c.is_alphanumeric())
            .flat_map(|c| c.to_lowercase())
            .collect();
        l.sort_unstable();
        l
    };
    // Satır sonu eksikse ilk satırlar gönderilmiş (sohbet kutusu) olabilir;
    // yeniden yazmak iletiyi ikinci kez gönderirdi.
    if t.last() == Some(&'\n') || !plain(typed) || own_newline(base, after, typed) {
        return None;
    }
    insertions(base, after)
        .into_iter()
        .find(|i| {
            i.len() <= t.len()
                && lines(i) == lines(&t)
                && *i != t
                && (letters(i) != letters(&t) || squeezed(i) == squeezed(&t))
        })
        .map(|i| i.len())
}

/// Sondaki satır sonu yazıdan mı geldi, düzenleyici mi ekledi, belirsiz mi?
/// Belirsizken gelen karakterler sayılamaz.
fn own_newline(base: &str, after: &str, typed: &str) -> bool {
    normalize_text(after).ends_with('\n')
        && !normalize_text(base).ends_with('\n')
        && typed.contains('\n')
}

/// Karakter sayısı tuş sayısına eşit mi (görünmez/birleştirici karakter yok)?
fn plain(typed: &str) -> bool {
    normalize_text(typed).chars().count() == typed.replace("\r\n", "\n").chars().count()
}

/// Metnin yalnızca başı alana ulaştıysa kaç karakterinin ulaştığı (yavaş
/// açılan uygulama girdinin kalanını düşürebiliyor). Kalan kısım yazılabilir.
pub fn arrived_prefix(base: &str, after: &str, typed: &str) -> Option<usize> {
    let t: Vec<char> = normalize_text(typed).chars().collect();
    // Alana yalnızca satır sonu eklendiyse o, yazının başındaki Enter'dır:
    // yeni açılan Not Defteri Enter'dan sonrasını düşürebiliyor.
    let only_enter = t.len() > 1
        && t[0] == '\n'
        && normalize_text(after) == format!("{}\n", normalize_text(base));
    if plain(typed) && only_enter {
        return Some(1);
    }
    if !plain(typed) || own_newline(base, after, typed) {
        return None;
    }
    let i = insertions(base, after)
        .into_iter()
        .find(|i| i.len() < t.len() && t.starts_with(i))?;
    // "ok\nok": alandaki "ok", ilki gönderildikten sonra gelen ikincisi olabilir.
    let ambiguous = t
        .split(|c| matches!(c, '\n' | '\t'))
        .skip(1)
        .any(|line| line.starts_with(&i));
    (!ambiguous).then_some(i.len())
}

/// Aynı metin alanın sonunda zaten duruyor mu? Kısa metin bilerek
/// yinelenebilir; satır başıyla başlayanda alanın son satır sonu sayılmaz.
pub fn already_at_end(base: &str, text: &str) -> bool {
    let (base, text) = (normalize_text(base), normalize_text(text));
    let base = if text.starts_with('\n') {
        base.trim_end()
    } else {
        &base
    };
    text.trim().chars().count() >= 5 && base.ends_with(text.trim_end_matches('\n'))
}

/// Hesap Makinesi'ne yazılacak metin: boşluk odaktaki düğmeye basar, yabancı
/// ondalık ayraç ise yok sayılır (Türkçe Windows'ta "1.2" → 12 olur).
/// shortcut: "1.125" binlik ayraç da olabilir, dokunulmaz; model yanlış
/// okursa `prompts/dive_v2.txt`e ayraç kuralı eklenir.
pub fn calculator_text(text: &str, decimal: char) -> String {
    let c: Vec<char> = text.chars().filter(|c| *c != ' ').collect();
    let digits = |r: &mut dyn Iterator<Item = &char>| r.take_while(|c| c.is_ascii_digit()).count();
    (0..c.len())
        .map(|i| {
            let whole = digits(&mut c[..i].iter().rev());
            let fraction = digits(&mut c[i + 1..].iter());
            let zero = whole == 1 && c[i - 1] == '0';
            if matches!(c[i], '.' | ',')
                && whole > 0
                && fraction > 0
                && (fraction != 3 || zero || whole > 3)
            {
                decimal
            } else {
                c[i]
            }
        })
        .collect()
}

/// Tamamlanan metin alana tam olarak bir kez mi girdi?
pub fn typed_exactly(base: &str, after: &str, typed: &str) -> bool {
    let t = tight(normalize_text(typed).trim_end());
    insertions(base, after)
        .iter()
        .any(|i| tight(&i.iter().collect::<String>()).trim_end() == t)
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
    fn calculator_gets_the_local_decimal_mark() {
        assert_eq!(calculator_text("7450 * 1.2/6=", ','), "7450*1,2/6=");
        assert_eq!(calculator_text("0.125*8=", ','), "0,125*8=");
        assert_eq!(calculator_text("1000.125*2=", ','), "1000,125*2=");
        assert_eq!(calculator_text("1.250,50+1=", ','), "1.250,50+1=");
        assert_eq!(calculator_text("12.500/2=", ','), "12.500/2=");
        assert_eq!(calculator_text("1,5*2=", '.'), "1.5*2=");
        assert_eq!(calculator_text(".5+81@", ','), ".5+81@");
    }

    #[test]
    fn repeated_text_is_noticed_only_at_the_end() {
        assert!(already_at_end(
            "süt\r\npeynir\r\nzeytin\r",
            "\npeynir\nzeytin"
        ));
        assert!(!already_at_end(
            "süt\npeynir\nzeytin\nbal",
            "\npeynir\nzeytin"
        ));
        assert!(!already_at_end("Tamam olur\n", "Tamam olur"));
        assert!(!already_at_end("haha", "ha"));
        assert!(!already_at_end("", "merhaba"));
    }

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

    /// Seçim yokken karar.
    fn judge(before: &str, after: &str, typed: &str) -> TypeCheck {
        judge_typing(Some(before), Some(before), Some(after), typed)
    }

    #[test]
    fn typing_judgement() {
        // Bul kutusunda kalan eski aramanın ortasına yazılmış.
        assert_eq!(
            judge("köpekköpekköpek", "köpekköpekköpköpekek", "köpek"),
            TypeCheck::Confirmed
        );
        // Not Defteri'nde metin değişmedi → ulaşmadı (canlı test T1/T8).
        assert_eq!(judge("eski", "eski", "Merhaba"), TypeCheck::NotDelivered);
        assert_eq!(judge("", "Merhaba", "Merhaba"), TypeCheck::Confirmed);
        assert_eq!(
            judge("a\r\nb", "a\r\nb Tamam", " Tamam"),
            TypeCheck::Confirmed
        );
        assert_eq!(judge("a", "a\n    b", "\nb"), TypeCheck::Confirmed);
        // Odak metin alanı değil (sekme, düğme) → bilinmiyor, ama yalan "ok" da yok.
        assert_eq!(judge_typing(None, None, None, "x"), TypeCheck::Unknown);
        assert_eq!(
            judge_typing(None, None, Some("Merhaba dünya"), "Merhaba"),
            TypeCheck::Confirmed
        );
        // Yalnızca Enter ya da Enter'la gönderilen ileti: bilinmiyor.
        assert_eq!(judge("a", "a", "\n"), TypeCheck::Unknown);
        assert_eq!(judge("", "", "selam\n"), TypeCheck::Unknown);
        // Seçili metnin üzerine aynısı yazıldı: alan değişmez ama doğrudur.
        for base in [Some(""), None] {
            assert_eq!(
                judge_typing(Some("calc"), base, Some("calc"), "calc"),
                TypeCheck::Confirmed
            );
        }
        // Seçim yokken alan zaten "5" ise ikinci "5" ulaşmamıştır.
        assert_eq!(judge("5", "5", "5"), TypeCheck::NotDelivered);
        assert_eq!(
            judge("elma armut", "elma armut", "elma"),
            TypeCheck::NotDelivered
        );
        assert_eq!(
            judge("", "“Selam” – Ali’den", "\"selam\" - Ali'den"),
            TypeCheck::Confirmed
        );
    }

    #[test]
    fn corruption_is_told_apart_from_autocorrect() {
        // Windows 11 Not Defteri: karakterler sonuncusuyla değişti ya da düştü.
        for (b, a, t) in [
            ("", "süt,kkkkkk\r", "süt, ekmek"),
            ("eski\r", "eski\rMerhabaaaaaaa", "Merhaba dünya"),
            ("", "Yarınsaat 10", "Yarın saat 10"),
            ("", "Yrın saat 10", "Yarın saat 10"),
        ] {
            assert_eq!(judge(b, a, t), TypeCheck::Corrupted, "{a}");
        }
        let replaced =
            |after: &str| judge_typing(Some("seçili eski"), Some(""), Some(after), "Merhaba dünya");
        assert_eq!(replaced("Merhabaaaaaaa"), TypeCheck::Corrupted);
        // Düzeltme ve biçimlendirme bozulma değildir ama doğrulanmış da sayılmaz.
        for (a, t) in [
            ("the", "teh"),
            ("01/02/2026", "01.02.2026"),
            ("merhaba dünyalı", "merhba dünya"),
        ] {
            assert_eq!(judge("", a, t), TypeCheck::Different, "{a}");
        }
        // Kullanıcının metni değiştiyse geri silinmez (seçim bilinmiyor).
        assert_eq!(corrupted_len("abcde", "0123444444", "0123456789"), None);
        // Yalnızca gelen kısım silinir, önceki metin kalır.
        assert_eq!(corrupted_len("abcde", "abcde01244", "0123456789"), Some(5));
        assert_eq!(corrupted_len("eski", "eskiMerhxxa\r", "Mer\nhaba"), None);
        // İlk satırı gönderilmiş ileti yeniden yazılmaz.
        assert_eq!(corrupted_len("", "Nasılsınnn", "Merhaba\nNasılsın?"), None);
    }

    #[test]
    fn selection_is_taken_out_of_the_text() {
        let f = |t, s| without_selection(t, s);
        assert_eq!(f("a b", Some("")).as_deref(), Some("a b"));
        assert_eq!(f("a b\r", Some("a b")).as_deref(), Some(""));
        assert_eq!(f("a b c", Some("b ")).as_deref(), Some("a c"));
        assert_eq!(f("b a b", Some("b")), None);
        assert_eq!(f("a", None), None);
    }

    #[test]
    fn partly_arrived_text_is_recognised() {
        assert_eq!(
            arrived_prefix("", "Yarın saat", "Yarın saat 10'da"),
            Some(10)
        );
        assert_eq!(arrived_prefix("eski\r", "eski son\r", " sonu"), Some(4));
        assert_eq!(arrived_prefix("süt", "süt\r", "\npeynir\nbal"), Some(1));
        assert_eq!(arrived_prefix("süt", "süt\r", "peynir\nbal"), None);
        assert_eq!(arrived_prefix("aaa", "aaaa", "aab"), Some(1));
        assert_eq!(arrived_prefix("", "a\nb", "a\nb\nc"), Some(3));
        for (b, a, t) in [
            ("", "Yarın xaat", "Yarın saat 10'da"),
            ("a", "a", "b"),
            ("Yarın", "Yarın", "Yarın saat"),
            ("", "", "b"),
            ("", "tam", "tam"),
            ("", "ok", "ok\nok"),
            ("", "a@b.co", "a@b.co\ta@b.co"),
        ] {
            assert_eq!(arrived_prefix(b, a, t), None, "{a}");
        }
        assert!(typed_exactly("x ", "x Merhaba dünya\r", "Merhaba dünya"));
        assert!(!typed_exactly("", "Merhaba dünyaünya", "Merhaba dünya"));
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

    #[test]
    fn screen_capture_chord_is_known_in_every_spelling() {
        for key in [
            "PrtSc",
            "prtscn",
            "PrtScr",
            "Print Screen",
            "print_screen",
            "PRINTSCREEN",
        ] {
            assert_eq!(key_to_vk(key), Some(vk::SNAPSHOT), "{key}");
        }
        assert_eq!(key_to_vk("win"), Some(vk::LWIN));
    }
}
