"""EVREN model ölçümü: dalış motorunun gerçek istemi (agent-core/src/prompts/dive_v2.txt) ve
20 gerçek masaüstü ekranıyla (GroundCUA, MIT; öğe adları ve kutuları etiketli).

Her model için: ilk jeton, toplam süre, girdi/görüntü/önbellek jetonu, çıktı jetonu, şemaya uyma
ve doğru öğe kimliğini seçme oranı. Varyantlar: 960 px JPEG + liste, yalnız liste, 1280 px PNG + liste.
Ayrıca `response_format: json_object` kabul ediliyor mu denenir. Anahtar asla yazdırılmaz.
"""
import base64, io, json, os, random, re, statistics, sys, time, urllib.error, urllib.request
from concurrent.futures import ThreadPoolExecutor

from PIL import Image

BASE = "https://evren-llmapi.ssyz.org.tr/v1"
KEY = os.environ["EVREN_API_KEY"].strip()
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SYSTEM = open(os.path.join(ROOT, "agent-core/src/prompts/dive_v2.txt"), encoding="utf-8").read().strip()
N_SCREENS = int(os.environ.get("N_SCREENS", "20"))
SKIP = {"", "cursor", "image", "icon"}
ROLE = {"button": "btn", "menu": "menu", "input": "edit", "text": "text", "link": "link", "tab": "tab"}


def http(method, path, body=None, timeout=120):
    req = urllib.request.Request(BASE + path, method=method,
                                 data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Authorization": f"Bearer {KEY}", "Content-Type": "application/json"})
    return urllib.request.urlopen(req, timeout=timeout)


def screens():
    from huggingface_hub import HfApi, hf_hub_download
    repo = "ServiceNow/GroundCUA"
    files = [f[5:-5] for f in HfApi().list_repo_files(repo, repo_type="dataset")
             if f.startswith("data/") and f.endswith(".json")]
    r = random.Random(7)
    r.shuffle(files)
    out = []
    for rel in files:
        if len(out) >= N_SCREENS:
            break
        try:
            ann = json.load(open(hf_hub_download(repo, f"data/{rel}.json", repo_type="dataset")))
            im = Image.open(hf_hub_download(repo, f"images/{rel}.png", repo_type="dataset")).convert("RGB")
        except Exception as e:
            print("atlandı", rel, str(e)[:60]); continue
        seen, els = {}, []
        for e in ann:
            t = (e.get("text") or "").strip()
            if t.lower() in SKIP or len(t) > 50:
                continue
            seen[t.lower()] = seen.get(t.lower(), 0) + 1
            els.append((t, (e.get("category") or "element").lower(), e["bbox"]))
        els = [e for e in els if seen[e[0].lower()] == 1]
        if len(els) < 6:
            continue
        r.shuffle(els)
        els = sorted(els[:40], key=lambda e: (round(e[2][1] / 20), e[2][0]))
        target = r.randrange(len(els))
        lines = "\n".join(f"{i + 1}|{ROLE.get(c.split()[0], c[:6])}|{t}|" for i, (t, c, _) in enumerate(els))
        out.append({"rel": rel, "im": im, "lines": lines, "target": target + 1, "label": els[target][0]})
    print(f"{len(out)} ekran hazır")
    return out


def encode(im, width, fmt):
    s = min(1.0, width / im.width)
    small = im.resize((round(im.width * s), round(im.height * s)), Image.BILINEAR) if s < 1 else im
    buf = io.BytesIO()
    if fmt == "jpeg":
        small.save(buf, "JPEG", quality=70)
    else:
        small.save(buf, "PNG")
    return f"data:image/{fmt};base64," + base64.b64encode(buf.getvalue()).decode()


def ask(model, scr, variant, response_format=False):
    goal = f'"{scr["label"]}" öğesine tıkla'
    text = f"UYGULAMA: {scr['rel'].split('/')[0]}\nEKRAN (id|tür|ad|değer):\n{scr['lines']}"
    user = [{"type": "text", "text": text}]
    if variant != "liste":
        width, fmt = (960, "jpeg") if variant == "960jpeg" else (1280, "png")
        user.append({"type": "image_url", "image_url": {"url": encode(scr["im"], width, fmt)}})
    body = {"model": model, "stream": True, "stream_options": {"include_usage": True},
            "temperature": 0, "max_tokens": 160,
            "messages": [{"role": "system", "content": SYSTEM},
                         {"role": "user", "content": f"GÖREV: {goal}"},
                         {"role": "user", "content": user}]}
    if response_format:
        body["response_format"] = {"type": "json_object"}
    t0 = time.time(); first = None; out = ""; usage = {}
    try:
        with http("POST", "/chat/completions", body) as r:
            for line in r:
                line = line.decode(errors="replace").strip()
                if not line.startswith("data:") or line.endswith("[DONE]"):
                    continue
                try:
                    obj = json.loads(line[5:])
                except Exception:
                    continue
                if obj.get("usage"):
                    usage = obj["usage"]
                for ch in obj.get("choices") or []:
                    piece = (ch.get("delta") or {}).get("content") or ""
                    if piece and first is None:
                        first = time.time() - t0
                    out += piece
    except urllib.error.HTTPError as e:
        return {"err": f"HTTP {e.code} {e.read()[:120]!r}"}
    except Exception as e:
        return {"err": repr(e)[:100]}
    total = time.time() - t0
    m = re.search(r"\{.*\}", out, re.S)
    reply = None
    if m:
        try:
            reply = json.loads(m.group(0))
        except Exception:
            pass
    schema = isinstance(reply, dict) and isinstance(reply.get("a"), list) and len(reply["a"]) <= 3
    first_act = reply["a"][0] if schema and reply["a"] and isinstance(reply["a"][0], dict) else {}
    pick = first_act.get("click")
    correct = str(pick).lstrip("#") == str(scr["target"])
    det = usage.get("prompt_tokens_details") or {}
    return {"first": first or total, "total": total, "prompt": usage.get("prompt_tokens", 0),
            "image": ((det.get("multimodal_tokens") or {}).get("image") or 0),
            "cached": det.get("cached_tokens") or 0, "out": usage.get("completion_tokens", 0),
            "schema": schema, "correct": correct,
            "resolved": (usage.get("evren") or {}).get("resolved_model") or model, "text": out.strip()[:80]}


def bench_model(model, scrs):
    rows = []
    variants = ["960jpeg", "liste"] + (["1280png"] if model in ("qwen3-vl-30b", "mimo-v2.6-pro") else [])
    for variant in variants:
        res = [ask(model, s, variant) for s in scrs]
        ok = [x for x in res if "err" not in x]
        errs = [x["err"] for x in res if "err" in x]
        if not ok:
            rows.append(f"| {model} | {variant} | hata: {errs[0][:60] if errs else '-'} |||||||||")
            continue
        med = lambda k: statistics.median(x[k] for x in ok)
        p90 = sorted(x["total"] for x in ok)[int(0.9 * (len(ok) - 1))]
        rows.append(
            f"| {model} → {ok[0]['resolved']} | {variant} | {med('first'):.1f} | {med('total'):.1f} | {p90:.1f} | "
            f"{med('prompt'):.0f} | {med('image'):.0f} | {med('cached'):.0f} | {med('out'):.0f} | "
            f"{sum(x['schema'] for x in ok)}/{len(res)} | {sum(x['correct'] for x in ok)}/{len(res)} |")
        print(model, variant, "örnek:", ok[0]["text"], "hatalar:", len(errs), flush=True)
    rf = ask(model, scrs[0], "liste", response_format=True)
    rows.append(f"| {model} | response_format | {'kabul' if 'err' not in rf else rf['err'][:60]} "
                f"| şema {'evet' if rf.get('schema') else 'hayır'} ||||||||")
    return rows


def main():
    with http("GET", "/models", timeout=30) as r:
        listed = [m["id"] for m in json.load(r)["data"]]
    print("listelenen modeller:", listed)
    skip = {"auto", "dots-ocr", "deepseek-ocr-2", "voxcpm2", "clef", "laya"}
    models = [m for m in listed if m not in skip and not re.search(r"embedding|reranker|asr|guard", m)]
    models.append("mimo-v2.6-pro")
    scrs = screens()
    head = ["| Model (istenen → çözülen) | Varyant | İlk jeton sn | Toplam sn | p90 sn | Girdi jt | Görüntü jt "
            "| Önbellek jt | Çıktı jt | Şema | Doğru öğe |", "|" + "---|" * 11]
    with ThreadPoolExecutor(len(models)) as ex:
        rows = sum(ex.map(lambda m: bench_model(m, scrs), models), [])
    msg = "\n".join(head + rows).replace(KEY, "***")
    print(msg)
    with open(os.environ.get("GITHUB_STEP_SUMMARY", "/dev/null"), "a", encoding="utf-8") as f:
        f.write("## EVREN model ölçümü\n\n" + msg + "\n")
    os.makedirs(os.path.join(ROOT, "bench/evren"), exist_ok=True)
    with open(os.path.join(ROOT, "bench/evren/sonuc.md"), "w", encoding="utf-8") as f:
        f.write(msg + "\n")
    for i in range(0, len(rows), 8):
        part = "\n".join(rows[i:i + 8])
        print("::notice title=EVREN ölçümü " + str(i // 8 + 1) + "::" + part.replace("%", "%25").replace("\n", "%0A"))


if __name__ == "__main__":
    sys.exit(main())
