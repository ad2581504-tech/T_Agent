/*
 * Yüzen görev kutusu (pencere etiketi "kutu"). Görev ana ekrandan başlayınca
 * ekranın üst ortasında açılır; DeskDive'daki "Ask DeskDive to do something…"
 * hapının T-Agent karşılığıdır. Kullanıcı buraya yazarak çalışan göreve ek
 * talimat verir ya da görev bitince aynı sohbette yeni istek yazar; riskli
 * eylem onayları, elle müdahale duraklaması ve durdurma da buradan yapılır.
 * Pencere ekran görüntüsünden gizlenir (model kutuyu görmez).
 */
import { useEffect, useRef, useState } from 'react';
import { invoke } from '@tauri-apps/api/core';
import { listen } from '@tauri-apps/api/event';
import { getCurrentWindow, LogicalSize } from '@tauri-apps/api/window';

type Phase = 'working' | 'consent' | 'paused' | 'done' | 'failed' | 'stopped' | 'idle';

interface Consent {
  requestId: string;
  title: string;
  detail: string;
}

type BoxEvent =
  | { kind: 'state'; state: string }
  | { kind: 'step_start'; step_id: number; intent: string }
  | { kind: 'say'; text: string }
  | { kind: 'paused'; reason: string }
  | { kind: 'resumed' }
  | { kind: 'action_request'; request_id: string; reasons: string[] }
  | { kind: 'permission_request'; request_id: string; reason: string }
  | { kind: 'guard_consent_request'; request_id: string; message: string }
  | { kind: 'consent_resolved'; request_id: string }
  | { kind: 'done'; summary: string }
  | { kind: 'error'; message: string };

const PHASE_LABEL: Record<Phase, string> = {
  working: 'Çalışıyor',
  consent: 'Onayınız gerekiyor',
  paused: 'Duraklatıldı',
  done: 'Bitti',
  failed: 'Yapılamadı',
  stopped: 'Durduruldu',
  idle: 'Hazır',
};

const BASE_H = 84;
const CONSENT_H = 168;

export default function FloatingBox() {
  const [phase, setPhase] = useState<Phase>('working');
  const [line, setLine] = useState('Ekrana bakıyorum…');
  const [consent, setConsent] = useState<Consent | null>(null);
  const [text, setText] = useState('');
  const lastIntent = useRef('');
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    document.documentElement.classList.add('kutu-root');
    const un = listen<BoxEvent>('agent-event', ({ payload: ev }) => {
      switch (ev.kind) {
        case 'state':
          if (['planning', 'observing', 'executing'].includes(ev.state)) {
            setPhase((p) => (p === 'paused' || p === 'consent' ? p : 'working'));
          }
          if (ev.state === 'killed') setPhase('stopped');
          break;
        case 'step_start':
          lastIntent.current = ev.intent;
          setLine(ev.intent);
          break;
        case 'say':
          setLine(ev.text);
          break;
        case 'paused':
          setPhase('paused');
          setLine(ev.reason);
          break;
        case 'resumed':
          setPhase('working');
          setLine('Devam ediyorum…');
          break;
        case 'action_request':
          setConsent({
            requestId: ev.request_id,
            title: lastIntent.current || 'Riskli bir eylem',
            detail: ev.reasons.join(' · '),
          });
          setPhase('consent');
          break;
        case 'permission_request':
          setConsent({ requestId: ev.request_id, title: 'İzin gerekiyor', detail: ev.reason });
          setPhase('consent');
          break;
        case 'guard_consent_request':
          setConsent({
            requestId: ev.request_id,
            title: 'Ekranda şüpheli bir talimat var',
            detail: ev.message,
          });
          setPhase('consent');
          break;
        case 'consent_resolved':
          setConsent((c) => (c && c.requestId === ev.request_id ? null : c));
          setPhase((p) => (p === 'consent' ? 'working' : p));
          break;
        case 'done':
          setPhase('done');
          setLine(ev.summary);
          setConsent(null);
          break;
        case 'error':
          setPhase('failed');
          setLine(ev.message);
          setConsent(null);
          break;
      }
    });
    return () => {
      void un.then((f) => f());
    };
  }, []);

  // Onay kartı açıkken kutu büyür.
  useEffect(() => {
    void getCurrentWindow()
      .setSize(new LogicalSize(640, consent ? CONSENT_H : BASE_H))
      .catch(() => undefined);
  }, [consent]);

  const busy = phase === 'working' || phase === 'consent' || phase === 'paused';

  async function send() {
    const t = text.trim();
    if (!t) return;
    setText('');
    const wasStopped = phase === 'stopped';
    setLine(busy ? `Eklendi: ${t}` : t);
    setPhase('working');
    try {
      if (wasStopped) await invoke('agent_reset_kill');
      await invoke<string>('agent_follow_up', { text: t });
    } catch (e) {
      setPhase('failed');
      setLine(String(e));
    }
  }

  async function decide(decision: 'approve' | 'reject') {
    if (!consent) return;
    const id = consent.requestId;
    setConsent(null);
    setPhase('working');
    await invoke('agent_resolve_consent', { requestId: id, decision }).catch(() => undefined);
  }

  async function stop() {
    setConsent(null);
    setPhase('stopped');
    setLine('Durduruldu. Yeni bir istek yazabilirsiniz.');
    await invoke('agent_trigger_kill', { source: 'kutu' }).catch(() => undefined);
  }

  return (
    <div className={`kutu is-${phase}`}>
      <div className="kutu-row">
        <div className="kutu-status" data-tauri-drag-region title="Sürükleyerek taşıyın">
          <span className="kutu-dot" aria-hidden="true" />
          <span className="kutu-label" data-tauri-drag-region>
            {PHASE_LABEL[phase]}
          </span>
        </div>
        <form
          className="kutu-form"
          onSubmit={(e) => {
            e.preventDefault();
            void send();
          }}
        >
          <input
            ref={input}
            className="kutu-input"
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={busy ? 'Eklemek istediğinizi yazın…' : "T-Agent'a ne yapmasını istediğinizi yazın…"}
            aria-label="T-Agent'a istek yazın"
            autoComplete="off"
          />
        </form>
        {phase === 'paused' && (
          <button className="kutu-btn kutu-btn-light" onClick={() => void invoke('agent_resume')}>
            Devam
          </button>
        )}
        {busy ? (
          <button className="kutu-btn kutu-btn-stop" onClick={() => void stop()}>
            Durdur
          </button>
        ) : (
          <button
            className="kutu-btn kutu-btn-ghost"
            aria-label="Kutuyu kapat"
            title="Kapat ve ana pencereye dön"
            onClick={() => void invoke('agent_close_box')}
          >
            ✕
          </button>
        )}
      </div>
      <div className="kutu-line" aria-live="polite" title={line}>
        {line}
      </div>
      {consent && (
        <div className="kutu-consent" role="alertdialog" aria-label="Onay isteği">
          <div className="kutu-consent-text">
            <strong>{consent.title}</strong>
            <span>{consent.detail}</span>
          </div>
          <div className="kutu-consent-actions">
            <button className="kutu-btn kutu-btn-light" onClick={() => void decide('approve')}>
              Onayla
            </button>
            <button className="kutu-btn kutu-btn-dark" onClick={() => void decide('reject')}>
              Vazgeç
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
