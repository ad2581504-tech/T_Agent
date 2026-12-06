//! LLM sağlayıcı soyutlaması. NVIDIA NIM uygulaması
//! `agent-providers-nim` crate'inde bulunur.

use async_trait::async_trait;
use futures::stream::BoxStream;
use serde::{Deserialize, Serialize};

use crate::error::Result;
use crate::types::{ModelInfo, TokenUsage};

/// Sohbet rolü.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum Role {
    System,
    User,
    Assistant,
}

/// Çok modlu içerik parçası (Nemotron VL görüntü destekler).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "snake_case")]
pub enum ContentPart {
    Text { text: String },
    Image { mime: String, data_b64: String },
}

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ChatMessage {
    pub role: Role,
    /// Düz metin ya da çok modlu parçalar.
    #[serde(default)]
    pub content: Option<String>,
    #[serde(default)]
    pub parts: Vec<ContentPart>,
}

impl ChatMessage {
    pub fn system(text: impl Into<String>) -> Self {
        Self {
            role: Role::System,
            content: Some(text.into()),
            parts: Vec::new(),
        }
    }

    pub fn user(text: impl Into<String>) -> Self {
        Self {
            role: Role::User,
            content: Some(text.into()),
            parts: Vec::new(),
        }
    }

    pub fn assistant(text: impl Into<String>) -> Self {
        Self {
            role: Role::Assistant,
            content: Some(text.into()),
            parts: Vec::new(),
        }
    }

    /// Metin + görüntü içeren kullanıcı mesajı (görsel dil modelleri için).
    pub fn user_with_image(text: impl Into<String>, mime: &str, data_b64: String) -> Self {
        Self {
            role: Role::User,
            content: None,
            parts: vec![
                ContentPart::Image {
                    mime: mime.to_string(),
                    data_b64,
                },
                ContentPart::Text { text: text.into() },
            ],
        }
    }

    /// İçeriği tek metne indirger.
    pub fn text(&self) -> String {
        if let Some(t) = &self.content {
            return t.clone();
        }
        self.parts
            .iter()
            .map(|p| match p {
                ContentPart::Text { text } => text.clone(),
                ContentPart::Image { .. } => "[görsel]".to_string(),
            })
            .collect::<Vec<_>>()
            .join("\n")
    }
}

/// Sağlayıcı isteği.
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ChatRequest {
    pub model: String,
    pub messages: Vec<ChatMessage>,
    #[serde(default = "default_temperature")]
    pub temperature: f32,
    #[serde(default)]
    pub max_tokens: Option<u32>,
    #[serde(default)]
    pub json_mode: bool,
    /// Nucleus örnekleme (None → sağlayıcı varsayılanı).
    #[serde(default)]
    pub top_p: Option<f32>,
    /// Modelin "düşünme" (reasoning) modu. None → sağlayıcı varsayılanı.
    #[serde(default)]
    pub enable_thinking: Option<bool>,
}

fn default_temperature() -> f32 {
    0.2
}

impl ChatRequest {
    pub fn new(model: impl Into<String>, messages: Vec<ChatMessage>) -> Self {
        Self {
            model: model.into(),
            messages,
            temperature: default_temperature(),
            max_tokens: None,
            json_mode: false,
            top_p: None,
            enable_thinking: None,
        }
    }

    pub fn with_temperature(mut self, t: f32) -> Self {
        self.temperature = t;
        self
    }

    pub fn with_top_p(mut self, p: f32) -> Self {
        self.top_p = Some(p);
        self
    }

    pub fn with_thinking(mut self, on: bool) -> Self {
        self.enable_thinking = Some(on);
        self
    }

    pub fn with_json_mode(mut self, on: bool) -> Self {
        self.json_mode = on;
        self
    }

    pub fn with_max_tokens(mut self, max: u32) -> Self {
        self.max_tokens = Some(max);
        self
    }
}

/// Tamamlanmış sohbet yanıtı.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct ChatResponse {
    pub content: String,
    pub usage: TokenUsage,
    pub model: String,
    pub finish_reason: Option<String>,
}

/// Streaming parçaları.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(tag = "kind", rename_all = "snake_case")]
pub enum ProviderChunk {
    /// Metin parçası.
    Delta {
        text: String,
    },
    /// Son kullanımda bir kez gelir.
    Usage {
        usage: TokenUsage,
    },
    Done {
        finish_reason: Option<String>,
    },
}

/// Sağlayıcı akışı.
pub type ProviderStream = BoxStream<'static, Result<ProviderChunk>>;

/// Tüm LLM sağlayıcıları için soyut trait.
#[async_trait]
pub trait Provider: Send + Sync {
    /// Sağlayıcı adı (örn. "nim").
    fn name(&self) -> &str;

    /// Varsayılan model kimliği.
    fn default_model(&self) -> &str;

    /// Streaming tamamlama.
    async fn chat_stream(&self, request: ChatRequest) -> Result<ProviderStream>;

    /// Akışı toplayarak tek yanıt döndürür (varsayılan uygulama).
    async fn chat(&self, request: ChatRequest) -> Result<ChatResponse> {
        let mut stream = self.chat_stream(request.clone()).await?;
        let mut content = String::new();
        let mut usage = TokenUsage::default();
        let mut finish_reason = None;
        while let Some(chunk) = futures::StreamExt::next(&mut stream).await {
            match chunk? {
                ProviderChunk::Delta { text } => content.push_str(&text),
                ProviderChunk::Usage { usage: u } => usage = usage.saturating_add(&u),
                ProviderChunk::Done { finish_reason: fr } => finish_reason = fr,
            }
        }
        Ok(ChatResponse {
            content,
            usage,
            model: request.model,
            finish_reason,
        })
    }

    /// Sağlayıcıdaki model listesi.
    async fn list_models(&self) -> Result<Vec<ModelInfo>>;

    /// API anahtarını çalışma anında değiştirir (Ayarlar → API anahtarı).
    /// Varsayılan: hiçbir şey yapmaz.
    fn set_api_key(&self, _key: &str) {}

    /// Anahtar ayarlı mı? Varsayılan: `true`.
    fn has_api_key(&self) -> bool {
        true
    }

    /// Verilen kullanım için maliyet tahmini (USD). Varsayılan: 0.0.
    fn estimate_cost_usd(&self, _model: &str, _usage: &TokenUsage) -> f64 {
        0.0
    }
}
