//! Yapay zekâ imlecinin önizleme karelerini PNG olarak üretir (Windows gerekmez).
//!
//! `cargo run -p agent-windows --example overlay_preview -- <çıktı-klasörü>`
//! Kareler saydam arka planlıdır; bir ekran görüntüsünün üstüne bindirilip
//! GIF yapılabilir.

use std::time::{Duration, Instant};

use agent_core::overlay_renderer::{CursorStyle, HighlightStyle};
use agent_core::types::BBox;
use agent_windows::overlay::{renderer, OverlayState};
use tiny_skia::Pixmap;

const W: u32 = 900;
const H: u32 = 560;
const FPS: u64 = 30;

/// Zaman çizelgesindeki bir olay.
enum Ev {
    Move(f64, f64),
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

    let timeline: Vec<(u64, Ev)> = vec![
        (500, Ev::Tip(Some("İlçe kutusuna gidiyorum"))),
        (
            500,
            Ev::Highlight(Some(BBox::new(90.0, 200.0, 410.0, 40.0))),
        ),
        (500, Ev::Move(300.0, 222.0)),
        (1500, Ev::Style(CursorStyle::Clicking)),
        (2200, Ev::Tip(None)),
        (2200, Ev::Style(CursorStyle::Typing)),
        (3900, Ev::Style(CursorStyle::Idle)),
        (3900, Ev::Tip(Some("Randevu Ara düğmesine tıklıyorum"))),
        (
            3900,
            Ev::Highlight(Some(BBox::new(90.0, 330.0, 190.0, 44.0))),
        ),
        (3900, Ev::Move(190.0, 354.0)),
        (4900, Ev::Style(CursorStyle::Clicking)),
        (5600, Ev::Highlight(None)),
    ];
    let total_ms = 6200;

    let t0 = Instant::now();
    let mut state = OverlayState::initial();
    state.visible = true;
    state.cursor = Some((720.0, 470.0));
    state.cursor_pos = (720.0, 470.0);
    state.cursor_style = CursorStyle::Ready;

    let mut pixmap = Pixmap::new(W, H).expect("pixmap");
    let mut next = 0;
    let step = 1000 / FPS;
    let mut frame = 0;
    let mut ms = 0;
    while ms <= total_ms {
        let now = t0 + Duration::from_millis(ms);
        while next < timeline.len() && timeline[next].0 <= ms {
            match &timeline[next].1 {
                Ev::Move(x, y) => state.start_move((*x, *y), now),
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
        state.advance_at(now);
        renderer::draw(&mut pixmap, &state, (0, 0), font.as_ref(), now);
        pixmap
            .save_png(format!("{out}/frame_{frame:04}.png"))
            .expect("png");
        frame += 1;
        ms += step;
    }
    println!("{frame} kare → {out}");
}
