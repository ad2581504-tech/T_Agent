//! Yedekli sağlayıcı: bir model veya servis geçici olarak yanıt vermezse
//! (429, 5xx, zaman aşımı, bağlantı hatası) isteği sıradaki modele, en son da
//! isteğe bağlı yedek bir OpenAI uyumlu servise (OpenRouter, Groq, yerel
//! Ollama / LM Studio …) yönlendirir.
//!
//! NVIDIA NIM'in ücretsiz uçları sık sık "Overloaded" / "content safety
//! screening temporarily unavailable" döndürür; görev tek bir modele bağlı
//! kalmasın diye çalışma zamanının gördüğü sağlayıcı budur. Kalıcı hatalar
//! (geçersiz anahtar, hatalı istek) yedeğe geçirilmez, olduğu gibi döner.

use std::sync::{Arc, RwLock};

use async_trait::async_trait;

use crate::error::{AgentError, Result};
use crate::provider::{ChatRequest, Provider, ProviderStream};
use crate::types::ModelInfo;

/// Yedekleme ayarları (Ayarlar ekranından gelir).
#[derive(Debug, Clone, Default, PartialEq)]
pub struct FailoverConfig {
    /// Birincil servisteki yedek modeller, sırayla denenir.
    pub fallback_models: Vec<String>,
    /// Yedek servis kullanılsın mı?
    pub backup_enabled: bool,
    /// Yedek serviste kullanılacak model.
    pub backup_model: String,
    /// Yedek servis ana servis olsun (ör. Google Gemini); NVIDIA modelleri
    /// ondan sonra denenir.
    pub prefer_backup: bool,
}

/// Model değiştiğinde kullanıcıya gösterilecek kısa not için geri çağırma.
pub type SwitchNotifier = Arc<dyn Fn(&str) + Send + Sync>;

pub struct FailoverProvider {
    primary: Arc<dyn Provider>,
    backup: Option<Arc<dyn Provider>>,
    config: RwLock<FailoverConfig>,
    notifier: RwLock<Option<SwitchNotifier>>,
}

impl FailoverProvider {
    pub fn new(primary: Arc<dyn Provider>, backup: Option<Arc<dyn Provider>>) -> Self {
        Self {
            primary,
            backup,
            config: RwLock::new(FailoverConfig::default()),
            notifier: RwLock::new(None),
        }
    }

    pub fn configure(&self, config: FailoverConfig) {
        if let Ok(mut c) = self.config.write() {
            *c = config;
        }
    }

    pub fn set_notifier(&self, notifier: SwitchNotifier) {
        if let Ok(mut n) = self.notifier.write() {
            *n = Some(notifier);
        }
    }

    pub fn backup(&self) -> Option<&Arc<dyn Provider>> {
        self.backup.as_ref()
    }

    fn notify(&self, message: &str) {
        if let Some(n) = self.notifier.read().ok().and_then(|n| n.clone()) {
            n(message);
        }
    }

    /// Denenecek (sağlayıcı, model) sırası.
    fn plan(&self, requested: &str) -> Vec<(Arc<dyn Provider>, String, bool)> {
        let config = self.config.read().map(|c| c.clone()).unwrap_or_default();
        let backup = self.backup.as_ref().and_then(|b| {
            let model = config.backup_model.trim().to_string();
            (config.backup_enabled && !model.is_empty() && b.has_api_key())
                .then(|| (Arc::clone(b), model, true))
        });
        let mut out: Vec<(Arc<dyn Provider>, String, bool)> = Vec::new();
        if config.prefer_backup {
            out.extend(backup.clone());
        }
        // Anahtarı olmayan birincil servis denenmez (yalnızca yedek kullanılıyorsa).
        if self.primary.has_api_key() || out.is_empty() && backup.is_none() {
            let mut models = vec![requested.to_string()];
            for m in &config.fallback_models {
                let m = m.trim().to_string();
                if !m.is_empty() && !models.contains(&m) {
                    models.push(m);
                }
            }
            out.extend(
                models
                    .into_iter()
                    .map(|m| (Arc::clone(&self.primary), m, false)),
            );
        }
        if !config.prefer_backup {
            out.extend(backup);
        }
        out
    }
}

/// Başka bir modelde/serviste tekrar denemeye değer mi?
pub fn is_transient(err: &AgentError) -> bool {
    let AgentError::Provider { message, .. } = err else {
        return false;
    };
    let m = message.to_lowercase();
    [
        "429",
        "500",
        "502",
        "503",
        "504",
        "istek limiti",
        "overloaded",
        "unavailable",
        "bağlantı",
        "timed out",
        "timeout",
        "akış",
    ]
    .iter()
    .any(|k| m.contains(k))
}

#[async_trait]
impl Provider for FailoverProvider {
    fn name(&self) -> &str {
        self.primary.name()
    }

    fn default_model(&self) -> &str {
        self.primary.default_model()
    }

    async fn chat_stream(&self, request: ChatRequest) -> Result<ProviderStream> {
        let requested = request.model.clone();
        let mut last_err: Option<AgentError> = None;
        for (i, (provider, model, is_backup)) in self.plan(&requested).into_iter().enumerate() {
            if i > 0 {
                self.notify(&if is_backup {
                    format!("NVIDIA yanıt vermiyor; yedek servis ({model}) ile devam ediliyor.")
                } else if i == 1 && self.config.read().is_ok_and(|c| c.prefer_backup) {
                    format!("Ana servis yanıt vermiyor; NVIDIA ({model}) ile devam ediliyor.")
                } else {
                    format!("Model yanıt vermiyor; {model} ile devam ediliyor.")
                });
            }
            let mut req = request.clone();
            req.model = model.clone();
            match provider.chat_stream(req).await {
                Ok(stream) => return Ok(stream),
                Err(e) if is_transient(&e) => {
                    tracing::warn!(%model, "geçici hata, sıradaki modele geçiliyor: {e}");
                    last_err = Some(e);
                }
                // Seçili modelde kalıcı hata (geçersiz anahtar, hatalı istek)
                // olduğu gibi döner. Yedek modellerden biri kalıcı hata verirse
                // (ör. bu hesapta olmayan model) o atlanır; kullanıcıya ilk
                // geçici hata gösterilir.
                Err(e) if i == 0 => return Err(e),
                Err(e) => {
                    tracing::warn!(%model, "yedek model kullanılamadı, atlanıyor: {e}");
                    last_err.get_or_insert(e);
                }
            }
        }
        Err(last_err.unwrap_or_else(|| AgentError::provider("failover", "denenecek model yok")))
    }

    async fn list_models(&self) -> Result<Vec<ModelInfo>> {
        self.primary.list_models().await
    }

    fn set_api_key(&self, key: &str) {
        self.primary.set_api_key(key);
    }

    /// Birincil serviste anahtar varsa ya da kullanılabilir bir yedek servis
    /// ayarlıysa görev başlayabilir.
    fn has_api_key(&self) -> bool {
        self.primary.has_api_key() || self.plan("").iter().any(|(_, _, is_backup)| *is_backup)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::provider::{ChatMessage, ProviderChunk};
    use std::sync::Mutex;

    /// Belirli modellerde verilen hatayı, diğerlerinde "ok" döndürür.
    struct Fake {
        failing: Vec<(&'static str, &'static str)>,
        calls: Mutex<Vec<String>>,
        key: bool,
    }

    #[async_trait]
    impl Provider for Fake {
        fn name(&self) -> &str {
            "fake"
        }
        fn default_model(&self) -> &str {
            "a"
        }
        async fn chat_stream(&self, request: ChatRequest) -> Result<ProviderStream> {
            self.calls.lock().unwrap().push(request.model.clone());
            if let Some((_, err)) = self.failing.iter().find(|(m, _)| *m == request.model) {
                return Err(AgentError::provider("fake", *err));
            }
            let chunks = vec![Ok(ProviderChunk::Delta {
                text: format!("ok:{}", request.model),
            })];
            Ok(Box::pin(futures::stream::iter(chunks)))
        }
        async fn list_models(&self) -> Result<Vec<ModelInfo>> {
            Ok(vec![])
        }
        fn has_api_key(&self) -> bool {
            self.key
        }
    }

    fn fake(failing: Vec<(&'static str, &'static str)>) -> Arc<Fake> {
        Arc::new(Fake {
            failing,
            calls: Mutex::new(vec![]),
            key: true,
        })
    }

    fn req(model: &str) -> ChatRequest {
        ChatRequest::new(model, vec![ChatMessage::user("x")])
    }

    #[tokio::test]
    async fn falls_through_models_then_backup() {
        let primary = fake(vec![
            (
                "a",
                "HTTP 503 Service Unavailable: content safety screening is temporarily unavailable",
            ),
            ("b", "İstek limiti aşıldı (429 Too Many Requests)"),
        ]);
        let backup = fake(vec![]);
        let fp = FailoverProvider::new(primary.clone(), Some(backup.clone()));
        fp.configure(FailoverConfig {
            fallback_models: vec!["b".into(), "a".into()],
            backup_enabled: true,
            backup_model: "local-vl".into(),
            prefer_backup: false,
        });
        let notes = Arc::new(Mutex::new(Vec::<String>::new()));
        let n2 = Arc::clone(&notes);
        fp.set_notifier(Arc::new(move |m| n2.lock().unwrap().push(m.to_string())));

        let resp = fp.chat(req("a")).await.unwrap();
        assert_eq!(resp.content, "ok:local-vl");
        assert_eq!(*primary.calls.lock().unwrap(), vec!["a", "b"]);
        assert_eq!(*backup.calls.lock().unwrap(), vec!["local-vl"]);
        assert_eq!(notes.lock().unwrap().len(), 2);
    }

    #[tokio::test]
    async fn permanent_errors_are_not_retried_elsewhere() {
        let primary = fake(vec![("a", "API anahtarı geçersiz/yetersiz (401)")]);
        let fp = FailoverProvider::new(primary.clone(), None);
        fp.configure(FailoverConfig {
            fallback_models: vec!["b".into()],
            ..Default::default()
        });
        assert!(fp.chat(req("a")).await.is_err());
        assert_eq!(*primary.calls.lock().unwrap(), vec!["a"]);
    }

    #[tokio::test]
    async fn unusable_fallback_model_is_skipped() {
        let primary = fake(vec![
            ("a", "HTTP 503 Service Unavailable"),
            ("b", "Model/uç bulunamadı (404 Not Found)"),
        ]);
        let fp = FailoverProvider::new(primary.clone(), None);
        fp.configure(FailoverConfig {
            fallback_models: vec!["b".into(), "c".into()],
            ..Default::default()
        });
        assert!(fp.chat(req("a")).await.is_ok());
        assert_eq!(*primary.calls.lock().unwrap(), vec!["a", "b", "c"]);
    }

    #[tokio::test]
    async fn preferred_backup_goes_first_and_works_without_nvidia_key() {
        let primary = Arc::new(Fake {
            failing: vec![],
            calls: Mutex::new(vec![]),
            key: false,
        });
        let backup = fake(vec![]);
        let fp = FailoverProvider::new(primary.clone(), Some(backup.clone()));
        let config = FailoverConfig {
            fallback_models: vec!["b".into()],
            backup_enabled: true,
            backup_model: "gemini".into(),
            prefer_backup: true,
        };
        fp.configure(config.clone());
        assert!(fp.has_api_key());
        assert!(fp.chat(req("a")).await.is_ok());
        assert_eq!(*backup.calls.lock().unwrap(), vec!["gemini"]);
        assert!(primary.calls.lock().unwrap().is_empty());

        // Yedek düşerse NVIDIA modelleri sırayla denenir.
        let primary = fake(vec![]);
        let backup = fake(vec![("gemini", "HTTP 503")]);
        let fp = FailoverProvider::new(primary.clone(), Some(backup));
        fp.configure(config);
        assert!(fp.chat(req("a")).await.is_ok());
        assert_eq!(*primary.calls.lock().unwrap(), vec!["a"]);
    }

    #[tokio::test]
    async fn backup_without_key_or_disabled_is_skipped() {
        let primary = fake(vec![("a", "HTTP 503")]);
        let backup = Arc::new(Fake {
            failing: vec![],
            calls: Mutex::new(vec![]),
            key: false,
        });
        let fp = FailoverProvider::new(primary, Some(backup.clone()));
        fp.configure(FailoverConfig {
            fallback_models: vec![],
            backup_enabled: true,
            backup_model: "m".into(),
            prefer_backup: false,
        });
        assert!(fp.chat(req("a")).await.is_err());
        assert!(backup.calls.lock().unwrap().is_empty());
    }

    #[test]
    fn transient_classification() {
        let t = |m: &str| is_transient(&AgentError::provider("nim", m));
        assert!(t("bağlantı: error sending request"));
        assert!(t("HTTP 504 Gateway Timeout"));
        assert!(!t("Geçersiz istek (400): bad"));
        assert!(!t("Model/uç bulunamadı (404)"));
        assert!(!is_transient(&AgentError::Killed));
    }
}
