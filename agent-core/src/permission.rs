//! PermissionManager — varsayılan-durum: **tümü kapalı** (default-deny).
//!
//! Akış:
//! 1. Kullanıcı Ayarlar panelinden anahtarları açar VEYA
//! 2. Ajan bir yetenek istediğinde `PermissionRequest` olayı çıkar,
//!    kullanıcı onaylar/rededer ("oturum için hatırla" seçeneğiyle).
//! 3. Her karar AuditLog'a yazılır.

use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::sync::RwLock;

use serde::{Deserialize, Serialize};
use tracing::info;

use crate::audit::AuditLog;
use crate::error::Result;
use crate::types::{Capability, RiskLevel};

/// Bir yetenek için izin durumu.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct Grant {
    pub capability: Capability,
    /// Açık mı? (varsayılan: false)
    pub enabled: bool,
    /// Oturum için mi yoksa kalıcı mı?
    pub remember: bool,
    /// Son karar zamanı.
    pub updated_at_ms: i64,
    pub risk: RiskLevel,
}

impl Grant {
    fn new(capability: Capability) -> Self {
        Self {
            capability,
            enabled: false,
            remember: false,
            updated_at_ms: 0,
            risk: capability.risk(),
        }
    }
}

/// İzin yöneticisi.
pub struct PermissionManager {
    grants: RwLock<HashMap<Capability, Grant>>,
    audit: AuditLog,
    persist_path: Option<PathBuf>,
}

impl PermissionManager {
    /// `dir/permissions.json` ile kalıcı; `None` ile yalnızca bellek.
    pub fn new(audit: AuditLog, dir: Option<&Path>) -> Self {
        let persist_path = dir.map(|d| d.join("permissions.json"));
        let mut grants: HashMap<Capability, Grant> = Capability::ALL
            .into_iter()
            .map(|c| (c, Grant::new(c)))
            .collect();

        if let Some(path) = &persist_path {
            if let Ok(content) = std::fs::read_to_string(path) {
                if let Ok(saved) = serde_json::from_str::<Vec<Grant>>(&content) {
                    for g in saved {
                        // Yalnızca `remember=true` kayıtlar uygulanır; oturul
                        // izinleri her açılışta sıfırlanır.
                        if g.remember {
                            grants.insert(g.capability, g);
                        }
                    }
                }
            }
        }

        Self {
            grants: RwLock::new(grants),
            audit,
            persist_path,
        }
    }

    /// Test için: yalnızca bellek.
    pub fn in_memory(audit: AuditLog) -> Self {
        Self::new(audit, None)
    }

    /// Yetenek verilmiş mi?
    pub fn is_granted(&self, cap: Capability) -> bool {
        self.grants
            .read()
            .map(|g| g.get(&cap).map(|x| x.enabled).unwrap_or(false))
            .unwrap_or(false)
    }

    /// Karar ver (kullanıcı paneli veya onay modalından).
    pub fn set(&self, cap: Capability, enabled: bool, remember: bool) -> Result<Grant> {
        let grant = {
            let mut map = self
                .grants
                .write()
                .map_err(|_| crate::AgentError::Other("izin kilidi bozuk".into()))?;
            let mut g = map.get(&cap).cloned().unwrap_or_else(|| Grant::new(cap));
            g.enabled = enabled;
            g.remember = remember;
            g.updated_at_ms = chrono::Utc::now().timestamp_millis();
            map.insert(cap, g.clone());
            g
        };

        self.audit.log_permission(cap, enabled, remember);
        info!(capability = ?cap, enabled, remember, "izin kararı");

        // persist() yalnızca `remember=true` kayıtları diske yazar.
        self.persist()?;
        Ok(grant)
    }

    fn persist(&self) -> Result<()> {
        let Some(path) = &self.persist_path else {
            return Ok(());
        };
        let map = self
            .grants
            .read()
            .map_err(|_| crate::AgentError::Other("izin kilidi bozuk".into()))?;
        let remembered: Vec<&Grant> = map.values().filter(|g| g.remember).collect();
        let json = serde_json::to_string_pretty(&remembered)?;
        std::fs::write(path, json)?;
        Ok(())
    }

    /// Tüm durumlar (UI kartları için).
    pub fn snapshot(&self) -> Vec<Grant> {
        let Some(map) = self.grants.read().ok() else {
            return Vec::new();
        };
        let mut out: Vec<Grant> = map.values().cloned().collect();
        out.sort_by_key(|g| format!("{:?}", g.capability));
        out
    }

    /// Hiçbir yetenek açık mı? (ilk kurulum rozeti için)
    pub fn all_disabled(&self) -> bool {
        self.snapshot().iter().all(|g| !g.enabled)
    }

    /// Kill switch: tüm oturum izinlerini kapat (kalıcı kayıtlara dokunulmaz).
    pub fn revoke_session(&self) {
        if let Ok(mut map) = self.grants.write() {
            for g in map.values_mut() {
                if !g.remember {
                    g.enabled = false;
                    g.updated_at_ms = chrono::Utc::now().timestamp_millis();
                }
            }
        }
        self.audit.append_lossy(crate::audit::AuditEntry::new(
            "permission.revoke_all",
            "ok",
            "kill-switch oturum iptali",
        ));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn default_deny() {
        let pm = PermissionManager::in_memory(AuditLog::in_memory());
        for cap in Capability::ALL {
            assert!(
                !pm.is_granted(cap),
                "{cap:?} varsayılan olarak kapalı olmalı"
            );
        }
        assert!(pm.all_disabled());
    }

    #[test]
    fn grant_and_revoke() {
        let pm = PermissionManager::in_memory(AuditLog::in_memory());
        pm.set(Capability::Mouse, true, false).unwrap();
        assert!(pm.is_granted(Capability::Mouse));
        assert!(!pm.is_granted(Capability::Keyboard));
        pm.set(Capability::Mouse, false, false).unwrap();
        assert!(!pm.is_granted(Capability::Mouse));
    }

    #[test]
    fn revoke_session_keeps_remembered() {
        let pm = PermissionManager::in_memory(AuditLog::in_memory());
        pm.set(Capability::Overlay, true, true).unwrap();
        pm.set(Capability::Mouse, true, false).unwrap();
        pm.revoke_session();
        assert!(pm.is_granted(Capability::Overlay));
        assert!(!pm.is_granted(Capability::Mouse));
    }

    #[test]
    fn audit_records_decisions() {
        let audit = AuditLog::in_memory();
        let pm = PermissionManager::in_memory(audit.clone());
        pm.set(Capability::ScreenCapture, true, false).unwrap();
        assert!(!audit.search("permission.grant", 10).is_empty());
    }
}
