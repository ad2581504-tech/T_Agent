//! Yakalanan kare ile modele giden görüntü arasındaki koordinat dönüşümü.
//!
//! Oran tek yerde, kare yakalandığı anda hesaplanır ve o kareye bağlı taşınır.
//! Süreç Per-Monitor-V2 DPI uyumlu olduğu için yakalama ve UI Automation
//! fiziksel pikseldir; `ox`/`oy` karenin sanal masaüstündeki başlangıcıdır
//! (ikinci ekranda ya da kırpmada sıfırdan farklı, negatif olabilir).

/// Karenin geometrisi: ekran (`sw`×`sh`, başlangıç `ox`,`oy`) ve görüntü (`iw`×`ih`).
#[derive(Debug, Clone, Copy, PartialEq)]
pub struct FrameGeom {
    pub ox: i32,
    pub oy: i32,
    pub sw: u32,
    pub sh: u32,
    pub iw: u32,
    pub ih: u32,
}

impl FrameGeom {
    /// Görüntü genişliği `min(sw, max_w)`, yükseklik oranla yuvarlanır
    /// (yakalayıcının küçültmesiyle aynı).
    pub fn new(ox: i32, oy: i32, sw: u32, sh: u32, max_w: u32) -> Self {
        let iw = if max_w == 0 { sw } else { sw.min(max_w) };
        let ih = if sw == 0 {
            0
        } else {
            ((sh as u64 * iw as u64) / sw as u64).max(1) as u32
        };
        Self {
            ox,
            oy,
            sw,
            sh,
            iw,
            ih,
        }
    }

    /// Modelin 0-1000 noktası → ekran pikseli (piksel merkezine).
    pub fn from_norm(&self, nx: u32, ny: u32) -> (f64, f64) {
        self.from_fraction(
            (nx.min(999) as f64 + 0.5) / 1000.0,
            (ny.min(999) as f64 + 0.5) / 1000.0,
        )
    }

    /// Ekran oranı (0-1) → ekran pikseli.
    pub fn from_fraction(&self, fx: f64, fy: f64) -> (f64, f64) {
        (
            self.ox as f64 + fx.clamp(0.0, 1.0) * self.sw as f64,
            self.oy as f64 + fy.clamp(0.0, 1.0) * self.sh as f64,
        )
    }

    /// Görüntü pikseli → ekran pikseli (x ve y ayrı oranla).
    pub fn from_img(&self, ix: f64, iy: f64) -> (f64, f64) {
        if self.iw == 0 || self.ih == 0 {
            return (self.ox as f64 + ix, self.oy as f64 + iy);
        }
        (
            self.ox as f64 + ix * self.sw as f64 / self.iw as f64,
            self.oy as f64 + iy * self.sh as f64 / self.ih as f64,
        )
    }

    /// Ekran pikseli → görüntü pikseli.
    pub fn to_img(&self, x: f64, y: f64) -> (f64, f64) {
        if self.sw == 0 || self.sh == 0 {
            return (x - self.ox as f64, y - self.oy as f64);
        }
        (
            (x - self.ox as f64) * self.iw as f64 / self.sw as f64,
            (y - self.oy as f64) * self.ih as f64 / self.sh as f64,
        )
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn round_trips_within_one_image_pixel() {
        for g in [
            FrameGeom::new(0, 0, 1920, 1080, 960),
            FrameGeom::new(0, 0, 2560, 1440, 960), // %150 ölçekli dizüstü
            FrameGeom::new(-1920, 0, 1920, 1080, 1280), // soldaki ikinci ekran
            FrameGeom::new(0, 0, 1366, 768, 960),
        ] {
            for (x, y) in [
                (0.0, 0.0),
                (17.0, 931.0),
                (g.sw as f64 - 1.0, g.sh as f64 - 1.0),
            ] {
                let (sx, sy) = (g.ox as f64 + x, g.oy as f64 + y);
                let (ix, iy) = g.to_img(sx, sy);
                let (bx, by) = g.from_img(ix, iy);
                let px = g.sw as f64 / g.iw as f64;
                assert!(
                    (bx - sx).abs() <= px && (by - sy).abs() <= px,
                    "{g:?} {x},{y}"
                );
            }
        }
        let g = FrameGeom::new(0, 0, 1920, 1080, 960);
        assert_eq!((g.iw, g.ih), (960, 540));
        let (x, y) = g.from_norm(500, 500);
        assert!((x - 960.96).abs() < 1e-9 && (y - 540.54).abs() < 1e-9);
        let g2 = FrameGeom::new(-1920, 0, 1920, 1080, 960);
        assert!((g2.from_norm(0, 0).0 - (-1920.0 + 0.96)).abs() < 1e-9);
        assert_eq!(
            g2.from_norm(5000, 5000),
            g2.from_norm(999, 999),
            "taşma kırpılır"
        );
    }
}
