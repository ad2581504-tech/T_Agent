//! tiny-skia ile overlay çizimi — platform bağımsız ve birim testli.
//!
//! Yapay zekâ imleci DeskDive'ın imleç dilini izler (lymvista/DeskDive,
//! MIT OR Apache-2.0, `src/overlay/render.rs`): gerçek fare imleci hedefe
//! süzülürken arkasında incelerek sönen parlak bir iz, ucunda küçük bir nokta,
//! hedefte cam gibi bir halka ya da yuvarlak köşeli çerçeve, varışta genişleyen
//! bir halka ve tıklamada içten dışa açılan bir dalga. DeskDive buz mavisi
//! kullanır; T-Agent kendi turkuazını kullanır. Klavye eylemlerinde imlecin
//! yanında koyu bir rozet ne yazıldığını söyler. Ajan çalışırken ekran
//! kenarında ince turkuaz bir parıltı görünür.

use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use std::time::Instant;

use tiny_skia::{
    Color, FillRule, LineCap, LineJoin, Paint, Path, PathBuilder, Pixmap, Rect, Stroke, Transform,
};

use super::{OverlayState, LANDING_MS, RIPPLE_MS, TRAIL_LIFE};

/// Rozet metni boyutu (px).
const TOOLTIP_SIZE: f32 = 14.0;
/// Rozet yatay dolgu payı (px).
const TOOLTIP_PAD: f32 = 10.0;
/// Rozet azami genişlik (px).
const TOOLTIP_MAX_W: f32 = 380.0;
/// Ekran kenarı çerçevesi kalınlığı (px).
const EDGE: f32 = 3.0;
/// İz ve parıltı rengi: T-Agent turkuazı (#2DD4BF). DeskDive'da #7DD3FC.
const GLOW: (u8, u8, u8) = (45, 212, 191);
/// Açık zeminde de okunan koyu turkuaz çizgi (#0F766E).
const LINE: (u8, u8, u8) = (15, 118, 110);
/// Yumuşak gölge (#0F172A).
const SOFT_SHADOW: (u8, u8, u8) = (15, 23, 42);
/// Dalga halkasının iç ve dış rengi (DeskDive INK / COAL).
const INK: (u8, u8, u8) = (244, 241, 234);
const COAL: (u8, u8, u8) = (20, 21, 24);
/// Rozet zemini ve kenarı (DeskDive DARK / RIM).
const DARK: (u8, u8, u8, u8) = (20, 21, 24, 250);
const RIM: (u8, u8, u8) = (116, 116, 119);
/// Ekran kenarı parıltısı (ana marka turkuazı #1A6873'ün parlak tonu).
const EDGE_COLOR: (u8, u8, u8) = (20, 184, 166);

/// Vurgu stilinin rengi.
fn highlight_color(style: HighlightStyle) -> (u8, u8, u8) {
    match style {
        HighlightStyle::Target => LINE,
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
    let g = global as f32 / 255.0;
    let a = |opacity: f32| (opacity.clamp(0.0, 1.0) * 255.0 * g) as u8;
    let local = |(x, y): (f64, f64)| ((x - ox as f64) as f32, (y - oy as f64) as f32);

    // --- Ekran kenarı: "yapay zekâ kontrolde" parıltısı ---
    let (pw, ph) = (pixmap.width() as f32, pixmap.height() as f32);
    for (inset, width, al) in [(0.0, EDGE, 200u8), (EDGE, 3.0, 40), (EDGE + 3.0, 5.0, 14)] {
        let edge = (
            EDGE_COLOR.0,
            EDGE_COLOR.1,
            EDGE_COLOR.2,
            scale_alpha(al, global),
        );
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

    // --- Hedef: öğe çerçevesi ya da (öğe yoksa) noktada cam halka ---
    if let Some((bbox, style)) = state.highlight {
        let (r, gg, b) = highlight_color(style);
        let (x, y) = local((bbox.x, bbox.y));
        if bbox.w > 0.0 && bbox.h > 0.0 {
            let pad = 3.0;
            let (sx, sy, sw, sh) = (
                x - pad,
                y - pad,
                bbox.w as f32 + pad * 2.0,
                bbox.h as f32 + pad * 2.0,
            );
            if let Some(path) = rounded_rect_path(sx, sy, sw, sh, 8.0) {
                fill(pixmap, &path, GLOW.0, GLOW.1, GLOW.2, a(0.10));
                stroke(pixmap, &path, (GLOW.0, GLOW.1, GLOW.2, a(0.35)), 4.0);
                stroke(
                    pixmap,
                    &path,
                    (SOFT_SHADOW.0, SOFT_SHADOW.1, SOFT_SHADOW.2, a(0.18)),
                    2.6,
                );
                stroke(pixmap, &path, (r, gg, b, a(0.92)), 1.6);
            }
        } else if let Some(path) = circle_path(x, y, 21.0) {
            stroke(pixmap, &path, (GLOW.0, GLOW.1, GLOW.2, a(0.30)), 4.0);
            stroke(
                pixmap,
                &path,
                (SOFT_SHADOW.0, SOFT_SHADOW.1, SOFT_SHADOW.2, a(0.18)),
                2.4,
            );
            stroke(pixmap, &path, (r, gg, b, a(0.85)), 1.5);
        }
    }

    // --- Hareket izi: sıraya göre incelen ve sönen parlak çizgi ---
    let life = TRAIL_LIFE.as_secs_f32();
    let samples: Vec<((f32, f32), f32)> = state
        .trail
        .iter()
        .map(|&(p, at)| {
            let age = now.saturating_duration_since(at).as_secs_f32();
            (local(p), (1.0 - age / life).clamp(0.0, 1.0))
        })
        .collect();
    if samples.len() >= 2 {
        let last = (samples.len() - 1) as f32;
        for (i, pair) in samples.windows(2).enumerate() {
            let weight = (i + 1) as f32 / last;
            let mut line = PathBuilder::new();
            line.move_to(pair[0].0 .0, pair[0].0 .1);
            line.line_to(pair[1].0 .0, pair[1].0 .1);
            if let Some(path) = line.finish() {
                stroke(
                    pixmap,
                    &path,
                    (GLOW.0, GLOW.1, GLOW.2, a((0.2 + 0.6 * weight) * pair[0].1)),
                    1.0 + 4.0 * weight,
                );
            }
        }
    }
    if let Some(&(p, opacity)) = samples.last() {
        if let Some(dot) = circle_path(p.0, p.1, 3.0) {
            fill(pixmap, &dot, GLOW.0, GLOW.1, GLOW.2, a(opacity));
        }
    }

    // --- Varış halkası ---
    if let Some((p, at)) = state.landing {
        let t = (now.saturating_duration_since(at).as_millis() as f32 / LANDING_MS as f32).min(1.0);
        let (x, y) = local(p);
        if let Some(ring) = circle_path(x, y, 8.0 + 24.0 * t) {
            stroke(pixmap, &ring, (GLOW.0, GLOW.1, GLOW.2, a(1.0 - t)), 2.0);
        }
    }

    let Some(_) = state.cursor else {
        return;
    };
    let (cx, cy) = local(state.cursor_pos);

    // --- Tıklama dalgası: koyu + açık çift halka, içten dışa ---
    if let Some(at) = state.click_at {
        let t = (now.saturating_duration_since(at).as_millis().min(RIPPLE_MS) as f32)
            / RIPPLE_MS as f32;
        let radius = 28.0 - 20.0 * (1.0 - t).powi(3);
        if let Some(ring) = circle_path(cx, cy, radius) {
            stroke(pixmap, &ring, (COAL.0, COAL.1, COAL.2, a(1.0 - t)), 3.5);
            stroke(pixmap, &ring, (INK.0, INK.1, INK.2, a(1.0 - t)), 1.5);
        }
    }

    // --- Ajan imleci: turkuaz ok, beyaz kenar, yumuşak gölge ve parıltı.
    // Gerçek imlecin üstüne biraz büyük çizilir; görev boyunca hep görünür.
    let press = if state.click_at.is_some() { 0.9 } else { 1.0 };
    let scale = ARROW_SCALE * press;
    if let Some(halo) = circle_path(cx, cy, 14.0) {
        fill(pixmap, &halo, GLOW.0, GLOW.1, GLOW.2, a(0.16));
    }
    if let Some(shadow) = arrow_path(cx + 1.5, cy + 3.0, scale) {
        fill(pixmap, &shadow, COAL.0, COAL.1, COAL.2, a(0.35));
    }
    if let Some(arrow) = arrow_path(cx, cy, scale) {
        stroke(pixmap, &arrow, (255, 255, 255, a(1.0)), 3.0);
        fill(pixmap, &arrow, GLOW.0, GLOW.1, GLOW.2, a(1.0));
        stroke(pixmap, &arrow, (LINE.0, LINE.1, LINE.2, a(0.9)), 1.0);
    }

    // --- Klavye rozeti: ne yazıldığı / hangi tuşa basıldığı ---
    let typing = state.cursor_style == CursorStyle::Typing && state.typing_since.is_some();
    if !typing && state.cursor_style != CursorStyle::Alert {
        return;
    }
    let text: &str = match &state.tooltip {
        Some((t, _, _)) if !t.trim().is_empty() => t.as_str(),
        _ => "Yazıyor",
    };
    let dots_w = if typing { 26.0 } else { 0.0 };
    let tw = font
        .map(|f| text_width(f, text, TOOLTIP_SIZE))
        .unwrap_or(8.0 * text.chars().count() as f32);
    let box_w = (tw + TOOLTIP_PAD * 2.0 + dots_w).min(TOOLTIP_MAX_W);
    let box_h = TOOLTIP_SIZE + 14.0;
    let mut bx = cx + 18.0;
    let mut by = cy + 24.0;
    if bx + box_w > pw - 8.0 {
        bx = cx - box_w - 10.0;
    }
    if by + box_h > ph - 8.0 {
        by = cy - box_h - 10.0;
    }
    bx = bx.max(8.0);
    by = by.max(8.0);
    if let Some(pill) = rounded_rect_path(bx, by, box_w, box_h, 10.0) {
        fill(
            pixmap,
            &pill,
            DARK.0,
            DARK.1,
            DARK.2,
            scale_alpha(DARK.3, global),
        );
        stroke(pixmap, &pill, (RIM.0, RIM.1, RIM.2, global), 1.5);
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
            (INK.0, INK.1, INK.2, global),
        );
    }
    // --- Yazma göstergesi: sırayla parlayan turkuaz üç nokta ---
    if let Some(since) = state.typing_since.filter(|_| typing) {
        let phase = now.saturating_duration_since(since).as_millis() as f32 / 900.0;
        let base_x = bx + box_w - TOOLTIP_PAD - dots_w + 6.0;
        let mid_y = by + box_h / 2.0;
        for i in 0..3 {
            let p = (phase - i as f32 * 0.18).rem_euclid(1.0);
            let wave = if p < 0.5 {
                (p * 2.0 * std::f32::consts::PI).sin().max(0.0)
            } else {
                0.0
            };
            let al = scale_alpha((120.0 + 135.0 * wave) as u8, global);
            if let Some(dot) = circle_path(base_x + i as f32 * 7.0, mid_y - 2.5 * wave, 2.3) {
                fill(pixmap, &dot, GLOW.0, GLOW.1, GLOW.2, al);
            }
        }
    }
}

/// Ok imleci çokgeni (uç 0,0; piksel).
const ARROW: [(f32, f32); 7] = [
    (0.0, 0.0),
    (0.0, 22.0),
    (5.6, 17.2),
    (9.6, 25.6),
    (13.4, 23.9),
    (9.5, 15.8),
    (16.6, 15.8),
];
/// Ok ölçeği: sistem imlecini örtecek kadar büyük.
const ARROW_SCALE: f32 = 1.9;

/// Ok imleci yolu (uç `x, y`, `scale` ölçekli).
fn arrow_path(x: f32, y: f32, scale: f32) -> Option<Path> {
    let mut pb = PathBuilder::new();
    pb.move_to(x, y);
    for (px, py) in ARROW.iter().skip(1) {
        pb.line_to(x + px * scale, y + py * scale);
    }
    pb.close();
    pb.finish()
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
    fn trail_and_tip_dot_drawn_in_teal() {
        let mut pixmap = Pixmap::new(200, 120).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        let now = Instant::now();
        state.cursor = Some((20.0, 60.0));
        state.cursor_pos = (20.0, 60.0);
        for x in [60.0, 100.0, 140.0] {
            state.push_sample((x, 60.0), now);
        }
        draw(&mut pixmap, &state, (0, 0), None, now);
        // İzin ortası boyalı ve turkuaz (yeşil > kırmızı).
        let i = (60 * 200 + 120) * 4;
        assert!(pixmap.data()[i + 3] > 60, "iz çizilmeli");
        assert!(pixmap.data()[i + 1] > pixmap.data()[i], "iz turkuaz olmalı");
        // Ucun sağ altında turkuaz ajan oku görünür; uzak köşe boş.
        let (x, y) = (
            state.cursor_pos.0 as usize + 4,
            state.cursor_pos.1 as usize + 14,
        );
        assert_eq!(alpha_at(&pixmap, x, y), 255, "ajan oku çizilmeli");
        assert_eq!(alpha_at(&pixmap, 100, 30), 0);
    }

    #[test]
    fn point_target_draws_a_ring_not_a_box() {
        let mut pixmap = Pixmap::new(120, 120).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.highlight = Some((BBox::new(60.0, 60.0, 0.0, 0.0), HighlightStyle::Target));
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        assert!(alpha_at(&pixmap, 81, 60) > 0, "halka yarıçapı 21");
        assert_eq!(alpha_at(&pixmap, 60, 60), 0, "halkanın içi boş");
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
    fn typing_badge_drawn_without_font() {
        let mut pixmap = Pixmap::new(200, 100).expect("pixmap");
        let mut state = OverlayState::initial();
        state.visible = true;
        state.cursor = Some((60.0, 30.0));
        state.cursor_pos = (60.0, 30.0);
        state.cursor_style = CursorStyle::Typing;
        state.typing_since = Some(Instant::now());
        state.tooltip = Some(("Merhaba".into(), 60.0, 30.0));
        draw(&mut pixmap, &state, (0, 0), None, Instant::now());
        // Rozet imlecin sağ altında: x ≈ 78.., y ≈ 54..
        assert!(alpha_at(&pixmap, 90, 66) > 200, "rozet çizilmeli");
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
