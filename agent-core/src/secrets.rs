//! Güvenli saklama trait'i (Windows Credential Manager / keyring).
//!
//! Üretimde anahtarlar **asla** loglanmaz, config dosyasına yazılmaz ve
//! `Debug` çıktısına girmez. Bellekten temizleme (`zeroize`) implementasyon
//! sorumluluğudur.

use crate::error::Result;

/// OS seviyesinde şifreli KV saklayıcı.
pub trait SecureStore: Send + Sync {
    /// Değer yaz (varsa üzerine yaz).
    fn set(&self, key: &str, value: &str) -> Result<()>;

    /// Değer oku.
    fn get(&self, key: &str) -> Result<Option<String>>;

    /// Sil.
    fn delete(&self, key: &str) -> Result<()>;

    /// Anahtar var mı?
    fn contains(&self, key: &str) -> Result<bool> {
        Ok(self.get(key)?.is_some())
    }
}

/// Yalnızca geliştirme/CI için: bellekte saklayan mağaza.
/// Üretimde kullanılmaz (anahtar süreç sonunda kaybolur).
#[derive(Default)]
pub struct MemoryStore {
    inner: std::sync::Mutex<std::collections::HashMap<String, String>>,
}

impl MemoryStore {
    pub fn new() -> Self {
        Self::default()
    }
}

impl SecureStore for MemoryStore {
    fn set(&self, key: &str, value: &str) -> Result<()> {
        let mut map = self
            .inner
            .lock()
            .map_err(|_| crate::AgentError::Other("MemoryStore kilitlenmesi".into()))?;
        map.insert(key.to_string(), value.to_string());
        Ok(())
    }

    fn get(&self, key: &str) -> Result<Option<String>> {
        let map = self
            .inner
            .lock()
            .map_err(|_| crate::AgentError::Other("MemoryStore kilitlenmesi".into()))?;
        Ok(map.get(key).cloned())
    }

    fn delete(&self, key: &str) -> Result<()> {
        let mut map = self
            .inner
            .lock()
            .map_err(|_| crate::AgentError::Other("MemoryStore kilitlenmesi".into()))?;
        map.remove(key);
        Ok(())
    }
}
