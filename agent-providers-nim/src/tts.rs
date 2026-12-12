//! Doğal sesli okuma: Google Gemini TTS ve ElevenLabs.
//!
//! Okunacak kısa Türkçe cümle servise gönderilir, ses (base64) arayüze döner; arayüz çalar. Anahtar yoksa,
//! internet yoksa ya da servis hata verirse arayüz Windows'un kendi sesine geçer.

use serde::Serialize;
use serde_json::json;
use std::time::Duration;

/// Arayüze dönen ses: `audio/mpeg` (ElevenLabs) ya da `audio/L16;rate=24000` (Gemini, ham 16 bit PCM).
#[derive(Debug, Clone, Serialize)]
pub struct SpeechAudio {
    pub mime: String,
    pub data_base64: String,
}

fn client() -> Result<reqwest::Client, String> {
    reqwest::Client::builder()
        .connect_timeout(Duration::from_secs(6))
        .timeout(Duration::from_secs(20))
        .build()
        .map_err(|e| format!("istemci kurulamadı: {e}"))
}

/// Gemini TTS: `generateContent` + `responseModalities: ["AUDIO"]`.
pub async fn gemini_tts(
    key: &str,
    model: &str,
    voice: &str,
    text: &str,
) -> Result<SpeechAudio, String> {
    let url =
        format!("https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent");
    let body = json!({
        "contents": [{ "parts": [{ "text": text }] }],
        "generationConfig": {
            "responseModalities": ["AUDIO"],
            "speechConfig": { "voiceConfig": { "prebuiltVoiceConfig": { "voiceName": voice } } }
        }
    });
    let resp = client()?
        .post(url)
        .header("x-goog-api-key", key)
        .json(&body)
        .send()
        .await
        .map_err(|e| format!("Gemini sesine bağlanılamadı: {e}"))?;
    let status = resp.status();
    if !status.is_success() {
        return Err(format!("Gemini sesi HTTP {}", status.as_u16()));
    }
    let v: serde_json::Value = resp
        .json()
        .await
        .map_err(|e| format!("Gemini yanıtı okunamadı: {e}"))?;
    parse_gemini(&v).ok_or_else(|| "Gemini yanıtında ses yok".to_string())
}

fn parse_gemini(v: &serde_json::Value) -> Option<SpeechAudio> {
    let inline = v.pointer("/candidates/0/content/parts/0/inlineData")?;
    let data = inline.get("data")?.as_str()?.to_string();
    let mime = inline
        .get("mimeType")
        .and_then(|m| m.as_str())
        .unwrap_or("audio/L16;rate=24000")
        .to_string();
    Some(SpeechAudio {
        mime,
        data_base64: data,
    })
}

/// ElevenLabs: çok dilli hızlı model (`eleven_flash_v2_5`), Türkçe, MP3.
pub async fn elevenlabs_tts(key: &str, voice_id: &str, text: &str) -> Result<SpeechAudio, String> {
    let url = format!(
        "https://api.elevenlabs.io/v1/text-to-speech/{voice_id}?output_format=mp3_44100_128"
    );
    let body = json!({ "text": text, "model_id": "eleven_flash_v2_5", "language_code": "tr" });
    let resp = client()?
        .post(url)
        .header("xi-api-key", key)
        .header("Accept", "audio/mpeg")
        .json(&body)
        .send()
        .await
        .map_err(|e| format!("ElevenLabs'e bağlanılamadı: {e}"))?;
    let status = resp.status();
    if !status.is_success() {
        return Err(format!("ElevenLabs HTTP {}", status.as_u16()));
    }
    let bytes = resp
        .bytes()
        .await
        .map_err(|e| format!("ElevenLabs sesi okunamadı: {e}"))?;
    Ok(SpeechAudio {
        mime: "audio/mpeg".into(),
        data_base64: base64_encode(&bytes),
    })
}

/// Küçük, bağımlılıksız base64 (standart alfabe, dolgulu).
fn base64_encode(data: &[u8]) -> String {
    const T: &[u8; 64] = b"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    let mut out = String::with_capacity(data.len().div_ceil(3) * 4);
    for chunk in data.chunks(3) {
        let b = [
            chunk[0],
            *chunk.get(1).unwrap_or(&0),
            *chunk.get(2).unwrap_or(&0),
        ];
        let n = (u32::from(b[0]) << 16) | (u32::from(b[1]) << 8) | u32::from(b[2]);
        out.push(T[(n >> 18) as usize & 63] as char);
        out.push(T[(n >> 12) as usize & 63] as char);
        out.push(if chunk.len() > 1 {
            T[(n >> 6) as usize & 63] as char
        } else {
            '='
        });
        out.push(if chunk.len() > 2 {
            T[n as usize & 63] as char
        } else {
            '='
        });
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn base64_matches_rfc4648_vectors() {
        assert_eq!(base64_encode(b""), "");
        assert_eq!(base64_encode(b"f"), "Zg==");
        assert_eq!(base64_encode(b"fo"), "Zm8=");
        assert_eq!(base64_encode(b"foo"), "Zm9v");
        assert_eq!(base64_encode(b"foobar"), "Zm9vYmFy");
    }

    #[test]
    fn gemini_inline_audio_is_read() {
        let v = json!({"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"audio/L16;codec=pcm;rate=24000","data":"AAAA"}}]}}]});
        let a = parse_gemini(&v).unwrap();
        assert_eq!(a.data_base64, "AAAA");
        assert!(a.mime.contains("rate=24000"));
        assert!(parse_gemini(&json!({"candidates":[]})).is_none());
    }
}
