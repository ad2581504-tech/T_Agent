//! Hız ölçümü: aynı görev setinin tekrarlı koşularından görev başına medyan
//! süre, başarı ve aşama dökümü; iki ölçümün karşılaştırması.

use std::collections::BTreeMap;
use std::fmt::Write;

use serde::{Deserialize, Serialize};

use crate::TaskResult;

/// Bir görevin tekrarlı koşularının özeti.
#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq)]
pub struct TaskPerf {
    pub task_id: String,
    pub runs: usize,
    pub success: usize,
    pub median_s: f64,
    pub min_s: f64,
    pub max_s: f64,
    /// Aşama başına medyan toplam süre (ms).
    pub stages_median_ms: BTreeMap<String, f64>,
}

/// Bir ölçümün (tüm görevler) özeti.
#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq)]
pub struct PerfSummary {
    pub label: String,
    pub tasks: Vec<TaskPerf>,
    /// Görev medyanlarının toplamı (sn): turlar arası ana karşılaştırma ölçütü.
    pub total_median_s: f64,
    pub success: usize,
    pub runs: usize,
    /// Tüm görevlerde aşama başına medyan sürelerin toplamı (ms).
    pub stages_total_ms: BTreeMap<String, f64>,
}

fn median(mut v: Vec<f64>) -> f64 {
    if v.is_empty() {
        return 0.0;
    }
    v.sort_by(|a, b| a.total_cmp(b));
    let n = v.len();
    if n % 2 == 1 {
        v[n / 2]
    } else {
        (v[n / 2 - 1] + v[n / 2]) / 2.0
    }
}

pub fn summarize(label: &str, results: &[TaskResult]) -> PerfSummary {
    let mut by_task: BTreeMap<&str, Vec<&TaskResult>> = BTreeMap::new();
    for r in results {
        by_task.entry(r.task_id.as_str()).or_default().push(r);
    }
    let mut out = PerfSummary {
        label: label.to_string(),
        ..Default::default()
    };
    for (id, rs) in by_task {
        let d: Vec<f64> = rs.iter().map(|r| r.duration_s).collect();
        let mut stage_names: Vec<&String> = rs.iter().flat_map(|r| r.stages.keys()).collect();
        stage_names.sort();
        stage_names.dedup();
        let stages_median_ms: BTreeMap<String, f64> = stage_names
            .into_iter()
            .map(|s| {
                let v = rs
                    .iter()
                    .map(|r| r.stages.get(s).map(|t| t.total_ms).unwrap_or(0.0))
                    .collect();
                (s.clone(), median(v))
            })
            .collect();
        for (k, v) in &stages_median_ms {
            *out.stages_total_ms.entry(k.clone()).or_default() += v;
        }
        let t = TaskPerf {
            task_id: id.to_string(),
            runs: rs.len(),
            success: rs.iter().filter(|r| r.success).count(),
            median_s: median(d.clone()),
            min_s: d.iter().cloned().fold(f64::INFINITY, f64::min),
            max_s: d.iter().cloned().fold(0.0, f64::max),
            stages_median_ms,
        };
        out.total_median_s += t.median_s;
        out.success += t.success;
        out.runs += t.runs;
        out.tasks.push(t);
    }
    out
}

/// Karşılaştırma kararı.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize)]
pub enum Verdict {
    /// Toplam medyan süre en az %5 düştü ve başarı düşmedi.
    Better,
    /// Fark ±%5 içinde: gürültü sayılır, yeniden koşulmalı.
    Noise,
    /// Başarı düştü ya da süre %5'ten fazla arttı.
    Worse,
}

/// Gürültü eşiği: bu orandan küçük farklar gelişme sayılmaz.
pub const NOISE_RATIO: f64 = 0.05;

pub fn verdict(before: &PerfSummary, after: &PerfSummary) -> Verdict {
    let rate = |s: &PerfSummary| s.success as f64 / s.runs.max(1) as f64;
    if rate(after) < rate(before) {
        return Verdict::Worse;
    }
    if after.total_median_s < before.total_median_s * (1.0 - NOISE_RATIO) {
        Verdict::Better
    } else if after.total_median_s > before.total_median_s * (1.0 + NOISE_RATIO) {
        Verdict::Worse
    } else {
        Verdict::Noise
    }
}

/// Önce/sonra tablosu (PR açıklaması ve kullanıcı raporu için).
pub fn compare_markdown(before: &PerfSummary, after: &PerfSummary) -> String {
    let mut out = String::new();
    let _ = writeln!(
        out,
        "| Görev | Önce (medyan sn) | Sonra (medyan sn) | Başarı önce | Başarı sonra |\n|---|---|---|---|---|"
    );
    for a in &after.tasks {
        let b = before.tasks.iter().find(|b| b.task_id == a.task_id);
        let _ = writeln!(
            out,
            "| {} | {} | {:.1} ({:.1}-{:.1}) | {} | {}/{} |",
            a.task_id,
            b.map(|b| format!("{:.1} ({:.1}-{:.1})", b.median_s, b.min_s, b.max_s))
                .unwrap_or_else(|| "-".into()),
            a.median_s,
            a.min_s,
            a.max_s,
            b.map(|b| format!("{}/{}", b.success, b.runs))
                .unwrap_or_else(|| "-".into()),
            a.success,
            a.runs
        );
    }
    let _ = writeln!(
        out,
        "| **Toplam** | {:.1} | {:.1} | {}/{} | {}/{} |",
        before.total_median_s,
        after.total_median_s,
        before.success,
        before.runs,
        after.success,
        after.runs
    );
    let _ = writeln!(out, "\n| Aşama | Önce (ms) | Sonra (ms) |\n|---|---|---|");
    let mut names: Vec<&String> = before
        .stages_total_ms
        .keys()
        .chain(after.stages_total_ms.keys())
        .collect();
    names.sort();
    names.dedup();
    for n in names {
        let g = |s: &PerfSummary| {
            s.stages_total_ms
                .get(n)
                .map(|v| format!("{v:.0}"))
                .unwrap_or_else(|| "-".into())
        };
        let _ = writeln!(out, "| {n} | {} | {} |", g(before), g(after));
    }
    let _ = writeln!(out, "\nKarar: {:?}", verdict(before, after));
    out
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::{AgentOutcome, Expect};
    use agent_core::runtime::StageTiming;

    fn r(id: &str, d: f64, ok: bool, model_ms: f64) -> TaskResult {
        let mut stages = BTreeMap::new();
        stages.insert(
            "model".to_string(),
            StageTiming {
                total_ms: model_ms,
                count: 1,
            },
        );
        TaskResult {
            task_id: id.into(),
            category: "c".into(),
            expect: Expect::Complete,
            model: "m".into(),
            run: 1,
            success: ok,
            agent_outcome: AgentOutcome::Completed,
            false_success: false,
            self_verified: false,
            turns: 1,
            actions: 1,
            duration_s: d,
            tokens: 0,
            cost_usd: 0.0,
            summary: String::new(),
            checks: vec![],
            started_at: String::new(),
            pre_passed: false,
            stages,
            consents: vec![],
        }
    }

    #[test]
    fn medians_and_verdict() {
        let before = summarize(
            "önce",
            &[
                r("a", 40.0, true, 30000.0),
                r("a", 10.0, true, 5000.0),
                r("a", 20.0, true, 10000.0),
                r("b", 5.0, true, 0.0),
            ],
        );
        assert_eq!(before.tasks[0].median_s, 20.0);
        assert_eq!(before.tasks[0].stages_median_ms["model"], 10000.0);
        assert_eq!(before.total_median_s, 25.0);
        assert_eq!((before.success, before.runs), (4, 4));

        let faster = summarize("sonra", &[r("a", 10.0, true, 0.0), r("b", 5.0, true, 0.0)]);
        assert_eq!(verdict(&before, &faster), Verdict::Better);
        let noise = summarize("sonra", &[r("a", 19.5, true, 0.0), r("b", 5.0, true, 0.0)]);
        assert_eq!(verdict(&before, &noise), Verdict::Noise);
        let broke = summarize("sonra", &[r("a", 1.0, false, 0.0), r("b", 5.0, true, 0.0)]);
        assert_eq!(verdict(&before, &broke), Verdict::Worse);
        assert!(compare_markdown(&before, &faster).contains("| a | 20.0 (10.0-40.0) | 10.0"));
    }
}
