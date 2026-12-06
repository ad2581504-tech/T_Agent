//! Denetim kaydı (AuditLog) — JSONL, PII maskeli, aranabilir.
//!
//! Her izin verme/red, her eylem, her guard uyarısı buraya yazılır.
//! Yazmadan önce `redaction::mask_text` uygulanır (log PII'si sızmaz).

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};

use serde::{Deserialize, Serialize};
use tracing::{info, warn};

use crate::error::Result;
use crate::redaction;
use crate::types::Capability;

/// Tek bir denetim kaydı.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct AuditEntry {
    /// Unix zaman damgası (ms).
    pub ts_ms: i64,
    /// Olay türü: "permission.grant", "action.execute", "guard.block", ...
    pub event: String,
    #[serde(default)]
    pub capability: Option<Capability>,
    /// Hedef (uygulama, pencere, koordinat özeti) — maskeli.
    #[serde(default)]
    pub target: Option<String>,
    /// Sonuç: "allowed" | "denied" | "blocked" | "ok" | "error"
    pub outcome: String,
    /// Ek detay — maskeli.
    #[serde(default)]
    pub detail: String,
}

impl AuditEntry {
    pub fn new(
        event: impl Into<String>,
        outcome: impl Into<String>,
        detail: impl Into<String>,
    ) -> Self {
        Self {
            ts_ms: chrono::Utc::now().timestamp_millis(),
            event: event.into(),
            capability: None,
            target: None,
            outcome: outcome.into(),
            detail: detail.into(),
        }
    }

    pub fn with_capability(mut self, cap: Capability) -> Self {
        self.capability = Some(cap);
        self
    }

    pub fn with_target(mut self, target: impl Into<String>) -> Self {
        self.target = Some(target.into());
        self
    }
}

/// Kalıcı denetim günlüğü. Tek process (Tauri uygulaması) yazdığı için
/// dosya başına kilit yeterlidir.
#[derive(Clone)]
pub struct AuditLog {
    path: PathBuf,
    /// Yazma sırası (payload klonu kopyalanmadan önce tutulur).
    lock: Arc<Mutex<()>>,
    /// Bellek sonu (UI için hızlı okuma). `Arc` ile paylaşılır ki
    /// `Clone` (ör. PermissionManager klonu) aynı tampona yazsın.
    memory: Arc<Mutex<Vec<AuditEntry>>>,
    max_memory: usize,
}

impl AuditLog {
    /// `dir/audit.jsonl` üzerinde açar; varsa mevcut kayıtları yükler.
    pub fn open(dir: &Path) -> Result<Self> {
        std::fs::create_dir_all(dir)?;
        let path = dir.join("audit.jsonl");
        let mut log = Self {
            path,
            lock: Arc::new(Mutex::new(())),
            memory: Arc::new(Mutex::new(Vec::new())),
            max_memory: 2000,
        };
        log.reload()?;
        Ok(log)
    }

    /// Bellek içi test/kullanım için dosyasız log.
    pub fn in_memory() -> Self {
        Self {
            path: PathBuf::from(":memory:"),
            lock: Arc::new(Mutex::new(())),
            memory: Arc::new(Mutex::new(Vec::new())),
            max_memory: 2000,
        }
    }

    fn reload(&mut self) -> Result<()> {
        if self.path == Path::new(":memory:") || !self.path.exists() {
            return Ok(());
        }
        let content = std::fs::read_to_string(&self.path)?;
        let mut entries = Vec::new();
        for line in content.lines() {
            if line.trim().is_empty() {
                continue;
            }
            if let Ok(entry) = serde_json::from_str::<AuditEntry>(line) {
                entries.push(entry);
            }
        }
        let start = entries.len().saturating_sub(self.max_memory);
        match self.memory.lock() {
            Ok(mut mem) => *mem = entries[start..].to_vec(),
            Err(_) => tracing::warn!("audit bellek kilidi bozuk; kayıt listesi sıfırlandı"),
        }
        Ok(())
    }

    /// Kayıt ekle (PII maskesi uygulanır, JSONL'e eklenir).
    pub fn append(&self, mut entry: AuditEntry) -> Result<()> {
        entry.detail = redaction::mask_text(&entry.detail);
        if let Some(t) = &entry.target {
            entry.target = Some(redaction::mask_text(t));
        }

        let _guard = self.lock.lock().unwrap_or_else(|e| e.into_inner());

        if self.path != Path::new(":memory:") {
            use std::io::Write;
            let mut f = std::fs::OpenOptions::new()
                .create(true)
                .append(true)
                .open(&self.path)?;
            let line = serde_json::to_string(&entry)?;
            writeln!(f, "{line}")?;
            f.sync_all()?;
        }

        if let Ok(mut mem) = self.memory.lock() {
            mem.push(entry.clone());
            let overflow = mem.len().saturating_sub(self.max_memory);
            if overflow > 0 {
                mem.drain(0..overflow);
            }
        }

        tracing::debug!(event = %entry.event, outcome = %entry.outcome, "audit");
        Ok(())
    }

    /// Kayıt ekle; hata durumunda panic yerine logla.
    pub fn append_lossy(&self, entry: AuditEntry) {
        if let Err(e) = self.append(entry) {
            warn!("audit kaydı yazılamadı: {e}");
        }
    }

    /// Son `limit` kayıt.
    pub fn tail(&self, limit: usize) -> Vec<AuditEntry> {
        self.memory
            .lock()
            .map(|m| {
                let start = m.len().saturating_sub(limit);
                m[start..].to_vec()
            })
            .unwrap_or_default()
    }

    /// Serbest metin filtresiyle arama (olay, hedef, detay, sonuç).
    pub fn search(&self, filter: &str, limit: usize) -> Vec<AuditEntry> {
        let f = filter.to_lowercase();
        let Some(mem) = self.memory.lock().ok() else {
            return Vec::new();
        };
        let mut out: Vec<AuditEntry> = mem
            .iter()
            .filter(|e| {
                if f.is_empty() {
                    return true;
                }
                e.event.to_lowercase().contains(&f)
                    || e.detail.to_lowercase().contains(&f)
                    || e.outcome.to_lowercase().contains(&f)
                    || e.target
                        .as_ref()
                        .map(|t| t.to_lowercase().contains(&f))
                        .unwrap_or(false)
            })
            .cloned()
            .collect();
        let start = out.len().saturating_sub(limit);
        out = out.split_off(start);
        out
    }

    /// Kayıt sayısı.
    pub fn len(&self) -> usize {
        self.memory.lock().map(|m| m.len()).unwrap_or(0)
    }

    pub fn is_empty(&self) -> bool {
        self.len() == 0
    }

    /// Olay türüne göre sayaç (UI rozetleri için).
    pub fn counts_by_event(&self) -> HashMap<String, usize> {
        self.memory
            .lock()
            .map(|m| {
                let mut map = HashMap::new();
                for e in m.iter() {
                    *map.entry(e.event.clone()).or_insert(0) += 1;
                }
                map
            })
            .unwrap_or_default()
    }
}

/// Kolay kayıt yardımcıları.
impl AuditLog {
    pub fn log_permission(&self, cap: Capability, granted: bool, remember: bool) {
        let entry = AuditEntry::new(
            "permission.grant",
            if granted { "allowed" } else { "denied" },
            format!("remember={remember}"),
        )
        .with_capability(cap);
        info!(event = %entry.event, capability = ?cap, granted, "izin kararı");
        self.append_lossy(entry);
    }

    pub fn log_action(&self, description: &str, outcome: &str, app: Option<&str>) {
        let mut entry = AuditEntry::new("action.execute", outcome, description);
        if let Some(a) = app {
            entry = entry.with_target(a);
        }
        self.append_lossy(entry);
    }

    pub fn log_guard(&self, matched: &[String], outcome: &str) {
        let entry = AuditEntry::new("guard.scan", outcome, format!("matched={matched:?}"));
        self.append_lossy(entry);
    }

    pub fn log_api(&self, model: &str, tokens: u64, cost_usd: f64) {
        let entry = AuditEntry::new(
            "api.call",
            "ok",
            format!("model={model} tokens={tokens} cost_usd={cost_usd:.6}"),
        );
        self.append_lossy(entry);
    }

    pub fn log_kill_switch(&self, source: &str) {
        let entry = AuditEntry::new("kill_switch", "triggered", format!("source={source}"));
        self.append_lossy(entry);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn appends_and_searches() {
        let log = AuditLog::in_memory();
        log.append(AuditEntry::new("permission.grant", "allowed", "mouse"))
            .unwrap();
        log.append(AuditEntry::new("action.execute", "ok", "tıklama"))
            .unwrap();
        assert_eq!(log.len(), 2);
        assert_eq!(log.search("tıklama", 10).len(), 1);
        assert_eq!(log.search("permission", 10).len(), 1);
        assert_eq!(log.search("", 10).len(), 2);
    }

    #[test]
    fn masks_pii_on_write() {
        let log = AuditLog::in_memory();
        log.append(AuditEntry::new(
            "action.execute",
            "ok",
            "yazıldı: a@b.com ve 10000000146",
        ))
        .unwrap();
        let entries = log.tail(1);
        assert!(!entries[0].detail.contains("a@b.com"));
        assert!(entries[0].detail.contains("[MASKELİ:EPOSTA]"));
    }
}
