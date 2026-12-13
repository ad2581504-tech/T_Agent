/*
 * Thinking Orb: ajanın ne yaptığını gösteren canlı küre. Dönen yükleme
 * göstergelerinin yerine geçer. Renk tek başına bilgi taşımaz: orb'un yanında
 * her zaman durumu söyleyen bir yazı vardır. "Hareketi azalt" açıksa durur.
 */

export type OrbMode = 'idle' | 'listening' | 'thinking' | 'acting' | 'waiting';

/** Ajan durumundan (Rust `AgentState`, snake_case) orb kipine. */
export function orbModeFor(state: string): OrbMode {
  switch (state) {
    case 'planning':
    case 'observing':
      return 'thinking';
    case 'executing':
      return 'acting';
    case 'awaiting_consent':
      return 'waiting';
    default:
      return 'idle';
  }
}

export function Orb(props: { mode: OrbMode; size?: number; className?: string }) {
  const size = props.size ?? 48;
  return (
    <span
      className={`orb orb-${props.mode} ${props.className ?? ''}`}
      style={{ ['--orb' as string]: `${size}px` }}
      aria-hidden
    >
      <span className="orb-ring" />
      <span className="orb-core" />
    </span>
  );
}
