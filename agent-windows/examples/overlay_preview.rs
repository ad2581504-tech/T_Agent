//! Yapay zekâ imlecinin (DeskDive tarzı iz + hedef halkası + varış halkası +
//! tıklama dalgası, T-Agent turkuazı) önizleme karelerini PNG olarak üretir.
//! Windows gerekmez.
//!
//! `cargo run -p agent-windows --example overlay_preview -- <çıktı-klasörü>`
//! Kareler saydam arka planlıdır; bir ekran görüntüsünün üstüne bindirilip
//! GIF yapılabilir. Gerçek uygulamada imleci yürütücü taşır ve overlay her
//! adımı iz olarak çizer; burada aynı yol `push_sample` ile canlandırılır.

use std::time::{Duration, Instant};

use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use agent_core::types::BBox;
use agent_windows::overlay::{curved_point, ease_in_out, renderer, OverlayState};
use tiny_skia::Pixmap;

const W: u32 = 1280;
const H: u32 = 800;
const FPS: u64 = 30;

/// Süren süzülme: (başlangıç, hedef, başlangıç ms, süre ms).
type Glide = ((f64, f64), (f64, f64), u64, u64);

/// Zaman çizelgesindeki bir olay.
enum Ev {
    /// Gerçek imlecin süzülmesi: (hedef, süre ms).
    Glide((f64, f64), u64),
    Style(CursorStyle),
    Tip(Option<&'static str>),
    Highlight(Option<BBox>),
}

fn main() {
    let out = std::env::args()
        .nth(1)
        .unwrap_or_else(|| "overlay-frames".into());
    std::fs::create_dir_all(&out).expect("klasör");
    let font = renderer::load_font();

    let text_end = (212.0, 296.0);
    let timeline: Vec<(u64, Ev)> = vec![
        (
            300,
            Ev::Highlight(Some(BBox::new(text_end.0, text_end.1, 0.0, 0.0))),
        ),
        (450, Ev::Glide(text_end, 380)),
        (1000, Ev::Style(CursorStyle::Clicking)),
        (1600, Ev::Highlight(None)),
        (1600, Ev::Tip(Some("Yaz: \"EVREN ile test edildi\""))),
        (1600, Ev::Style(CursorStyle::Typing)),
        (3000, Ev::Style(CursorStyle::Ready)),
        (3000, Ev::Tip(None)),
        (
            3100,
            Ev::Highlight(Some(BBox::new(184.0, 188.0, 38.0, 20.0))),
        ),
        (3250, Ev::Glide((203.0, 198.0), 260)),
        (3700, Ev::Style(CursorStyle::Clicking)),
        (4400, Ev::Highlight(None)),
    ];
    let total_ms = 4800;

    let t0 = Instant::now();
    let mut state = OverlayState::initial();
    state.visible = true;
    state.cursor = Some((960.0, 620.0));
    state.cursor_pos = (960.0, 620.0);
    state.cursor_style = CursorStyle::Ready;

    let mut glide: Option<Glide> = None;
    let step: u64 = 1000 / FPS;
    let mut pixmap = Pixmap::new(W, H).expect("pixmap");
    let mut next = 0;

    let mut frame = 0;
    let mut ms: u64 = 0;
    // Her karede gerçek imlecin konumu (önizlemede sistem okunu çizmek için).
    let mut positions = String::new();
    while ms <= total_ms {
        // Yürütücü 10 ms'de bir örnek verir; kare aralığında hepsini ekle.
        for sub in (ms.saturating_sub(step) + 1..=ms).filter(|t| t % 10 == 0) {
            let now = t0 + Duration::from_millis(sub);
            while next < timeline.len() && timeline[next].0 <= sub {
                match &timeline[next].1 {
                    Ev::Glide(to, dur) => glide = Some((state.cursor_pos, *to, sub, *dur)),
                    Ev::Style(s) => {
                        if *s == CursorStyle::Clicking {
                            state.click_at = Some(now);
                        }
                        state.typing_since = (*s == CursorStyle::Typing).then_some(now);
                        state.cursor_style = *s;
                    }
                    Ev::Tip(t) => state.tooltip = t.map(|t| (t.to_string(), 0.0, 0.0)),
                    Ev::Highlight(b) => state.highlight = b.map(|b| (b, HighlightStyle::Target)),
                }
                next += 1;
            }
            if let Some((from, to, start, dur)) = glide {
                let t = ((sub - start) as f64 / dur as f64).min(1.0);
                state.push_sample(curved_point(from, to, ease_in_out(t)), now);
                if t >= 1.0 {
                    glide = None;
                }
            }
        }
        let now = t0 + Duration::from_millis(ms);
        state.advance_at(now);
        renderer::draw(&mut pixmap, &state, (0, 0), font.as_ref(), now);
        pixmap
            .save_png(format!("{out}/frame_{frame:04}.png"))
            .expect("png");
        positions.push_str(&format!(
            "{:.1},{:.1}\n",
            state.cursor_pos.0, state.cursor_pos.1
        ));
        frame += 1;
        ms += step;
    }
    std::fs::write(format!("{out}/positions.csv"), positions).expect("konumlar");
    println!("{frame} kare → {out}");
}
