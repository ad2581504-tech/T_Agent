//! tiny-skia ile overlay çizimi — platform bağımsız ve birim testli.
//!
//! Halkalar `Stroke` yerine **halka (annulus)** olarak iki dairenin
//! `FillRule::EvenOdd` birleşimiyle çizilir; kenarlıklar dört dolu
//! dikdörtgendir. İpucu metni fontdue ile doğrudan pixmap'e harmanlanır.

use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use tiny_skia::{Color, FillRule, Paint, Path, PathBuilder, Pixmap, Rect, Transform};

use super::OverlayState;

/// İpucu metni boyutu (px).
const TOOLTIP_SIZE: f32 = 14.0;
/// İpucu dolgu payı (px).
const TOOLTIP_PAD: f32 = 8.0;
/// İpucu azami genişlik (px).
const TOOLTIP_MAX_W: f32 = 360.0;
/// Vurgu kenar kalınlığı (px).
const BORDER: f32 = 3.0;

/// Vurgu stilinin rengi.
fn highlight_color(style: HighlightStyle) -> (u8, u8, u8) {
    match style {
        HighlightStyle::Target => (59, 130, 246),
        HighlightStyle::Danger => (239, 68, 68),
        HighlightStyle::Success => (34, 197, 94),
    }
}

/// İmleç halka rengi (r, g, b, alfa).
fn cursor_ring(style: CursorStyle) -> (u8, u8, u8, u8) {
    match style {
        CursorStyle::Idle => (255, 255, 255, 150),
        CursorStyle::Ready => (74, 222, 128, 235),
        CursorStyle::Clicking => (248, 113, 113, 245),
        CursorStyle::Alert => (251, 191, 36, 245),
    }
}

/// Genel alfa uygulaması.
fn scale_alpha(base: u8, state_alpha: u8) -> u8 {
    ((base as u32 * state_alpha as u32) / 255) as u8
}

fn append_circle(pb: &mut PathBuilder, cx: f32, cy: f32, r: f32) {
    let k = 0.552_284_8 * r;
    pb.move_to(cx + r, cy);
    pb.cubic_to(cx + r, cy + k, cx + k, cy + r, cx, cy + r);
    pb.cubic_to(cx - k, cy + r, cx - r, cy + k, cx - r, cy);
    pb.cubic_to(cx - r, cy - k, cx - k, cy - r, cx, cy - r);
    pb.cubic_to(cx + k, cy - r, cx + r, cy - k, cx + r, cy);
    pb.close();
}

fn circle_path(cx: f32, cy: f32, r: f32) -> Option<Path> {
    let mut pb = PathBuilder::new();
    append_circle(&mut pb, cx, cy, r);
    pb.finish()
}

/// İki daire arasındaki halka (annulus) — EvenOdd ile.
fn ring_path(cx: f32, cy: f32, outer: f32, inner: f32) -> Option<Path> {
    let mut pb = PathBuilder::new();
    append_circle(&mut pb, cx, cy, outer);
    append_circle(&mut pb, cx, cy, inner);
    pb.finish()
}

fn fill(pixmap: &mut Pixmap, path: &Path, r: u8, g: u8, b: u8, a: u8) {
    let mut paint = Paint::default();
    paint.set_color_rgba8(r, g, b, a);
    pixmap.fill_path(path, &paint, FillRule::EvenOdd, Transform::identity(), None);
}

fn fill_rect(pixmap: &mut Pixmap, x: f32, y: f32, w: f32, h: f32, color: (u8, u8, u8, u8)) {
    if w <= 0.0 || h <= 0.0 {
        return;
    }
    if let Some(rect) = Rect::from_xywh(x, y, w, h) {
        let path = PathBuilder::from_rect(rect);
        let (r, g, b, a) = color;
        fill(pixmap, &path, r, g, b, a);
    }
}

/// Metin genişliği (fontdue ilerleme genişlikleri toplamı).
fn text_width(font: &fontdue::Font, text: &str, size: f32) -> f32 {
    text.chars()
        .map(|c| font.metrics(c, size).advance_width)
        .sum()
}

/// Metni premultiplied RGBA pixmap'e harmanlayarak yazar (sol-üst orijinli).
fn draw_text(
    pixmap: &mut Pixmap,
    font: &fontdue::Font,
    text: &str,
    x: i32,
    baseline: i32,
    size: f32,
    color: (u8, u8, u8),
) {
    let mut pen = x as f32;
    let width = pixmap.width() as i32;
    let height = pixmap.height() as i32;
    let data = pixmap.data_mut();
    for c in text.chars() {
        let (metrics, bitmap) = font.rasterize(c, size);
        let left = pen + metrics.xmin as f32;
        let top = baseline as f32 - metrics.ymin as f32 - metrics.height as f32;
        let li = left.round() as i32;
        let ti = top.round() as i32;
        for gy in 0..metrics.height {
            let py = ti + gy as i32;
            if py < 0 || py >= height {
                continue;
            }
            for gx in 0..metrics.width {
                let px = li + gx as i32;
                if px < 0 || px >= width {
                    continue;
                }
                let coverage = bitmap[gy * metrics.width + gx] as u32;
                if coverage == 0 {
                    continue;
                }
                // Premultiplied kaynak: beyaz ⇒ (a, a, a, a).
                let inv = 255 - coverage;
                let i = ((py as usize * width as usize) + px as usize) * 4;
                data[i] = ((coverage * color.0 as u32) / 255 + (data[i] as u32 * inv) / 255) as u8;
                data[i + 1] =
                    ((coverage * color.1 as u32) / 255 + (data[i + 1] as u32 * inv) / 255) as u8;
                data[i + 2] =
                    ((coverage * color.2 as u32) / 255 + (data[i + 2] as u32 * inv) / 255) as u8;
                data[i + 3] = (coverage + (data[i + 3] as u32 * inv) / 255) as u8;
            }
        }
        pen += metrics.advance_width;
    }
}

/// Sistem fontunu yükler (bulunamazsa `None` → ipucu kutusu metinsiz çizilir).
pub fn load_font() -> Option<fontdue::Font> {
    let candidates: &[&str] = if cfg!(windows) {
        &[
            "C:\\Windows\\Fonts\\segoeui.ttf",
            "C:\\Windows\\Fonts\\arial.ttf",
        ]
    } else {
        &[
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
            "/usr/share/fonts/TTF/DejaVuSans.ttf",
            "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "/usr/share/fonts/liberation/LiberationSans-Regular.ttf",
        ]
    };
    for path in candidates {
        if let Ok(bytes) = std::fs::read(path) {
            match fontdue::Font::from_bytes(bytes, fontdue::FontSettings::default()) {
                Ok(font) => return Some(font),
                Err(e) => tracing::warn!("font açılamadı ({path}): {e:?}"),
            }
        }
    }
    tracing::warn!("sistem fontu bulunamadı — ipucu metni çizilmeyecek");
    None
}

/// Durumu pixmap'e çizer. `origin` sanal ekranın sol üst köşesidir
/// (negatif koordinatlı çoklu monitör düzenleri için).
pub fn draw(
    pixmap: &mut Pixmap,
    state: &OverlayState,
    origin: (i32, i32),
    font: Option<&fontdue::Font>,
) {
    pixmap.fill(Color::from_rgba8(0, 0, 0, 0));
    if state.alpha == 0 || (!state.visible && state.fade_start.is_none()) {
        return;
    }
    let (ox, oy) = origin;
    let global = state.alpha;

    // --- Hedef vurgusu ---
    if let Some((bbox, style)) = state.highlight {
        let (r, g, b) = highlight_color(style);
        let x = bbox.x - ox as f64;
        let y = bbox.y - oy as f64;
        if bbox.w > 0.0 && bbox.h > 0.0 {
            let (sx, sy, sw, sh) = (x as f32, y as f32, bbox.w as f32, bbox.h as f32);
            // Yarı saydam dolgu.
            fill_rect(pixmap, sx, sy, sw, sh, (r, g, b, scale_alpha(45, global)));
            // Kenarlık: dört dolu dikdörtgen.
            let a = scale_alpha(235, global);
            fill_rect(pixmap, sx, sy, sw, BORDER, (r, g, b, a));
            fill_rect(pixmap, sx, sy + sh - BORDER, sw, BORDER, (r, g, b, a));
            fill_rect(pixmap, sx, sy, BORDER, sh, (r, g, b, a));
            fill_rect(pixmap, sx + sw - BORDER, sy, BORDER, sh, (r, g, b, a));
        }
    }

    // --- İmleç halkası ---
    if state.cursor.is_some() {
        let (cx, cy) = (
            (state.cursor_pos.0 - ox as f64) as f32,
            (state.cursor_pos.1 - oy as f64) as f32,
        );
        let (r, g, b, base_a) = cursor_ring(state.cursor_style);
        let a = scale_alpha(base_a, global);
        let (outer, inner) = match state.cursor_style {
            CursorStyle::Idle => (12.0, 9.0),
            CursorStyle::Ready => (17.0, 13.0),
            CursorStyle::Clicking => (22.0, 17.0),
            CursorStyle::Alert => (17.0, 13.0),
        };
        if let Some(path) = ring_path(cx, cy, outer, inner) {
            fill(pixmap, &path, r, g, b, a);
        }
        // Tıklama dalgası.
        if state.cursor_style == CursorStyle::Clicking {
            if let Some(path) = ring_path(cx, cy, 30.0, 26.0) {
                fill(pixmap, &path, r, g, b, scale_alpha(120, global));
            }
        }
        // Merkez noktası (sistemin imleci gizliyken görünürlük).
        if let Some(path) = circle_path(cx, cy, 2.5) {
            fill(pixmap, &path, 255, 255, 255, scale_alpha(220, global));
        }
    }

    // --- İpucu balonu ---
    if let Some((text, x, y)) = &state.tooltip {
        if !text.is_empty() {
            let tw = font
                .map(|f| text_width(f, text, TOOLTIP_SIZE))
                .unwrap_or(120.0);
            let box_w = (tw + TOOLTIP_PAD * 2.0).min(TOOLTIP_MAX_W);
            let box_h = TOOLTIP_SIZE + TOOLTIP_PAD * 2.0;
            let mut bx = (*x - ox as f64) as f32 + 16.0;
            let mut by = (*y - oy as f64) as f32 - box_h - 16.0;
            let pw = pixmap.width() as f32;
            let ph = pixmap.height() as f32;
            if bx + box_w > pw - 4.0 {
                bx = (*x - ox as f64) as f32 - box_w - 16.0;
            }
            if bx < 4.0 {
                bx = 4.0;
            }
            if by < 4.0 {
                by = (*y - oy as f64) as f32 + 20.0;
            }
            if by + box_h > ph - 4.0 {
                by = ph - 4.0 - box_h;
            }
            // Arka plan + ince kenar.
            fill_rect(
                pixmap,
                bx,
                by,
                box_w,
                box_h,
                (17, 24, 39, scale_alpha(235, global)),
            );
            fill_rect(
                pixmap,
                bx,
                by,
                box_w,
                1.0,
                (255, 255, 255, scale_alpha(60, global)),
            );
            if let Some(font) = font {
                // Kırp: sığmayan karakterler atlanır.
                let mut shown = String::new();
                for c in text.chars() {
                    if text_width(font, &format!("{shown}{c}"), TOOLTIP_SIZE) + TOOLTIP_PAD * 2.0
                        > box_w
                    {
                        break;
                    }
                    shown.push(c);
                }
                let baseline = by + TOOLTIP_PAD + TOOLTIP_SIZE;
                draw_text(
                    pixmap,
                    font,
                    &shown,
                    (bx + TOOLTIP_PAD) as i32,
                    baseline as i32,
                    TOOLTIP_SIZE,
                    (248, 250, 252),
                );
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use agent_core::types::BBox;

    fn alpha_at(pixmap: &Pixmap, x: usize, y: usize) -> u8 {
        pixmap.data()[(y * pixmap.width() as usize + x) * 4 + 3]
    }

    #[test]
    fn hidden_state_draws_nothing() {
        let mut pixmap = Pixmap::new(64, 64).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = false;
        draw(&mut pixmap, &state, (0, 0), None);
        assert!(
            pixmap.data().iter().all(|&b| b == 0),
            "gizliyken tam saydam"
        );
    }

    #[test]
    fn highlight_border_has_pixels() {
        let mut pixmap = Pixmap::new(80, 80).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.highlight = Some((BBox::new(10.0, 10.0, 50.0, 30.0), HighlightStyle::Target));
        draw(&mut pixmap, &state, (0, 0), None);
        assert!(alpha_at(&pixmap, 11, 11) > 0, "kenarlık üst sol köşede");
        // Dolgu alanı saydam değil.
        assert!(alpha_at(&pixmap, 35, 25) > 0);
        // Uzak köşe saydam.
        assert_eq!(alpha_at(&pixmap, 75, 75), 0);
    }

    #[test]
    fn cursor_ring_drawn() {
        let mut pixmap = Pixmap::new(80, 80).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.cursor = Some((40.0, 40.0));
        state.cursor_pos = (40.0, 40.0);
        state.cursor_style = CursorStyle::Ready;
        draw(&mut pixmap, &state, (0, 0), None);
        // Halka bandı: yarıçap 13..17 → sol kenar (40-15=25).
        assert!(alpha_at(&pixmap, 25, 40) > 0, "halka bandında piksel");
        // İç boşluk: yarıçap < 13 → merkez çevresi (40-8=32) boş.
        assert_eq!(alpha_at(&pixmap, 32, 40), 0, "halka içi boş");
    }

    #[test]
    fn tooltip_box_drawn_without_font() {
        let mut pixmap = Pixmap::new(200, 100).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.tooltip = Some(("Merhaba".into(), 60.0, 60.0));
        draw(&mut pixmap, &state, (0, 0), None);
        // Kutu imlecin üstünde: y ≈ 60 - h - 16.
        let mut found = false;
        for y in 0..100 {
            for x in 0..200 {
                if alpha_at(&pixmap, x, y) > 0 {
                    found = true;
                    break;
                }
            }
            if found {
                break;
            }
        }
        assert!(found, "ipucu kutusu çizilmiş olmalı");
    }

    #[test]
    fn origin_offset_shifts_drawing() {
        let mut pixmap = Pixmap::new(80, 80).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.highlight = Some((BBox::new(60.0, 60.0, 10.0, 10.0), HighlightStyle::Danger));
        // Ekran (60,60) → pencere orijini (50,50) ise pixmap'te (10,10).
        draw(&mut pixmap, &state, (50, 50), None);
        assert!(alpha_at(&pixmap, 11, 11) > 0);
        assert_eq!(alpha_at(&pixmap, 61, 61), 0);
    }
}
