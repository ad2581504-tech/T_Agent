//! Set-of-Marks: modele giden ekran görüntüsüne, öğe listesindeki her
//! etkileşimli öğe için renkli bir çerçeve ve numara çizer.
//!
//! Model, "12 numaralı kutu" ile öğe listesindeki `el-12` kimliğini
//! eşleştirerek koordinat tahmin etmek yerine öğe seçer; bu, büyük görsel dil
//! modellerinde tıklama isabetini belirgin biçimde artırır (Set-of-Mark
//! prompting). Çizim, kare küçültülmeden önce tam çözünürlükte yapılır; etiket
//! boyutu küçültme oranına göre büyütülür ki küçültülmüş görüntüde okunsun.

use crate::types::{CapturedFrame, ScreenElement};

/// 3x5 piksel rakam yazı tipi (her satır 3 bit, MSB solda).
const DIGITS: [[u8; 5]; 10] = [
    [0b111, 0b101, 0b101, 0b101, 0b111], // 0
    [0b010, 0b110, 0b010, 0b010, 0b111], // 1
    [0b111, 0b001, 0b111, 0b100, 0b111], // 2
    [0b111, 0b001, 0b111, 0b001, 0b111], // 3
    [0b101, 0b101, 0b111, 0b001, 0b001], // 4
    [0b111, 0b100, 0b111, 0b001, 0b111], // 5
    [0b111, 0b100, 0b111, 0b101, 0b111], // 6
    [0b111, 0b001, 0b010, 0b010, 0b010], // 7
    [0b111, 0b101, 0b111, 0b101, 0b111], // 8
    [0b111, 0b101, 0b111, 0b001, 0b111], // 9
];

/// Komşu kutuların ayırt edilebilmesi için dönüşümlü, koyu zeminli renkler
/// (beyaz rakamla yüksek kontrast).
const PALETTE: [[u8; 3]; 6] = [
    [214, 39, 40],  // kırmızı
    [31, 119, 180], // mavi
    [44, 140, 44],  // yeşil
    [148, 70, 180], // mor
    [200, 100, 0],  // turuncu
    [0, 128, 128],  // camgöbeği
];

/// İşaretlenecek öğe mi? Yalnızca tıklanabilir/yazılabilir roller; düz metin
/// ve pencere çerçeveleri görüntüyü gereksiz kalabalıklaştırır.
pub fn is_markable(e: &ScreenElement) -> bool {
    crate::screen_parser::is_interactive(e)
}

/// `el-12` → `12`. Sayısal son eki olmayan kimlikler işaretlenmez.
pub fn mark_label(id: &str) -> Option<&str> {
    let tail = id.rsplit('-').next()?;
    (!tail.is_empty() && tail.len() <= 4 && tail.bytes().all(|b| b.is_ascii_digit()))
        .then_some(tail)
}

/// Etiket piksel ölçeği: küçültme sonrası her yazı tipi pikseli ~2 px kalsın.
pub fn label_scale(frame_width: u32, max_width: u32) -> u32 {
    if max_width == 0 || frame_width <= max_width {
        return 2;
    }
    let ratio = frame_width.div_ceil(max_width);
    (2 * ratio).clamp(2, 8)
}

/// Öğeleri kareye çizer; çizilen işaret sayısını döner.
pub fn draw_marks(frame: &mut CapturedFrame, elements: &[&ScreenElement], scale: u32) -> usize {
    let (fw, fh) = (frame.width as i64, frame.height as i64);
    if fw == 0 || fh == 0 || frame.rgba.len() < (fw * fh * 4) as usize {
        return 0;
    }
    let s = scale.max(1) as i64;
    let thickness = (s / 2).max(1);
    let mut canvas = Canvas {
        rgba: &mut frame.rgba,
        w: fw,
        h: fh,
    };
    let mut count = 0;
    for (i, e) in elements.iter().enumerate() {
        let Some(label) = mark_label(&e.id) else {
            continue;
        };
        let color = PALETTE[i % PALETTE.len()];
        let x0 = e.bbox.x.floor() as i64;
        let y0 = e.bbox.y.floor() as i64;
        let x1 = (e.bbox.x + e.bbox.w).ceil() as i64;
        let y1 = (e.bbox.y + e.bbox.h).ceil() as i64;
        if x1 - x0 < 2 || y1 - y0 < 2 {
            continue;
        }
        // Çerçeve.
        canvas.fill(x0, y0, x1, y0 + thickness, color);
        canvas.fill(x0, y1 - thickness, x1, y1, color);
        canvas.fill(x0, y0, x0 + thickness, y1, color);
        canvas.fill(x1 - thickness, y0, x1, y1, color);

        // Etiket: sol üst köşe, mümkünse kutunun hemen üstünde.
        let digits = label.len() as i64;
        let lw = digits * 4 * s + s; // rakam 3 + boşluk 1, kenar payı
        let lh = 7 * s;
        let lx = x0.clamp(0, (fw - lw).max(0));
        let ly = if y0 - lh >= 0 { y0 - lh } else { y0 };
        canvas.fill(lx, ly, lx + lw, ly + lh, color);
        for (d, ch) in label.bytes().enumerate() {
            let glyph = DIGITS[(ch - b'0') as usize];
            let gx = lx + s + d as i64 * 4 * s;
            let gy = ly + s;
            for (row, bits) in glyph.iter().enumerate() {
                for col in 0..3 {
                    if bits & (0b100 >> col) != 0 {
                        let px = gx + col * s;
                        let py = gy + row as i64 * s;
                        canvas.fill(px, py, px + s, py + s, [255, 255, 255]);
                    }
                }
            }
        }
        count += 1;
    }
    count
}

struct Canvas<'a> {
    rgba: &'a mut [u8],
    w: i64,
    h: i64,
}

impl Canvas<'_> {
    fn fill(&mut self, x0: i64, y0: i64, x1: i64, y1: i64, c: [u8; 3]) {
        let (x0, x1) = (x0.clamp(0, self.w), x1.clamp(0, self.w));
        let (y0, y1) = (y0.clamp(0, self.h), y1.clamp(0, self.h));
        for y in y0..y1 {
            let row = (y * self.w * 4) as usize;
            for x in x0..x1 {
                let i = row + (x * 4) as usize;
                self.rgba[i..i + 4].copy_from_slice(&[c[0], c[1], c[2], 255]);
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::types::{BBox, ElementRole};

    fn el(id: &str, role: ElementRole, x: f64, y: f64, w: f64, h: f64) -> ScreenElement {
        ScreenElement {
            id: id.into(),
            bbox: BBox { x, y, w, h },
            role,
            caption: String::new(),
            confidence: 1.0,
            text: String::new(),
            is_password: false,
            automation_id: String::new(),
            class_name: String::new(),
            app: String::new(),
        }
    }

    fn frame(w: u32, h: u32) -> CapturedFrame {
        CapturedFrame {
            rgba: vec![0; (w * h * 4) as usize],
            width: w,
            height: h,
            monitor: 0,
            captured_at_ms: 0,
        }
    }

    fn px(f: &CapturedFrame, x: u32, y: u32) -> [u8; 4] {
        let i = ((y * f.width + x) * 4) as usize;
        [f.rgba[i], f.rgba[i + 1], f.rgba[i + 2], f.rgba[i + 3]]
    }

    #[test]
    fn labels_come_from_numeric_id_suffix() {
        assert_eq!(mark_label("el-12"), Some("12"));
        assert_eq!(mark_label("el-x"), None);
        assert_eq!(mark_label("mock-btn"), None);
        assert_eq!(mark_label("el-123456"), None);
    }

    #[test]
    fn label_scale_grows_with_downscale() {
        assert_eq!(label_scale(1280, 1280), 2);
        assert_eq!(label_scale(1920, 1280), 4);
        assert_eq!(label_scale(3840, 1280), 6);
        assert_eq!(label_scale(100_000, 1280), 8);
    }

    #[test]
    fn draws_frame_and_label_inside_bounds() {
        let mut f = frame(100, 60);
        let a = el("el-7", ElementRole::Button, 20.0, 30.0, 40.0, 20.0);
        let n = draw_marks(&mut f, &[&a], 2);
        assert_eq!(n, 1);
        // Çerçevenin sol üst köşesi renkli (ilk palet rengi).
        assert_eq!(px(&f, 20, 30), [214, 39, 40, 255]);
        // Kutunun içi boş kalır.
        assert_eq!(px(&f, 40, 40), [0, 0, 0, 0]);
        // Etiket kutunun üstünde (y 16..30) ve beyaz piksel içerir.
        let white = (16..30)
            .flat_map(|y| (20..32).map(move |x| (x, y)))
            .any(|(x, y)| px(&f, x, y) == [255, 255, 255, 255]);
        assert!(white);
    }

    #[test]
    fn edge_elements_and_tiny_boxes_do_not_panic() {
        let mut f = frame(30, 20);
        let a = el("el-1", ElementRole::Button, -5.0, -5.0, 50.0, 50.0);
        let b = el("el-2", ElementRole::Button, 10.0, 10.0, 1.0, 1.0);
        let c = el("el-999", ElementRole::Edit, 28.0, 18.0, 10.0, 10.0);
        assert_eq!(draw_marks(&mut f, &[&a, &b, &c], 4), 2);
    }
}
