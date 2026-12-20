//! Makro önbelleği: bir kez model ile başarıyla yapılan görevin adımları
//! (öğe adı + rolü ile) saklanır; aynı görev tekrar istenince model
//! çağrılmadan aynı yoldan yürünür. Bir adım ekranda bulunamazsa makro
//! silinir ve görev normal yoldan (modelle) sürer.
//!
//! Gizlilik: yazı yazan adım içeren görevler hiç saklanmaz (parola, TC
//! kimlik, mesaj metni gibi kişisel veri sızmasın); parola alanına ya da
//! riskli (onay isteyen) öğelere dokunan adımlar da saklanmaz. Dosya:
//! `%APPDATA%\com.tubitak.bilgisayar-kullanicisi\makrolar.json`, en fazla
//! [`MAX_ENTRIES`] kayıt, [`TTL_SECS`] sonra geçersiz.

use std::path::PathBuf;

use serde::{Deserialize, Serialize};

pub const MAX_ENTRIES: usize = 200;
pub const TTL_SECS: i64 = 30 * 24 * 3600;

/// Saklanan tek adım.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "k", rename_all = "snake_case")]
pub enum MacroStep {
    /// Öğeye tıkla: UIA adı + rolü (`button`, `link` …) ile bulunur.
    Click {
        label: String,
        role: String,
        #[serde(default)]
        double: bool,
    },
    Key {
        keys: Vec<String>,
    },
    Open {
        app: String,
    },
    Url {
        url: String,
    },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct Entry {
    goal: String,
    steps: Vec<MacroStep>,
    saved_at: i64,
}

/// Dosyaya yazılan makro listesi. `path` yoksa yalnızca bellekte tutulur.
#[derive(Debug, Default)]
pub struct MacroCache {
    /// Kapalıysa hiçbir şey saklanmaz ve tekrar edilmez (ölçümler, testler).
    off: bool,
    path: Option<PathBuf>,
    entries: Vec<Entry>,
}

/// Görev metnini anahtar yapar (büyük/küçük harf, noktalama, boşluk farkı yok).
pub fn key(goal: &str) -> String {
    crate::fastpath::normalize(goal)
}

impl MacroCache {
    pub fn in_memory() -> Self {
        Self::default()
    }

    pub fn disabled() -> Self {
        Self {
            off: true,
            ..Self::default()
        }
    }

    /// Dosyadan yükler; dosya yoksa ya da bozuksa boş başlar.
    pub fn open(path: PathBuf) -> Self {
        let entries = std::fs::read_to_string(&path)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default();
        Self {
            off: false,
            path: Some(path),
            entries,
        }
    }

    pub fn get(&self, goal: &str, now: i64) -> Option<Vec<MacroStep>> {
        if self.off {
            return None;
        }
        let k = key(goal);
        self.entries
            .iter()
            .find(|e| e.goal == k && now - e.saved_at < TTL_SECS)
            .map(|e| e.steps.clone())
    }

    pub fn put(&mut self, goal: &str, steps: Vec<MacroStep>, now: i64) {
        if steps.is_empty() || self.off {
            return;
        }
        let k = key(goal);
        self.entries
            .retain(|e| e.goal != k && now - e.saved_at < TTL_SECS);
        self.entries.push(Entry {
            goal: k,
            steps,
            saved_at: now,
        });
        if self.entries.len() > MAX_ENTRIES {
            let extra = self.entries.len() - MAX_ENTRIES;
            self.entries.drain(..extra);
        }
        self.save();
    }

    pub fn remove(&mut self, goal: &str) {
        let k = key(goal);
        let before = self.entries.len();
        self.entries.retain(|e| e.goal != k);
        if self.entries.len() != before {
            self.save();
        }
    }

    pub fn len(&self) -> usize {
        self.entries.len()
    }

    pub fn is_empty(&self) -> bool {
        self.entries.is_empty()
    }

    fn save(&self) {
        let Some(path) = &self.path else { return };
        if let Ok(json) = serde_json::to_string(&self.entries) {
            // Önbellek: yazılamazsa görev yine çalışır, yalnızca hızlanmaz.
            if let Err(e) = std::fs::write(path, json) {
                tracing::warn!("makro önbelleği yazılamadı: {e}");
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn click(label: &str) -> MacroStep {
        MacroStep::Click {
            label: label.into(),
            role: "button".into(),
            double: false,
        }
    }

    #[test]
    fn stores_by_normalized_goal_and_expires() {
        let mut c = MacroCache::in_memory();
        c.put(
            "Ayarlar'da  Bluetooth'u aç!",
            vec![click("Bluetooth")],
            1_000,
        );
        assert_eq!(
            c.get("ayarlar'da bluetooth'u aç", 2_000),
            Some(vec![click("Bluetooth")])
        );
        assert_eq!(c.get("ayarlar'da bluetooth'u aç", 1_000 + TTL_SECS), None);
        c.remove("AYARLAR'DA BLUETOOTH'U AÇ");
        assert!(c.is_empty());
    }

    #[test]
    fn keeps_at_most_max_entries_and_survives_reload() {
        let dir = std::env::temp_dir().join(format!("makro-test-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("makrolar.json");
        let mut c = MacroCache::open(path.clone());
        for i in 0..(MAX_ENTRIES + 5) {
            c.put(&format!("görev {i}"), vec![click("Tamam")], 10);
        }
        assert_eq!(c.len(), MAX_ENTRIES);
        assert_eq!(c.get("görev 0", 11), None);
        let reloaded = MacroCache::open(path);
        assert_eq!(reloaded.len(), MAX_ENTRIES);
        assert!(reloaded
            .get(&format!("görev {}", MAX_ENTRIES + 4), 11)
            .is_some());
        let _ = std::fs::remove_dir_all(dir);
    }
}
