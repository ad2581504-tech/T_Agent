"""Seçilen ekranları modellere sorar; yanıtları bench/results/h2-kayitli/yanitlar.jsonl'a yazar (kaldığı yerden sürer). Anahtar yazdırılmaz."""
import base64, json, os, re, subprocess, sys, time, urllib.error, urllib.request
from concurrent.futures import ThreadPoolExecutor

MODELLER = ["deepseek-v4.1-flash", "gemma-4-31b", "qwen3-vl-30b"]
CIKTI = "bench/results/h2-kayitli/yanitlar.jsonl"
rs = open("agent-core/src/verifier.rs", encoding="utf-8").read()
ham = re.search(r'fn system_prompt\(\) -> &\'static str \{\s*"(.*?)"\n    \}', rs, re.S)[1]
YONERGE = re.sub(r"\\\n", "", ham).replace("\\n", "\n").replace('\\"', '"')


def karar(ham):
    """Uygulamadaki gibi: ilk geçerli JSON nesnesi; yoksa None (onaylanmadı sayılır)."""
    for m in re.finditer(r"\{", ham):
        try: d = json.JSONDecoder().raw_decode(ham[m.start():])[0]
        except ValueError: continue
        if isinstance(d, dict) and isinstance(d.get("verified"), bool): return d["verified"]
    return None


def sor(o, model):
    png = subprocess.run(["git", "show", f"origin/{o['dal']}:{o['yol']}"], capture_output=True, check=True).stdout
    govde = {"model": model, "temperature": 0, "max_tokens": 512, "response_format": {"type": "json_object"}, "messages": [
        {"role": "system", "content": YONERGE},
        {"role": "user", "content": [
            {"type": "text", "text": f"GÖREV:\n{o['metin']}\n\nEkran öğe listesi yok.\n\nKararını JSON olarak ver."},
            {"type": "image_url", "image_url": {"url": "data:image/png;base64," + base64.b64encode(png).decode()}}]}]}
    hata = ""
    for i in range(6):
        t = time.time()
        try:
            req = urllib.request.Request("https://evren-llmapi.ssyz.org.tr/v1/chat/completions", json.dumps(govde).encode(),
                                         {"Authorization": "Bearer " + os.environ["EVREN_API_KEY"].strip(), "Content-Type": "application/json"})
            d = json.load(urllib.request.urlopen(req, timeout=120))
            ham = d["choices"][0]["message"].get("content") or ""; u = d.get("usage") or {}
            return {"yol": o["yol"], "model": model, "cozen": (u.get("evren") or {}).get("resolved_model") or d.get("model"), "onay": karar(ham),
                    "ham": ham[:600], "sn": round(time.time() - t, 2), "girdi": u.get("prompt_tokens"), "cikti": u.get("completion_tokens"), "deneme": i + 1}
        except urllib.error.HTTPError as e: hata = f"HTTP {e.code} {e.read()[:150]!r}"
        except Exception as e: hata = repr(e)[:150]
        time.sleep(5 * (i + 1))
    return {"yol": o["yol"], "model": model, "hata": hata}


if __name__ == "__main__":
    assert karar('x {"a":1} {"verified":false}') is False and karar("yok") is None and YONERGE.startswith("Sen bir") and '{"verified":true|false' in YONERGE
    if len(sys.argv) > 1: print(YONERGE); sys.exit()
    os.makedirs(os.path.dirname(CIKTI), exist_ok=True); bitti = set()
    if os.path.exists(CIKTI):
        bitti = {(r["yol"], r["model"]) for r in map(json.loads, open(CIKTI, encoding="utf-8")) if "hata" not in r}
    isler = [(o, m) for o in json.load(open("bench/h2-kayitli/secim.json", encoding="utf-8")) for m in MODELLER if (o["yol"], m) not in bitti]
    with open(CIKTI, "a", encoding="utf-8") as f, ThreadPoolExecutor(2) as p:
        for n, r in enumerate(p.map(lambda x: sor(*x), isler), 1):
            f.write(json.dumps(r, ensure_ascii=False) + "\n"); f.flush()
            if n % 30 == 0 or "hata" in r: print(n, "/", len(isler), r["model"], r.get("hata", r.get("sn")), flush=True)
