//! NIM HTTP istemcisi: SSE streaming `chat/completions` + `models`.

use std::sync::RwLock;
use std::time::Duration;

use async_trait::async_trait;
use futures::StreamExt;
use serde::{Deserialize, Serialize};
use tracing::{debug, instrument};

use agent_core::error::{AgentError, Result};
use agent_core::provider::{
    ChatRequest, ContentPart, Provider, ProviderChunk, ProviderStream, Role,
};
use agent_core::types::{ModelInfo, TokenUsage};

use crate::pricing;
use crate::{DEFAULT_BASE_URL, DEFAULT_MODEL};

/// NIM yapılandırması.
#[derive(Debug, Clone)]
pub struct NimConfig {
    pub base_url: String,
    /// Bearer anahtarı — asla loglanmaz.
    pub api_key: String,
    pub model: String,
    pub timeout: Duration,
    /// Akışta iki veri parçası arasında beklenecek en uzun süre. Toplam
    /// zaman aşımından bağımsızdır: uzun ama akan yanıtlar kesilmez, takılan
    /// bağlantı ise erkenden bırakılıp yeniden denenir.
    pub read_timeout: Duration,
    /// Geçici hatalarda (429, 5xx, bağlantı) en fazla yeniden deneme sayısı.
    pub max_retries: u32,
    /// Yeniden denemelerin toplam süre sınırı (ilk istekten itibaren). Servis
    /// uzun süre yanıt vermiyorsa kullanıcı dakikalarca sessiz beklemesin;
    /// sınır dolunca son hata döner.
    pub retry_budget: Duration,
    /// KVKK: isteğe bağlı veri tutma kapalı (istemci tarafında saklama yok).
    pub data_retention: bool,
    /// Model eğitimi için veri kullanımı kapalı.
    pub no_training: bool,
    /// NIM'e özgü gövde alanları (`chat_template_kwargs`, `reasoning_effort`)
    /// gönderilsin mi? Başka OpenAI uyumlu servisler (OpenRouter, Groq,
    /// Ollama…) bunları tanımayabilir.
    pub nim_extensions: bool,
    /// Anahtar zorunlu mu? Yerel servisler (Ollama, LM Studio) anahtarsız çalışır.
    pub require_key: bool,
}

impl Default for NimConfig {
    fn default() -> Self {
        Self {
            base_url: DEFAULT_BASE_URL.to_string(),
            api_key: String::new(),
            model: DEFAULT_MODEL.to_string(),
            // Görsel + düşünme modunda yanıtlar uzun sürebilir.
            timeout: Duration::from_secs(300),
            read_timeout: Duration::from_secs(60),
            // 1+2+4+8 sn: kısa kesintileri aynı modelde bekler; servis daha
            // uzun süre yanıt vermezse yedek modele geçilir (agent-core
            // `FailoverProvider`), kullanıcı dakikalarca beklemez.
            max_retries: 4,
            retry_budget: Duration::from_secs(45),
            data_retention: false,
            no_training: true,
            nim_extensions: true,
            require_key: true,
        }
    }
}

impl NimConfig {
    /// Ortam değişkenlerinden üretir (`NIM_API_KEY`, `NIM_BASE_URL`, `NIM_MODEL`).
    pub fn from_env() -> Self {
        let mut c = Self::default();
        let non_empty = |k: &str| {
            std::env::var(k)
                .ok()
                .map(|v| v.trim().to_string())
                .filter(|v| !v.is_empty())
        };
        if let Some(v) = non_empty("NIM_API_KEY") {
            c.api_key = v;
        }
        if let Some(v) = non_empty("NIM_BASE_URL") {
            c.base_url = v;
        }
        if let Some(v) = non_empty("NIM_MODEL") {
            c.model = v;
        }
        c
    }
}

// -- wire types -------------------------------------------------------------

#[derive(Serialize)]
struct WireMessage {
    role: &'static str,
    content: serde_json::Value,
}

#[derive(Debug, Deserialize)]
struct SseChunk {
    #[serde(default)]
    choices: Vec<SseChoice>,
    #[serde(default)]
    usage: Option<WireUsage>,
}

#[derive(Debug, Deserialize)]
struct SseChoice {
    #[serde(default)]
    delta: SseDelta,
    #[serde(default)]
    finish_reason: Option<String>,
}

#[derive(Debug, Default, Deserialize)]
struct SseDelta {
    #[serde(default)]
    content: Option<String>,
}

#[derive(Debug, Deserialize)]
struct WireUsage {
    #[serde(default)]
    prompt_tokens: u64,
    #[serde(default)]
    completion_tokens: u64,
    #[serde(default)]
    total_tokens: u64,
}

impl From<WireUsage> for TokenUsage {
    fn from(w: WireUsage) -> Self {
        let total = if w.total_tokens > 0 {
            w.total_tokens
        } else {
            w.prompt_tokens + w.completion_tokens
        };
        TokenUsage {
            prompt_tokens: w.prompt_tokens,
            completion_tokens: w.completion_tokens,
            total_tokens: total,
        }
    }
}

#[derive(Debug, Deserialize)]
struct ModelsResponse {
    #[serde(default)]
    data: Vec<ModelEntry>,
}

#[derive(Debug, Deserialize)]
struct ModelEntry {
    id: String,
    #[serde(default)]
    owned_by: String,
}

// -- provider ---------------------------------------------------------------

/// NVIDIA NIM sağlayıcısı.
pub struct NimProvider {
    pub(crate) http: reqwest::Client,
    config: NimConfig,
    /// Çalışma anında değiştirilebilir anahtar (Ayarlar → API anahtarı).
    api_key: RwLock<String>,
    /// Çalışma anında değiştirilebilir adres (yedek servis ayarı).
    base_url: RwLock<String>,
}

impl NimProvider {
    /// Sağlayıcıyı kurar. Anahtar boş olabilir: uygulama anahtarsız da açılır,
    /// istek anında anlaşılır bir hata döner.
    pub fn new(config: NimConfig) -> Result<Self> {
        let http = reqwest::Client::builder()
            .timeout(config.timeout)
            .read_timeout(config.read_timeout)
            .connect_timeout(Duration::from_secs(15))
            .user_agent(concat!("agent-core-nim/", env!("CARGO_PKG_VERSION")))
            .build()
            .map_err(|e| AgentError::provider("nim", e.to_string()))?;
        let api_key = RwLock::new(config.api_key.trim().to_string());
        let base_url = RwLock::new(config.base_url.trim().to_string());
        Ok(Self {
            http,
            config,
            api_key,
            base_url,
        })
    }

    /// Genel OpenAI uyumlu servis (OpenRouter, Groq, Ollama, LM Studio…).
    /// NIM'e özgü alanlar gönderilmez; anahtar boş olabilir.
    pub fn openai_compatible(base_url: &str, api_key: &str) -> Result<Self> {
        Self::new(NimConfig {
            base_url: base_url.trim().to_string(),
            api_key: api_key.trim().to_string(),
            nim_extensions: false,
            require_key: false,
            ..NimConfig::default()
        })
    }

    /// Adresi değiştirir (ör. Ayarlar → Yedek servis).
    pub fn set_base_url(&self, url: &str) {
        if let Ok(mut u) = self.base_url.write() {
            *u = url.trim().to_string();
        }
    }

    pub fn base_url(&self) -> String {
        self.base_url
            .read()
            .map(|u| u.clone())
            .unwrap_or_else(|_| self.config.base_url.clone())
    }

    /// İstek için Bearer anahtarı: anahtar zorunluysa ve yoksa hata,
    /// zorunlu değilse ve boşsa `None` (başlık gönderilmez).
    pub(crate) fn auth(&self) -> Result<Option<String>> {
        let key = self.api_key.read().map(|k| k.clone()).unwrap_or_default();
        if key.is_empty() {
            if self.config.require_key {
                return self.key().map(Some);
            }
            return Ok(None);
        }
        Ok(Some(key))
    }

    fn key(&self) -> Result<String> {
        let key = self.api_key.read().map(|k| k.clone()).unwrap_or_default();
        if key.is_empty() {
            return Err(AgentError::provider(
                "nim",
                "Bu kurulumda yapay zekâ anahtarı yok. Uygulamanın güncel sürümünü indirin.",
            ));
        }
        Ok(key)
    }

    pub fn config(&self) -> &NimConfig {
        &self.config
    }

    pub(crate) fn url(&self, path: &str) -> String {
        let base = self.base_url();
        let base = base.trim_end_matches('/');
        format!("{base}/{path}")
    }

    fn build_body(&self, request: &ChatRequest, stream: bool) -> serde_json::Value {
        let messages: Vec<WireMessage> = request
            .messages
            .iter()
            .map(|m| {
                let role = role_static(m.role);
                let content = if m.parts.is_empty() {
                    serde_json::Value::String(m.content.clone().unwrap_or_default())
                } else {
                    let parts: Vec<serde_json::Value> = m
                        .parts
                        .iter()
                        .map(|p| match p {
                            ContentPart::Text { text } => serde_json::json!({
                                "type": "text",
                                "text": text,
                            }),
                            ContentPart::Image { mime, data_b64 } => serde_json::json!({
                                "type": "image_url",
                                "image_url": {
                                    "url": format!("data:{mime};base64,{data_b64}")
                                },
                            }),
                        })
                        .collect();
                    serde_json::Value::Array(parts)
                };
                WireMessage { role, content }
            })
            .collect();

        let mut map = serde_json::Map::new();
        map.insert("model".into(), serde_json::json!(request.model));
        map.insert(
            "messages".into(),
            serde_json::to_value(&messages).unwrap_or_else(|_| serde_json::json!([])),
        );
        map.insert("temperature".into(), serde_json::json!(request.temperature));
        map.insert("stream".into(), serde_json::json!(stream));
        let family = if self.config.nim_extensions {
            ModelFamily::of(&request.model)
        } else {
            ModelFamily::Generic
        };
        if let Some(max) = request.max_tokens {
            // Her zaman düşünen modellerde düşünme jetonları da max_tokens'a sayılır.
            let max = match family {
                ModelFamily::Kimi => max.max(KIMI_MIN_MAX_TOKENS),
                ModelFamily::Other | ModelFamily::Generic => max,
            };
            map.insert("max_tokens".into(), serde_json::json!(max));
        }
        match family {
            ModelFamily::Kimi => {
                // Kimi K3.x: top_p sabittir, düşünme kapatılamaz; yalnızca
                // reasoning_effort ayarlanabilir. Hız için "low" kullanılır.
                let effort = if request.enable_thinking == Some(true) {
                    "high"
                } else {
                    "low"
                };
                map.insert("reasoning_effort".into(), serde_json::json!(effort));
            }
            ModelFamily::Other => {
                if let Some(top_p) = request.top_p {
                    map.insert("top_p".into(), serde_json::json!(top_p));
                }
                if let Some(thinking) = request.enable_thinking {
                    map.insert(
                        "chat_template_kwargs".into(),
                        serde_json::json!({ "enable_thinking": thinking }),
                    );
                }
            }
            ModelFamily::Generic => {
                if let Some(top_p) = request.top_p {
                    map.insert("top_p".into(), serde_json::json!(top_p));
                }
            }
        }
        if stream {
            map.insert(
                "stream_options".into(),
                serde_json::json!({"include_usage": true}),
            );
        }
        // json_mode: EVREN'deki görsel modellerin hepsi `json_object` kabul
        // ediyor (2026-12-20 ölçümü).
        if request.json_mode {
            map.insert(
                "response_format".into(),
                serde_json::json!({"type": "json_object"}),
            );
        }
        serde_json::Value::Object(map)
    }

    fn map_status(status: reqwest::StatusCode, body: &str) -> AgentError {
        let short: String = body.chars().take(300).collect();
        match status.as_u16() {
            401 | 403 => {
                AgentError::provider("nim", format!("API anahtarı geçersiz/yetersiz ({status})"))
            }
            429 => AgentError::provider("nim", format!("İstek limiti aşıldı ({status})")),
            404 => AgentError::provider("nim", format!("Model/uç bulunamadı ({status}): {short}")),
            400 => AgentError::provider("nim", format!("Geçersiz istek ({status}): {short}")),
            _ => AgentError::provider("nim", format!("HTTP {status}: {short}")),
        }
    }
}

/// Kimi modellerinde düşünme + yanıt için en az bu kadar jeton ayrılır.
const KIMI_MIN_MAX_TOKENS: u32 = 8192;

/// İstek gövdesi model ailesine göre biraz farklıdır.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum ModelFamily {
    /// moonshotai/kimi-k3*, kimi-k2.5 …: `reasoning_effort` alır, `top_p` almaz.
    Kimi,
    /// Nemotron, Qwen vb.: `top_p` ve `chat_template_kwargs.enable_thinking`.
    Other,
    /// NIM dışı OpenAI uyumlu servis: yalnızca standart alanlar.
    Generic,
}

impl ModelFamily {
    fn of(model: &str) -> Self {
        let lower = model.to_ascii_lowercase();
        if lower.contains("kimi-k3") {
            ModelFamily::Kimi
        } else {
            ModelFamily::Other
        }
    }
}

fn role_static(role: Role) -> &'static str {
    match role {
        Role::System => "system",
        Role::User => "user",
        Role::Assistant => "assistant",
    }
}

// (Role::System eşlemesi mesaj üretiminde kullanılır)

#[async_trait]
impl Provider for NimProvider {
    fn name(&self) -> &str {
        "nim"
    }

    fn default_model(&self) -> &str {
        &self.config.model
    }

    #[instrument(skip_all, fields(model = %request.model))]
    async fn chat_stream(&self, request: ChatRequest) -> Result<ProviderStream> {
        let key = self.auth()?;
        let body = self.build_body(&request, true);
        debug!(model = %request.model, "NIM chat/stream isteği");

        let mut attempt = 0u32;
        let started = std::time::Instant::now();
        let resp = loop {
            let mut req = self.http.post(self.url("chat/completions"));
            if let Some(key) = &key {
                req = req.bearer_auth(key);
            }
            let sent = req.json(&body).send().await;
            let (delay, err) = match sent {
                Ok(resp) if resp.status().is_success() => break resp,
                Ok(resp) => {
                    let status = resp.status();
                    let retry_after = resp
                        .headers()
                        .get(reqwest::header::RETRY_AFTER)
                        .and_then(|v| v.to_str().ok())
                        .and_then(parse_retry_after);
                    let text = resp.text().await.unwrap_or_default();
                    (
                        retry_delay(Some(status.as_u16()), retry_after, attempt),
                        Self::map_status(status, &text),
                    )
                }
                Err(e) => (
                    // Bağlantı hatası yalnızca bir kez yeniden denenir: servise
                    // ulaşılamıyorsa aynı bekleme tekrar tekrar ödenmesin; yedek
                    // modele/servise geçmek üst katmanın (failover) işi.
                    if (e.is_connect() || e.is_timeout() || e.is_request()) && attempt < 1 {
                        retry_delay(None, None, attempt)
                    } else {
                        None
                    },
                    AgentError::provider("nim", format!("bağlantı: {}", error_chain(&e))),
                ),
            };
            let delay = delay
                .filter(|d| within_retry_budget(started.elapsed(), *d, self.config.retry_budget));
            match delay {
                Some(d) if attempt < self.config.max_retries => {
                    tracing::warn!(
                        attempt,
                        delay_ms = d.as_millis() as u64,
                        "NIM geçici hata, yeniden denenecek: {err}"
                    );
                    tokio::time::sleep(d).await;
                    attempt += 1;
                }
                _ => return Err(err),
            }
        };

        // SSE ayrıştırmasını ayrı görevde çalıştırıp kanala akıt.
        let (tx, rx) = tokio::sync::mpsc::channel::<Result<ProviderChunk>>(64);
        tokio::spawn(async move {
            let mut byte_stream = resp.bytes_stream();
            // Ham bayt tamponu: çok baytlı UTF-8 karakterler (ör. Türkçe "ş")
            // iki ağ paketine bölünebilir; satır tamamlanmadan çözülmez.
            let mut buf: Vec<u8> = Vec::new();
            while let Some(item) = byte_stream.next().await {
                let bytes = match item {
                    Ok(b) => b,
                    Err(e) => {
                        let _ = tx
                            .send(Err(AgentError::provider(
                                "nim",
                                format!("akış: {}", error_chain(&e)),
                            )))
                            .await;
                        return;
                    }
                };
                buf.extend_from_slice(&bytes);

                while let Some(pos) = buf.iter().position(|b| *b == b'\n') {
                    let raw: Vec<u8> = buf.drain(..=pos).collect();
                    let line = String::from_utf8_lossy(&raw);
                    let line = line.trim();
                    let Some(data) = line.strip_prefix("data:") else {
                        continue;
                    };
                    let data = data.trim();
                    if data == "[DONE]" {
                        let _ = tx
                            .send(Ok(ProviderChunk::Done {
                                finish_reason: None,
                            }))
                            .await;
                        return;
                    }
                    match parse_sse_data(data) {
                        Ok(chunks) => {
                            for c in chunks {
                                if tx.send(Ok(c)).await.is_err() {
                                    return;
                                }
                            }
                        }
                        Err(e) => {
                            let _ = tx.send(Err(e)).await;
                            return;
                        }
                    }
                }
            }
            // [DONE] gelmeden bitti.
            let _ = tx
                .send(Ok(ProviderChunk::Done {
                    finish_reason: None,
                }))
                .await;
        });

        let stream = futures::stream::unfold(rx, |mut rx| async move {
            rx.recv().await.map(|item| (item, rx))
        });
        Ok(Box::pin(stream))
    }

    async fn list_models(&self) -> Result<Vec<ModelInfo>> {
        let key = self.auth()?;
        let mut req = self.http.get(self.url("models"));
        if let Some(key) = &key {
            req = req.bearer_auth(key);
        }
        let resp = req
            .send()
            .await
            .map_err(|e| AgentError::provider("nim", format!("bağlantı: {}", error_chain(&e))))?;
        let status = resp.status();
        if !status.is_success() {
            let text = resp.text().await.unwrap_or_default();
            return Err(Self::map_status(status, &text));
        }
        let parsed: ModelsResponse = resp
            .json()
            .await
            .map_err(|e| AgentError::provider("nim", format!("models yanıtı: {e}")))?;
        Ok(parsed
            .data
            .into_iter()
            .map(|m| ModelInfo {
                id: m.id,
                owned_by: m.owned_by,
            })
            .collect())
    }

    fn set_api_key(&self, key: &str) {
        if let Ok(mut k) = self.api_key.write() {
            *k = key.trim().to_string();
        }
    }

    fn has_api_key(&self) -> bool {
        !self.config.require_key || self.api_key.read().map(|k| !k.is_empty()).unwrap_or(false)
    }

    fn estimate_cost_usd(&self, model: &str, usage: &TokenUsage) -> f64 {
        pricing::cost_usd(model, usage)
    }
}

/// Yeniden deneme beklemesi üst sınırı.
const MAX_RETRY_DELAY: Duration = Duration::from_secs(30);

/// Geçici hata için bekleme süresi; kalıcı hatalarda `None`.
///
/// - 429 / 500 / 502 / 503 / 504 ve bağlantı hataları (`status = None`)
///   yeniden denenir; 4xx (anahtar, istek hatası) denenmez.
/// - `Retry-After` varsa ona uyulur (en fazla 30 sn), yoksa üstel geri
///   çekilme: 1, 2, 4, 8 … sn.
pub(crate) fn retry_delay(
    status: Option<u16>,
    retry_after: Option<Duration>,
    attempt: u32,
) -> Option<Duration> {
    let transient = match status {
        None => true,
        Some(code) => matches!(code, 429 | 500 | 502 | 503 | 504),
    };
    if !transient {
        return None;
    }
    let backoff = Duration::from_secs(1u64 << attempt.min(5));
    Some(retry_after.unwrap_or(backoff).min(MAX_RETRY_DELAY))
}

/// Bir sonraki deneme, beklemesiyle birlikte toplam süre sınırına sığıyor mu?
/// reqwest hatasını alt nedenleriyle yazar ("error sending request" tek başına
/// bir şey söylemez; asıl neden DNS, TLS, zaman aşımı veya bağlantı reddidir).
pub(crate) fn error_chain(e: &(dyn std::error::Error + 'static)) -> String {
    let mut out = e.to_string();
    let mut cur = e.source();
    while let Some(src) = cur {
        let s = src.to_string();
        if !s.is_empty() && !out.contains(&s) {
            out.push_str(": ");
            out.push_str(&s);
        }
        cur = src.source();
    }
    out
}

pub(crate) fn within_retry_budget(elapsed: Duration, delay: Duration, budget: Duration) -> bool {
    elapsed + delay < budget
}

/// `Retry-After` başlığı (saniye cinsinden; HTTP tarih biçimi desteklenmez).
fn parse_retry_after(v: &str) -> Option<Duration> {
    v.trim().parse::<u64>().ok().map(Duration::from_secs)
}

/// Bir SSE `data:` satırını parçalara çevirir.
fn parse_sse_data(data: &str) -> Result<Vec<ProviderChunk>> {
    let chunk: SseChunk = serde_json::from_str(data)
        .map_err(|e| AgentError::provider("nim", format!("SSE ayrıştırma: {e}")))?;

    let mut out = Vec::new();
    for choice in &chunk.choices {
        if let Some(text) = &choice.delta.content {
            if !text.is_empty() {
                out.push(ProviderChunk::Delta { text: text.clone() });
            }
        }
        if let Some(reason) = &choice.finish_reason {
            out.push(ProviderChunk::Done {
                finish_reason: Some(reason.clone()),
            });
        }
    }
    if let Some(usage) = chunk.usage {
        out.push(ProviderChunk::Usage {
            usage: usage.into(),
        });
    }
    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use agent_core::provider::ChatMessage;

    #[test]
    fn retry_policy() {
        // Geçici hatalar: üstel geri çekilme.
        assert_eq!(
            retry_delay(Some(429), None, 0),
            Some(Duration::from_secs(1))
        );
        assert_eq!(
            retry_delay(Some(503), None, 1),
            Some(Duration::from_secs(2))
        );
        assert_eq!(retry_delay(None, None, 3), Some(Duration::from_secs(8)));
        // Retry-After başlığına uyulur ama üst sınır vardır.
        assert_eq!(
            retry_delay(Some(429), Some(Duration::from_secs(5)), 0),
            Some(Duration::from_secs(5))
        );
        assert_eq!(
            retry_delay(Some(429), Some(Duration::from_secs(600)), 0),
            Some(MAX_RETRY_DELAY)
        );
        // Kalıcı hatalar denenmez.
        assert_eq!(retry_delay(Some(401), None, 0), None);
        assert_eq!(retry_delay(Some(400), None, 0), None);
        assert_eq!(retry_delay(Some(404), None, 0), None);
        assert_eq!(parse_retry_after(" 7 "), Some(Duration::from_secs(7)));
        assert_eq!(parse_retry_after("Wed, 21 Oct 2026 07:28:00 GMT"), None);
    }

    #[test]
    fn parses_delta_chunk() {
        let data = r#"{"choices":[{"delta":{"content":"Merhaba"},"finish_reason":null}]}"#;
        let chunks = parse_sse_data(data).unwrap();
        assert_eq!(
            chunks,
            vec![ProviderChunk::Delta {
                text: "Merhaba".into()
            }]
        );
    }

    #[test]
    fn parses_usage_chunk() {
        let data = r#"{"choices":[],"usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}}"#;
        let chunks = parse_sse_data(data).unwrap();
        assert_eq!(
            chunks,
            vec![ProviderChunk::Usage {
                usage: TokenUsage {
                    prompt_tokens: 10,
                    completion_tokens: 5,
                    total_tokens: 15
                }
            }]
        );
    }

    #[test]
    fn evren_body_asks_for_json_and_sends_no_thinking_fields() {
        let provider = NimProvider::openai_compatible("https://example.com/v1", "k").unwrap();
        let req = ChatRequest::new("qwen3-vl-30b", vec![ChatMessage::user("selam")])
            .with_json_mode(true)
            .with_temperature(0.0)
            .with_max_tokens(160);
        let body = provider.build_body(&req, true);
        assert_eq!(
            body["response_format"]["type"],
            serde_json::json!("json_object")
        );
        assert_eq!(body["max_tokens"], serde_json::json!(160));
        assert!(body.get("chat_template_kwargs").is_none());
        assert!(body.get("top_p").is_none());
    }

    #[test]
    fn body_includes_stream_options() {
        let provider = NimProvider::new(NimConfig {
            api_key: "test".into(),
            ..Default::default()
        })
        .unwrap();
        let req = ChatRequest::new("m", vec![ChatMessage::user("selam")]);
        let body = provider.build_body(&req, true);
        assert_eq!(body["stream"], serde_json::json!(true));
        assert_eq!(
            body["stream_options"]["include_usage"],
            serde_json::json!(true)
        );
        assert_eq!(body["messages"][0]["role"], serde_json::json!("user"));
    }

    #[test]
    fn error_chain_includes_underlying_cause() {
        #[derive(Debug)]
        struct Inner;
        impl std::fmt::Display for Inner {
            fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
                f.write_str("dns error: no such host")
            }
        }
        impl std::error::Error for Inner {}
        #[derive(Debug)]
        struct Outer(Inner);
        impl std::fmt::Display for Outer {
            fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
                f.write_str("error sending request")
            }
        }
        impl std::error::Error for Outer {
            fn source(&self) -> Option<&(dyn std::error::Error + 'static)> {
                Some(&self.0)
            }
        }
        assert_eq!(
            error_chain(&Outer(Inner)),
            "error sending request: dns error: no such host"
        );
    }

    #[test]
    fn retry_budget_stops_long_waits() {
        let budget = Duration::from_secs(150);
        assert!(within_retry_budget(
            Duration::from_secs(10),
            Duration::from_secs(4),
            budget
        ));
        // Bağlantı başına 60 sn zaman aşımı + bekleme: iki-üç denemeden sonra durur.
        assert!(!within_retry_budget(
            Duration::from_secs(130),
            Duration::from_secs(30),
            budget
        ));
    }

    #[test]
    fn missing_key_does_not_fail_construction() {
        let provider = NimProvider::new(NimConfig::default()).unwrap();
        assert!(!provider.has_api_key());
        assert!(provider.key().is_err());
        provider.set_api_key("  nvapi-test  ");
        assert!(provider.has_api_key());
        assert_eq!(provider.key().unwrap(), "nvapi-test");
    }

    #[test]
    fn body_includes_thinking_and_top_p() {
        let provider = NimProvider::new(NimConfig::default()).unwrap();
        let req = ChatRequest::new("m", vec![ChatMessage::user("selam")])
            .with_top_p(0.95)
            .with_thinking(false);
        let body = provider.build_body(&req, false);
        assert!((body["top_p"].as_f64().unwrap() - 0.95).abs() < 1e-6);
        assert_eq!(
            body["chat_template_kwargs"]["enable_thinking"],
            serde_json::json!(false)
        );
    }

    #[test]
    fn kimi_body_uses_reasoning_effort_not_top_p() {
        let provider = NimProvider::new(NimConfig::default()).unwrap();
        let req = ChatRequest::new("moonshotai/kimi-k3.1-pro", vec![ChatMessage::user("selam")])
            .with_top_p(0.95)
            .with_thinking(false)
            .with_max_tokens(2048);
        let body = provider.build_body(&req, true);
        assert!(body.get("top_p").is_none());
        assert!(body.get("chat_template_kwargs").is_none());
        assert_eq!(body["reasoning_effort"], serde_json::json!("low"));
        assert_eq!(body["max_tokens"], serde_json::json!(8192));
    }

    #[test]
    fn generic_endpoint_sends_only_standard_fields_and_needs_no_key() {
        let provider = NimProvider::openai_compatible("http://localhost:11434/v1/", "").unwrap();
        assert!(provider.has_api_key());
        assert_eq!(provider.auth().unwrap(), None);
        assert_eq!(
            provider.url("chat/completions"),
            "http://localhost:11434/v1/chat/completions"
        );
        let req = ChatRequest::new("moonshotai/kimi-k3.1-pro", vec![ChatMessage::user("selam")])
            .with_top_p(0.9)
            .with_thinking(false)
            .with_max_tokens(512);
        let body = provider.build_body(&req, true);
        assert!(body.get("chat_template_kwargs").is_none());
        assert!(body.get("reasoning_effort").is_none());
        assert_eq!(body["max_tokens"], serde_json::json!(512));
        provider.set_base_url("https://openrouter.ai/api/v1");
        provider.set_api_key("sk-or-test");
        assert_eq!(provider.auth().unwrap().as_deref(), Some("sk-or-test"));
        assert_eq!(
            provider.url("models"),
            "https://openrouter.ai/api/v1/models"
        );
    }

    #[test]
    fn image_parts_become_data_urls() {
        let provider = NimProvider::new(NimConfig::default()).unwrap();
        let msg = ChatMessage::user_with_image("ekrana bak", "image/png", "QUJD".into());
        let req = ChatRequest::new("m", vec![msg]);
        let body = provider.build_body(&req, false);
        assert_eq!(
            body["messages"][0]["content"][0]["image_url"]["url"],
            serde_json::json!("data:image/png;base64,QUJD")
        );
        assert_eq!(body["messages"][0]["content"][1]["text"], "ekrana bak");
    }
}
