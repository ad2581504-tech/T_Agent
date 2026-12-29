//! Doğruluk ve hız ölçümü: `cargo run --release -p agent-goclick --example eval -- <model_klasörü> <data.jsonl> [ort_kitaplığı] [genişlik] [ayrıntı.jsonl]`
//! `genişlik` verilirse görüntü önce uygulamadaki gibi o genişlikte JPEG'e çevrilir (0: değiştirme).
//! jsonl satırı: {"image": "...", "bbox": [x1,y1,x2,y2] (piksel), "instruction": "..."} (ml/data/synth biçimi).
use std::path::{Path, PathBuf};
use std::time::Instant;

fn main() {
    let a: Vec<String> = std::env::args().collect();
    let (dir, data) = (Path::new(&a[1]), Path::new(&a[2]));
    let g =
        agent_goclick::GoClick::load(dir, a.get(3).map(PathBuf::from)).expect("model yüklenemedi");
    let root = data.parent().unwrap_or(Path::new("."));
    let width: u32 = a.get(4).map_or(0, |w| w.parse().expect("genişlik"));
    let mut detail = a.get(5).map(|p| std::fs::File::create(p).expect("ayrıntı"));
    let (mut hit, mut n, mut missing, mut ms) = (0, 0, 0, Vec::new());
    for line in std::fs::read_to_string(data).expect("jsonl").lines() {
        let r: serde_json::Value = serde_json::from_str(line).expect("satır");
        let Ok(img) = image::open(root.join(r["image"].as_str().unwrap_or_default())) else {
            missing += 1;
            continue;
        };
        let full = img.to_rgb8();
        let img = if width > 0 && full.width() > width {
            let h = full.height() * width / full.width();
            let small =
                image::imageops::resize(&full, width, h, image::imageops::FilterType::Triangle);
            let mut jpg = std::io::Cursor::new(Vec::new());
            small
                .write_to(&mut jpg, image::ImageFormat::Jpeg)
                .expect("jpeg");
            image::load_from_memory(jpg.get_ref())
                .expect("jpeg")
                .to_rgb8()
        } else {
            full.clone()
        };
        let b: Vec<f64> = r["bbox"]
            .as_array()
            .unwrap()
            .iter()
            .filter_map(|v| v.as_f64())
            .collect();
        let t = Instant::now();
        let p = g
            .locate_normalized(r["instruction"].as_str().unwrap_or_default(), &img)
            .expect("çalıştırma");
        ms.push(t.elapsed().as_millis());
        let ok = p.is_some_and(|(x, y)| {
            let (x, y) = (x * full.width() as f64, y * full.height() as f64);
            b[0] <= x && x <= b[2] && b[1] <= y && y <= b[3]
        });
        if let Some(f) = detail.as_mut() {
            use std::io::Write;
            let row =
                serde_json::json!({"q": r["instruction"], "bbox": r["bbox"], "ok": ok, "nokta": p});
            writeln!(f, "{row}").expect("ayrıntı");
        }
        hit += ok as u32;
        n += 1;
    }
    ms.sort();
    println!(
        "doğruluk {:.2}% ({hit}/{n}), açılamayan görüntü {missing}, medyan {} ms",
        100.0 * hit as f64 / n.max(1) as f64,
        ms.get(ms.len() / 2).copied().unwrap_or(0)
    );
}
