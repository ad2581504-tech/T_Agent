//! Overlay (sanal imleç, vurgu, ipucu) trait'i.

use serde::{Deserialize, Serialize};

use crate::error::Result;
use crate::types::BBox;

/// Sanal imleç stili.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum CursorStyle {
    /// Hedefe yaklaşırken/hiçlikte.
    #[default]
    Idle,
    /// Tıklamaya hazır (yeşil halka).
    Ready,
    /// Tıklama anında (kırmızı halka + dalga).
    Clicking,
    /// Bilgi/uyarı.
    Alert,
    /// Klavye ile yazıyor.
    Typing,
}

/// Vurgu stili.
#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum HighlightStyle {
    #[default]
    Target,
    Danger,
    Success,
}

/// Sanal imleç + vurgu overlay'i.
pub trait OverlayRenderer: Send + Sync {
    /// İmleci animasyonla yeni konuma taşı (Bezier kaydırma).
    fn move_cursor(&self, x: f64, y: f64) -> Result<()>;

    /// İmleç stili.
    fn set_cursor_style(&self, style: CursorStyle) -> Result<()>;

    /// Hedef kutusunu vurgula.
    fn highlight(&self, bbox: BBox, style: HighlightStyle) -> Result<()>;

    /// Hedef vurgusunu kaldır.
    fn clear_highlight(&self) -> Result<()> {
        Ok(())
    }

    /// İpucu balonu göster.
    fn tooltip(&self, text: &str, x: f64, y: f64) -> Result<()>;

    /// Tüm overlay'i gizle (180 ms sönümleme).
    fn hide(&self) -> Result<()>;

    /// Görünürlük (kill switch → false).
    fn set_visible(&self, visible: bool) -> Result<()>;
}
