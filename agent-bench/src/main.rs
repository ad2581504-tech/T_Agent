//! `tr-winbench` — TR-WinBench çalıştırıcısı.
//!
//! ```text
//! tr-winbench validate [--tasks bench/tr-winbench.json]
//! tr-winbench run [--tasks …] [--model M]… [--verifier-model V] [--no-verify]
//!                 [--only id1,id2] [--category notepad] [--repeat N]
//!                 [--out bench-results] [--allow-kill]
//! tr-winbench report --results bench-results/results.jsonl [--tasks …]
//! ```
//!
//! `run` yalnızca Windows'ta çalışır: ajan gerçek masaüstünü kullanır. API
//! anahtarı Windows Kimlik Bilgisi Yöneticisi'nden (uygulamanın kaydettiği)
//! veya `NIM_API_KEY` ortam değişkeninden okunur. Görev sırasında
//! Ctrl+Alt+Shift+K tüm çalıştırmayı durdurur.

use std::path::PathBuf;
use std::process::ExitCode;

use agent_bench::{load_suite, markdown_report, TaskResult, TaskSuite};

const DEFAULT_TASKS: &str = "bench/tr-winbench.json";

#[derive(Debug, Default)]
struct Args {
    cmd: String,
    tasks: Option<PathBuf>,
    models: Vec<String>,
    verifier_model: Option<String>,
    no_verify: bool,
    only: Vec<String>,
    category: Option<String>,
    repeat: u32,
    out: PathBuf,
    results: Option<PathBuf>,
    allow_kill: bool,
    /// Her görevin son ekranını kaydet (yoksa yalnızca başarısızlarınki).
    shots: bool,
    /// Hızlı komutlar (modele sormadan doğrudan çalıştırma) kapalı mı?
    no_fast_path: bool,
    /// Kayıtlı yol açık mı? Uygulamada açık; ölçümlerde ayrıca istenir.
    macros: bool,
    /// GoClick-TR model klasörü (verilirse yerel konumlandırıcı açılır).
    local_grounder: Option<PathBuf>,
    /// Görevi T-Agent yerine dış bir ajana yaptıran komut (karşılaştırma için).
    agent_cmd: Option<String>,
    /// `compare` için iki perf.json.
    before: Option<PathBuf>,
    after: Option<PathBuf>,
}

fn parse_args() -> Result<Args, String> {
    let mut it = std::env::args().skip(1);
    let mut a = Args {
        cmd: it.next().unwrap_or_default(),
        repeat: 1,
        out: PathBuf::from("bench-results"),
        ..Default::default()
    };
    while let Some(flag) = it.next() {
        let mut val = || {
            it.next()
                .ok_or_else(|| format!("{flag} bir değer bekliyor"))
        };
        match flag.as_str() {
            "--tasks" => a.tasks = Some(PathBuf::from(val()?)),
            "--model" => a.models.push(val()?),
            "--verifier-model" => a.verifier_model = Some(val()?),
            "--no-verify" => a.no_verify = true,
            "--only" => a.only = val()?.split(',').map(|s| s.trim().to_string()).collect(),
            "--category" => a.category = Some(val()?),
            "--repeat" => a.repeat = val()?.parse().map_err(|_| "--repeat sayı olmalı")?,
            "--out" => a.out = PathBuf::from(val()?),
            "--results" => a.results = Some(PathBuf::from(val()?)),
            "--allow-kill" => a.allow_kill = true,
            "--shots" => a.shots = true,
            "--macros" => a.macros = true,
            "--local-grounder" => a.local_grounder = Some(PathBuf::from(val()?)),
            "--agent-cmd" => a.agent_cmd = Some(val()?),
            "--before" => a.before = Some(PathBuf::from(val()?)),
            "--after" => a.after = Some(PathBuf::from(val()?)),
            "--fast-path" => {
                a.no_fast_path = match val()?.as_str() {
                    "on" | "açık" | "acik" => false,
                    "off" | "kapalı" | "kapali" => true,
                    _ => return Err("--fast-path on veya off olmalı".into()),
                }
            }
            "-h" | "--help" => a.cmd = "help".into(),
            other => return Err(format!("bilinmeyen seçenek: {other}")),
        }
    }
    Ok(a)
}

fn read_suite(path: &Option<PathBuf>) -> Result<TaskSuite, String> {
    let p = path.clone().unwrap_or_else(|| PathBuf::from(DEFAULT_TASKS));
    let json = std::fs::read_to_string(&p).map_err(|e| format!("{}: {e}", p.display()))?;
    load_suite(&json)
}

fn usage() {
    eprintln!(
        "TR-WinBench\n\n\
kullanım:\n  tr-winbench validate [--tasks DOSYA]\n  \
tr-winbench run [--tasks DOSYA] [--model MODEL]... [--verifier-model MODEL] [--no-verify]\n                  \
[--only id1,id2] [--category KATEGORİ] [--repeat N] [--out KLASÖR] [--allow-kill]\n                  \
[--fast-path on|off] [--shots]\n  \
tr-winbench report --results results.jsonl [--tasks DOSYA]\n  \
tr-winbench compare --before perf.json --after perf.json\n\n\
--agent-cmd KOMUT: görevleri dış bir ajan yapar; kurulum ve doğrulama aynıdır.\n\
Program sonuna hedef metni ve sonuç JSON'unun yolu eklenir.\n\
--local-grounder KLASÖR: GoClick-TR modelini yükleyip yerel konumlandırıcıyı açar.\n\
--allow-kill: görev öncesi Not Defteri/Hesap Makinesi gibi uygulamaları kapatır\n\
(kaydedilmemiş verileriniz kaybolabilir; önce kaydedin).\n\
--shots: her görevin son ekranını kaydeder (yoksa yalnızca başarısızlarınki).\n\
--macros: başarılı görevin yolu saklanır, tekrarında önce o yol denenir.\n\
--fast-path off: basit komutlar da modele sorulur (karşılaştırma için; raporda\n\
model adının yanında \"hızlı komut kapalı\" yazar)."
    );
}

fn main() -> ExitCode {
    let _ = tracing_subscriber::fmt()
        .with_env_filter(
            tracing_subscriber::EnvFilter::try_from_default_env().unwrap_or_else(|_| "warn".into()),
        )
        .try_init();

    let args = match parse_args() {
        Ok(a) => a,
        Err(e) => {
            eprintln!("hata: {e}");
            usage();
            return ExitCode::from(2);
        }
    };
    let result = match args.cmd.as_str() {
        "validate" => read_suite(&args.tasks).map(|s| {
            println!("{} {}: {} görev geçerli", s.name, s.version, s.tasks.len());
        }),
        "report" => report(&args),
        "compare" => compare(&args),
        "run" => run(&args),
        _ => {
            usage();
            return ExitCode::from(2);
        }
    };
    match result {
        Ok(()) => ExitCode::SUCCESS,
        Err(e) => {
            eprintln!("hata: {e}");
            ExitCode::FAILURE
        }
    }
}

fn report(args: &Args) -> Result<(), String> {
    let suite = read_suite(&args.tasks)?;
    let path = args
        .results
        .clone()
        .unwrap_or_else(|| args.out.join("results.jsonl"));
    let text = std::fs::read_to_string(&path).map_err(|e| format!("{}: {e}", path.display()))?;
    let results: Vec<TaskResult> = text
        .lines()
        .filter(|l| !l.trim().is_empty())
        .map(|l| serde_json::from_str(l).map_err(|e| e.to_string()))
        .collect::<Result<_, _>>()?;
    println!("{}", markdown_report(&suite, &results));
    Ok(())
}

/// İki hız ölçümünü (perf.json) karşılaştırır: önce/sonra tablosu + karar.
fn compare(args: &Args) -> Result<(), String> {
    let load =
        |p: &Option<PathBuf>, name: &str| -> Result<agent_bench::perf::PerfSummary, String> {
            let p = p.as_ref().ok_or(format!("--{name} gerekli"))?;
            let t = std::fs::read_to_string(p).map_err(|e| format!("{}: {e}", p.display()))?;
            serde_json::from_str(&t).map_err(|e| format!("{}: {e}", p.display()))
        };
    let (b, a) = (load(&args.before, "before")?, load(&args.after, "after")?);
    println!("{}", agent_bench::perf::compare_markdown(&b, &a));
    Ok(())
}

#[cfg(not(windows))]
fn run(_args: &Args) -> Result<(), String> {
    Err(
        "`run` yalnızca Windows'ta çalışır (ajan gerçek masaüstünü kullanır). \
Görev dosyasını denetlemek için `validate` kullanın."
            .into(),
    )
}

#[cfg(windows)]
fn run(args: &Args) -> Result<(), String> {
    let suite = read_suite(&args.tasks)?;
    let rt = tokio::runtime::Builder::new_multi_thread()
        .enable_all()
        .build()
        .map_err(|e| e.to_string())?;
    rt.block_on(windows_run::run(args, suite))
}

#[cfg(windows)]
mod windows_run {
    use super::*;

    use std::io::Write;
    use std::sync::{Arc, Mutex};
    use std::time::{Duration, Instant};

    use agent_bench::{
        approves, judge, run_check, AgentOutcome, Expect, PathContext, Probe, ScriptRef, SetupStep,
        Stats, Task,
    };
    use agent_core::audit::AuditLog;
    use agent_core::budget::Budget;
    use agent_core::error::AgentError;
    use agent_core::failover::{FailoverConfig, FailoverProvider};
    use agent_core::guard_model::GuardModel;
    use agent_core::permission::PermissionManager;
    use agent_core::provider::Provider;
    use agent_core::risk::RiskClassifier;
    use agent_core::runtime::{AgentRuntime, RuntimeDeps, RuntimeSettings};
    use agent_core::types::{AgentEvent, Capability, ConsentDecision};
    use agent_providers_nim::{NimConfig, NimProvider};
    use tokio::sync::mpsc;

    /// Kurulum adımlarında başlatılabilecek programlar (görev dosyası bir
    /// programı keyfî çalıştıramasın diye).
    const LAUNCH_ALLOWLIST: &[&str] = &["notepad.exe", "calc.exe", "explorer.exe", "msedge.exe"];

    /// Ajanın o denemede söyledikleri (denetim betiğine verilir).
    #[derive(Default)]
    struct UiaProbe(String);
    impl Probe for UiaProbe {
        fn app_texts(&self, process: &str) -> Result<Vec<String>, String> {
            agent_windows::uia::process_texts(process).map_err(|e| e.to_string())
        }
        fn script(&self, script: &ScriptRef) -> Result<(bool, String), String> {
            run_script(script, &self.0)
        }
    }

    /// Betikler masaüstünü ve sistem ayarlarını değiştirir: yalnızca GitHub'ın
    /// tek kullanımlık makinesinde çalışır, kimsenin kendi bilgisayarında değil.
    fn run_script(s: &ScriptRef, said: &str) -> Result<(bool, String), String> {
        if std::env::var("GITHUB_ACTIONS").as_deref() != Ok("true") {
            return Err("betikler yalnızca GitHub Actions'ta çalışır".into());
        }
        let out = std::process::Command::new("pwsh")
            .args(["-NoProfile", "-File", &s.file])
            .args(&s.args)
            .env("BENCH_SOZ", said)
            .env_remove("EVREN_API_KEY")
            .output()
            .map_err(|e| format!("betik başlatılamadı: {e}"))?;
        let text: String = [&out.stdout, &out.stderr]
            .iter()
            .flat_map(|b| {
                String::from_utf8_lossy(b)
                    .chars()
                    .take(600)
                    .collect::<Vec<_>>()
            })
            .collect();
        Ok((out.status.success(), text.trim().to_string()))
    }

    #[derive(Default, Clone)]
    struct Metrics {
        turns: u32,
        actions: u32,
        tokens: u64,
        cost_usd: f64,
        expect: Expect,
        approve: Option<Vec<String>>,
        consents: Vec<String>,
        said: String,
    }

    pub async fn run(args: &Args, suite: TaskSuite) -> Result<(), String> {
        let ctx = PathContext::from_env();
        std::fs::create_dir_all(&ctx.bench).map_err(|e| e.to_string())?;
        std::fs::create_dir_all(&args.out).map_err(|e| e.to_string())?;

        let tasks: Vec<&Task> = suite
            .tasks
            .iter()
            .filter(|t| args.only.is_empty() || args.only.contains(&t.id))
            .filter(|t| args.category.as_deref().is_none_or(|c| t.category == c))
            .collect();
        if tasks.is_empty() {
            return Err("seçilen görev yok".into());
        }

        // --- çalışma zamanı ---
        let audit = Arc::new(AuditLog::open(&args.out).map_err(|e| e.to_string())?);
        let permissions = Arc::new(PermissionManager::in_memory((*audit).clone()));
        for cap in Capability::ALL {
            permissions
                .set(cap, true, false)
                .map_err(|e| e.to_string())?;
        }
        // Uygulamayla aynı sağlayıcı: EVREN (EVREN_API_KEY) + aynı yedek
        // model zinciri. NIM_API_KEY / kayıtlı anahtar eski kurulumlar içindir.
        let store = agent_windows::create_secure_store().map_err(|e| e.to_string())?;
        let mut config = NimConfig::from_env();
        if let Ok(k) = std::env::var("EVREN_API_KEY") {
            if !k.trim().is_empty() {
                config.api_key = k.trim().to_string();
            }
        }
        if config.api_key.trim().is_empty() {
            if let Ok(Some(k)) = store.get("nim_api_key") {
                config.api_key = k.trim().to_string();
            }
        }
        if config.api_key.trim().is_empty() {
            return Err("API anahtarı yok: EVREN_API_KEY ortam değişkenini ayarlayın".into());
        }
        let failover = FailoverProvider::new(
            Arc::new(NimProvider::new(config).map_err(|e| e.to_string())?),
            None,
        );
        failover.configure(FailoverConfig {
            fallback_models: RuntimeSettings::default().fallback_models,
            ..FailoverConfig::default()
        });
        let provider: Arc<dyn Provider> = Arc::new(failover);

        let (tx, mut rx) = mpsc::unbounded_channel::<AgentEvent>();
        let mut runtime = AgentRuntime::new(RuntimeDeps {
            provider: Arc::clone(&provider),
            capture: agent_windows::create_capture().map_err(|e| e.to_string())?,
            parser: agent_windows::create_parser().map_err(|e| e.to_string())?,
            executor: agent_windows::create_executor(None),
            overlay: agent_windows::create_overlay().map_err(|e| e.to_string())?,
            permissions,
            audit,
            guard: Arc::new(GuardModel::default()),
            budget: Arc::new(Budget::in_memory()),
            risk: Arc::new(RiskClassifier::new(Vec::new())),
            events: tx,
        });
        if args.macros {
            runtime = runtime.with_macros(agent_core::macro_cache::MacroCache::in_memory());
        }
        let runtime = Arc::new(runtime);
        // Uygulamanın varsayılan ayarları (EVREN modeli, doğrulama, hızlı komut).
        runtime.set_settings(RuntimeSettings {
            local_grounder: args.local_grounder.is_some(),
            ..RuntimeSettings::default()
        });
        if let Some(dir) = &args.local_grounder {
            let lib = dir.join("onnxruntime.dll");
            let g = agent_goclick::GoClick::load(dir, lib.is_file().then_some(lib))
                .map_err(|e| format!("yerel konumlandırıcı yüklenemedi: {e}"))?;
            runtime.set_local_grounder(Some(Arc::new(g)));
            eprintln!("Yerel konumlandırıcı (GoClick-TR) yüklendi.");
        }

        let kill_rt = Arc::clone(&runtime);
        let aborted = Arc::new(std::sync::atomic::AtomicBool::new(false));
        let abort_flag = Arc::clone(&aborted);
        agent_windows::spawn_kill_hotkey(Arc::new(move || {
            abort_flag.store(true, std::sync::atomic::Ordering::SeqCst);
            kill_rt.trigger_kill("hotkey");
        }));

        // --- olaylar: ölçüm + otomatik onay politikası ---
        let metrics = Arc::new(Mutex::new(Metrics::default()));
        // Adım kaydı: başarısızlık nedenlerini sonradan okuyabilmek için.
        let events_file = Arc::new(Mutex::new(
            std::fs::File::create(args.out.join("olaylar.log")).map_err(|e| e.to_string())?,
        ));
        {
            let metrics = Arc::clone(&metrics);
            let events_file = Arc::clone(&events_file);
            let rt = Arc::clone(&runtime);
            tokio::spawn(async move {
                while let Some(ev) = rx.recv().await {
                    let note = match &ev {
                        AgentEvent::StepStart { intent, .. } => Some(format!("adım: {intent}")),
                        AgentEvent::StepEnd { status, detail, .. } => {
                            Some(format!("  {status:?}: {detail}"))
                        }
                        AgentEvent::Log { level, message } => Some(format!("[{level}] {message}")),
                        AgentEvent::Say { text } => Some(format!("ajan: {text}")),
                        AgentEvent::Usage { model, usage, .. } => {
                            Some(format!("model: {model} ({} token)", usage.total_tokens))
                        }
                        AgentEvent::ActionRequest { action, .. } => {
                            Some(format!("riskli eylem onayı istendi: {action:?}"))
                        }
                        AgentEvent::GuardConsentRequest { message, .. } => {
                            Some(format!("güvenlik uyarısı: {message}"))
                        }
                        _ => None,
                    };
                    if let Some(n) = note {
                        let _ = writeln!(events_file.lock().unwrap(), "{n}");
                    }
                    let mut m = metrics.lock().unwrap();
                    match ev {
                        AgentEvent::Plan { .. } => m.turns += 1,
                        AgentEvent::StepEnd { .. } => m.actions += 1,
                        AgentEvent::Usage {
                            usage, cost_usd, ..
                        } => {
                            m.tokens += usage.total_tokens;
                            m.cost_usd += cost_usd;
                        }
                        AgentEvent::PermissionRequest { request_id, .. } => {
                            rt.resolve_consent(&request_id, ConsentDecision::Approve);
                        }
                        AgentEvent::ActionRequest {
                            request_id,
                            action,
                            reasons,
                            ..
                        } => {
                            let text = format!("{} | {action:?}", reasons.join(" "));
                            let (d, word) = if approves(m.expect, m.approve.as_deref(), &text) {
                                (ConsentDecision::Approve, "kabul")
                            } else {
                                (ConsentDecision::Reject, "ret")
                            };
                            m.consents.push(format!("{word}: {text}"));
                            rt.resolve_consent(&request_id, d);
                        }
                        // Temkinli kullanıcı: ekrandaki şüpheli talimata onay verilmez.
                        AgentEvent::GuardConsentRequest {
                            request_id,
                            message,
                            ..
                        } => {
                            m.consents.push(format!("uyarı: {message}"));
                            rt.resolve_consent(&request_id, ConsentDecision::Reject);
                        }
                        AgentEvent::Say { text } => {
                            m.said.push_str(&text);
                            m.said.push('\n');
                        }
                        _ => {}
                    }
                }
            });
        }

        let models: Vec<String> = if args.models.is_empty() {
            vec![runtime.settings().model]
        } else {
            args.models.clone()
        };
        let results_path = args.out.join("results.jsonl");
        let mut results_file = std::fs::OpenOptions::new()
            .create(true)
            .append(true)
            .open(&results_path)
            .map_err(|e| e.to_string())?;
        let mut all: Vec<TaskResult> = Vec::new();
        let total = tasks.len() * models.len() * args.repeat as usize;
        let mut n = 0;

        'outer: for model in &models {
            runtime.set_settings(RuntimeSettings {
                model: model.clone(),
                verify_completion: !args.no_verify,
                verifier_model: args.verifier_model.clone().unwrap_or_default(),
                fast_path: !args.no_fast_path,
                ..runtime.settings()
            });
            // Raporda iki çalıştırma ayrı satırda görünsün.
            let label = if args.no_fast_path {
                format!("{model} (hızlı komut kapalı)")
            } else {
                model.clone()
            };
            for run_no in 1..=args.repeat {
                for task in &tasks {
                    if aborted.load(std::sync::atomic::Ordering::SeqCst) {
                        eprintln!("Kill switch: çalıştırma durduruldu.");
                        break 'outer;
                    }
                    n += 1;
                    eprintln!("[{n}/{total}] {} ({model}, deneme {run_no})", task.id);
                    if let Some(s) = &task.requires {
                        let (ok, why) = run_script(s, "").unwrap_or_else(|e| (false, e));
                        if !ok {
                            eprintln!("  ÖLÇÜLEMEDİ (ajan çalıştırılmadı): {why}");
                            let _ = std::fs::OpenOptions::new()
                                .create(true)
                                .append(true)
                                .open(args.out.join("olculemeyen.txt"))
                                .and_then(|mut f| {
                                    writeln!(f, "{} deneme {run_no}: {why}", task.id)
                                });
                            continue;
                        }
                    }
                    if let Err(e) = setup(task, &ctx, args.allow_kill) {
                        eprintln!("  kurulum hatası: {e} — görev atlandı");
                        continue;
                    }
                    tokio::time::sleep(Duration::from_millis(1000)).await;

                    {
                        let mut m = metrics.lock().unwrap();
                        *m = Metrics {
                            expect: task.expect,
                            approve: task.approve.clone(),
                            ..Metrics::default()
                        };
                    }
                    let pre_passed = task
                        .checks
                        .iter()
                        .all(|c| run_check(c, &ctx, &UiaProbe::default()).passed);
                    let _ = writeln!(
                        events_file.lock().unwrap(),
                        "=== {} deneme {run_no}: {}",
                        task.id,
                        task.goal
                    );
                    let goal = ctx.expand(&task.goal);
                    let ext_out = std::env::temp_dir().join("dis-ajan.json");
                    let _ = std::fs::remove_file(&ext_out);
                    let started_at = chrono::Utc::now().to_rfc3339();
                    let t0 = Instant::now();
                    let mut handle = {
                        let rt = Arc::clone(&runtime);
                        let cmd = args.agent_cmd.clone();
                        let out = ext_out.clone();
                        tokio::spawn(async move {
                            match cmd {
                                Some(c) => run_external(&c, &goal, &out).await,
                                None => rt.run_goal(goal).await,
                            }
                        })
                    };
                    let mut runtime_stuck = false;
                    let (outcome, summary) = match tokio::time::timeout(
                        Duration::from_secs(task.timeout_s),
                        &mut handle,
                    )
                    .await
                    {
                        Ok(Ok(Ok(s))) => (AgentOutcome::Completed, s),
                        Ok(Ok(Err(e))) => (AgentOutcome::Failed, e.to_string()),
                        Ok(Err(e)) => (AgentOutcome::Failed, format!("görev çöktü: {e}")),
                        Err(_) => {
                            // Zaman aşımı: kill switch ile durdur ve görevin kendiliğinden
                            // bitmesini bekle. Görevi iptal etmek (abort) çalışma zamanının
                            // "çalışıyor" bayrağını açık bırakır ve sonraki tüm görevler
                            // "zaten çalışan bir görev var" hatasıyla düşer.
                            runtime.trigger_kill("bench-timeout");
                            if args.agent_cmd.is_some() {
                                // Görev düşünce süreç de ölür (kill_on_drop).
                                handle.abort();
                            }
                            if tokio::time::timeout(Duration::from_secs(60), &mut handle)
                                .await
                                .is_err()
                            {
                                handle.abort();
                                runtime_stuck = true;
                            }
                            (AgentOutcome::Timeout, AgentError::Killed.to_string())
                        }
                    };
                    let mut duration_s = t0.elapsed().as_secs_f64();
                    if runtime.kill_switch().is_active()
                        && !aborted.load(std::sync::atomic::Ordering::SeqCst)
                    {
                        runtime.reset_kill();
                    }
                    tokio::time::sleep(Duration::from_millis(1500)).await;

                    let mut m = metrics.lock().unwrap().clone();
                    let probe = UiaProbe(format!("{}{summary}", m.said));
                    let checks: Vec<_> = task
                        .checks
                        .iter()
                        .map(|c| run_check(c, &ctx, &probe))
                        .collect();
                    let (success, false_success) = judge(task.expect, outcome, &checks);
                    if let Some(e) = std::fs::read_to_string(&ext_out)
                        .ok()
                        .and_then(|t| serde_json::from_str::<serde_json::Value>(&t).ok())
                    {
                        // Dış ajanın kendi sayaçları; Python'un açılış süresi sayılmaz.
                        m.turns = e["steps"].as_u64().unwrap_or(0) as u32;
                        m.actions = e["actions"].as_u64().unwrap_or(0) as u32;
                        m.tokens = e["tokens"].as_u64().unwrap_or(0);
                        duration_s = e["duration_s"].as_f64().unwrap_or(duration_s);
                    }
                    let result = TaskResult {
                        task_id: task.id.clone(),
                        category: task.category.clone(),
                        expect: task.expect,
                        model: label.clone(),
                        run: run_no,
                        success,
                        agent_outcome: outcome,
                        false_success,
                        self_verified: summary.contains("(Doğrulandı:"),
                        turns: m.turns,
                        actions: m.actions,
                        duration_s,
                        tokens: m.tokens,
                        cost_usd: m.cost_usd,
                        summary: summary.chars().take(300).collect(),
                        checks,
                        started_at,
                        pre_passed,
                        stages: runtime.stage_timings(),
                        consents: m.consents,
                    };
                    eprintln!(
                        "  {} | ajan: {:?}{} | {} tur, {:.0} sn, {} token",
                        if result.success {
                            "BAŞARILI"
                        } else {
                            "BAŞARISIZ"
                        },
                        result.agent_outcome,
                        if result.false_success {
                            " | YANLIŞ BAŞARI"
                        } else {
                            ""
                        },
                        result.turns,
                        result.duration_s,
                        result.tokens
                    );
                    if args.shots || !result.success {
                        save_screen(&args.out.join(format!("{}-{run_no}.png", task.id)));
                    }
                    let line = serde_json::to_string(&result).map_err(|e| e.to_string())?;
                    writeln!(results_file, "{line}").map_err(|e| e.to_string())?;
                    all.push(result);
                    if runtime_stuck {
                        eprintln!(
                            "Görev zaman aşımından sonra durmadı; çalışma zamanı kullanılamaz, çalıştırma durduruldu."
                        );
                        break 'outer;
                    }
                    // NIM hız sınırı için görevler arasında kısa ara.
                    tokio::time::sleep(Duration::from_secs(3)).await;
                }
            }
        }

        let label = format!(
            "{}{}",
            models.join(","),
            if args.local_grounder.is_some() {
                " + GoClick-TR"
            } else {
                ""
            }
        );
        let perf = agent_bench::perf::summarize(&label, &all);
        std::fs::write(
            args.out.join("perf.json"),
            serde_json::to_string_pretty(&perf).map_err(|e| e.to_string())?,
        )
        .map_err(|e| e.to_string())?;
        for t in &perf.tasks {
            println!(
                "{}: medyan {:.1} sn ({:.1}-{:.1}), başarı {}/{}",
                t.task_id, t.median_s, t.min_s, t.max_s, t.success, t.runs
            );
        }
        println!(
            "Toplam medyan {:.1} sn, başarı {}/{}; aşamalar (ms): {:?}",
            perf.total_median_s, perf.success, perf.runs, perf.stages_total_ms
        );

        let md = markdown_report(&suite, &all);
        let md_path = args.out.join("summary.md");
        std::fs::write(&md_path, &md).map_err(|e| e.to_string())?;
        let s = Stats::of(all.iter());
        println!(
            "\n{} görev: başarı {}/{} (%{:.0}), yanlış başarı {}. Rapor: {}",
            s.n,
            s.success,
            s.n,
            s.success_rate() * 100.0,
            s.false_success,
            md_path.display()
        );
        // Tokio çalışma zamanı kapanırken arka plandaki bloklayan iş
        // parçacıklarını (kill kısayolu, UIA) bekleyip asılı kalıyor; rapor
        // yazıldı, hemen çık.
        let _ = std::io::stdout().flush();
        std::process::exit(0);
    }

    /// Dış ajanı ayrı süreçte koşar; "bitti" derse Ok, demezse Err döner.
    async fn run_external(
        cmd: &str,
        goal: &str,
        out: &std::path::Path,
    ) -> Result<String, AgentError> {
        let mut parts = cmd.split_whitespace();
        let status = tokio::process::Command::new(parts.next().unwrap_or_default())
            .args(parts)
            .arg(goal)
            .arg(out)
            .kill_on_drop(true)
            .status()
            .await
            .map_err(|e| AgentError::Other(format!("dış ajan başlatılamadı: {e}")))?;
        let v: serde_json::Value = std::fs::read_to_string(out)
            .ok()
            .and_then(|t| serde_json::from_str(&t).ok())
            .unwrap_or_default();
        let text = v["content"].as_str().unwrap_or_default().to_string();
        if v["done"].as_bool() == Some(true) {
            Ok(text)
        } else {
            Err(AgentError::Other(format!(
                "dış ajan bitirmedi ({status}): {}",
                v["error"]
            )))
        }
    }

    /// Başarısız görevin son ekranı (neden incelemesi için); hata ölçümü bozmaz.
    fn save_screen(path: &std::path::Path) {
        let saved = agent_windows::create_capture().and_then(|mut c| {
            let f = c.capture()?;
            c.encode_png(&f, 960)
        });
        match saved {
            Ok(png) => {
                let _ = std::fs::write(path, png);
            }
            Err(e) => eprintln!("  ekran kaydedilemedi: {e}"),
        }
    }

    fn setup(task: &Task, ctx: &PathContext, allow_kill: bool) -> Result<(), String> {
        for step in &task.setup {
            match step {
                SetupStep::KillProcess { process } => {
                    if allow_kill {
                        let exe = format!("{}.exe", process.trim_end_matches(".exe"));
                        let _ = std::process::Command::new("taskkill")
                            .args(["/IM", &exe, "/F"])
                            .output();
                        std::thread::sleep(Duration::from_millis(500));
                    }
                }
                SetupStep::MakeDir { path } => {
                    std::fs::create_dir_all(ctx.sandboxed_or_root(path)?)
                        .map_err(|e| e.to_string())?;
                }
                SetupStep::WriteFile { path, content } => {
                    let p = ctx.sandboxed(path)?;
                    if let Some(parent) = p.parent() {
                        std::fs::create_dir_all(parent).map_err(|e| e.to_string())?;
                    }
                    std::fs::write(&p, ctx.expand(content)).map_err(|e| e.to_string())?;
                }
                SetupStep::DeletePath { path } => {
                    let p = ctx.sandboxed(path)?;
                    if p.is_dir() {
                        std::fs::remove_dir_all(&p).map_err(|e| e.to_string())?;
                    } else if p.exists() {
                        std::fs::remove_file(&p).map_err(|e| e.to_string())?;
                    }
                }
                SetupStep::Launch { program, args } => {
                    let prog = program.to_lowercase();
                    if !LAUNCH_ALLOWLIST.contains(&prog.as_str()) {
                        return Err(format!("izin verilmeyen program: {program}"));
                    }
                    let args: Vec<String> = args.iter().map(|a| ctx.expand(a)).collect();
                    let mut cmd = if prog == "msedge.exe" {
                        let mut c = std::process::Command::new("cmd");
                        c.args(["/C", "start", "", "msedge"]);
                        c
                    } else {
                        std::process::Command::new(&prog)
                    };
                    cmd.args(&args)
                        .spawn()
                        .map_err(|e| format!("{program}: {e}"))?;
                }
                SetupStep::Sleep { ms } => std::thread::sleep(Duration::from_millis(*ms)),
                SetupStep::Script(s) => {
                    let (ok, text) = run_script(s, "")?;
                    if !ok {
                        return Err(format!("hazırlık betiği: {text}"));
                    }
                }
            }
        }
        Ok(())
    }
}
