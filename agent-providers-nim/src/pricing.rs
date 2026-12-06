//! Model başına maliyet tablosu (USD / 1M token).
//!
//! Not: NVIDIA NIM fiyatları zamanla değişebilir ve ücretsiz katman (build.nvidia.com
//! anahtarları) için $0 olabilir. Değerler tahminidir; bütçe takibi doğru
//! çalışır, mutlak fatura garantisi verilmez.

use agent_core::types::TokenUsage;

/// (girdi USD/1M, çıktı USD/1M)
fn table() -> &'static [(&'static str, f64, f64)] {
    &[
        ("nvidia/nemotron-3.5-super-vl-120b-a12b", 0.20, 0.80),
        ("nvidia/nemotron-3-ultra-550b-a55b", 0.60, 1.80),
        ("meta/llama-3.3-70b-instruct", 0.23, 0.40),
        ("meta/llama-3.1-8b-instruct", 0.04, 0.08),
        ("google/gemma-2-9b-it", 0.08, 0.16),
        ("mistralai/mistral-large-2-instruct", 2.00, 6.00),
        ("qwen/qwen2.5-coder-32b-instruct", 0.30, 0.60),
    ]
}

/// Model kimliği için (girdi, çıktı) fiyat çifti. Bilinmiyorsa `(0.0, 0.0)`.
pub fn price_for(model: &str) -> (f64, f64) {
    let lower = model.to_lowercase();
    table()
        .iter()
        .find(|(id, _, _)| lower.contains(id))
        .map(|(_, i, o)| (*i, *o))
        .unwrap_or((0.0, 0.0))
}

/// Kullanım karşılığı maliyet (USD).
pub fn cost_usd(model: &str, usage: &TokenUsage) -> f64 {
    let (in_price, out_price) = price_for(model);
    let input = (usage.prompt_tokens as f64 / 1_000_000.0) * in_price;
    let output = (usage.completion_tokens as f64 / 1_000_000.0) * out_price;
    input + output
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn known_model_priced() {
        let usage = TokenUsage {
            prompt_tokens: 1_000_000,
            completion_tokens: 1_000_000,
            total_tokens: 2_000_000,
        };
        let c = cost_usd("nvidia/nemotron-3.5-super-vl-120b-a12b", &usage);
        assert!((c - 1.0).abs() < 1e-9, "beklenen 1.0 USD, bulunan {c}");
    }

    #[test]
    fn unknown_model_zero() {
        let usage = TokenUsage {
            prompt_tokens: 1000,
            completion_tokens: 1000,
            total_tokens: 2000,
        };
        assert_eq!(cost_usd("bilinmeyen/model", &usage), 0.0);
    }
}
