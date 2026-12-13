/*
 * Thinking Orbs (thinkingorbs.com, @yogesharc/thinking-orbs, MIT): ajanın ne yaptığını
 * gösteren canlı küre. Dönen yükleme göstergelerinin yerine geçer. Renk tek başına
 * bilgi taşımaz: orb'un yanında her zaman durumu söyleyen bir yazı vardır.
 * Kütüphane "hareketi azalt" açıksa orb'u kendisi durdurur.
 */
import { Orb as ThinkingOrb, type OrbState } from '@yogesharc/thinking-orbs';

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

// Kütüphanedeki karşılıkları: düşünmek = reasoning, fare/klavye işi = using, dinlemek = searching.
const STATE: Record<OrbMode, OrbState> = {
  idle: 'idle',
  listening: 'searching',
  thinking: 'reasoning',
  acting: 'using',
  waiting: 'waiting',
};

export function Orb(props: { mode: OrbMode; size?: number; className?: string }) {
  return (
    <ThinkingOrb
      state={STATE[props.mode]}
      size={props.size ?? 48}
      className={`orb orb-${props.mode} ${props.className ?? ''}`}
    />
  );
}
