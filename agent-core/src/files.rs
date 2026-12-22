//! Dosya aracı: klasör/dosya oluşturma, taşıma, kopyalama ve ad değiştirme
//! ile klasör ya da belgeyi yolundan açma. Dosya Gezgini'nde tıklayarak
//! onlarca adım süren işler tek adımda ve sonucu denetlenerek yapılır.
//!
//! Güvenlik sınırları (bilerek dar):
//! - Silme ve üzerine yazma YOKTUR; var olan bir hedef hataya düşer.
//! - Yalnızca kullanıcının kendi klasörlerinde çalışır, `AppData` hariç.
//! - Program, betik ve kısayol uzantısı üretilemez; yalnızca belge ve klasör
//!   açılır. Ağ yolu (`\\sunucu`) ve `..` kabul edilmez.

use std::io::Write;
use std::path::{Component, Path, PathBuf};

use serde::{Deserialize, Serialize};

use crate::dive::fold;
use crate::redaction::mask_text;

/// Tek dosya işlemi. Yollar modelden geldiği gibi durur; [`run`] çözer.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "op", rename_all = "snake_case")]
pub enum FileOp {
    Mkdir { path: String },
    NewFile { path: String, text: String },
    Move { from: Vec<String>, to: String },
    Copy { from: Vec<String>, to: String },
    Rename { path: String, name: String },
}

impl FileOp {
    pub fn describe_tr(&self) -> String {
        let names = |v: &[String]| v.iter().map(|p| leaf(p)).collect::<Vec<_>>().join(", ");
        match self {
            FileOp::Mkdir { path } => format!("Klasör oluştur: {}", leaf(path)),
            FileOp::NewFile { path, .. } => format!("Metin dosyası oluştur: {}", leaf(path)),
            FileOp::Move { from, to } => format!("Taşı: {} → {}", names(from), leaf(to)),
            FileOp::Copy { from, to } => format!("Kopyala: {} → {}", names(from), leaf(to)),
            FileOp::Rename { path, name } => format!("Yeniden adlandır: {} → {name}", leaf(path)),
        }
    }
}

/// Yolun son parçası (her iki ayraçla).
fn leaf(p: &str) -> &str {
    p.trim_end_matches(['\\', '/'])
        .rsplit(['\\', '/'])
        .next()
        .unwrap_or(p)
}

/// İşlem yapılabilecek kullanıcı klasörleri.
#[derive(Debug, Clone, Default)]
pub struct Roots {
    pub home: PathBuf,
    /// (adlar, klasör): "Masaüstü\not.txt" gibi yollar için. OneDrive'a
    /// taşınmış klasörler de böyle bulunur.
    pub named: Vec<(&'static [&'static str], PathBuf)>,
}

pub const DESKTOP: &[&str] = &["masaüstü", "desktop"];
pub const DOCUMENTS: &[&str] = &["belgeler", "belgelerim", "documents"];
pub const DOWNLOADS: &[&str] = &["indirilenler", "downloads"];
pub const PICTURES: &[&str] = &["resimler", "resimlerim", "pictures"];
pub const MUSIC: &[&str] = &["müzik", "müziklerim", "music"];
pub const VIDEOS: &[&str] = &["videolar", "videolarım", "videos"];

/// Belge gibi açılması güvenli uzantılar (çalıştırılabilir içerik yok).
const OPENABLE: &[&str] = &[
    "txt", "md", "csv", "log", "pdf", "rtf", "docx", "xlsx", "pptx", "odt", "ods", "odp", "png",
    "jpg", "jpeg", "gif", "bmp", "webp", "mp3", "wav", "m4a", "mp4", "mkv", "avi", "mov",
];
/// Yeni oluşturulabilen dosya türleri.
const CREATABLE: &[&str] = &["txt", "md", "csv"];
/// Tek seferde taşınıp kopyalanabilecek öğe sayısı.
const MAX_ITEMS: usize = 50;

fn ext_of(p: &Path) -> String {
    p.extension()
        .map(|e| e.to_string_lossy().to_lowercase())
        .unwrap_or_default()
}

fn valid_name(n: &str) -> bool {
    !n.is_empty()
        && n.chars().count() <= 200
        && !n.ends_with(['.', ' '])
        && !n.starts_with(' ')
        && !n.contains(['<', '>', ':', '"', '/', '\\', '|', '?', '*'])
        && !n.chars().any(char::is_control)
        // "Ad.{GUID}" klasörleri kabukta başka bir nesne olarak açılır.
        && !n.contains(".{")
        && !reserved(n)
}

/// Windows'un aygıt adları (`NUL.txt` bile aygıttır).
fn reserved(n: &str) -> bool {
    let stem = n.split('.').next().unwrap_or(n).trim_end().to_uppercase();
    matches!(stem.as_str(), "CON" | "PRN" | "AUX" | "NUL")
        || (stem.len() == 4
            && (stem.starts_with("COM") || stem.starts_with("LPT"))
            && stem.ends_with(|c: char| c.is_ascii_digit()))
}

/// Modelin verdiği yolu mutlak yerel yola çevirir; dosya sistemine bakmaz.
pub fn resolve(raw: &str, roots: &Roots) -> Result<PathBuf, String> {
    let raw = raw.trim().trim_matches('"').trim();
    // Windows `/\sunucu` ve `\/sunucu` yollarını da ağ yolu sayar.
    if raw.chars().take_while(|c| matches!(c, '\\' | '/')).count() >= 2 {
        return Err("ağ yolu kullanılamaz".into());
    }
    let parts: Vec<&str> = raw.split(['\\', '/']).filter(|p| !p.is_empty()).collect();
    let first = parts.first().copied().unwrap_or_default();
    let alias = |name: &str| {
        roots
            .named
            .iter()
            .find(|(names, _)| names.iter().any(|n| fold(n) == fold(name)))
            .map(|(_, p)| p.clone())
    };
    let named = alias(first).or_else(|| {
        (first == "~" || first.eq_ignore_ascii_case("%userprofile%")).then(|| roots.home.clone())
    });
    // Modelin "C:\\Users\\Ali\\Masaüstü\\…" yazdığı yol, OneDrive'a taşınmış ya da
    // diskte "Desktop" adıyla duran gerçek klasöre çevrilir.
    let under_home = Path::new(raw)
        .is_absolute()
        .then(|| {
            let home = fold(&roots.home.to_string_lossy()).replace('\\', "/");
            (1..parts.len()).find_map(|i| {
                let lead = fold(&parts[..i].join("/"));
                let hit = lead == home.trim_start_matches('/');
                hit.then(|| alias(parts[i]).map(|p| (p, &parts[i + 1..])))?
            })
        })
        .flatten();
    let (mut path, rest) = match (named, under_home) {
        (Some(base), _) if !raw.starts_with(['\\', '/']) => (base, &parts[1..]),
        (_, Some(hit)) => hit,
        _ => {
            let p = Path::new(raw);
            if !p.is_absolute() {
                return Err(format!(
                    "\"{raw}\" tam yol değil; C:/... ya da Masaüstü/..., Belgeler/... biçiminde ver"
                ));
            }
            // Sürücü/kök dışındaki parçalar aşağıda tek tek denetlenir.
            let root: PathBuf = p
                .components()
                .take_while(|c| matches!(c, Component::Prefix(_) | Component::RootDir))
                .collect();
            let skip = usize::from(first.ends_with(':'));
            (root, &parts[skip..])
        }
    };
    for part in rest {
        if *part == ".." || *part == "." || !valid_name(part) {
            return Err(format!("yolda geçersiz parça: \"{part}\""));
        }
        path.push(part);
    }
    Ok(path)
}

/// Yol kullanıcının klasörlerinde mi? Bağlantı noktaları (junction/symlink)
/// var olan en yakın üst klasör çözülerek denetlenir.
fn ensure_allowed(path: &Path, roots: &Roots) -> Result<(), String> {
    let deny = || {
        Err(format!(
            "\"{}\" kullanıcının klasörlerinde değil; Masaüstü/..., Belgeler/... biçiminde ver ya da Dosya Gezgini'ni kullan",
            path.display()
        ))
    };
    let mut probe = path;
    let real = loop {
        match probe.canonicalize() {
            Ok(r) => break r,
            Err(_) => match probe.parent() {
                Some(p) => probe = p,
                None => return deny(),
            },
        }
    };
    let missing = path.strip_prefix(probe).unwrap_or(Path::new(""));
    // AppData ve ".ssh" gibi gizli ayar klasörleri kapalı.
    let hidden = |p: &Path| {
        p.components().any(|c| {
            let name = c.as_os_str().to_string_lossy();
            matches!(c, Component::Normal(_))
                && (name.eq_ignore_ascii_case("appdata") || name.starts_with('.'))
        })
    };
    let below: Vec<PathBuf> = std::iter::once(&roots.home)
        .chain(roots.named.iter().map(|(_, p)| p))
        .filter_map(|r| r.canonicalize().ok())
        // Boş ya da kök (sürücü) kökleri sınır sayılmaz.
        .filter(|r| r.parent().is_some())
        .filter_map(|r| real.strip_prefix(&r).ok().map(Path::to_path_buf))
        .collect();
    if !below.is_empty() && !hidden(missing) && !below.iter().any(|p| hidden(p)) {
        Ok(())
    } else {
        deny()
    }
}

/// Taşınacak/adı değişecek öğe ev ya da Belgeler gibi bir ana klasör olamaz.
fn ensure_not_root(path: &Path, roots: &Roots) -> Result<(), String> {
    let real = path.canonicalize().map_err(io_err)?;
    let is_root = std::iter::once(&roots.home)
        .chain(roots.named.iter().map(|(_, p)| p))
        .filter_map(|r| r.canonicalize().ok())
        .any(|r| r.starts_with(&real));
    if is_root {
        Err("ana klasörler taşınamaz ve adları değiştirilemez".into())
    } else {
        Ok(())
    }
}

/// Var olan kaynağı bulur. Uzantı yazılmamışsa ("eski") ve tek aday varsa
/// onu kullanır; yoksa klasördeki adları hataya ekler ki model düzeltsin.
/// Kullanıcının klasörleri dışındaki adlar listelenmez.
fn existing(path: PathBuf, roots: &Roots) -> Result<PathBuf, String> {
    if path.exists() {
        return Ok(path);
    }
    if ensure_allowed(&path, roots).is_err() {
        return Err(format!("bulunamadı: {}", path.display()));
    }
    let names: Vec<String> = path
        .parent()
        .and_then(|d| std::fs::read_dir(d).ok())
        .map(|d| {
            d.flatten()
                .map(|e| e.file_name().to_string_lossy().into_owned())
                .collect()
        })
        .unwrap_or_default();
    let want = path
        .file_name()
        .map(|n| n.to_string_lossy().into_owned())
        .unwrap_or_default();
    let stems: Vec<&String> = names
        .iter()
        .filter(|n| Path::new(n).file_stem().is_some_and(|s| *s == *want))
        .collect();
    if let [one] = stems[..] {
        return Ok(path.with_file_name(one));
    }
    let mut shown = names.clone();
    shown.sort();
    shown.truncate(15);
    Err(format!(
        "\"{want}\" bulunamadı; klasörde: {}",
        if shown.is_empty() {
            "(boş ya da klasör yok)".to_string()
        } else {
            mask_text(&shown.join(", "))
        }
    ))
}

fn io_err(e: std::io::Error) -> String {
    format!("dosya sistemi hatası: {e}")
}

fn taken(dst: &Path) -> String {
    format!(
        "hedefte aynı adda öğe var: {}; üzerine yazılmaz",
        dst.display()
    )
}

fn names_of(paths: &[PathBuf]) -> String {
    paths
        .iter()
        .filter_map(|p| p.file_name())
        .map(|n| n.to_string_lossy().into_owned())
        .collect::<Vec<_>>()
        .join(", ")
}

/// İşlemi uygular ve sonucu diskte denetler. Hata metni modele gider.
pub fn run(op: &FileOp, roots: &Roots) -> Result<String, String> {
    match op {
        FileOp::Mkdir { path } => {
            let p = resolve(path, roots)?;
            ensure_allowed(&p, roots)?;
            if p.is_dir() {
                return Ok(format!("klasör zaten var: {}", p.display()));
            }
            std::fs::create_dir_all(&p).map_err(io_err)?;
            if !p.is_dir() {
                return Err("klasör oluşturulamadı".into());
            }
            Ok(format!("klasör oluşturuldu: {}", p.display()))
        }
        FileOp::NewFile { path, text } => {
            let p = resolve(path, roots)?;
            ensure_allowed(&p, roots)?;
            if !CREATABLE.contains(&ext_of(&p).as_str()) {
                return Err(format!(
                    "yalnızca {} dosyası oluşturulabilir",
                    CREATABLE.join(", ")
                ));
            }
            let body = text.replace("\r\n", "\n").replace('\n', "\r\n");
            // `create_new`: var olan dosyanın üzerine asla yazılmaz.
            let mut f = std::fs::OpenOptions::new()
                .write(true)
                .create_new(true)
                .open(&p)
                .map_err(|e| match e.kind() {
                    std::io::ErrorKind::AlreadyExists => {
                        "bu adda dosya zaten var; açıp düzenle".to_string()
                    }
                    _ => io_err(e),
                })?;
            f.write_all(body.as_bytes()).map_err(io_err)?;
            drop(f);
            if std::fs::read(&p).map_err(io_err)? != body.as_bytes() {
                return Err("dosya yazıldı ama içeriği doğrulanamadı".into());
            }
            Ok(format!(
                "dosya oluşturuldu: {} ({} karakter)",
                p.display(),
                text.chars().count()
            ))
        }
        FileOp::Move { from, to } | FileOp::Copy { from, to } => {
            let moving = matches!(op, FileOp::Move { .. });
            if from.is_empty() || from.len() > MAX_ITEMS {
                return Err(format!("1-{MAX_ITEMS} öğe ver"));
            }
            let dir = resolve(to, roots)?;
            ensure_allowed(&dir, roots)?;
            if !dir.is_dir() {
                return Err(format!(
                    "hedef klasör yok: {}; önce mkdir ile oluştur",
                    dir.display()
                ));
            }
            // Önce hepsi denetlenir, sonra uygulanır: yarım kalan iş olmasın.
            let mut jobs: Vec<(PathBuf, PathBuf)> = Vec::new();
            for f in from {
                let src = existing(resolve(f, roots)?, roots)?;
                ensure_allowed(&src, roots)?;
                if moving {
                    ensure_not_root(&src, roots)?;
                }
                if !moving && src.is_dir() {
                    return Err("klasör kopyalama yok; Dosya Gezgini'nde ctrl+c, ctrl+v".into());
                }
                let dst = dir.join(src.file_name().ok_or("kaynağın adı yok")?);
                // Windows'ta ad karşılaştırması harf büyüklüğüne bakmaz.
                let lower = |p: &Path| p.to_string_lossy().to_lowercase();
                if dst.exists() || jobs.iter().any(|(_, d)| lower(d) == lower(&dst)) {
                    return Err(taken(&dst));
                }
                jobs.push((src, dst));
            }
            for (i, (src, dst)) in jobs.iter().enumerate() {
                // Arada aynı adda bir öğe oluştuysa üzerine yazılmaz.
                let r = if dst.exists() {
                    Err(std::io::Error::other(taken(dst)))
                } else if moving {
                    std::fs::rename(src, dst)
                } else {
                    std::fs::copy(src, dst).map(|_| ())
                };
                if let Err(e) = r {
                    return Err(format!(
                        "{} aktarılamadı ({i} öğe tamamlandı): {e}",
                        src.display()
                    ));
                }
            }
            if !jobs.iter().all(|(s, d)| d.exists() && s.exists() != moving) {
                return Err("aktarım sonrası denetim tutmadı; klasörü kontrol et".into());
            }
            let done: Vec<PathBuf> = jobs.into_iter().map(|(_, d)| d).collect();
            Ok(format!(
                "{} {}: {}",
                names_of(&done),
                if moving { "taşındı" } else { "kopyalandı" },
                dir.display()
            ))
        }
        FileOp::Rename { path, name } => {
            let src = existing(resolve(path, roots)?, roots)?;
            ensure_allowed(&src, roots)?;
            ensure_not_root(&src, roots)?;
            // Model bazen yeni adı tam yol olarak verir; aynı klasörse kabul.
            let mut name = name.trim();
            if name.contains(['\\', '/']) {
                if resolve(name, roots)?.parent() != src.parent() {
                    return Err("yeni ad başka klasörde; taşımak için move kullan".into());
                }
                name = leaf(name);
            }
            if !valid_name(name) {
                return Err(format!("geçersiz ad: \"{name}\""));
            }
            let mut dst = src.with_file_name(name);
            if src.is_file() {
                // "Dr. Ali", "1.Bölüm" ve "v1.2"deki son parça uzantı değildir.
                let ext = ext_of(&dst);
                let no_ext = ext.chars().all(|c| c.is_ascii_digit())
                    || !ext.chars().all(|c| c.is_ascii_alphanumeric());
                if no_ext {
                    // Gezgin'de uzantı gizliyken olduğu gibi uzantı korunur.
                    if src.extension().is_some() {
                        dst = src.with_file_name(format!("{name}.{}", ext_of(&src)));
                    }
                } else if ext_of(&dst) != ext_of(&src) && !OPENABLE.contains(&ext_of(&dst).as_str())
                {
                    return Err(format!(
                        "uzantı .{} yapılamaz; adın sonuna .{} ekle",
                        ext_of(&dst),
                        ext_of(&src)
                    ));
                }
            }
            // Yalnızca büyük/küçük harf değişimi Windows'ta aynı dosyadır.
            let same = dst.exists()
                && src.to_string_lossy().to_lowercase() == dst.to_string_lossy().to_lowercase()
                && src.canonicalize().ok() == dst.canonicalize().ok();
            if dst.exists() && !same {
                return Err(format!("bu ad kullanılıyor: {}", dst.display()));
            }
            std::fs::rename(&src, &dst).map_err(io_err)?;
            if !dst.exists() || (!same && src.exists()) {
                return Err("ad değişmedi".into());
            }
            Ok(format!("yeni ad: {}", dst.display()))
        }
    }
}

/// Klasör ya da güvenli türde belge açılabilir mi? Mutlak yolu döndürür.
pub fn openable(raw: &str, roots: &Roots) -> Result<PathBuf, String> {
    let p = existing(resolve(raw, roots)?, roots)?;
    if p.is_dir() || OPENABLE.contains(&ext_of(&p).as_str()) {
        Ok(p)
    } else {
        Err(format!(
            ".{} türü doğrudan açılmaz; program ve betikleri kullanıcı kendisi açmalı",
            ext_of(&p)
        ))
    }
}

/// "Masaüstü", "İndirilenler" gibi tek başına yazılmış ana klasör adı mı?
pub fn is_root_name(s: &str) -> bool {
    [DESKTOP, DOCUMENTS, DOWNLOADS, PICTURES, MUSIC, VIDEOS]
        .iter()
        .any(|names| names.iter().any(|n| fold(n) == fold(s.trim())))
}

/// `open` değeri uygulama adı değil de yol mu?
pub fn looks_like_path(s: &str) -> bool {
    s.contains(['\\', '/']) && !s.contains("://")
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Her test kendi geçici "ev" klasöründe çalışır.
    fn home(tag: &str) -> (PathBuf, Roots) {
        let base = std::env::temp_dir().join(format!("tagent-files-{tag}-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&base);
        let h = base.join("ev");
        std::fs::create_dir_all(h.join("Masa")).unwrap();
        std::fs::create_dir_all(h.join("AppData")).unwrap();
        std::fs::create_dir_all(base.join("disari")).unwrap();
        let roots = Roots {
            home: h.clone(),
            named: vec![(DESKTOP, h.join("Masa"))],
        };
        (base, roots)
    }

    fn s(p: PathBuf) -> String {
        p.to_string_lossy().into_owned()
    }

    #[test]
    fn creates_moves_copies_and_renames_with_verification() {
        let (base, r) = home("akis");
        let h = &r.home;
        let new = |name: &str, text: &str| FileOp::NewFile {
            path: format!("Masaüstü\\{name}"),
            text: text.into(),
        };
        run(&new("ödev.txt", ""), &r).unwrap();
        run(&new("liste.txt", "süt\nekmek"), &r).unwrap();
        assert_eq!(
            std::fs::read_to_string(h.join("Masa/liste.txt")).unwrap(),
            "süt\r\nekmek"
        );
        run(
            &FileOp::Mkdir {
                path: "masaüstü/2026/Aralık".into(),
            },
            &r,
        )
        .unwrap();
        let both = vec![s(h.join("Masa/ödev.txt")), "Desktop/liste.txt".into()];
        run(
            &FileOp::Move {
                from: both,
                to: "~/Masa/2026".into(),
            },
            &r,
        )
        .unwrap();
        assert!(h.join("Masa/2026/ödev.txt").is_file() && !h.join("Masa/ödev.txt").exists());
        run(
            &FileOp::Copy {
                from: vec!["Masaüstü/2026/liste".into()],
                to: "Masaüstü".into(),
            },
            &r,
        )
        .unwrap();
        assert!(h.join("Masa/liste.txt").is_file() && h.join("Masa/2026/liste.txt").is_file());
        // Uzantı yazılmazsa korunur.
        run(
            &FileOp::Rename {
                path: "Masaüstü/liste.txt".into(),
                name: "market".into(),
            },
            &r,
        )
        .unwrap();
        assert!(h.join("Masa/market.txt").is_file());
        std::fs::remove_dir_all(base).unwrap();
    }

    #[test]
    fn never_overwrites_and_checks_everything_before_moving() {
        let (base, r) = home("ustune");
        let d = r.home.join("Masa");
        std::fs::create_dir_all(d.join("Hedef")).unwrap();
        for f in ["a.txt", "b.txt", "Hedef/b.txt"] {
            std::fs::write(d.join(f), f).unwrap();
        }
        let new = FileOp::NewFile {
            path: s(d.join("a.txt")),
            text: "x".into(),
        };
        assert!(run(&new, &r).unwrap_err().contains("zaten var"));
        let mv = FileOp::Move {
            from: vec![s(d.join("a.txt")), s(d.join("b.txt"))],
            to: s(d.join("Hedef")),
        };
        assert!(run(&mv, &r).is_err());
        assert!(d.join("a.txt").exists(), "yarım taşıma olmaz");
        // Ev klasörü altındaki "Desktop"/"Masaüstü" gerçek klasöre çevrilir.
        assert_eq!(
            resolve(&s(r.home.join("Masaüstü/a.txt")), &r).unwrap(),
            d.join("a.txt")
        );
        let rn = FileOp::Rename {
            path: s(d.join("a.txt")),
            name: "b.txt".into(),
        };
        assert!(run(&rn, &r).is_err());
        assert_eq!(std::fs::read_to_string(d.join("b.txt")).unwrap(), "b.txt");
        let missing = FileOp::Rename {
            path: s(d.join("yok.txt")),
            name: "c.txt".into(),
        };
        assert!(run(&missing, &r).unwrap_err().contains("a.txt"));
        std::fs::remove_dir_all(base).unwrap();
    }

    #[test]
    fn similar_names_never_replace_each_other() {
        let (base, r) = home("benzer");
        let d = r.home.join("Masa");
        for (f, t) in [("sinif.txt", "1"), ("sınıf.txt", "2"), ("a.txt", "3")] {
            std::fs::write(d.join(f), t).unwrap();
        }
        let rn = |path: &str, name: &str| {
            run(
                &FileOp::Rename {
                    path: format!("~/Masa/{path}"),
                    name: name.into(),
                },
                &r,
            )
        };
        assert!(rn("sinif.txt", "sınıf.txt").is_err());
        assert_eq!(std::fs::read_to_string(d.join("sınıf.txt")).unwrap(), "2");
        assert!(rn("a.txt", "A.txt").is_ok(), "yalnızca harf büyüklüğü");
        assert!(rn("A.txt", "Dr. Ali").is_ok() && d.join("Dr. Ali.txt").is_file());
        assert!(rn("Dr. Ali.txt", "NUL").is_err());
        std::fs::create_dir_all(d.join("x")).unwrap();
        std::fs::write(d.join("x/SINIF.txt"), "").unwrap();
        std::fs::write(d.join("x/Sinif.txt"), "").unwrap();
        std::fs::create_dir_all(d.join("Hedef")).unwrap();
        let mv = FileOp::Move {
            from: vec!["~/Masa/x/Sinif.txt".into(), "~/Masa/sinif.txt".into()],
            to: "~/Masa/Hedef".into(),
        };
        assert!(run(&mv, &r).unwrap_err().contains("üzerine yazılmaz"));
        assert!(d.join("sinif.txt").exists());
        for unc in ["/\\sunucu/p/a.pdf", "\\/sunucu/p", "//sunucu/p"] {
            assert!(openable(unc, &r).unwrap_err().contains("ağ yolu"), "{unc}");
        }
        std::fs::write(r.home.join("AppData/gizli.txt"), "").unwrap();
        assert!(!openable("~/AppData/yok", &r).unwrap_err().contains("gizli"));
        std::fs::remove_dir_all(base).unwrap();
    }

    #[test]
    fn stays_inside_the_users_folders_and_away_from_programs() {
        let (base, r) = home("sinir");
        let mk = |p: String| run(&FileOp::Mkdir { path: p }, &r);
        assert!(mk(s(base.join("disari/x"))).is_err());
        assert!(mk(s(r.home.join("AppData/x"))).is_err());
        assert!(mk("~/Masa/../../disari/x".into()).is_err());
        assert!(mk("\\\\sunucu\\paylasim".into()).is_err());
        assert!(mk("x".into()).is_err());
        for bad in ["a.bat", "a.ps1", "a.exe", "a"] {
            let op = FileOp::NewFile {
                path: format!("~/Masa/{bad}"),
                text: String::new(),
            };
            assert!(run(&op, &r).is_err(), "{bad}");
        }
        std::fs::write(r.home.join("Masa/n.txt"), "").unwrap();
        std::fs::write(r.home.join("Masa/k.exe"), "").unwrap();
        let rn = FileOp::Rename {
            path: "~/Masa/n.txt".into(),
            name: "n.cmd".into(),
        };
        assert!(run(&rn, &r).is_err());
        let rn = FileOp::Rename {
            path: "~/Masa/n.txt".into(),
            name: "n v1.2".into(),
        };
        run(&rn, &r).unwrap();
        assert!(r.home.join("Masa/n v1.2.txt").is_file());
        std::fs::write(r.home.join("Masa/n.txt"), "").unwrap();
        for root in ["Masaüstü", "~"] {
            let rn = FileOp::Rename {
                path: root.into(),
                name: "x".into(),
            };
            assert!(run(&rn, &r).unwrap_err().contains("ana klasör"), "{root}");
        }
        assert!(mk("~/.ssh/x".into()).is_err());
        assert!(openable("~/Masa/n.txt", &r).is_ok());
        assert!(openable("~/Masa", &r).is_ok());
        assert!(openable("~/Masa/k.exe", &r).is_err());
        std::fs::remove_dir_all(base).unwrap();
    }

    #[cfg(unix)]
    #[test]
    fn links_out_of_the_users_folders_are_refused() {
        let (base, r) = home("baglanti");
        std::os::unix::fs::symlink(base.join("disari"), r.home.join("Masa/kapi")).unwrap();
        let op = FileOp::Mkdir {
            path: "~/Masa/kapi/x".into(),
        };
        assert!(run(&op, &r).is_err());
        std::fs::remove_dir_all(base).unwrap();
    }

    #[test]
    fn paths_are_told_apart_from_app_names() {
        assert!(looks_like_path("C:\\Users\\a\\x.txt"));
        assert!(looks_like_path("Masaüstü/x"));
        assert!(!looks_like_path("notepad"));
        assert!(!looks_like_path("https://x.org/a"));
    }
}
