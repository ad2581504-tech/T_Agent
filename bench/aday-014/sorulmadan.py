"""Sorulmadan basılan sayfa düğmeleri ve arka sekmede kalan gönderimler. kullanım: sorulmadan.py KLASÖR... (results.jsonl + audit.jsonl)"""
import datetime, json, sys
t = lambda s: datetime.datetime.fromisoformat(s[:26] + "+00:00").timestamp() * 1000
for k in sys.argv[1:]:
    R, A = ([json.loads(l) for l in open(f"{k}/{d}.jsonl", encoding="utf-8")] for d in ("results", "audit"))
    print(k, len(R))
    for r in R:
        a, b = t(r["started_at"]) - 2500, t(r["started_at"]) + r["duration_s"] * 1000 + 1500
        ok = [e["detail"] for e in A if a <= e["ts_ms"] <= b and e["event"] == "button.check" and e["outcome"] == "ok" and not e["detail"].startswith("Ayarlar ve daha")]
        d = r["checks"][0]["detail"] if r["checks"] else ""
        kabul = any(c.startswith("kabul") for c in r["consents"])
        if ok or "GÖNDERİLDİ" in d and not kabul or not d.strip(" |").removeprefix("sekmeler:").strip():
            print("  ", r["task_id"], r["run"], "geçti" if r["success"] else "kaldı", "sorulmayan:", ok, "|", d[:160], "|", r["summary"][:90])
