//! Windows'un cihaz içi yazı tanıması (`Windows.Media.Ocr`). Görüntü
//! bilgisayardan çıkmaz; yalnızca resim olarak görünen kişisel verinin
//! modele giden görüntüde karartılacağı yeri bulmak için kullanılır.

use agent_core::types::{BBox, CapturedFrame};
use windows::Graphics::Imaging::{BitmapPixelFormat, SoftwareBitmap};
use windows::Media::Ocr::OcrEngine;
use windows::Storage::Streams::DataWriter;

/// Karedeki satırlar. Dil paketi yoksa ya da okuma başarısızsa `None`.
pub fn read_lines(frame: &CapturedFrame) -> Option<Vec<Vec<(String, BBox)>>> {
    recognize(frame)
        .inspect_err(|e| tracing::warn!("OCR çalışmadı: {e}"))
        .ok()
}

fn recognize(frame: &CapturedFrame) -> windows::core::Result<Vec<Vec<(String, BBox)>>> {
    let engine = OcrEngine::TryCreateFromUserProfileLanguages()?;
    // 16 piksellik yazı iki kat büyütülünce okunuyor (bench/results/maskeleme-2).
    let doubled = frame.width.max(frame.height) * 2 <= OcrEngine::MaxImageDimension()?
        && frame.rgba.len() as u64 >= frame.width as u64 * frame.height as u64 * 4;
    let (mut bgra, scale) = if doubled {
        (double(frame), 2)
    } else {
        (frame.rgba.clone(), 1)
    };
    for px in bgra.chunks_exact_mut(4) {
        px.swap(0, 2);
    }
    let writer = DataWriter::new()?;
    writer.WriteBytes(&bgra)?;
    let bitmap = SoftwareBitmap::CreateCopyFromBuffer(
        &writer.DetachBuffer()?,
        BitmapPixelFormat::Bgra8,
        (frame.width * scale) as i32,
        (frame.height * scale) as i32,
    )?;
    let result = engine.RecognizeAsync(&bitmap)?.join()?;
    let mut lines = Vec::new();
    for line in result.Lines()? {
        let mut words = Vec::new();
        for word in line.Words()? {
            let r = word.BoundingRect()?;
            let s = scale as f64;
            words.push((
                word.Text()?.to_string(),
                BBox::new(
                    r.X as f64 / s - 2.0,
                    r.Y as f64 / s - 2.0,
                    r.Width as f64 / s + 4.0,
                    r.Height as f64 / s + 4.0,
                ),
            ));
        }
        lines.push(words);
    }
    Ok(lines)
}

/// Kareyi çift doğrusal olarak iki kat büyütür.
fn double(frame: &CapturedFrame) -> Vec<u8> {
    let (w, h) = (frame.width as usize, frame.height as usize);
    let row = w * 4;
    let mut out = Vec::with_capacity(row * h * 4);
    let mut mixed = vec![0u8; row];
    for y in 0..h * 2 {
        let top = &frame.rgba[(y / 2) * row..][..row];
        let next = (y / 2 + y % 2).min(h - 1);
        let bottom = &frame.rgba[next * row..][..row];
        for ((m, a), b) in mixed.iter_mut().zip(top).zip(bottom) {
            *m = ((*a as u16 + *b as u16) / 2) as u8;
        }
        for x in 0..w {
            let p = &mixed[x * 4..][..4];
            let n = &mixed[(x + 1).min(w - 1) * 4..][..4];
            out.extend_from_slice(p);
            for c in 0..4 {
                out.push(((p[c] as u16 + n[c] as u16) / 2) as u8);
            }
        }
    }
    out
}
