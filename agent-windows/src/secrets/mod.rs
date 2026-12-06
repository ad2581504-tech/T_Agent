//! Güvenli saklama: Windows Credential Manager (`keyring`).
//!
//! Windows dışı derlemelerde bellek üstünde çalışan [`MemoryStore`] döner
//! (yalnızca geliştirme/CI içindir; süreç sonunda anahtarlar kaybolur).

use std::sync::Arc;

use agent_core::error::Result;
use agent_core::secrets::SecureStore;

#[cfg(windows)]
mod keyring_impl;

/// Platforma uygun güvenli saklayıcı oluşturur.
pub fn create_store() -> Result<Arc<dyn SecureStore>> {
    #[cfg(windows)]
    {
        Ok(Arc::new(keyring_impl::KeyringStore::new()?))
    }
    #[cfg(not(windows))]
    {
        tracing::warn!("Windows dışı platform: bellek üstünde saklayıcı kullanılıyor (geliştirme)");
        Ok(Arc::new(agent_core::secrets::MemoryStore::new()))
    }
}
