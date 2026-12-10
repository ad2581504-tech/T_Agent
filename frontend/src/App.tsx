import { useCallback, useEffect, useRef, useState } from 'react';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';

// ---------------------------------------------------------------------------
// Rust tipleri (serde: snake_case) ile birebir eşleşen tipler
// ---------------------------------------------------------------------------

type AgentState =
  | 'idle'
  | 'planning'
  | 'executing'
  | 'observing'
  | 'awaiting_consent'
  | 'completed'
  | 'failed'
  | 'killed';

type Capability = 'screen_capture' | 'api_access' | 'mouse' | 'keyboard' | 'overlay';
type RiskLevel = 'low' | 'medium' | 'high';
type StepStatus = 'pending' | 'running' | 'done' | 'failed' | 'blocked' | 'skipped';
type ConsentDecision = 'approve' | 'reject' | 'approve_always';

interface Grant {
  capability: Capability;
  enabled: boolean;
  remember: boolean;
  updated_at_ms: number;
  risk: RiskLevel;
}

interface AuditEntry {
  ts_ms: number;
  event: string;
  outcome: string;
  detail: string;
}

interface AgentStateSnapshot {
  state: AgentState;
  goal: string;
  current_step_id?: number | null;
  kill_active: boolean;
}

interface RuntimeSettings {
  model: string;
  guard_llm_enabled: boolean;
  guard_model: string;
  terminology_enabled: boolean;
  thinking: boolean;
  verify_completion: boolean;
  verifier_model: string;
  grounding_enabled: boolean;
  grounder_model: string;
  set_of_marks: boolean;
}

interface BudgetStatus {
  daily_spent_usd: number;
  daily_tokens: number;
}

type Action =
  | { type: 'click'; x: number; y: number; button?: string; element_id?: string | null }
  | { type: 'double_click'; x: number; y: number; element_id?: string | null }
  | { type: 'right_click'; x: number; y: number }
  | { type: 'move_mouse'; x: number; y: number }
  | { type: 'type_text'; text: string; element_id?: string | null }
  | { type: 'press_keys'; keys: string[] }
  | { type: 'scroll'; x: number; y: number; dx: number; dy: number }
  | { type: 'wait'; ms: number }
  | { type: 'open_app'; app: string }
  | { type: 'done'; summary: string }
  | { type: 'fail'; reason: string };

interface Plan {
  goal: string;
  thought: string;
  steps: { id: number; intent: string; action: Action }[];
}

type AgentEvent =
  | { kind: 'state'; state: AgentState }
  | { kind: 'stream'; text: string }
  | { kind: 'plan'; plan: Plan }
  | { kind: 'step_start'; step_id: number; intent: string }
  | { kind: 'step_end'; step_id: number; status: StepStatus; detail: string }
  | {
      kind: 'action_request';
      request_id: string;
      action: Action;
      risk: RiskLevel;
      reasons: string[];
      screenshot_png_b64?: string | null;
      app?: string | null;
    }
  | {
      kind: 'permission_request';
      request_id: string;
      capability: Capability;
      reason: string;
      risk: RiskLevel;
    }
  | { kind: 'consent_resolved'; request_id: string; approved: boolean }
  | { kind: 'usage'; model: string; cost_usd: number }
  | { kind: 'guard_alert'; message: string; matched: string[] }
  | {
      kind: 'guard_consent_request';
      request_id: string;
      message: string;
      matched: string[];
      screenshot_png_b64?: string | null;
    }
  | { kind: 'log'; level: string; message: string }
  | { kind: 'done'; summary: string }
  | { kind: 'error'; message: string };

// ---------------------------------------------------------------------------
// Etiketler
// ---------------------------------------------------------------------------

const CAPABILITIES: Capability[] = ['api_access', 'screen_capture', 'mouse', 'keyboard', 'overlay'];

const CAP_LABELS: Record<Capability, string> = {
  screen_capture: 'Ekranı görme',
  api_access: 'NVIDIA NIM API',
  mouse: 'Fare kontrolü',
  keyboard: 'Klavye kontrolü',
  overlay: 'Yapay zekâ imleci',
};

const STATE_LABELS: Record<AgentState, string> = {
  idle: 'Hazır',
  planning: 'Düşünüyor',
  executing: 'Çalışıyor',
  observing: 'Ekrana bakıyor',
  awaiting_consent: 'Onay bekliyor',
  completed: 'Tamamlandı',
  failed: 'Başarısız',
  killed: 'Durduruldu',
};

const RISK_LABELS: Record<RiskLevel, string> = {
  low: 'Düşük risk',
  medium: 'Orta risk',
  high: 'Yüksek risk',
};

const BUSY: AgentState[] = ['planning', 'executing', 'observing', 'awaiting_consent'];

const EXAMPLES = ['Not Defteri\'ni aç ve "Merhaba" yaz', "Hesap Makinesi'nde 128 * 46 hesapla"];

// ---------------------------------------------------------------------------
// Akış öğeleri
// ---------------------------------------------------------------------------

type FeedItem =
  | { id: number; kind: 'goal'; text: string }
  | { id: number; kind: 'thought'; text: string }
  | { id: number; kind: 'step'; stepId: number; text: string; status: StepStatus; detail?: string }
  | { id: number; kind: 'result'; ok: boolean; text: string }
  | { id: number; kind: 'note'; text: string };

type NewFeedItem =
  | { kind: 'goal'; text: string }
  | { kind: 'thought'; text: string }
  | { kind: 'step'; stepId: number; text: string; status: StepStatus; detail?: string }
  | { kind: 'result'; ok: boolean; text: string }
  | { kind: 'note'; text: string };

interface Consent {
  requestId: string;
  title: string;
  body: string;
  risk: RiskLevel;
  screenshot?: string | null;
  allowAlways: boolean;
}

let nextId = 1;

export default function App() {
  const [snap, setSnap] = useState<AgentStateSnapshot>({
    state: 'idle',
    goal: '',
    kill_active: false,
  });
  const [feed, setFeed] = useState<FeedItem[]>([]);
  const [goal, setGoal] = useState('');
  const [starting, setStarting] = useState(false);
  const [consents, setConsents] = useState<Consent[]>([]);
  const [showSettings, setShowSettings] = useState(false);

  const [grants, setGrants] = useState<Grant[]>([]);
  const [hasKey, setHasKey] = useState<boolean | null>(null);
  const [keyInput, setKeyInput] = useState('');
  const [settings, setSettings] = useState<RuntimeSettings | null>(null);
  const [budget, setBudget] = useState<BudgetStatus | null>(null);
  const [audit, setAudit] = useState<AuditEntry[]>([]);
  const [notice, setNotice] = useState('');

  const feedEnd = useRef<HTMLDivElement>(null);

  const push = useCallback((item: NewFeedItem) => {
    setFeed((prev) => [...prev, { ...item, id: nextId++ }]);
  }, []);

  const busy = BUSY.includes(snap.state) || starting;

  // ---------------------------------------------------------------- yükleme

  const refresh = useCallback(async () => {
    try {
      const [s, g, k, st, b] = await Promise.all([
        invoke<AgentStateSnapshot>('agent_state'),
        invoke<Grant[]>('agent_permissions'),
        invoke<boolean>('agent_api_key_present'),
        invoke<RuntimeSettings>('agent_settings'),
        invoke<BudgetStatus>('agent_budget_status'),
      ]);
      setSnap(s);
      setGrants(g);
      setHasKey(k);
      setSettings((prev) => prev ?? st);
      setBudget(b);
    } catch (e) {
      console.error(e);
    }
  }, []);

  const loadAudit = useCallback(async () => {
    try {
      setAudit(await invoke<AuditEntry[]>('agent_audit', { limit: 100 }));
    } catch (e) {
      console.error(e);
    }
  }, []);

  useEffect(() => {
    void refresh();
    const t = setInterval(() => void refresh(), 4000);
    return () => clearInterval(t);
  }, [refresh]);

  useEffect(() => {
    if (showSettings) void loadAudit();
  }, [showSettings, loadAudit]);

  useEffect(() => {
    feedEnd.current?.scrollIntoView({ block: 'end' });
  }, [feed]);

  // ---------------------------------------------------------------- olaylar

  useEffect(() => {
    let unlisten: (() => void) | undefined;
    let disposed = false;
    void listen<AgentEvent>('agent-event', (event) => {
      const ev = event.payload;
      switch (ev.kind) {
        case 'state':
          setSnap((prev) => ({
            ...prev,
            state: ev.state,
            kill_active: ev.state === 'killed' ? true : prev.kill_active,
          }));
          break;
        case 'plan':
          if (ev.plan.thought) push({ kind: 'thought', text: ev.plan.thought });
          break;
        case 'step_start':
          push({ kind: 'step', stepId: ev.step_id, text: ev.intent, status: 'running' });
          break;
        case 'step_end':
          setFeed((prev) => {
            const next = [...prev];
            for (let i = next.length - 1; i >= 0; i--) {
              const it = next[i];
              if (it.kind === 'step' && it.stepId === ev.step_id) {
                next[i] = { ...it, status: ev.status, detail: ev.detail };
                break;
              }
            }
            return next;
          });
          break;
        case 'action_request':
          setConsents((prev) => [
            ...prev,
            {
              requestId: ev.request_id,
              title: 'Bu eyleme izin veriyor musunuz?',
              body: [describeAction(ev.action), ...ev.reasons].join('\n'),
              risk: ev.risk,
              screenshot: ev.screenshot_png_b64,
              allowAlways: !!ev.app,
            },
          ]);
          break;
        case 'permission_request':
          setConsents((prev) => [
            ...prev,
            {
              requestId: ev.request_id,
              title: `${CAP_LABELS[ev.capability]} izni`,
              body: ev.reason,
              risk: ev.risk,
              allowAlways: true,
            },
          ]);
          break;
        case 'consent_resolved':
          setConsents((prev) => prev.filter((c) => c.requestId !== ev.request_id));
          void refresh();
          break;
        case 'guard_alert':
          push({ kind: 'note', text: ev.message });
          break;
        case 'guard_consent_request':
          setConsents((prev) => [
            ...prev,
            {
              requestId: ev.request_id,
              title: 'Ekranda şüpheli talimat bulundu. Devam edilsin mi?',
              body: [ev.message, `Eşleşen desenler: ${ev.matched.join(', ')}`].join('\n'),
              risk: 'high',
              screenshot: ev.screenshot_png_b64,
              allowAlways: false,
            },
          ]);
          break;
        case 'done':
          push({ kind: 'result', ok: true, text: ev.summary });
          break;
        case 'error':
          push({ kind: 'result', ok: false, text: ev.message });
          break;
        case 'log':
          if (ev.level !== 'debug') push({ kind: 'note', text: ev.message });
          break;
        default:
          break;
      }
    }).then((fn) => {
      if (disposed) fn();
      else unlisten = fn;
    });
    return () => {
      disposed = true;
      unlisten?.();
    };
  }, [push, refresh]);

  // ---------------------------------------------------------------- eylemler

  const start = async () => {
    const text = goal.trim();
    if (!text || busy) return;
    setGoal('');
    push({ kind: 'goal', text });
    setStarting(true);
    try {
      await invoke<string>('agent_start_goal', { goal: text });
    } catch (e) {
      // Görev hataları "error" olayıyla akışa zaten düşer. Komut başlamadan
      // reddedildiyse (ör. başka görev çalışıyor) sonucu burada göster.
      setFeed((prev) => {
        const last = prev[prev.length - 1];
        if (last && last.kind === 'result') return prev;
        return [...prev, { id: nextId++, kind: 'result', ok: false, text: String(e) }];
      });
    } finally {
      setStarting(false);
      void refresh();
    }
  };

  const stop = async () => {
    try {
      await invoke('agent_trigger_kill', { source: 'ui' });
    } finally {
      void refresh();
    }
  };

  const resume = async () => {
    await invoke('agent_reset_kill');
    setSnap((prev) => ({ ...prev, kill_active: false }));
    void refresh();
  };

  const decide = async (c: Consent, decision: ConsentDecision) => {
    setConsents((prev) => prev.filter((x) => x.requestId !== c.requestId));
    try {
      await invoke('agent_resolve_consent', { requestId: c.requestId, decision });
    } catch (e) {
      push({ kind: 'note', text: `Onay iletilemedi: ${String(e)}` });
    }
  };

  const saveKey = async () => {
    const key = keyInput.trim();
    if (!key) return;
    try {
      await invoke('agent_set_api_key', { key });
      setKeyInput('');
      setHasKey(true);
      setNotice('API anahtarı kaydedildi.');
    } catch (e) {
      setNotice(`Anahtar kaydedilemedi: ${String(e)}`);
    }
  };

  const saveSettings = async (next: RuntimeSettings) => {
    setSettings(next);
    try {
      await invoke('agent_set_settings', { settings: next });
    } catch (e) {
      setNotice(`Ayar kaydedilemedi: ${String(e)}`);
    }
  };

  const togglePermission = async (cap: Capability, enabled: boolean) => {
    try {
      const g = await invoke<Grant>('agent_set_permission', {
        capability: cap,
        enabled,
        remember: true,
      });
      setGrants((prev) => prev.map((x) => (x.capability === cap ? g : x)));
    } catch (e) {
      setNotice(`İzin değiştirilemedi: ${String(e)}`);
    }
  };

  const consent = consents[0];

  // ---------------------------------------------------------------- arayüz

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <img src="/favicon.svg" alt="" width={22} height={22} />
          <span>T_Agent</span>
        </div>
        <div className={`status status-${snap.state}`}>
          <span className="dot" />
          {STATE_LABELS[snap.state] ?? snap.state}
        </div>
        <div className="spacer" />
        {busy && (
          <button className="btn danger" onClick={stop}>
            Durdur
          </button>
        )}
        {snap.kill_active && !busy && (
          <button className="btn" onClick={resume}>
            Devam et
          </button>
        )}
        <button
          className={`btn ghost ${showSettings ? 'active' : ''}`}
          onClick={() => setShowSettings((v) => !v)}
        >
          Ayarlar
        </button>
      </header>

      <div className="body">
        <main className="feed">
          {hasKey === false && (
            <div className="banner">
              NVIDIA NIM API anahtarı yok.{' '}
              <button className="link" onClick={() => setShowSettings(true)}>
                Ayarlar
              </button>{' '}
              bölümünden ekleyin.
            </div>
          )}

          {feed.length === 0 ? (
            <div className="empty">
              <p className="empty-title">Bilgisayarda ne yapmamı istersiniz?</p>
              <p className="muted">
                Görevi yazın. Ajan ekrana bakar, mavi imleçle ne yaptığını gösterir ve riskli
                adımlarda onayınızı ister.
              </p>
              <div className="examples">
                {EXAMPLES.map((ex) => (
                  <button key={ex} className="chip" onClick={() => setGoal(ex)}>
                    {ex}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <ol className="items">
              {feed.map((it) => (
                <FeedRow key={it.id} item={it} />
              ))}
              {busy && <li className="item note muted">{STATE_LABELS[snap.state]}…</li>}
            </ol>
          )}
          <div ref={feedEnd} />
        </main>

        {showSettings && (
          <aside className="settings">
            <section>
              <h3>API anahtarı</h3>
              <p className="muted small">
                {hasKey ? 'Anahtar kayıtlı.' : 'Anahtar yok.'} build.nvidia.com adresinden
                alabilirsiniz. Windows Kimlik Bilgisi Yöneticisi'nde saklanır.
              </p>
              <div className="row">
                <input
                  className="input"
                  type="password"
                  placeholder="nvapi-…"
                  value={keyInput}
                  onChange={(e) => setKeyInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') void saveKey();
                  }}
                />
                <button className="btn" onClick={saveKey} disabled={!keyInput.trim()}>
                  Kaydet
                </button>
              </div>
            </section>

            {settings && (
              <section>
                <h3>Model</h3>
                <input
                  className="input mono"
                  list="model-options"
                  value={settings.model}
                  onChange={(e) => setSettings({ ...settings, model: e.target.value })}
                  onBlur={() => void saveSettings(settings)}
                />
                <datalist id="model-options">
                  <option value="moonshotai/kimi-k3.1-pro">Kimi K3.1 Pro (önerilen)</option>
                  <option value="moonshotai/kimi-k3">Kimi K3</option>
                  <option value="qwen/qwen3.5-397b-a17b">Qwen3.5 397B</option>
                  <option value="nvidia/nemotron-3.5-super-vl-120b-a12b">Nemotron 3.5 Super VL (hızlı)</option>
                  <option value="nvidia/nemotron-3-nano-omni-30b-a3b-reasoning">
                    Nemotron 3 Nano Omni (küçük, doğrulayıcı/konumlandırıcı)
                  </option>
                </datalist>
                <p className="muted small">Ekran görüntüsü okuyabilen (görsel) bir model olmalıdır.</p>
                <label className="check">
                  <input
                    type="checkbox"
                    checked={settings.thinking}
                    onChange={(e) => void saveSettings({ ...settings, thinking: e.target.checked })}
                  />
                  Düşünme modu (daha isabetli, daha yavaş)
                </label>
                <label className="check">
                  <input
                    type="checkbox"
                    checked={settings.verify_completion}
                    onChange={(e) =>
                      void saveSettings({ ...settings, verify_completion: e.target.checked })
                    }
                  />
                  Bitti demeden önce sonucu ekranda doğrula (önerilen)
                </label>
                {settings.verify_completion && (
                  <>
                    <input
                      className="input mono"
                      list="model-options"
                      placeholder="Doğrulayıcı model (boş: ana model)"
                      value={settings.verifier_model}
                      onChange={(e) => setSettings({ ...settings, verifier_model: e.target.value })}
                      onBlur={() => void saveSettings(settings)}
                    />
                    <p className="muted small">
                      Boş bırakılırsa doğrulama ana modelle yapılır.
                    </p>
                  </>
                )}
                <label className="check">
                  <input
                    type="checkbox"
                    checked={settings.grounding_enabled}
                    onChange={(e) =>
                      void saveSettings({ ...settings, grounding_enabled: e.target.checked })
                    }
                  />
                  Tıklama noktasını küçük bir modelle ince ayarla (deneysel)
                </label>
                <label className="check">
                  <input
                    type="checkbox"
                    checked={settings.set_of_marks}
                    onChange={(e) => void saveSettings({ ...settings, set_of_marks: e.target.checked })}
                  />
                  Ekran görüntüsündeki öğeleri numaralandır (Set-of-Marks, deneysel)
                </label>
                {settings.grounding_enabled && (
                  <>
                    <input
                      className="input mono"
                      list="model-options"
                      placeholder="Konumlandırıcı model"
                      value={settings.grounder_model}
                      onChange={(e) => setSettings({ ...settings, grounder_model: e.target.value })}
                      onBlur={() => void saveSettings(settings)}
                    />
                    <p className="muted small">
                      Yalnızca öğe kimliği olmayan tıklamalarda kullanılır; model bulamazsa planlayıcının
                      noktası kullanılır.
                    </p>
                  </>
                )}
              </section>
            )}

            <section>
              <h3>İzinler</h3>
              <p className="muted small">Kapalı izinler görev sırasında sorulur.</p>
              {CAPABILITIES.map((cap) => {
                const g = grants.find((x) => x.capability === cap);
                return (
                  <label key={cap} className="check">
                    <input
                      type="checkbox"
                      checked={g?.enabled ?? false}
                      onChange={(e) => void togglePermission(cap, e.target.checked)}
                    />
                    {CAP_LABELS[cap]}
                  </label>
                );
              })}
            </section>

            <section>
              <h3>Kullanım</h3>
              <p className="muted small">
                Bugün:{' '}
                {budget
                  ? `${budget.daily_tokens.toLocaleString('tr-TR')} token, $${budget.daily_spent_usd.toFixed(4)}`
                  : '…'}
              </p>
              <p className="muted small">Acil durdurma: Ctrl+Alt+Shift+K</p>
            </section>

            <section>
              <div className="row between">
                <h3>Kayıtlar</h3>
                <button className="link small" onClick={loadAudit}>
                  Yenile
                </button>
              </div>
              <ul className="audit">
                {audit.length === 0 && <li className="muted small">Kayıt yok.</li>}
                {[...audit].reverse().map((e, i) => (
                  <li key={`${e.ts_ms}-${i}`}>
                    <span className="mono muted">
                      {new Date(e.ts_ms).toLocaleTimeString('tr-TR')}
                    </span>{' '}
                    <span className="mono">{e.event}</span>{' '}
                    <span className={`outcome outcome-${e.outcome}`}>{e.outcome}</span>
                    {e.detail && <div className="small muted">{e.detail}</div>}
                  </li>
                ))}
              </ul>
            </section>

            {notice && <p className="small notice">{notice}</p>}
          </aside>
        )}
      </div>

      <footer className="composer">
        <textarea
          className="input"
          rows={2}
          placeholder="Örn. Chrome'u aç ve bugünkü hava durumuna bak"
          value={goal}
          onChange={(e) => setGoal(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter' && !e.shiftKey) {
              e.preventDefault();
              void start();
            }
          }}
          disabled={busy}
        />
        <button className="btn primary" onClick={start} disabled={busy || !goal.trim()}>
          Başlat
        </button>
      </footer>

      {consent && (
        <div className="modal-backdrop">
          <div className="modal" role="dialog" aria-modal="true">
            <div className="row between">
              <h3>{consent.title}</h3>
              <span className={`risk risk-${consent.risk}`}>{RISK_LABELS[consent.risk]}</span>
            </div>
            <p className="pre">{consent.body}</p>
            {consent.screenshot && (
              <img
                className="shot"
                src={`data:image/png;base64,${consent.screenshot}`}
                alt="Ekran görüntüsü"
              />
            )}
            <div className="row end">
              <button className="btn ghost" onClick={() => decide(consent, 'reject')}>
                Reddet
              </button>
              {consent.allowAlways && (
                <button className="btn" onClick={() => decide(consent, 'approve_always')}>
                  Her zaman izin ver
                </button>
              )}
              <button className="btn primary" onClick={() => decide(consent, 'approve')}>
                İzin ver
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function stepMark(status: StepStatus): string {
  switch (status) {
    case 'done':
      return '✓';
    case 'running':
      return '•';
    case 'pending':
    case 'skipped':
      return '·';
    default:
      return '✕';
  }
}

function FeedRow({ item }: { item: FeedItem }) {
  switch (item.kind) {
    case 'goal':
      return <li className="item goal">{item.text}</li>;
    case 'thought':
      return <li className="item thought">{item.text}</li>;
    case 'step': {
      const showDetail = item.detail && item.status !== 'done' && item.status !== 'running';
      return (
        <li className={`item step step-${item.status}`}>
          <span className="mark" aria-hidden>
            {stepMark(item.status)}
          </span>
          <span>
            {item.text}
            {showDetail && <span className="small muted"> — {item.detail}</span>}
          </span>
        </li>
      );
    }
    case 'result':
      return <li className={`item result ${item.ok ? 'ok' : 'err'}`}>{item.text}</li>;
    case 'note':
      return <li className="item note small muted">{item.text}</li>;
  }
}

function describeAction(action: Action): string {
  switch (action.type) {
    case 'click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna tıkla`;
    case 'double_click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna çift tıkla`;
    case 'right_click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna sağ tıkla`;
    case 'move_mouse':
      return `İmleci (${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna taşı`;
    case 'type_text':
      return `Yaz: "${action.text.slice(0, 80)}${action.text.length > 80 ? '…' : ''}"`;
    case 'press_keys':
      return `Tuşlar: ${action.keys.join(' + ')}`;
    case 'scroll':
      return `Kaydır (${action.dy > 0 ? 'aşağı' : 'yukarı'})`;
    case 'wait':
      return `${action.ms} ms bekle`;
    case 'open_app':
      return `Uygulamayı aç: ${action.app}`;
    case 'done':
      return `Bitti: ${action.summary}`;
    case 'fail':
      return `Yapılamadı: ${action.reason}`;
  }
}
