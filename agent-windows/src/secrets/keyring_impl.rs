//! `keyring` üzerinden Windows Credential Manager erişimi.

use agent_core::error::{AgentError, Result};
use agent_core::secrets::SecureStore;

/// Credential Manager'daki hizmet adı.
const SERVICE: &str = "com.tubitak.bilgisayar-kullanicisi";

/// OS seviyesinde şifreli saklayıcı (DPAPI ile korunan girdiler).
pub struct KeyringStore;

impl KeyringStore {
    pub fn new() -> Result<Self> {
        Ok(Self)
    }

    fn entry(&self, key: &str) -> Result<keyring::Entry> {
        keyring::Entry::new(SERVICE, key)
            .map_err(|e| AgentError::Other(format!("credential girdisi oluşturulamadı: {e}")))
    }
}

fn wrap(e: keyring::Error) -> AgentError {
    AgentError::Other(format!("credential işlemi başarısız: {e}"))
}

impl SecureStore for KeyringStore {
    fn set(&self, key: &str, value: &str) -> Result<()> {
        self.entry(key)?.set_password(value).map_err(wrap)
    }

    fn get(&self, key: &str) -> Result<Option<String>> {
        match self.entry(key)?.get_password() {
            Ok(v) => Ok(Some(v)),
            Err(keyring::Error::NoEntry) => Ok(None),
            Err(e) => Err(wrap(e)),
        }
    }

    fn delete(&self, key: &str) -> Result<()> {
        match self.entry(key)?.delete_credential() {
            Ok(()) => Ok(()),
            Err(keyring::Error::NoEntry) => Ok(()),
            Err(e) => Err(wrap(e)),
        }
    }
}
