//! Eylem yürütücü trait'i (fare, klavye, bekleme).

use async_trait::async_trait;

use crate::error::Result;
use crate::types::{Action, ActionOutcome, ScreenElement};

/// Web sayfasındaki bağlantının gittiği adres ve üzerinde durduğu sayfanın adresi.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PageLink {
    pub to: String,
    pub page: String,
}

/// Bir üst düzey pencere. Başlık kişisel bilgi taşıyabilir: günlüğe yazılmaz.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FrontWindow {
    pub handle: isize,
    /// Süreç adı, küçük harf.
    pub app: String,
    pub title: String,
}

/// Eylemleri gerçek girdiye çeviren platform implementasyonu.
///
/// Güvenlik sözleşmesi:
/// - Çağran taraf (runtime) izin ve risk kontrolünü **önceden** yapar.
/// - Parola alanlarına yazma burada da ikinci bir savunma olarak engellenir.
/// - Kill switch aktifse hiçbir eylem uygulanmaz.
#[async_trait]
pub trait ActionExecutor: Send + Sync {
    /// Tek bir eylemi uygula.
    async fn execute(&self, action: &Action) -> Result<ActionOutcome>;

    /// Kill switch durumunu sorgula (executor kendi kontrolünü de yapar).
    fn set_kill_switch(&self, active: bool);

    /// Görsel geri bildirim için overlay'e hareket bildir (varsa).
    fn notify_move(&self, _x: f64, _y: f64) {}

    /// Yeni istek başlıyor: önceki isteğin izi (ör. son yazılan metin) unutulur.
    /// `goal`: kullanıcının kendi cümlesi; adıyla uygulama açma buna bakar.
    fn new_request(&self, _goal: &str) {}

    /// Ön plandaki pencerenin süreç adı (küçük harf, uzantısız, ör.
    /// `notepad`, `calculatorapp`). Bilinmiyorsa `None`.
    fn foreground_app(&self) -> Option<String> {
        None
    }

    /// Klavye odağındaki öğe. Tuşla silme ve odaktaki düğmeyi Enter/Boşluk ile
    /// basma da tıklama gibi risk denetiminden geçsin diye sorulur.
    fn focused(&self) -> Option<ScreenElement> {
        None
    }

    /// O anda bu noktada duran öğe. Ekran okunduktan sonra pencereler yer
    /// değiştirebilir; tıklamadan önce neye basılacağı buradan sorulur.
    fn at(&self, _x: f64, _y: f64) -> Option<ScreenElement> {
        None
    }

    /// Bu noktadaki (`None`: klavye odağındaki) sayfa bağlantısının adresi.
    /// Okunamıyorsa `None`; o bağlantı kullanıcıya sorulur.
    fn link(&self, _at: Option<(f64, f64)>) -> Option<PageLink> {
        None
    }

    /// Kullanıcı klasörlerindeki dosyanın boyutu. `Some(None)`: öyle bir dosya
    /// yok; `None`: bakılamadı.
    fn user_file(&self, _name: &str) -> Option<Option<u64>> {
        None
    }

    /// Odaktaki alanın tam metni; parola alanında ve okunamıyorsa `None`.
    /// Maskelenmez: yalnızca bellekte karşılaştırılır.
    fn focused_text(&self) -> Option<String> {
        None
    }

    /// Ajanın çalıştığı ön pencere. T-Agent'ın kendisi öndeyse ondan önceki.
    fn front_window(&self) -> Option<FrontWindow> {
        None
    }

    /// Görünür pencereler (üstteki önce).
    fn windows(&self) -> Vec<FrontWindow> {
        Vec::new()
    }

    /// Pencereyi öne alır. `None`: pencere artık yok.
    fn raise_window(&self, _handle: isize) -> Option<bool> {
        Some(false)
    }

    /// Dosya eylemiyle silinecek öğelerin gerçek yolları; silmeden önce sorulur.
    fn deletable(&self, _paths: &[String]) -> std::result::Result<Vec<std::path::PathBuf>, String> {
        Err("silme bu platformda yok".into())
    }

    /// Dosya Gezgini'nde seçili öğelerin gerçek yolları; silmeden önce sorulur.
    /// Okunamıyorsa `None`.
    fn selected_files(&self) -> Option<Vec<std::path::PathBuf>> {
        None
    }
}
