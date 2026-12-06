//! NIM HTTP istemcisi: SSE streaming `chat/completions` + `models`.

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
    /// KVKK: isteğe bağlı veri tutma kapalı (istemci tarafında saklama yok).
    pub data_retention: bool,
    /// Model eğitimi için veri kullanımı kapalı.
    pub no_training: bool,
}

impl Default for NimConfig {
    fn default() -> Self {
        Self {
            base_url: DEFAULT_BASE_URL.to_string(),
            api_key: String::new(),
            model: DEFAULT_MODEL.to_string(),
            timeout: Duration::from_secs(120),
            data_retention: false,
            no_training: true,
        }
    }
}

impl NimConfig {
    /// Ortam değişkenlerinden üretir (`NIM_API_KEY`, `NIM_BASE_URL`, `NIM_MODEL`).
    pub fn from_env() -> Self {
        let mut c = Self::default();
        if let Ok(v) = std::env::var("NIM_API_KEY") {
            c.api_key = v;
        }
        if let Ok(v) = std::env::var("NIM_BASE_URL") {
            c.base_url = v;
        }
        if let Ok(v) = std::env::var("NIM_MODEL") {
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
    http: reqwest::Client,
    config: NimConfig,
}

impl NimProvider {
    pub fn new(config: NimConfig) -> Result<Self> {
        if config.api_key.trim().is_empty() {
            return Err(AgentError::provider(
                "nim",
                "API anahtarı yok — NIM_API_KEY ortam değişkeni veya Ayarlar → API Anahtarı",
            ));
        }
        let http = reqwest::Client::builder()
            .timeout(config.timeout)
            .connect_timeout(Duration::from_secs(15))
            .user_agent(concat!("agent-core-nim/", env!("CARGO_PKG_VERSION")))
            .build()
            .map_err(|e| AgentError::provider("nim", e.to_string()))?;
        Ok(Self { http, config })
    }

    pub fn config(&self) -> &NimConfig {
        &self.config
    }

    fn url(&self, path: &str) -> String {
        let base = self.config.base_url.trim_end_matches('/');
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
        if let Some(max) = request.max_tokens {
            map.insert("max_tokens".into(), serde_json::json!(max));
        }
        if stream {
            map.insert(
                "stream_options".into(),
                serde_json::json!({"include_usage": true}),
            );
        }
        // json_mode: istemci tarafında yalnızca istemci tutulur; JSON zorlaması
        // sistem istemi üzerinden yapılır (model uyumluluğu için).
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
        let body = self.build_body(&request, true);
        debug!(model = %request.model, "NIM chat/stream isteği");

        let resp = self
            .http
            .post(self.url("chat/completions"))
            .bearer_auth(&self.config.api_key)
            .json(&body)
            .send()
            .await
            .map_err(|e| AgentError::provider("nim", format!("bağlantı: {e}")))?;

        let status = resp.status();
        if !status.is_success() {
            let text = resp.text().await.unwrap_or_default();
            return Err(Self::map_status(status, &text));
        }

        // SSE ayrıştırmasını ayrı görevde çalıştırıp kanala akıt.
        let (tx, rx) = tokio::sync::mpsc::channel::<Result<ProviderChunk>>(64);
        tokio::spawn(async move {
            let mut byte_stream = resp.bytes_stream();
            let mut buf = String::new();
            while let Some(item) = byte_stream.next().await {
                let bytes = match item {
                    Ok(b) => b,
                    Err(e) => {
                        let _ = tx
                            .send(Err(AgentError::provider("nim", format!("akış: {e}"))))
                            .await;
                        return;
                    }
                };
                buf.push_str(&String::from_utf8_lossy(&bytes));

                while let Some(pos) = buf.find('\n') {
                    let line: String = buf.drain(..=pos).collect();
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
        let resp = self
            .http
            .get(self.url("models"))
            .bearer_auth(&self.config.api_key)
            .send()
            .await
            .map_err(|e| AgentError::provider("nim", format!("bağlantı: {e}")))?;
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

    fn estimate_cost_usd(&self, model: &str, usage: &TokenUsage) -> f64 {
        pricing::cost_usd(model, usage)
    }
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
    fn missing_key_is_error() {
        let err = NimProvider::new(NimConfig::default());
        assert!(err.is_err());
    }
}
