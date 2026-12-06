//! Türkçe terminoloji sözlüğü — Windows arayüz terimlerini Türkçeye çevirir.
//!
//! Kaynak: `assets/terminology_tr.json` (EN → TR eşlemesi).
//! Planlayıcıya giden ekran öğesi açıklamaları bu sözlükten geçirilir.

use std::collections::HashMap;
use std::path::Path;
use std::sync::OnceLock;

use regex::Regex;
use serde::Deserialize;

use crate::error::Result;

/// Sözlük.
#[derive(Debug, Clone, Default)]
pub struct Terminology {
    map: HashMap<String, String>,
    /// Küçük-harfli, kelime-sınırlı regex değiştiricileri.
    rules: Vec<(Regex, String)>,
}

#[derive(Deserialize)]
struct RawDict(HashMap<String, String>);

impl Terminology {
    /// JSON dosyasından yükle.
    pub fn from_json_file(path: &Path) -> Result<Self> {
        let content = std::fs::read_to_string(path)?;
        Self::from_json_str(&content)
    }

    pub fn from_json_str(json: &str) -> Result<Self> {
        let raw: RawDict = serde_json::from_str(json)?;
        Ok(Self::from_map(raw.0))
    }

    pub fn from_map(map: HashMap<String, String>) -> Self {
        let mut rules = Vec::new();
        for (en, tr) in &map {
            // Kelime sınırı deseni üret; özel karakterleri kaçır.
            let escaped = regex::escape(en);
            let pattern = format!(r"(?i)\b{escaped}\b");
            if let Ok(re) = Regex::new(&pattern) {
                rules.push((re, tr.clone()));
            }
        }
        Self { map, rules }
    }

    /// Kaydaki varsayılan sözlük (gömülü; dosya bulunamazsa kullanılır).
    pub fn embedded() -> &'static Terminology {
        static EMBEDDED: OnceLock<Terminology> = OnceLock::new();
        EMBEDDED.get_or_init(|| Self::from_map(default_dictionary()))
    }

    /// Tek terim çevirisi.
    pub fn translate_term(&self, term: &str) -> Option<&String> {
        self.map.get(&term.to_lowercase())
    }

    /// Metindeki terimleri çevir (case-insensitive, kelime sınırı).
    pub fn translate(&self, text: &str) -> String {
        let mut out = text.to_string();
        for (re, tr) in &self.rules {
            out = re.replace_all(&out, tr.as_str()).into_owned();
        }
        out
    }

    pub fn len(&self) -> usize {
        self.map.len()
    }

    pub fn is_empty(&self) -> bool {
        self.map.is_empty()
    }
}

/// Gömülü varsayılan sözlük (assets dosyası yoksa).
fn default_dictionary() -> HashMap<String, String> {
    let pairs = [
        ("button", "düğme"),
        ("ok", "tamam"),
        ("cancel", "iptal"),
        ("close", "kapat"),
        ("save", "kaydet"),
        ("save as", "farklı kaydet"),
        ("open", "aç"),
        ("delete", "sil"),
        ("remove", "kaldır"),
        ("edit", "düzenle"),
        ("copy", "kopyala"),
        ("cut", "kes"),
        ("paste", "yapıştır"),
        ("undo", "geri al"),
        ("redo", "yinele"),
        ("search", "ara"),
        ("find", "bul"),
        ("settings", "ayarlar"),
        ("preferences", "tercihler"),
        ("options", "seçenekler"),
        ("help", "yardım"),
        ("about", "hakkında"),
        ("file", "dosya"),
        ("edit menu", "düzenle menüsü"),
        ("view", "görünüm"),
        ("tools", "araçlar"),
        ("window", "pencere"),
        ("minimize", "simge durumuna küçült"),
        ("maximize", "ekranı kapla"),
        ("restore", "geri yükle"),
        ("exit", "çıkış"),
        ("quit", "çıkış"),
        ("login", "giriş yap"),
        ("log in", "giriş yap"),
        ("logout", "çıkış yap"),
        ("sign in", "giriş yap"),
        ("sign out", "çıkış yap"),
        ("username", "kullanıcı adı"),
        ("password", "parola"),
        ("email", "e-posta"),
        ("next", "ileri"),
        ("back", "geri"),
        ("continue", "devam et"),
        ("finish", "bitir"),
        ("apply", "uygula"),
        ("yes", "evet"),
        ("no", "hayır"),
        ("refresh", "yenile"),
        ("reload", "yeniden yükle"),
        ("download", "indir"),
        ("upload", "yükle"),
        ("send", "gönder"),
        ("receive", "al"),
        ("new", "yeni"),
        ("folder", "klasör"),
        ("desktop", "masaüstü"),
        ("documents", "belgeler"),
        ("downloads", "indirilenler"),
        ("recycle bin", "geri dönüşüm kutusu"),
        ("task manager", "görev yöneticisi"),
        ("control panel", "denetim masası"),
        ("run as administrator", "yönetici olarak çalıştır"),
        ("properties", "özellikler"),
        ("rename", "yeniden adlandır"),
        ("sort by", "sıralama ölçütü"),
        ("name", "ad"),
        ("date modified", "değiştirilme tarihi"),
        ("size", "boyut"),
        ("type", "tür"),
        ("total", "toplam"),
        ("subtotal", "ara toplam"),
        ("checkout", "ödeme adımına geç"),
        ("payment", "ödeme"),
        ("buy now", "hemen satın al"),
        ("add to cart", "sepete ekle"),
        ("shopping cart", "alışveriş sepeti"),
        ("order", "sipariş"),
        ("invoice", "fatura"),
        ("receipt", "fiş/fatura"),
        ("confirm", "onayla"),
        ("notification", "bildirim"),
        ("message", "mesaj"),
        ("calendar", "takvim"),
        ("contacts", "kişiler"),
        ("notes", "notlar"),
        ("browser", "tarayıcı"),
        ("address bar", "adres çubuğu"),
        ("bookmark", "yer imi"),
        ("tab", "sekme"),
        ("refresh page", "sayfayı yenile"),
        ("scroll", "kaydır"),
        ("checkbox", "onay kutusu"),
        ("radio button", "seçenek düğmesi"),
        ("dropdown list", "açılır liste"),
        ("text field", "metin alanı"),
        ("slider", "kaydırıcı"),
        ("progress bar", "ilerleme çubuğu"),
        ("status bar", "durum çubuğu"),
        ("menu bar", "menü çubuğu"),
        ("toolbar", "araç çubuğu"),
        ("title bar", "başlık çubuğu"),
        ("dialog", "iletişim kutusu"),
        ("error", "hata"),
        ("warning", "uyarı"),
        ("information", "bilgi"),
        ("success", "başarılı"),
        ("failed", "başarısız"),
        ("loading", "yükleniyor"),
        ("please wait", "lütfen bekleyin"),
        ("administrator", "yönetici"),
        ("guest", "misafir"),
    ];
    pairs
        .into_iter()
        .map(|(en, tr)| (en.to_string(), tr.to_string()))
        .collect()
}

/// Test edilebilir yardımcı: tek seferlik terim çevirimi (gömülü sözlük).
pub fn translate_embedded(text: &str) -> String {
    Terminology::embedded().translate(text)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn translates_common_terms() {
        let t = Terminology::from_map(
            [("button".to_string(), "düğme".to_string())]
                .into_iter()
                .collect(),
        );
        assert_eq!(t.translate("Click the Button now"), "Click the düğme now");
        assert_eq!(t.translate("buttoneer"), "buttoneer"); // kelime sınırı
    }

    #[test]
    fn embedded_dictionary_loads() {
        let t = Terminology::embedded();
        assert!(!t.is_empty());
        assert!(t.translate("Save the file").contains("kaydet"));
    }
}
