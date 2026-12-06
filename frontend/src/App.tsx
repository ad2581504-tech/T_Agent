import { useState, useEffect, useCallback, useRef } from 'react';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';

// ---------------------------------------------------------------------------
// Types (mirror agent-core Rust types, snake_case as serialized)
// ---------------------------------------------------------------------------

type AgentState =
  | 'Idle'
  | 'Planning'
  | 'Executing'
  | 'Observing'
  | 'AwaitingConsent'
  | 'Completed'
  | 'Failed'
  | 'Killed';

type Capability = 'screen_capture' | 'api_access' | 'mouse' | 'keyboard' | 'overlay';

type RiskLevel = 'Low' | 'Medium' | 'High';

type ConsentDecision = 'approve' | 'reject' | 'approve_always';

type MessageRole = 'user' | 'agent' | 'system';

interface ChatMessage {
  role: MessageRole;
  text: string;
}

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
  capability?: Capability;
  target?: string;
  outcome: string;
  detail: string;
}

interface AgentStateSnapshot {
  state: AgentState;
  goal: string;
  current_step_id?: number;
  kill_active: boolean;
}

interface RuntimeSettings {
  model: string;
  guard_llm_enabled: boolean;
  guard_model: string;
  terminology_enabled: boolean;
}

interface BudgetStatus {
  daily_limit_usd: number;
  monthly_limit_usd: number;
  daily_token_limit: number;
  daily_spent_usd: number;
  monthly_spent_usd: number;
  daily_tokens: number;
  monthly_tokens: number;
  daily_remaining_usd?: number | null;
  monthly_remaining_usd?: number | null;
}

type MouseButton = 'Left' | 'Right' | 'Middle';

interface ActionClick {
  type: 'click';
  x: number;
  y: number;
  button?: MouseButton;
  element_id?: string;
}
interface ActionDoubleClick {
  type: 'double_click';
  x: number;
  y: number;
  element_id?: string;
}
interface ActionRightClick {
  type: 'right_click';
  x: number;
  y: number;
}
interface ActionMoveMouse {
  type: 'move_mouse';
  x: number;
  y: number;
}
interface ActionTypeText {
  type: 'type_text';
  text: string;
  element_id?: string;
}
interface ActionPressKeys {
  type: 'press_keys';
  keys: string[];
}
interface ActionScroll {
  type: 'scroll';
  x: number;
  y: number;
  dx: number;
  dy: number;
}
interface ActionWait {
  type: 'wait';
  ms: number;
}
interface ActionDone {
  type: 'done';
  summary: string;
}
interface ActionFail {
  type: 'fail';
  reason: string;
}

type Action =
  | ActionClick
  | ActionDoubleClick
  | ActionRightClick
  | ActionMoveMouse
  | ActionTypeText
  | ActionPressKeys
  | ActionScroll
  | ActionWait
  | ActionDone
  | ActionFail;

interface AgentEventState { kind: 'state'; state: AgentState }
interface AgentEventStream { kind: 'stream'; text: string }
interface AgentEventPlan { kind: 'plan'; plan: unknown }
interface AgentEventStepStart { kind: 'step_start'; step_id: number; intent: string }
interface AgentEventStepEnd { kind: 'step_end'; step_id: number; status: string; detail: string }
interface AgentEventActionRequest {
  kind: 'action_request';
  request_id: string;
  action: Action;
  risk: RiskLevel;
  reasons: string[];
  screenshot_png_b64?: string | null;
  app?: string | null;
}
interface AgentEventPermissionRequest {
  kind: 'permission_request';
  request_id: string;
  capability: Capability;
  reason: string;
  risk: RiskLevel;
}
interface AgentEventConsentResolved {
  kind: 'consent_resolved';
  request_id: string;
  approved: boolean;
}
interface AgentEventUsage { kind: 'usage'; model: string; usage: unknown; cost_usd: number }
interface AgentEventGuardAlert { kind: 'guard_alert'; message: string; matched: string[] }
interface AgentEventLog { kind: 'log'; level: string; message: string }
interface AgentEventDone { kind: 'done'; summary: string }
interface AgentEventError { kind: 'error'; message: string }

type AgentEvent =
  | AgentEventState
  | AgentEventStream
  | AgentEventPlan
  | AgentEventStepStart
  | AgentEventStepEnd
  | AgentEventActionRequest
  | AgentEventPermissionRequest
  | AgentEventConsentResolved
  | AgentEventUsage
  | AgentEventGuardAlert
  | AgentEventLog
  | AgentEventDone
  | AgentEventError;

// ---------------------------------------------------------------------------
// Constants
// ---------------------------------------------------------------------------

const CAPABILITIES: Capability[] = [
  'screen_capture',
  'api_access',
  'mouse',
  'keyboard',
  'overlay',
];

const CAP_LABELS: Record<Capability, string> = {
  screen_capture: 'Ekran GÃ¶rÃ¼ntÃ¼sÃ¼',
  api_access: 'API EriÅŸimi',
  mouse: 'Fare KontrolÃ¼',
  keyboard: 'Klavye KontrolÃ¼',
  overlay: 'Overlay (Sanal Ä°mleÃ§)',
};

const RISK_LABELS: Record<RiskLevel, string> = {
  Low: 'DÃ¼ÅŸÃ¼k',
  Medium: 'Orta',
  High: 'YÃ¼ksek',
};

const STATE_LABELS: Record<AgentState, string> = {
  Idle: 'BoÅŸta',
  Planning: 'PlanlanÄ±yor',
  Executing: 'UygulanÄ±yor',
  Observing: 'GÃ¶zlemleniyor',
  AwaitingConsent: 'Onay Bekleniyor',
  Completed: 'TamamlandÄ±',
  Failed: 'BaÅŸarÄ±sÄ±z',
  Killed: 'Durduruldu',
};

const RISK_CLASS: Record<RiskLevel, string> = {
  Low: 'risk-low',
  Medium: 'risk-medium',
  High: 'risk-high',
};

const STATE_CLASS: Record<AgentState, string> = {
  Idle: 'state-idle',
  Planning: 'state-planning',
  Executing: 'state-executing',
  Observing: 'state-observing',
  AwaitingConsent: 'state-awaiting-consent',
  Completed: 'state-completed',
  Failed: 'state-failed',
  Killed: 'state-killed',
};

const OUTCOME_CLASS: Record<string, string> = {
  allowed: 'outcome-ok',
  ok: 'outcome-ok',
  denied: 'outcome-denied',
  blocked: 'outcome-blocked',
  error: 'outcome-error',
};

const CAP_RISK: Record<Capability, RiskLevel> = {
  screen_capture: 'High',
  api_access: 'Medium',
  mouse: 'Medium',
  keyboard: 'High',
  overlay: 'Low',
};

// ---------------------------------------------------------------------------
// App
// ---------------------------------------------------------------------------

export default function App() {
  const [state, setState] = useState<AgentStateSnapshot>({
    state: 'Idle',
    goal: '',
    current_step_id: undefined,
    kill_active: false,
  });
  const [grants, setGrants] = useState<Grant[]>([]);
  const [apiKeyPresent, setApiKeyPresent] = useState(false);
  const [apiKeyInput, setApiKeyInput] = useState('');
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [streamingText, setStreamingText] = useState('');
  const [inputValue, setInputValue] = useState('');
  const [goalValue, setGoalValue] = useState('');
  const [audit, setAudit] = useState<AuditEntry[]>([]);
  const [budget, setBudget] = useState<BudgetStatus | null>(null);
  const [settings, setSettings] = useState<RuntimeSettings | null>(null);
  const [consent, setConsent] = useState<{
    request_id: string;
    summary: string;
    risk: RiskLevel;
    kind: 'action' | 'permission';
  } | null>(null);
  const [loadingState, setLoadingState] = useState<Record<string, boolean>>({});

  const lastAssistantIdx = useRef<number | null>(null);

  // ------------------------------------------------------------------
  // Helpers
  // ------------------------------------------------------------------

  const setLoadingFlag = useCallback((key: string, val: boolean) => {
    setLoadingState((prev) => ({ ...prev, [key]: val }));
  }, []);

  const appendSystem = useCallback((text: string) => {
    setMessages((prev) => [...prev, { role: 'system', text }]);
  }, []);

  const appendUser = useCallback((text: string) => {
    setMessages((prev) => [...prev, { role: 'user', text } as ChatMessage]);
    lastAssistantIdx.current = null;
    setStreamingText('');
  }, []);

  const appendStream = useCallback((text: string) => {
    setStreamingText((prev) => prev + text);
    setMessages((prev) => {
      const next = [...prev];
      if (lastAssistantIdx.current === null) {
        next.push({ role: 'agent', text } as ChatMessage);
        lastAssistantIdx.current = next.length - 1;
      } else {
        const idx = lastAssistantIdx.current;
        next[idx] = { ...next[idx], text: next[idx].text + text };
      }
      return next;
    });
  }, []);

  const finalizeStream = useCallback(() => {
    setStreamingText('');
  }, []);

  // ------------------------------------------------------------------
  // Tauri commands
  // ------------------------------------------------------------------

  const fetchState = useCallback(async () => {
    try {
      const snap = await invoke<AgentStateSnapshot>('agent_state', {});
      setState(snap);
    } catch (e) {
      console.error('agent_state failed', e);
    }
  }, []);

  const fetchPermissions = useCallback(async () => {
    try {
      const g = await invoke<Grant[]>('agent_permissions', {});
      setGrants(g);
    } catch (e) {
      console.error('agent_permissions failed', e);
    }
  }, []);

  const fetchApiKeyPresent = useCallback(async () => {
    try {
      const present = await invoke<boolean>('agent_api_key_present', {});
      setApiKeyPresent(present);
    } catch (e) {
      console.error('agent_api_key_present failed', e);
    }
  }, []);

  const fetchAudit = useCallback(async () => {
    try {
      const entries = await invoke<AuditEntry[]>('agent_audit', { limit: 50 });
      setAudit(entries);
    } catch (e) {
      console.error('agent_audit failed', e);
    }
  }, []);

  const fetchBudget = useCallback(async () => {
    try {
      const b = await invoke<BudgetStatus>('agent_budget_status', {});
      setBudget(b);
    } catch (e) {
      console.error('agent_budget_status failed', e);
    }
  }, []);

  const fetchSettings = useCallback(async () => {
    try {
      const s = await invoke<RuntimeSettings>('agent_settings', {});
      setSettings(s);
    } catch (e) {
      console.error('agent_settings failed', e);
    }
  }, []);

  const startGoal = useCallback(async (goal: string) => {
    setLoadingFlag('start', true);
    try {
      const result = await invoke<string>('agent_start_goal', { goal });
      appendSystem(`Sunucu yanÄ±tÄ±: ${result}`);
    } catch (e) {
      appendSystem(`Hata: ${String(e)}`);
    } finally {
      setLoadingFlag('start', false);
    }
  }, [appendSystem]);

  const sendMessage = useCallback(async (text: string) => {
    appendUser(text);
    setLoadingFlag('send', true);
    try {
      const result = await invoke<string>('agent_send_message', { text });
      appendSystem(`YanÄ±t: ${result}`);
    } catch (e) {
      appendSystem(`Hata: ${String(e)}`);
    } finally {
      setLoadingFlag('send', false);
    }
  }, [appendUser, appendSystem]);

  const setPermission = useCallback(
    async (cap: Capability, enabled: boolean, remember: boolean) => {
      setLoadingFlag(`perm-${cap}`, true);
      try {
        const g = await invoke<Grant>('agent_set_permission', {
          capability: cap,
          enabled,
          remember,
        });
        setGrants((prev) =>
          prev.map((x) => (x.capability === cap ? g : x)),
        );
      } catch (e) {
        appendSystem(`Ä°zin hatasÄ± (${cap}): ${String(e)}`);
      } finally {
        setLoadingFlag(`perm-${cap}`, false);
      }
    },
    [appendSystem],
  );

  const handleSetApiKey = useCallback(async (key: string) => {
    setLoadingFlag('api-key', true);
    try {
      await invoke<void>('agent_set_api_key', { key });
      setApiKeyInput('');
      setApiKeyPresent(true);
      appendSystem('API anahtarÄ± kaydedildi.');
    } catch (e) {
      appendSystem(`API anahtarÄ± hatasÄ±: ${String(e)}`);
    } finally {
      setLoadingFlag('api-key', false);
    }
  }, [appendSystem]);

  const triggerKill = useCallback(async () => {
    setLoadingFlag('kill', true);
    try {
      await invoke<void>('agent_trigger_kill', { source: 'ui' });
      appendSystem('Kill switch tetiklendi (kaynak: ui).');
    } catch (e) {
      appendSystem(`Kill hatasÄ±: ${String(e)}`);
    } finally {
      setLoadingFlag('kill', false);
    }
  }, [appendSystem]);

  const resetKill = useCallback(async () => {
    setLoadingFlag('kill-reset', true);
    try {
      await invoke<void>('agent_reset_kill', {});
      appendSystem('Kill switch sÄ±fÄ±rlandÄ±.');
    } catch (e) {
      appendSystem(`SÄ±fÄ±rlama hatasÄ±: ${String(e)}`);
    } finally {
      setLoadingFlag('kill-reset', false);
    }
  }, [appendSystem]);

  const resolveConsent = useCallback(
    async (decision: ConsentDecision) => {
      if (!consent) return;
      setLoadingFlag('consent', true);
      try {
        await invoke<boolean>('agent_resolve_consent', {
          request_id: consent.request_id,
          decision,
        });
      } catch (e) {
        appendSystem(`Onay hatasÄ±: ${String(e)}`);
      } finally {
        setLoadingFlag('consent', false);
        setConsent(null);
      }
    },
    [consent, appendSystem],
  );

  // ------------------------------------------------------------------
  // Event listener
  // ------------------------------------------------------------------

  useEffect(() => {
    let unlistenFn: (() => void) | undefined;
    const init = async () => {
      unlistenFn = await listen<AgentEvent>('agent-event', (event) => {
        const ev = event.payload;
        switch (ev.kind) {
          case 'state':
            setState((prev) => ({ ...prev, state: ev.state }));
            break;
          case 'stream':
            appendStream(ev.text);
            break;
          case 'step_start':
            appendSystem(`AdÄ±m baÅŸlÄ±yor: ${ev.intent}`);
            break;
          case 'step_end':
            appendSystem(`AdÄ±m ${ev.step_id} bitti (${ev.status}): ${ev.detail}`);
            break;
          case 'done':
            appendSystem(`TamamlandÄ±: ${ev.summary}`);
            finalizeStream();
            break;
          case 'error':
            appendSystem(`Hata: ${ev.message}`);
            finalizeStream();
            break;
          case 'action_request': {
            const summary = describeAction(ev.action);
            setConsent({
              request_id: ev.request_id,
              summary,
              risk: ev.risk,
              kind: 'action',
            });
            break;
          }
          case 'permission_request': {
            setConsent({
              request_id: ev.request_id,
              summary: `${CAP_LABELS[ev.capability]} izni istendi: ${ev.reason}`,
              risk: ev.risk,
              kind: 'permission',
            });
            break;
          }
          case 'consent_resolved':
            appendSystem(ev.approved ? 'Onay verildi.' : 'Onay reddedildi.');
            setConsent(null);
            break;
          case 'log':
            appendSystem(`[${ev.level}] ${ev.message}`);
            break;
          default:
            break;
        }
      });
    };
    void init();
    return () => {
      if (unlistenFn) unlistenFn();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [appendStream, appendSystem, finalizeStream]);

  // ------------------------------------------------------------------
  // Initial load + polling
  // ------------------------------------------------------------------

  useEffect(() => {
    fetchState();
    fetchPermissions();
    fetchApiKeyPresent();
    fetchAudit();
    fetchBudget();
    fetchSettings();
    const t = setInterval(() => {
      fetchState();
      fetchPermissions();
      fetchAudit();
    }, 3000);
    return () => clearInterval(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [fetchState, fetchPermissions, fetchApiKeyPresent, fetchAudit, fetchBudget, fetchSettings]);

  // ------------------------------------------------------------------
  // Render
  // ------------------------------------------------------------------

  const isPermLoading = (cap: Capability) => !!loadingState[`perm-${cap}`];

  return (
    <div className="app">
      <header>
        <h1>TÃœBÄ°TAK Bilgisayar KullanÄ±cÄ±sÄ±</h1>
        <span className="chip">
          <span className={`dot ${state.kill_active ? '' : 'active'}`}></span>
          {STATE_LABELS[state.state]}
        </span>
      </header>

      <div className="main">
        {/* Sidebar */}
        <section className="panel sidebar">
          <div className="scroll">
            <h2>Durum</h2>
            <div className="card">
              <div className="label">
                <span className={`badge ${STATE_CLASS[state.state]}`}>
                  {STATE_LABELS[state.state]}
                </span>
              </div>
              {state.goal && <div className="small-note">Hedef: {state.goal}</div>}
              {state.kill_active && (
                <div className="small-note" style={{ color: 'var(--danger)' }}>
                  Kill switch etkin
                </div>
              )}
              <div className="goal-row" style={{ marginTop: 12 }}>
                <input
                  className="input"
                  placeholder="Hedef girin (Ã¶rn. not defteri aÃ§)"
                  value={goalValue}
                  onChange={(e) => setGoalValue(e.target.value)}
                />
                <button
                  className="btn"
                  onClick={() => {
                    if (goalValue.trim()) {
                      startGoal(goalValue);
                      setGoalValue('');
                    }
                  }}
                  disabled={loadingState['start'] || !goalValue.trim()}
                >
                  BaÅŸlat
                </button>
              </div>
            </div>

            <h2>API AnahtarÄ± (NIM)</h2>
            <div className="card">
              <div className="label">
                <span className={`badge ${apiKeyPresent ? 'state-idle' : 'state-failed'}`}>
                  {apiKeyPresent ? 'Anahtar mevcut' : 'Anahtar yok'}
                </span>
              </div>
              <div className="row">
                <input
                  className="input"
                  type="password"
                  placeholder="NIM API anahtarÄ±"
                  value={apiKeyInput}
                  onChange={(e) => setApiKeyInput(e.target.value)}
                />
                <button
                  className="btn small secondary"
                  onClick={() => handleSetApiKey(apiKeyInput)}
                  disabled={!apiKeyInput || loadingState['api-key']}
                >
                  Kaydet
                </button>
              </div>
              {loadingState['api-key'] && <span className="small-note">Kaydediliyorâ€¦</span>}
            </div>

            <h2>Ä°zinler</h2>
            <div className="card">
              {CAPABILITIES.map((cap) => {
                const g = grants.find((x) => x.capability === cap);
                const enabled = g?.enabled ?? false;
                const risk = g?.risk ?? CAP_RISK[cap];
                return (
                  <div
                    key={cap}
                    className="label"
                    style={{
                      marginBottom: 8,
                      padding: 8,
                      borderRadius: 8,
                      border: `1px solid ${enabled ? 'var(--accent)' : 'transparent'}`,
                    }}
                  >
                    <input
                      type="checkbox"
                      checked={enabled}
                      onChange={() => setPermission(cap, !enabled, true)}
                      disabled={isPermLoading(cap)}
                    />
                    <span>{CAP_LABELS[cap]}</span>
                    <span className={`risk-badge ${RISK_CLASS[risk]}`}>
                      {RISK_LABELS[risk]}
                    </span>
                  </div>
                );
              })}
              {CAPABILITIES.some(isPermLoading) && <span className="small-note">GÃ¼ncelleniyorâ€¦</span>}
            </div>

            <h2>Kill Switch</h2>
            <div className="card">
              <div className="row" style={{ gap: 6 }}>
                <button
                  className="btn danger small"
                  onClick={triggerKill}
                  disabled={loadingState['kill']}
                >
                  Durdur (Kill Switch)
                </button>
                <button
                  className="btn secondary small"
                  onClick={resetKill}
                  disabled={loadingState['kill-reset']}
                >
                  SÄ±fÄ±rla
                </button>
              </div>
            </div>

            <h2>BÃ¼tÃ§e</h2>
            <div className="card">
              {budget ? (
                <div className="small-note">
                  GÃ¼nlÃ¼k: ${budget.daily_spent_usd.toFixed(4)} /{' '}
                  {budget.daily_limit_usd > 0 ? budget.daily_limit_usd : 'âˆ'} <br />
                  AylÄ±k: ${budget.monthly_spent_usd.toFixed(4)} /{' '}
                  {budget.monthly_limit_usd > 0 ? budget.monthly_limit_usd : 'âˆ'} <br />
                  Token (gÃ¼n): {budget.daily_tokens}
                </div>
              ) : (
                <span className="small-note">YÃ¼kleniyorâ€¦</span>
              )}
            </div>

            <h2>Ayarlar</h2>
            <div className="card">
              {settings ? (
                <div className="small-note">
                  Model: {settings.model} <br />
                  Guard LLM: {settings.guard_llm_enabled ? 'AÃ§Ä±k' : 'KapalÄ±'}
                </div>
              ) : (
                <span className="small-note">YÃ¼kleniyorâ€¦</span>
              )}
            </div>
          </div>
        </section>

        {/* Main panel: chat + audit */}
        <section className="panel main-panel">
          <div className="chat">
            <div className="messages">
              {messages.map((m, i) => {
                if (m.role === 'system') {
                  return (
                    <div key={i} className="msg system">
                      {m.text}
                    </div>
                  );
                }
                const showStreaming =
                  m.role === 'agent' &&
                  streamingText &&
                  i === messages.length - 1 &&
                  lastAssistantIdx.current === i;
                return (
                  <div key={i} className={`msg ${m.role}`}>
                    {showStreaming ? streamingText : m.text}
                  </div>
                );
              })}
              {streamingText && lastAssistantIdx.current === null && (
                <div className="msg agent">{streamingText}</div>
              )}
            </div>
            <div className="composer">
              <input
                className="input"
                placeholder="Mesaj yazÄ±nâ€¦"
                value={inputValue}
                onChange={(e) => setInputValue(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    if (inputValue.trim()) {
                      sendMessage(inputValue);
                      setInputValue('');
                    }
                  }
                }}
              />
              <button
                className="btn"
                onClick={() => {
                  if (inputValue.trim()) {
                    sendMessage(inputValue);
                    setInputValue('');
                  }
                }}
                disabled={loadingState['send']}
              >
                GÃ¶nder
              </button>
            </div>
          </div>

          <div
            className="panel"
            style={{
              borderLeft: '1px solid var(--border)',
              borderRight: 'none',
              height: '40%',
              display: 'flex',
              flexDirection: 'column',
            }}
          >
            <div
              style={{
                padding: '14px 18px',
                borderBottom: '1px solid var(--border)',
                background: '#10141b',
              }}
            >
              <h2
                style={{
                  margin: 0,
                  fontSize: '14px',
                  textTransform: 'uppercase',
                  letterSpacing: '0.8px',
                  color: 'var(--muted)',
                }}
              >
                Denetim GÃ¼nlÃ¼ÄŸÃ¼
              </h2>
            </div>
            <div className="scroll" style={{ flex: 1 }}>
              <table className="audit-table">
                <thead>
                  <tr>
                    <th>Zaman</th>
                    <th>Olay</th>
                    <th>SonuÃ§</th>
                    <th>Detay</th>
                  </tr>
                </thead>
                <tbody>
                  {audit.map((e) => (
                    <tr key={`${e.ts_ms}-${e.event}-${e.detail}`}>
                      <td className="mono">
                        {new Date(e.ts_ms).toLocaleTimeString('tr-TR')}
                      </td>
                      <td className="mono">{e.event}</td>
                      <td className={`mono ${OUTCOME_CLASS[e.outcome] || ''}`}>
                        {e.outcome}
                      </td>
                      <td className="mono">{e.detail}</td>
                    </tr>
                  ))}
                  {audit.length === 0 && (
                    <tr>
                      <td colSpan={4} className="mono" style={{ color: 'var(--muted)', textAlign: 'center' }}>
                        KayÄ±t yok
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </section>
      </div>

      {/* Consent modal */}
      {consent && (
        <div className="modal-backdrop">
          <div className="modal">
            <h3>Eylem OnayÄ± Gerekli</h3>
            <p>{consent.summary}</p>
            <span className={`risk-badge ${RISK_CLASS[consent.risk]}`}>
              Risk: {RISK_LABELS[consent.risk]}
            </span>
            <div className="actions">
              <button
                className="btn secondary small"
                onClick={() => resolveConsent('reject')}
                disabled={loadingState['consent']}
              >
                Reddet
              </button>
              <button
                className="btn small"
                onClick={() => resolveConsent('approve')}
                disabled={loadingState['consent']}
              >
                Onayla
              </button>
              <button
                className="btn small"
                onClick={() => resolveConsent('approve_always')}
                disabled={loadingState['consent']}
              >
                Oturum iÃ§in hatÄ±rla
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

// ---------------------------------------------------------------------------
// Helpers (module level)
// ---------------------------------------------------------------------------

function describeAction(action: Action): string {
  switch (action.type) {
    case 'click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna ${action.button ?? 'Left'} tÄ±kla`;
    case 'double_click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna Ã§ift tÄ±kla`;
    case 'right_click':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna saÄŸ tÄ±kla`;
    case 'move_mouse':
      return `Ä°mleci (${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumuna taÅŸÄ±`;
    case 'type_text':
      return `Metin yaz: "${action.text.slice(0, 60)}${action.text.length > 60 ? 'â€¦' : ''}"`;
    case 'press_keys':
      return `TuÅŸ kombinasyonu: ${action.keys.join('+')}`;
    case 'scroll':
      return `(${action.x.toFixed(0)}, ${action.y.toFixed(0)}) konumunda kaydÄ±r (dx=${action.dx}, dy=${action.dy})`;
    case 'wait':
      return `${action.ms} ms bekle`;
    case 'done':
      return `GÃ¶rev tamamlandÄ±: ${action.summary}`;
    case 'fail':
      return `GÃ¶rev baÅŸarÄ±sÄ±z: ${action.reason}`;
    default:
      return 'Bilinmeyen eylem';
  }
}

