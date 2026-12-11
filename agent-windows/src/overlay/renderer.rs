//! tiny-skia ile overlay çizimi — platform bağımsız ve birim testli.
//!
//! Yapay zekâ imleci: yumuşak gölgeli, beyaz kenarlı mavi bir ok; yanında
//! ne yaptığını söyleyen mavi bir etiket (yazarken üç nokta göstergesi) ve
//! tıklamada genişleyen bir dalga. Ajan çalışırken ekranın kenarında ince
//! mavi bir parıltı görünür; böylece kontrolün yapay zekâda olduğu her
//! uygulamada anlaşılır.

use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use std::time::Instant;

use tiny_skia::{
    Color, FillRule, LineCap, LineJoin, Paint, Path, PathBuilder, Pixmap, Rect, Stroke, Transform,
};

use super::{OverlayState, RIPPLE_MS};

/// Etiket metni boyutu (px).
const TOOLTIP_SIZE: f32 = 14.0;
/// Etiket yatay dolgu payı (px).
const TOOLTIP_PAD: f32 = 10.0;
/// Etiket azami genişlik (px).
const TOOLTIP_MAX_W: f32 = 380.0;
/// Vurgu kenar kalınlığı (px).
const BORDER: f32 = 2.0;
/// Ekran kenarı çerçevesi kalınlığı (px).
const EDGE: f32 = 3.0;
/// Ana renk: mavi (#2563EB).
const BLUE: (u8, u8, u8) = (37, 99, 235);
/// İmleç etiketi (ipucu yokken).
const LABEL: &str = "T_Agent";
/// Ok imleci çokgeni (uç 0,0; piksel). Klasik işaretçiden biraz daha
/// dolgun ve kısa kuyruklu; köşeler çizimde yuvarlatılır.
const ARROW: [(f32, f32); 7] = [
    (0.0, 0.0),
    (0.0, 22.0),
    (5.6, 17.2),
    (9.6, 25.6),
    (13.4, 23.9),
    (9.5, 15.8),
    (16.6, 15.8),
];
/// Ok ölçeği (yüksek DPI ekranlarda da okunaklı olsun).
const ARROW_SCALE: f32 = 1.25;

/// Vurgu stilinin rengi.
fn highlight_color(style: HighlightStyle) -> (u8, u8, u8) {
    match style {
        HighlightStyle::Target => BLUE,
        HighlightStyle::Danger => (239, 68, 68),
        HighlightStyle::Success => (34, 197, 94),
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
    // (r, g, b, genel alfa)
    color: (u8, u8, u8, u8),
) {
    let global_alpha = color.3;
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
                let coverage = (bitmap[gy * metrics.width + gx] as u32 * global_alpha as u32) / 255;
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
    now: Instant,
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
            // Hedefin biraz dışına taşan yuvarlak köşeli çerçeve.
            let pad = 3.0;
            let (sx, sy, sw, sh) = (
                x as f32 - pad,
                y as f32 - pad,
                bbox.w as f32 + pad * 2.0,
                bbox.h as f32 + pad * 2.0,
            );
            let radius = 6.0_f32.min(sw / 2.0).min(sh / 2.0);
            if let Some(path) = rounded_rect_path(sx, sy, sw, sh, radius) {
                fill(pixmap, &path, r, g, b, scale_alpha(28, global));
                stroke(pixmap, &path, (r, g, b, scale_alpha(235, global)), BORDER);
            }
        }
    }

    // --- Ekran kenarı: "yapay zekâ kontrolde" parıltısı ---
    let (pw, ph) = (pixmap.width() as f32, pixmap.height() as f32);
    // İçe doğru sönen katmanlar: keskin çizgi + yumuşak hale.
    for (inset, width, a) in [(0.0, EDGE, 210u8), (EDGE, 3.0, 45), (EDGE + 3.0, 5.0, 16)] {
        let edge = (BLUE.0, BLUE.1, BLUE.2, scale_alpha(a, global));
        fill_rect(pixmap, inset, inset, pw - inset * 2.0, width, edge);
        fill_rect(
            pixmap,
            inset,
            ph - inset - width,
            pw - inset * 2.0,
            width,
            edge,
        );
        fill_rect(
            pixmap,
            inset,
            inset + width,
            width,
            ph - (inset + width) * 2.0,
            edge,
        );
        fill_rect(
            pixmap,
            pw - inset - width,
            inset + width,
            width,
            ph - (inset + width) * 2.0,
            edge,
        );
    }

    let Some(_) = state.cursor else {
        return;
    };
    let (cx, cy) = (
        (state.cursor_pos.0 - ox as f64) as f32,
        (state.cursor_pos.1 - oy as f64) as f32,
    );
    let (r, g, b) = match state.cursor_style {
        CursorStyle::Alert => (217, 119, 6),
        _ => BLUE,
    };

    // --- Tıklama: basma dairesi + iki halkalı, yavaşlayarak genişleyen dalga ---
    let mut press = 1.0_f32;
    if let Some(at) = state.click_at {
        let ms = now.saturating_duration_since(at).as_millis().min(RIPPLE_MS) as f32;
        let t = ms / RIPPLE_MS as f32;
        // Basma anında imleç hafifçe küçülür ve geri gelir.
        press = 1.0 - 0.12 * (1.0 - (t * 4.0).min(1.0)) * (t * 8.0).min(1.0);
        if t < 0.35 {
            let k = t / 0.35;
            let a = scale_alpha((70.0 * (1.0 - k)) as u8, global);
            if let Some(dot) = circle_path(cx, cy, 6.0 + 10.0 * ease_out(k)) {
                fill(pixmap, &dot, r, g, b, a);
            }
        }
        for (delay, max_r, base_a) in [(0.0_f32, 30.0_f32, 190.0_f32), (0.18, 22.0, 120.0)] {
            if t <= delay {
                continue;
            }
            let k = ((t - delay) / (1.0 - delay)).min(1.0);
            let rr = 5.0 + max_r * ease_out(k);
            let a = scale_alpha((base_a * (1.0 - k)) as u8, global);
            if let Some(path) = ring_path(cx, cy, rr, (rr - 2.5).max(0.0)) {
                fill(pixmap, &path, r, g, b, a);
            }
        }
    }

    // --- Ok imleci: yumuşak gölge, beyaz kenar, mavi dolgu ---
    let scale = ARROW_SCALE * press;
    if let Some(shadow) = arrow_path(cx + 1.0, cy + 2.5, scale) {
        // Bulanık gölge taklidi: genişten dara, düşük alfalı katmanlar.
        for (w, a) in [(9.0, 10u8), (6.0, 16), (3.5, 24)] {
            stroke(pixmap, &shadow, (0, 0, 0, scale_alpha(a, global)), w);
        }
        fill(pixmap, &shadow, 0, 0, 0, scale_alpha(40, global));
    }
    if let Some(arrow) = arrow_path(cx, cy, scale) {
        stroke(pixmap, &arrow, (255, 255, 255, global), 3.2);
        fill(pixmap, &arrow, r, g, b, global);
        // Üst kenarda ince bir parlaklık (düz renkten daha canlı görünür).
        stroke(
            pixmap,
            &arrow,
            (255, 255, 255, scale_alpha(60, global)),
            1.0,
        );
        fill(pixmap, &arrow, r, g, b, scale_alpha(200, global));
    }

    // --- Etiket: ne yaptığını söyleyen mavi hap ---
    let typing = state.cursor_style == CursorStyle::Typing && state.typing_since.is_some();
    let text: &str = match &state.tooltip {
        Some((t, _, _)) if !t.trim().is_empty() => t.as_str(),
        _ if typing => "Yazıyor",
        _ => LABEL,
    };
    let dots_w = if typing { 26.0 } else { 0.0 };
    let tw = font
        .map(|f| text_width(f, text, TOOLTIP_SIZE))
        .unwrap_or(8.0 * text.chars().count() as f32);
    let box_w = (tw + TOOLTIP_PAD * 2.0 + dots_w).min(TOOLTIP_MAX_W);
    let box_h = TOOLTIP_SIZE + 14.0;
    let mut bx = cx + 18.0 * ARROW_SCALE;
    let mut by = cy + 26.0 * ARROW_SCALE;
    if bx + box_w > pw - 8.0 {
        bx = cx - box_w - 10.0;
    }
    if by + box_h > ph - 8.0 {
        by = cy - box_h - 10.0;
    }
    bx = bx.max(8.0);
    by = by.max(8.0);
    // Hap gölgesi.
    for (grow, dy, a) in [(4.0, 3.0, 14u8), (2.0, 2.0, 22), (0.5, 1.0, 30)] {
        if let Some(sh) = rounded_rect_path(
            bx - grow,
            by - grow + dy,
            box_w + grow * 2.0,
            box_h + grow * 2.0,
            box_h / 2.0 + grow,
        ) {
            fill(pixmap, &sh, 0, 0, 0, scale_alpha(a, global));
        }
    }
    if let Some(pill) = rounded_rect_path(bx, by, box_w, box_h, box_h / 2.0) {
        fill(pixmap, &pill, r, g, b, scale_alpha(245, global));
        stroke(pixmap, &pill, (255, 255, 255, scale_alpha(90, global)), 1.0);
    }
    if let Some(font) = font {
        // Sığmayan karakterler "…" ile kısaltılır.
        let max_text = box_w - TOOLTIP_PAD * 2.0 - dots_w;
        let mut shown = String::new();
        let mut cut = false;
        let fits = text_width(font, text, TOOLTIP_SIZE) <= max_text + 0.5;
        for c in text.chars().take_while(|_| !fits) {
            if text_width(font, &format!("{shown}{c}…"), TOOLTIP_SIZE) > max_text {
                cut = true;
                break;
            }
            shown.push(c);
        }
        if fits {
            shown = text.to_string();
        } else if cut {
            shown.push('…');
        }
        let baseline = by + (box_h + TOOLTIP_SIZE) / 2.0 - 2.5;
        draw_text(
            pixmap,
            font,
            &shown,
            (bx + TOOLTIP_PAD) as i32,
            baseline as i32,
            TOOLTIP_SIZE,
            (255, 255, 255, global),
        );
    }
    // --- Yazma göstergesi: sırayla parlayıp zıplayan üç nokta ---
    if let Some(since) = state.typing_since.filter(|_| typing) {
        let phase = now.saturating_duration_since(since).as_millis() as f32 / 900.0;
        let base_x = bx + box_w - TOOLTIP_PAD - dots_w + 6.0;
        let mid_y = by + box_h / 2.0;
        for i in 0..3 {
            let p = (phase - i as f32 * 0.18).rem_euclid(1.0);
            // 0..1 arasında tek tepe (sinüs yarım dalgası).
            let wave = if p < 0.5 {
                (p * 2.0 * std::f32::consts::PI).sin().max(0.0)
            } else {
                0.0
            };
            let a = scale_alpha((120.0 + 135.0 * wave) as u8, global);
            if let Some(dot) = circle_path(base_x + i as f32 * 7.0, mid_y - 2.5 * wave, 2.3) {
                fill(pixmap, &dot, 255, 255, 255, a);
            }
        }
    }
}

/// Hızlı başlayıp yumuşakça duran eğri (ease-out cubic).
fn ease_out(t: f32) -> f32 {
    1.0 - (1.0 - t).powi(3)
}

fn circle_path(cx: f32, cy: f32, r: f32) -> Option<Path> {
    let mut pb = PathBuilder::new();
    append_circle(&mut pb, cx, cy, r);
    pb.finish()
}

fn stroke(pixmap: &mut Pixmap, path: &Path, color: (u8, u8, u8, u8), width: f32) {
    let mut paint = Paint::default();
    paint.set_color_rgba8(color.0, color.1, color.2, color.3);
    paint.anti_alias = true;
    let stroke = Stroke {
        width,
        line_join: LineJoin::Round,
        line_cap: LineCap::Round,
        ..Stroke::default()
    };
    pixmap.stroke_path(path, &paint, &stroke, Transform::identity(), None);
}

/// Ok imleci yolu (uç `x, y`, `scale` ölçekli).
fn arrow_path(x: f32, y: f32, scale: f32) -> Option<Path> {
    let mut pb = PathBuilder::new();
    let (fx, fy) = ARROW[0];
    pb.move_to(x + fx * scale, y + fy * scale);
    for (px, py) in ARROW.iter().skip(1) {
        pb.line_to(x + px * scale, y + py * scale);
    }
    pb.close();
    pb.finish()
}

/// Yuvarlak köşeli dikdörtgen yolu.
fn rounded_rect_path(x: f32, y: f32, w: f32, h: f32, r: f32) -> Option<Path> {
    if w <= 0.0 || h <= 0.0 {
        return None;
    }
    let r = r.min(w / 2.0).min(h / 2.0);
    let mut pb = PathBuilder::new();
    pb.move_to(x + r, y);
    pb.line_to(x + w - r, y);
    pb.quad_to(x + w, y, x + w, y + r);
    pb.line_to(x + w, y + h - r);
    pb.quad_to(x + w, y + h, x + w - r, y + h);
    pb.line_to(x + r, y + h);
    pb.quad_to(x, y + h, x, y + h - r);
    pb.line_to(x, y + r);
    pb.quad_to(x, y, x + r, y);
    pb.close();
    pb.finish()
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
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        assert!(
            pixmap.data().iter().all(|&b| b == 0),
            "gizliyken tam saydam"
        );
    }

    #[test]
    fn highlight_border_has_pixels() {
        let mut pixmap = Pixmap::new(120, 120).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.highlight = Some((BBox::new(20.0, 20.0, 50.0, 30.0), HighlightStyle::Target));
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        // Kenarlık hedefin 3 px dışında: üst kenar y ≈ 17.
        assert!(alpha_at(&pixmap, 40, 17) > 150, "üst kenarlık opak olmalı");
        // Dolgu alanı saydam değil.
        assert!(alpha_at(&pixmap, 45, 35) > 0);
        // Vurgu ve ekran kenarı dışındaki nokta saydam.
        assert_eq!(alpha_at(&pixmap, 90, 90), 0);
    }

    #[test]
    fn arrow_cursor_and_label_drawn() {
        let mut pixmap = Pixmap::new(200, 120).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.cursor = Some((40.0, 40.0));
        state.cursor_pos = (40.0, 40.0);
        state.cursor_style = CursorStyle::Ready;
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        // Okun içi (uçtan biraz aşağı-sağ) dolu ve mavi.
        let i = (52 * 200 + 43) * 4;
        assert!(pixmap.data()[i + 3] > 200, "ok içi opak olmalı");
        assert!(pixmap.data()[i + 2] > pixmap.data()[i], "ok mavi olmalı");
        // Okun solu (uçtan 6 px sol) boş.
        assert_eq!(alpha_at(&pixmap, 34, 50), 0);
        // Etiket hapı imlecin sağ altında.
        assert!(alpha_at(&pixmap, 70, 72) > 0, "etiket çizilmeli");
    }

    #[test]
    fn edge_frame_drawn_when_visible() {
        let mut pixmap = Pixmap::new(100, 100).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        assert!(alpha_at(&pixmap, 50, 0) > 0);
        assert!(alpha_at(&pixmap, 0, 50) > 0);
        assert_eq!(alpha_at(&pixmap, 50, 50), 0);
    }

    #[test]
    fn tooltip_box_drawn_without_font() {
        let mut pixmap = Pixmap::new(200, 100).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.cursor = Some((60.0, 30.0));
        state.cursor_pos = (60.0, 30.0);
        state.tooltip = Some(("Merhaba".into(), 60.0, 30.0));
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        // Hap imlecin sağ altında: x ≈ 80.., y ≈ 54..
        let mut found = false;
        for y in 54..80 {
            for x in 85..140 {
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
        draw(&mut pixmap, &state, (50, 50), None, Instant::now());
        assert!(alpha_at(&pixmap, 11, 11) > 0);
        assert_eq!(alpha_at(&pixmap, 61, 61), 0);
    }
}
