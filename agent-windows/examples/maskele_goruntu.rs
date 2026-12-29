//! Ölçüm: klasördeki 1920x1080 `N.rgba` karelerinde uygulamanın karartacağı
//! kutuları yazar (bench/maskeleme/uret_2.py, resim_degerlendir.py). İkinci
//! bağımsız değişken verilirse kare o kat büyütülerek okunur (deneme için).
#[cfg(windows)]
fn main() {
    let mut args = std::env::args().skip(1);
    let dir = std::path::PathBuf::from(args.next().expect("klasör"));
    let k: usize = args.next().map_or(1, |s| s.parse().expect("kat"));
    for i in 0.. {
        let Ok(rgba) = std::fs::read(dir.join(format!("{i}.rgba"))) else {
            break;
        };
        let (w, h) = (1920usize, 1080usize);
        let mut big = Vec::with_capacity(rgba.len() * k * k);
        for y in 0..h * k {
            for x in 0..w * k {
                // Çift doğrusal büyütme.
                let (fx, fy) = (x as f32 / k as f32, y as f32 / k as f32);
                let (x0, y0) = (fx as usize, fy as usize);
                let (x1, y1) = ((x0 + 1).min(w - 1), (y0 + 1).min(h - 1));
                let (dx, dy) = (fx - x0 as f32, fy - y0 as f32);
                for c in 0..4 {
                    let p = |x: usize, y: usize| rgba[(y * w + x) * 4 + c] as f32;
                    let top = p(x0, y0) * (1.0 - dx) + p(x1, y0) * dx;
                    let bottom = p(x0, y1) * (1.0 - dx) + p(x1, y1) * dx;
                    big.push((top * (1.0 - dy) + bottom * dy) as u8);
                }
            }
        }
        let frame = agent_core::types::CapturedFrame {
            rgba: big,
            width: (w * k) as u32,
            height: (h * k) as u32,
            monitor: 0,
            captured_at_ms: 0,
        };
        let t = std::time::Instant::now();
        let lines = agent_windows::uia::ocr::read_lines(&frame).expect("OCR çalışmadı");
        let ms = t.elapsed().as_millis();
        let text: Vec<String> = lines
            .iter()
            .map(|l| {
                l.iter()
                    .map(|(w, _)| w.as_str())
                    .collect::<Vec<_>>()
                    .join(" ")
            })
            .collect();
        let s = k as f64;
        let boxes: Vec<[f64; 4]> = agent_core::redaction::personal_boxes(&lines)
            .iter()
            .map(|b| [b.x / s, b.y / s, b.w / s, b.h / s])
            .collect();
        println!(
            "{}",
            serde_json::json!({"kare": i, "ms": ms, "okunan": text, "kutular": boxes})
        );
    }
}

#[cfg(not(windows))]
fn main() {
    eprintln!("yalnızca Windows");
}
