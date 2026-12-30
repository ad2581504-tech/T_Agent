//! Ölçüm: klasördeki 1920x1080 `N.rgba` karelerinde uygulamanın karartacağı
//! kutuları yazar (bench/maskeleme/uret_2.py, resim_degerlendir.py).
#[cfg(windows)]
fn main() {
    let dir = std::path::PathBuf::from(std::env::args().nth(1).expect("klasör"));
    for i in 0.. {
        let Ok(rgba) = std::fs::read(dir.join(format!("{i}.rgba"))) else {
            break;
        };
        let frame = agent_core::types::CapturedFrame {
            rgba,
            width: 1920,
            height: 1080,
            monitor: 0,
            captured_at_ms: 0,
        };
        let t = std::time::Instant::now();
        let lines = agent_windows::uia::ocr::read_lines(&frame).expect("OCR çalışmadı");
        let ms = t.elapsed().as_millis();
        let text: Vec<String> = lines
            .iter()
            .map(|l| {
                let words: Vec<&str> = l.iter().map(|(w, _)| w.as_str()).collect();
                words.join(" ")
            })
            .collect();
        let boxes: Vec<[f64; 4]> = agent_core::redaction::personal_boxes(&lines)
            .iter()
            .map(|b| [b.x, b.y, b.w, b.h])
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
