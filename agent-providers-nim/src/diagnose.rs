//! Bağlantı testi: "neden bağlanamıyorum?" sorusunu adım adım yanıtlar.
//!
//! Sırasıyla adres çözme (DNS), sunucuya TCP bağlantısı, anahtarla HTTPS
//! isteği (`models`) ve küçük bir metin isteği (`chat/completions`) denenir.
//! Her adımın süresi ve, başarısızsa, sade Türkçe bir açıklaması döner.
//! Ekran görüntüsü veya kişisel veri gönderilmez: sohbet adımında yalnızca
//! "1+1 kaç?" sorulur.

use std::time::{Duration, Instant};

use serde::Serialize;

use crate::client::{error_chain, NimProvider};

/// Testin bir adımı.
#[derive(Debug, Clone, Serialize, PartialEq)]
pub struct DiagStep {
    /// Kısa ad ("Adres (DNS)", "Bağlantı", "Anahtar", "Model yanıtı").
    pub name: String,
    pub ok: bool,
    pub ms: u64,
    /// Kullanıcıya gösterilecek açıklama.
    pub summary: String,
    /// Teknik ayrıntı (hata zinciri, HTTP kodu).
    pub detail: String,
}

/// Testin tamamı.
#[derive(Debug, Clone, Serialize, PartialEq)]
pub struct Diagnosis {
    pub base_url: String,
    pub model: String,
    pub steps: Vec<DiagStep>,
    /// Tüm adımlar geçti mi?
    pub ok: bool,
    /// Tek cümlelik sonuç.
    pub verdict: String,
}

fn step(name: &str, ok: bool, started: Instant, summary: &str, detail: String) -> DiagStep {
    DiagStep {
        name: name.into(),
        ok,
        ms: started.elapsed().as_millis() as u64,
        summary: summary.into(),
        detail,
    }
}

/// reqwest hatasını sade açıklamaya çevirir.
fn explain_request_error(e: &reqwest::Error) -> &'static str {
    let chain = error_chain(e).to_lowercase();
    if e.is_timeout() || chain.contains("timed out") {
        "Sunucu zamanında yanıt vermedi (zaman aşımı)."
    } else if chain.contains("certificate") || chain.contains("tls") || chain.contains("handshake")
    {
        "Güvenli bağlantı (TLS) kurulamadı. Bir antivirüs veya kurum ağı HTTPS trafiğini denetliyor olabilir."
    } else if chain.contains("dns") || chain.contains("resolve") {
        "Adres çözülemedi (DNS)."
    } else if chain.contains("refused") || chain.contains("reset") || chain.contains("aborted") {
        "Bağlantı karşı taraf veya araya giren bir program (güvenlik duvarı, antivirüs) tarafından kesildi."
    } else if e.is_connect() {
        "Sunucuya bağlanılamadı."
    } else {
        "İstek gönderilemedi."
    }
}

impl NimProvider {
    /// Bağlantıyı adım adım test eder; ilk başarısız adımda durur.
    pub async fn diagnose(&self, model: &str) -> Diagnosis {
        let base_url = self.base_url();
        let mut steps: Vec<DiagStep> = Vec::new();
        let finish = |steps: Vec<DiagStep>, verdict: &str| Diagnosis {
            base_url: base_url.clone(),
            model: model.to_string(),
            ok: steps.iter().all(|s| s.ok),
            steps,
            verdict: verdict.to_string(),
        };

        // 1) Adres çözme.
        let t = Instant::now();
        let parsed = reqwest::Url::parse(&base_url).ok();
        let Some((host, port)) = parsed
            .as_ref()
            .and_then(|u| Some((u.host_str()?.to_string(), u.port_or_known_default()?)))
        else {
            steps.push(step(
                "Adres",
                false,
                t,
                "Servis adresi geçersiz.",
                base_url.clone(),
            ));
            return finish(steps, "Servis adresi geçersiz; Ayarlar'dan kontrol edin.");
        };
        let addrs: Vec<std::net::SocketAddr> = match tokio::time::timeout(
            Duration::from_secs(10),
            tokio::net::lookup_host((host.as_str(), port)),
        )
        .await
        {
            Ok(Ok(a)) => a.collect(),
            Ok(Err(e)) => {
                steps.push(step(
                    "Adres (DNS)",
                    false,
                    t,
                    "Adres çözülemedi.",
                    e.to_string(),
                ));
                return finish(
                    steps,
                    "Bilgisayar servis adresini bulamıyor (DNS). İnternet bağlantısını veya DNS ayarlarını kontrol edin.",
                );
            }
            Err(_) => {
                steps.push(step(
                    "Adres (DNS)",
                    false,
                    t,
                    "Adres çözme 10 sn içinde bitmedi.",
                    String::new(),
                ));
                return finish(
                    steps,
                    "DNS yanıt vermiyor; internet bağlantısını kontrol edin.",
                );
            }
        };
        let v4 = addrs.iter().filter(|a| a.is_ipv4()).count();
        let v6 = addrs.len() - v4;
        steps.push(step(
            "Adres (DNS)",
            !addrs.is_empty(),
            t,
            "Adres bulundu.",
            format!("{host}: {v4} IPv4, {v6} IPv6 adresi"),
        ));

        // 2) TCP bağlantısı (önce IPv4, olmazsa IPv6).
        let t = Instant::now();
        let mut connected = None;
        let mut last_err = String::new();
        let mut ordered = addrs.clone();
        ordered.sort_by_key(|a| a.is_ipv6());
        for addr in ordered.iter().take(4) {
            match tokio::time::timeout(Duration::from_secs(8), tokio::net::TcpStream::connect(addr))
                .await
            {
                Ok(Ok(_)) => {
                    connected = Some(*addr);
                    break;
                }
                Ok(Err(e)) => last_err = format!("{addr}: {e}"),
                Err(_) => last_err = format!("{addr}: 8 sn içinde bağlanılamadı"),
            }
        }
        match connected {
            Some(addr) => steps.push(step(
                "Bağlantı",
                true,
                t,
                "Sunucuya bağlanıldı.",
                format!("{addr}"),
            )),
            None => {
                steps.push(step(
                    "Bağlantı",
                    false,
                    t,
                    "Sunucuya bağlanılamadı.",
                    last_err,
                ));
                return finish(
                    steps,
                    "Bilgisayar sunucuya bağlanamıyor. Güvenlik duvarı, antivirüs veya ağ (okul/iş ağı) bu uygulamayı engelliyor olabilir.",
                );
            }
        }

        // 3) Anahtarla HTTPS isteği (models; hızlı ve ücretsiz).
        let t = Instant::now();
        let auth = match self.auth() {
            Ok(a) => a,
            Err(e) => {
                steps.push(step(
                    "Anahtar",
                    false,
                    t,
                    "Anahtar girilmemiş.",
                    e.to_string(),
                ));
                return finish(steps, "Anahtar girilmemiş; Ayarlar'dan girin.");
            }
        };
        let mut req = self
            .http
            .get(self.url("models"))
            .timeout(Duration::from_secs(20));
        if let Some(k) = &auth {
            req = req.bearer_auth(k);
        }
        match req.send().await {
            Ok(resp) if resp.status().is_success() => steps.push(step(
                "Güvenli bağlantı ve anahtar",
                true,
                t,
                "Anahtar geçerli.",
                format!("HTTP {}", resp.status().as_u16()),
            )),
            Ok(resp) => {
                let status = resp.status();
                let body: String = resp
                    .text()
                    .await
                    .unwrap_or_default()
                    .chars()
                    .take(200)
                    .collect();
                let (summary, verdict) = match status.as_u16() {
                    401 | 403 => (
                        "Anahtar geçersiz veya yetkisiz.",
                        "Anahtar kabul edilmedi; yeni bir anahtar alıp Ayarlar'a girin.",
                    ),
                    429 => (
                        "İstek sınırı dolmuş.",
                        "Servisin istek sınırı dolmuş; biraz sonra tekrar deneyin.",
                    ),
                    _ => (
                        "Servis hata döndürdü.",
                        "Servis şu an hata veriyor; biraz sonra tekrar deneyin.",
                    ),
                };
                steps.push(step(
                    "Güvenli bağlantı ve anahtar",
                    false,
                    t,
                    summary,
                    format!("HTTP {status}: {body}"),
                ));
                return finish(steps, verdict);
            }
            Err(e) => {
                let summary = explain_request_error(&e);
                steps.push(step(
                    "Güvenli bağlantı ve anahtar",
                    false,
                    t,
                    summary,
                    error_chain(&e),
                ));
                return finish(steps, summary);
            }
        }

        // 4) Küçük bir model isteği (akışsız, en fazla 45 sn).
        let t = Instant::now();
        let body = serde_json::json!({
            "model": model,
            "messages": [{"role": "user", "content": "1+1 kaç? Yalnızca sayıyı yaz."}],
            "max_tokens": 16,
            "stream": false,
        });
        let mut req = self
            .http
            .post(self.url("chat/completions"))
            .timeout(Duration::from_secs(45))
            .json(&body);
        if let Some(k) = &auth {
            req = req.bearer_auth(k);
        }
        match req.send().await {
            Ok(resp) if resp.status().is_success() => {
                steps.push(step(
                    "Model yanıtı",
                    true,
                    t,
                    "Model yanıt verdi.",
                    format!("{model}: HTTP {}", resp.status().as_u16()),
                ));
                let secs = steps.last().map(|s| s.ms).unwrap_or(0) as f64 / 1000.0;
                finish(
                    steps,
                    &format!("Her şey çalışıyor. Model {secs:.1} sn'de yanıt verdi."),
                )
            }
            Ok(resp) => {
                let status = resp.status();
                let text: String = resp
                    .text()
                    .await
                    .unwrap_or_default()
                    .chars()
                    .take(300)
                    .collect();
                let verdict = match status.as_u16() {
                    404 => "Bu model bu serviste bulunamadı; Ayarlar'dan başka bir model seçin.",
                    429 => "Modelin istek sınırı dolmuş; biraz sonra tekrar deneyin veya başka model seçin.",
                    500..=599 => "Bağlantı sağlam, ama model şu an yanıt vermiyor (servis tarafı sorun). Yedek model veya yedek servis kullanılabilir.",
                    _ => "Model isteği reddedildi; ayrıntıya bakın.",
                };
                steps.push(step(
                    "Model yanıtı",
                    false,
                    t,
                    "Model hata döndürdü.",
                    format!("{model}: HTTP {status}: {text}"),
                ));
                finish(steps, verdict)
            }
            Err(e) => {
                let timeout = e.is_timeout();
                steps.push(step(
                    "Model yanıtı",
                    false,
                    t,
                    explain_request_error(&e),
                    format!("{model}: {}", error_chain(&e)),
                ));
                finish(
                    steps,
                    if timeout {
                        "Bağlantı ve anahtar sağlam, ama model 45 sn içinde yanıt vermedi (servis tarafı sorun). Yedek model veya yedek servis kullanılabilir."
                    } else {
                        "Bağlantı ve anahtar sağlam, ama model isteği yarıda kesildi. Yedek model veya yedek servis kullanılabilir."
                    },
                )
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[tokio::test]
    async fn invalid_address_is_reported_without_network() {
        let p = NimProvider::openai_compatible("not a url", "").unwrap();
        let d = p.diagnose("m").await;
        assert!(!d.ok);
        assert_eq!(d.steps.len(), 1);
        assert!(d.verdict.contains("geçersiz"));
    }

    #[tokio::test]
    async fn closed_local_port_stops_at_connection_step() {
        // 127.0.0.1:9 (discard) genellikle kapalıdır: DNS geçer, bağlantı düşer.
        let p = NimProvider::openai_compatible("http://127.0.0.1:9/v1", "").unwrap();
        let d = p.diagnose("m").await;
        assert!(!d.ok);
        assert!(d.steps[0].ok, "{:?}", d.steps);
        assert_eq!(d.steps[1].name, "Bağlantı");
        assert!(!d.steps[1].ok);
    }
}
