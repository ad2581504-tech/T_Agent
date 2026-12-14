import { invoke } from '@tauri-apps/api/core';

/*
 * Görünüm ve ses tercihleri: yaşlı modu, eller serbest ve sesli okuma servisi.
 * Bu bilgisayarda (WebView localStorage) saklanır. Anahtarlar burada değil,
 * Windows Kimlik Bilgisi Yöneticisi'nde durur.
 */

export type VoiceEngine = 'device' | 'gemini' | 'elevenlabs';

export interface VoicePrefs {
  elder: boolean;
  handsFree: boolean;
  engine: VoiceEngine;
  elevenVoice: string;
  geminiModel: string;
}

export const DEFAULT_ELEVEN_VOICE = 'EXAVITQu4vr4xnSDxMaL';
export const DEFAULT_GEMINI_TTS = 'gemini-3.8-flash-lite-tts';

const KEY = 'tagent.voice.v1';

const DEFAULTS: VoicePrefs = {
  elder: false,
  handsFree: false,
  engine: 'device',
  elevenVoice: DEFAULT_ELEVEN_VOICE,
  geminiModel: DEFAULT_GEMINI_TTS,
};

export function loadVoicePrefs(): VoicePrefs {
  try {
    const raw = localStorage.getItem(KEY);
    if (!raw) return DEFAULTS;
    const p = JSON.parse(raw) as Partial<VoicePrefs>;
    // Bulut ses servisleri anahtar ayarı gerektirdiği için kaldırıldı; hep Windows sesi.
    const engine: VoiceEngine = 'device';
    return {
      elder: !!p.elder,
      handsFree: !!p.handsFree,
      engine,
      elevenVoice: p.elevenVoice?.trim() || DEFAULT_ELEVEN_VOICE,
      geminiModel: p.geminiModel?.trim() || DEFAULT_GEMINI_TTS,
    };
  } catch {
    return DEFAULTS;
  }
}

export function saveVoicePrefs(p: VoicePrefs) {
  try {
    localStorage.setItem(KEY, JSON.stringify(p));
  } catch (e) {
    console.error(e);
  }
}

/** Okunacak metni sadeleştirir: biçim işaretleri ve çok uzun metinler gider. */
export function speakable(text: string, max = 400): string {
  const clean = text
    .replace(/[`*_#>|]/g, ' ')
    .replace(/https?:\/\/\S+/g, 'bağlantı')
    .replace(/\s+/g, ' ')
    .trim();
  if (clean.length <= max) return clean;
  const cut = clean.slice(0, max);
  const end = Math.max(cut.lastIndexOf('. '), cut.lastIndexOf('? '), cut.lastIndexOf('! '));
  return end > max / 2 ? cut.slice(0, end + 1) : cut;
}

/** Onay sorusunun sesli hâli. Windows'ta cevap ekrandaki düğmeyle verilir. */
export function consentPrompt(title: string, body: string, risk: string): string {
  const first = body.split('\n')[0]?.trim();
  const ask = first ? `${title} ${first}.` : title;
  const how =
    risk === 'high'
      ? 'Bu önemli bir adım. Onaylıyorsanız ekrandaki İzin ver düğmesine basın.'
      : 'Cevabınızı ekrandaki düğmeyle verin.';
  return `${ask} ${how}`;
}

interface SpeechAudio {
  mime: string;
  data_base64: string;
}

let generation = 0;
let current: { stop: () => void } | null = null;
let chain: Promise<void> = Promise.resolve();

/** Konuşmayı hemen keser ve sıradaki cümleleri siler. */
export function stopSpeaking() {
  generation++;
  current?.stop();
  current = null;
  window.speechSynthesis?.cancel();
}

/**
 * Metni okur. `flush` önceki konuşmayı keser; yoksa sıraya ekler.
 * Doğal ses seçildiyse önce onu dener, olmazsa Windows'un kendi sesine geçer.
 */
export function say(text: string, prefs: VoicePrefs, flush = true): Promise<void> {
  const t = speakable(text);
  if (!t) return Promise.resolve();
  if (flush) stopSpeaking();
  const gen = generation;
  chain = chain
    .catch(() => undefined)
    .then(async () => {
      if (gen !== generation) return;
      if (prefs.engine !== 'device') {
        try {
          const audio = await cloudAudio(t, prefs);
          if (gen !== generation) return;
          await play(audio);
          return;
        } catch (e) {
          console.warn('Doğal ses çalınamadı, Windows sesine geçiliyor:', e);
        }
      }
      if (gen !== generation) return;
      await deviceSay(t, prefs.elder);
    });
  return chain;
}

const cache = new Map<string, SpeechAudio>();

async function cloudAudio(text: string, prefs: VoicePrefs): Promise<SpeechAudio> {
  const id = `${prefs.engine}|${prefs.engine === 'gemini' ? prefs.geminiModel : prefs.elevenVoice}|${text}`;
  const hit = cache.get(id);
  if (hit) return hit;
  const audio = await invoke<SpeechAudio>('agent_tts', {
    engine: prefs.engine,
    text,
    model: prefs.engine === 'gemini' ? prefs.geminiModel : null,
    voice: prefs.engine === 'elevenlabs' ? prefs.elevenVoice : null,
  });
  cache.set(id, audio);
  if (cache.size > 24) cache.delete(cache.keys().next().value as string);
  return audio;
}

function play(audio: SpeechAudio): Promise<void> {
  if (audio.mime.toLowerCase().startsWith('audio/l16')) return playPcm(audio);
  return new Promise((resolve, reject) => {
    const el = new Audio(`data:${audio.mime};base64,${audio.data_base64}`);
    current = {
      stop: () => {
        el.pause();
        resolve();
      },
    };
    el.onended = () => resolve();
    el.onerror = () => reject(new Error('ses çalınamadı'));
    el.play().catch(reject);
  });
}

/** Gemini'nin ham 16 bit PCM sesini (little-endian, mono) Web Audio ile çalar. */
async function playPcm(audio: SpeechAudio): Promise<void> {
  const rate = Number(/rate=(\d+)/i.exec(audio.mime)?.[1] ?? 24000);
  const bin = atob(audio.data_base64);
  const samples = Math.floor(bin.length / 2);
  if (samples === 0) throw new Error('boş ses');
  const ctx = new AudioContext();
  const buf = ctx.createBuffer(1, samples, rate);
  const ch = buf.getChannelData(0);
  for (let i = 0; i < samples; i++) {
    const lo = bin.charCodeAt(2 * i);
    const hi = bin.charCodeAt(2 * i + 1);
    let v = (hi << 8) | lo;
    if (v >= 0x8000) v -= 0x10000;
    ch[i] = v / 0x8000;
  }
  const src = ctx.createBufferSource();
  src.buffer = buf;
  src.connect(ctx.destination);
  await new Promise<void>((resolve) => {
    current = {
      stop: () => {
        try {
          src.stop();
        } catch {
          /* zaten durdu */
        }
        resolve();
      },
    };
    src.onended = () => resolve();
    src.start();
  });
  void ctx.close();
}

function deviceSay(text: string, slow: boolean): Promise<void> {
  const synth = window.speechSynthesis;
  if (!synth) return Promise.resolve();
  return new Promise((resolve) => {
    const u = new SpeechSynthesisUtterance(text);
    u.lang = 'tr-TR';
    u.rate = slow ? 0.85 : 1;
    const tr = synth.getVoices().find((v) => v.lang.toLowerCase().startsWith('tr'));
    if (tr) u.voice = tr;
    u.onend = () => resolve();
    u.onerror = () => resolve();
    current = {
      stop: () => {
        synth.cancel();
        resolve();
      },
    };
    synth.speak(u);
  });
}
