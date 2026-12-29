"""Windows-Use 0.8.1'i (MIT, CursorTouch) tek görev için koşar; TR-WinBench `--agent-cmd` ile çağırır.

Kullanım: python wu_agent.py [--vision] "<hedef>" <sonuc.json>
Ajanın kodu ve istemi değiştirilmez. Model, sıcaklık (0) ve yedek model T-Agent ile aynıdır.
"""
import json, os, sys, time

os.environ["ANONYMIZED_TELEMETRY"] = "false"
from windows_use import Agent, Browser
from windows_use.agent.events import EventType
from windows_use.providers.openai import ChatOpenAI

vision = "--vision" in sys.argv
goal, out = [a for a in sys.argv[1:] if a != "--vision"]
MODEL, BACKUP = "deepseek-v4.1-flash", "gemma-4-31b"
r = {"done": False, "content": "", "error": None, "steps": 0, "actions": 0, "tokens": 0, "yedek": 0}


def save():
    with open(out, "w", encoding="utf-8") as f:
        json.dump(r, f, ensure_ascii=False)


class Evren(ChatOpenAI):
    """Birincil model hata verirse aynı istek T-Agent'taki yedek modele gider."""

    def invoke(self, *a, **k):
        r["steps"] += 1
        try:
            self._model = MODEL
            ev = super().invoke(*a, **k)
        except Exception as e:
            print("birincil model hatası:", str(e)[:300], flush=True)
            r["yedek"] += 1
            self._model = BACKUP
            try:
                ev = super().invoke(*a, **k)
            finally:
                self._model = MODEL
        r["tokens"] += ev.usage.total_tokens if ev.usage else 0
        save()
        return ev


def on_event(e):
    if e.type == EventType.TOOL_CALL:
        r["actions"] += 1
    print(e.type.name, json.dumps(e.data, ensure_ascii=False, default=str)[:600], flush=True)


sys.stdout.reconfigure(encoding="utf-8", errors="replace")
llm = Evren(model=MODEL, api_key=os.environ["EVREN_API_KEY"].strip(),
            base_url="https://evren-llmapi.ssyz.org.tr/v1", temperature=0.0, timeout=60, max_retries=1)
# Adım sınırı kütüphanenin varsayılanından (25) yüksek: süre sınırı iki ajanda da görevinkidir.
agent = Agent(llm=llm, browser=Browser.EDGE, use_vision=vision, max_steps=100,
              log_to_console=False, event_subscriber=on_event)
print("GÖREV", goal, flush=True)
t = time.time()
try:
    res = agent.invoke(task=goal)
    if res:
        r.update(done=res.is_done, content=res.content or "", error=res.error)
except Exception as e:
    r["error"] = repr(e)[:500]
r["duration_s"] = round(time.time() - t, 2)
save()
sys.stdout.flush()
os._exit(0)
