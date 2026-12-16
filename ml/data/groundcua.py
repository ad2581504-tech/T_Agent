"""GroundCUA (ServiceNow, MIT) alt kümesini indirir ve konumlandırma örneklerine çevirir.

  python ml/data/groundcua.py --out data/groundcua --n_screens 8000 --translate 0.5

Ekranlar platformlara dengeli dağıtılır; görüntüler en uzun kenarı 1920 olacak
şekilde JPEG'e çevrilir (disk). Ekranların %4'ü test için ayrılır. `--translate`
oranındaki talimatlar opus-mt ile Türkçeye çevrilip *_tr.jsonl dosyalarına yazılır.
"""
from __future__ import annotations

import argparse
import json
import os
import random
import time
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image

REPO = "ServiceNow/GroundCUA"
SKIP_TEXT = {"cursor", "", "image", "icon"}


DEADLINE = [float("inf")]


def retry(fn, tries=6, deadline=True):
    """HF anonim istek sınırına (429) takılınca bekleyip yeniden dener."""
    for i in range(tries):
        try:
            return fn()
        except Exception:
            if i == tries - 1 or (deadline and time.time() > DEADLINE[0]):
                raise
            time.sleep(min(120, 10 * 2 ** i) + random.random() * 5)


def fetch(args):
    from huggingface_hub import hf_hub_download
    rel, out = args
    if time.time() > DEADLINE[0]:  # süre doldu: elimizdekiyle devam
        return None
    try:
        ann = json.load(open(retry(lambda: hf_hub_download(REPO, f"data/{rel}.json", repo_type="dataset"))))
        png = retry(lambda: hf_hub_download(REPO, f"images/{rel}.png", repo_type="dataset"))
        im = Image.open(png).convert("RGB")
        s = min(1.0, 1920 / max(im.size))
        if s < 1:
            im = im.resize((round(im.width * s), round(im.height * s)), Image.LANCZOS)
        dst = out / "images" / (rel.replace("/", "__").replace(" ", "_") + ".jpg")
        im.save(dst, quality=90)
        os.remove(os.path.realpath(png))  # önbelleği büyütmesin
        return rel, dst.name, s, im.size, ann
    except Exception as e:  # tek ekran hatası tüm işi durdurmasın
        print("atlandı", rel, str(e)[:80])
        return None


def samples(r, name, s, size, ann, k):
    W, H = size
    texts = defaultdict(int)
    for e in ann:
        texts[(e.get("text") or "").strip().lower()] += 1
    cand = []
    for e in ann:
        t = (e.get("text") or "").strip()
        if t.lower() in SKIP_TEXT or len(t) > 50 or texts[t.lower()] != 1:
            continue
        b = [v * s for v in e["bbox"]]
        if b[2] - b[0] < 3 or b[3] - b[1] < 3 or (b[2] - b[0]) * (b[3] - b[1]) > 0.3 * W * H:
            continue
        cand.append((t, e.get("category") or "element", b))
    r.shuffle(cand)
    for t, cat, b in cand[:k]:
        yield {"image": f"images/{name}", "bbox": [round(v, 1) for v in b], "instruction": t, "style": "desc",
               "group": f"groundcua/{cat}", "en": t, "category": cat}


def translate(rows, frac, r):
    """Seçilen satırların talimatlarını Türkçeye çevirir (GPU varsa orada)."""
    import torch
    from transformers import MarianMTModel, MarianTokenizer
    name = "Helsinki-NLP/opus-mt-tc-big-en-tr"
    tok = retry(lambda: MarianTokenizer.from_pretrained(name), tries=8, deadline=False)
    dev = "cuda" if torch.cuda.is_available() else "cpu"
    m = retry(lambda: MarianMTModel.from_pretrained(name), tries=8, deadline=False).to(dev).eval()
    pick = [x for x in rows if r.random() < frac]
    uniq = sorted({x["en"] for x in pick})
    tr = {}
    for i in range(0, len(uniq), 64):
        chunk = uniq[i:i + 64]
        enc = tok(chunk, return_tensors="pt", padding=True, truncation=True, max_length=64).to(dev)
        with torch.no_grad():
            out = m.generate(**enc, max_new_tokens=48, num_beams=2)
        tr.update(zip(chunk, tok.batch_decode(out, skip_special_tokens=True)))
    res = []
    for x in pick:
        y = dict(x)
        t = tr[x["en"]].strip().strip(".")
        y["instruction"] = r.choice([f'"{t}"', t, f'"{x["en"]}" ({t})'])
        y["style"] = "tr"
        res.append(y)
    return res


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--n_screens", type=int, default=8000)
    ap.add_argument("--per_screen", type=int, default=6)
    ap.add_argument("--translate", type=float, default=0.5)
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--max_minutes", type=float, default=45, help="indirme süresi sınırı")
    ap.add_argument("--seed", type=int, default=0)
    a = ap.parse_args()
    from huggingface_hub import HfApi

    r = random.Random(a.seed)
    DEADLINE[0] = time.time() + a.max_minutes * 60
    out = Path(a.out)
    (out / "images").mkdir(parents=True, exist_ok=True)
    files = [f for f in retry(lambda: HfApi().list_repo_files(REPO, repo_type="dataset")) if f.startswith("data/") and f.endswith(".json")]
    by_plat = defaultdict(list)
    for f in files:
        by_plat[f.split("/")[1]].append(f[5:-5])
    per = max(1, a.n_screens // len(by_plat))
    chosen = []
    for plat, lst in sorted(by_plat.items()):
        r.shuffle(lst)
        chosen += lst[:per]
    print(f"{len(by_plat)} platform, {len(chosen)} ekran indiriliyor")
    rows_train, rows_test = [], []
    with ThreadPoolExecutor(a.workers) as ex:
        for i, res in enumerate(ex.map(fetch, [(c, out) for c in chosen])):
            if res is None:
                continue
            rel, name, s, size, ann = res
            test = r.random() < 0.04
            (rows_test if test else rows_train).extend(samples(r, name, s, size, ann, 2 if test else a.per_screen))
            if (i + 1) % 500 == 0:
                print(f"{i + 1}/{len(chosen)} ekran", flush=True)

    def dump(rows, fn):
        with open(out / fn, "w", encoding="utf-8") as f:
            for x in rows:
                f.write(json.dumps(x, ensure_ascii=False) + "\n")
        print(f"{fn}: {len(rows)} örnek")

    dump(rows_train, "train.jsonl")
    dump(rows_test[:600], "test.jsonl")
    if a.translate > 0:
        dump(translate(rows_train, a.translate, r), "train_tr.jsonl")
        dump(translate(rows_test[:600], 1.0, r)[:400], "test_tr.jsonl")


if __name__ == "__main__":
    main()
