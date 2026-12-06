//! Maliyet bütçesi — günlük/aylık limit, token ve USD takibi.
//!
//! NIM sağlayıcısı kullanım (token) raporlarını `record` ile iletir;
//! limit aşımında `check()` → `AgentError::BudgetExceeded` döner ve
//! runtime yeni API çağrısını durdurur.

use std::path::{Path, PathBuf};
use std::sync::Mutex;

use serde::{Deserialize, Serialize};

use crate::error::{AgentError, Result};
use crate::types::TokenUsage;

/// Kullanıcı yapılandırması.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BudgetConfig {
    /// Günlük limit (USD). 0 = limitsiz.
    pub daily_limit_usd: f64,
    /// Aylık limit (USD). 0 = limitsiz.
    pub monthly_limit_usd: f64,
    /// Günlük token limiti. 0 = limitsiz.
    pub daily_token_limit: u64,
}

impl Default for BudgetConfig {
    fn default() -> Self {
        Self {
            daily_limit_usd: 2.0,
            monthly_limit_usd: 40.0,
            daily_token_limit: 2_000_000,
        }
    }
}

/// Dönem sayaçları (gün/ay değişince sıfırlanır).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize, Default)]
struct BudgetState {
    day: String,
    month: String,
    daily_cost_usd: f64,
    monthly_cost_usd: f64,
    daily_tokens: u64,
    monthly_tokens: u64,
}

/// UI'a dönen anlık durum.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct BudgetStatus {
    pub daily_limit_usd: f64,
    pub monthly_limit_usd: f64,
    pub daily_token_limit: u64,
    pub daily_spent_usd: f64,
    pub monthly_spent_usd: f64,
    pub daily_tokens: u64,
    pub monthly_tokens: u64,
    /// Kalan USD (limitsizse None).
    pub daily_remaining_usd: Option<f64>,
    pub monthly_remaining_usd: Option<f64>,
}

pub struct Budget {
    config: Mutex<BudgetConfig>,
    state: Mutex<BudgetState>,
    path: Option<PathBuf>,
}

fn today_key() -> String {
    chrono::Utc::now().format("%Y-%m-%d").to_string()
}

fn month_key() -> String {
    chrono::Utc::now().format("%Y-%m").to_string()
}

impl Budget {
    /// `dir/budget.json` ile kalıcı; `None` ile bellek içi.
    pub fn new(dir: Option<&Path>) -> Self {
        let path = dir.map(|d| d.join("budget.json"));
        let mut config = BudgetConfig::default();
        let mut state = BudgetState::default();

        if let Some(p) = &path {
            if let Ok(content) = std::fs::read_to_string(p) {
                #[derive(Deserialize)]
                struct File {
                    config: BudgetConfig,
                    state: BudgetState,
                }
                if let Ok(file) = serde_json::from_str::<File>(&content) {
                    config = file.config;
                    state = file.state;
                }
            }
        }

        let s = Self {
            config: Mutex::new(config),
            state: Mutex::new(state),
            path,
        };
        s.roll_periods();
        s
    }

    pub fn in_memory() -> Self {
        Self::new(None)
    }

    fn roll_periods(&self) {
        if let Ok(mut st) = self.state.lock() {
            let today = today_key();
            let month = month_key();
            if st.day != today {
                st.day = today;
                st.daily_cost_usd = 0.0;
                st.daily_tokens = 0;
            }
            if st.month != month {
                st.month = month;
                st.monthly_cost_usd = 0.0;
                st.monthly_tokens = 0;
            }
        }
    }

    fn persist(&self) {
        let Some(path) = &self.path else { return };
        let Ok(config) = self.config.lock() else {
            return;
        };
        let Ok(state) = self.state.lock() else {
            return;
        };
        #[derive(Serialize)]
        struct File<'a> {
            config: &'a BudgetConfig,
            state: &'a BudgetState,
        }
        let json = serde_json::to_string_pretty(&File {
            config: &config,
            state: &state,
        });
        if let Ok(json) = json {
            let _ = std::fs::write(path, json);
        }
    }

    /// Yeni API çağrısından önce çağrılır.
    pub fn check(&self) -> Result<()> {
        self.roll_periods();
        let config = self
            .config
            .lock()
            .map_err(|_| AgentError::Other("bütçe kilidi bozuk".into()))?;
        let state = self
            .state
            .lock()
            .map_err(|_| AgentError::Other("bütçe kilidi bozuk".into()))?;

        if config.daily_limit_usd > 0.0 && state.daily_cost_usd >= config.daily_limit_usd {
            return Err(AgentError::BudgetExceeded {
                limit_usd: config.daily_limit_usd,
                spent_usd: state.daily_cost_usd,
            });
        }
        if config.monthly_limit_usd > 0.0 && state.monthly_cost_usd >= config.monthly_limit_usd {
            return Err(AgentError::BudgetExceeded {
                limit_usd: config.monthly_limit_usd,
                spent_usd: state.monthly_cost_usd,
            });
        }
        if config.daily_token_limit > 0 && state.daily_tokens >= config.daily_token_limit {
            return Err(AgentError::BudgetExceeded {
                limit_usd: 0.0,
                spent_usd: 0.0,
            });
        }
        Ok(())
    }

    /// Kullanımı kaydet (limitleri zaten aştıysa kaydetmeye devam edilir —
    /// gerçek harcama gizlenmez).
    pub fn record(&self, usage: &TokenUsage, cost_usd: f64) -> Result<BudgetStatus> {
        self.roll_periods();
        {
            let mut state = self
                .state
                .lock()
                .map_err(|_| AgentError::Other("bütçe kilidi bozuk".into()))?;
            state.daily_cost_usd += cost_usd;
            state.monthly_cost_usd += cost_usd;
            state.daily_tokens = state.daily_tokens.saturating_add(usage.total_tokens);
            state.monthly_tokens = state.monthly_tokens.saturating_add(usage.total_tokens);
        }
        let status = self.status();
        self.persist();
        Ok(status)
    }

    /// Anlık durum.
    pub fn status(&self) -> BudgetStatus {
        self.roll_periods();
        let config = self.config.lock().map(|c| c.clone()).unwrap_or_default();
        let state = self.state.lock().map(|s| s.clone()).unwrap_or_default();
        BudgetStatus {
            daily_limit_usd: config.daily_limit_usd,
            monthly_limit_usd: config.monthly_limit_usd,
            daily_token_limit: config.daily_token_limit,
            daily_spent_usd: state.daily_cost_usd,
            monthly_spent_usd: state.monthly_cost_usd,
            daily_tokens: state.daily_tokens,
            monthly_tokens: state.monthly_tokens,
            daily_remaining_usd: if config.daily_limit_usd > 0.0 {
                Some((config.daily_limit_usd - state.daily_cost_usd).max(0.0))
            } else {
                None
            },
            monthly_remaining_usd: if config.monthly_limit_usd > 0.0 {
                Some((config.monthly_limit_usd - state.monthly_cost_usd).max(0.0))
            } else {
                None
            },
        }
    }

    /// Limitleri güncelle.
    pub fn set_config(&self, config: BudgetConfig) -> Result<BudgetStatus> {
        {
            let mut c = self
                .config
                .lock()
                .map_err(|_| AgentError::Other("bütçe kilidi bozuk".into()))?;
            *c = config;
        }
        let status = self.status();
        self.persist();
        Ok(status)
    }

    pub fn config(&self) -> BudgetConfig {
        self.config.lock().map(|c| c.clone()).unwrap_or_default()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn records_and_checks() {
        let b = Budget::in_memory();
        b.check().unwrap();
        let usage = TokenUsage {
            prompt_tokens: 1000,
            completion_tokens: 500,
            total_tokens: 1500,
        };
        let status = b.record(&usage, 0.01).unwrap();
        assert!((status.daily_spent_usd - 0.01).abs() < 1e-9);
        assert_eq!(status.daily_tokens, 1500);
        b.check().unwrap();
    }

    #[test]
    fn exceeded_limit_blocks() {
        let b = Budget::in_memory();
        b.set_config(BudgetConfig {
            daily_limit_usd: 0.05,
            monthly_limit_usd: 0.0,
            daily_token_limit: 0,
        })
        .unwrap();
        let usage = TokenUsage {
            prompt_tokens: 1,
            completion_tokens: 1,
            total_tokens: 2,
        };
        b.record(&usage, 0.06).unwrap();
        assert!(matches!(b.check(), Err(AgentError::BudgetExceeded { .. })));
    }

    #[test]
    fn zero_means_unlimited() {
        let b = Budget::in_memory();
        b.set_config(BudgetConfig {
            daily_limit_usd: 0.0,
            monthly_limit_usd: 0.0,
            daily_token_limit: 0,
        })
        .unwrap();
        let usage = TokenUsage::default();
        b.record(&usage, 10_000.0).unwrap();
        b.check().unwrap();
    }
}
