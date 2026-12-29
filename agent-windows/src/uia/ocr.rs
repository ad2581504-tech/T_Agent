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
    let mut bgra = frame.rgba.clone();
    for px in bgra.chunks_exact_mut(4) {
        px.swap(0, 2);
    }
    let writer = DataWriter::new()?;
    writer.WriteBytes(&bgra)?;
    let bitmap = SoftwareBitmap::CreateCopyFromBuffer(
        &writer.DetachBuffer()?,
        BitmapPixelFormat::Bgra8,
        frame.width as i32,
        frame.height as i32,
    )?;
    let result = engine.RecognizeAsync(&bitmap)?.join()?;
    let mut lines = Vec::new();
    for line in result.Lines()? {
        let mut words = Vec::new();
        for word in line.Words()? {
            let r = word.BoundingRect()?;
            words.push((
                word.Text()?.to_string(),
                BBox::new(
                    r.X as f64 - 2.0,
                    r.Y as f64 - 2.0,
                    r.Width as f64 + 4.0,
                    r.Height as f64 + 4.0,
                ),
            ));
        }
        lines.push(words);
    }
    Ok(lines)
}
