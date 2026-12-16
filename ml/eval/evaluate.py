"""Konumlandırma doğruluğu: tahmin edilen nokta hedef kutunun içinde mi?

Kullanım:
  python -m ml.eval.evaluate --model HongxinLi/GoClick-Base --set screenspot_v2 --out sonuc.json
  python -m ml.eval.evaluate --model ./ckpt --set jsonl:ml/data/tr_eval.jsonl --style tr --zoom 2

jsonl biçimi (satır başına): {"image": "yol.png", "instruction": "...",
  "bbox": [x1, y1, x2, y2]  (piksel), "group": "windows/metin" (isteğe bağlı)}
"""
from __future__ import annotations

import argparse
import json
import os
import sys
import time
from collections import defaultdict

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
from ml.goclick.model import Grounder  # noqa: E402


def load_set(name: str, limit: int | None):
    """(PIL görüntü, talimat, bbox xyxy piksel, grup) üretir."""
    if name.startswith("jsonl:"):
        path = name[6:]
        root = os.path.dirname(path)
        with open(path, encoding="utf-8") as f:
            for i, line in enumerate(f):
                if limit and i >= limit:
                    break
                r = json.loads(line)
                img = Image.open(os.path.join(root, r["image"])).convert("RGB")
                yield img, r["instruction"], r["bbox"], r.get("group", "all")
        return
    from datasets import load_dataset
    repo = {"screenspot_v2": "HongxinLi/ScreenSpot_v2", "screenspot_pro": "likaixin/ScreenSpot-Pro"}[name]
    ds = load_dataset(repo, split="test", streaming=True)
    for i, ex in enumerate(ds):
        if limit and i >= limit:
            break
        yield adapt(ex)


def adapt(ex):
    """HF satırını ortak biçime çevirir; şema farklarını burada karşılar."""
    img = ex["image"].convert("RGB")
    q = ex.get("instruction") or ex.get("text") or ex.get("prompt")
    b = list(ex.get("bbox") or ex.get("box"))
    if max(b) <= 1.0:  # normalize ise piksele çevir
        b = [b[0] * img.width, b[1] * img.height, b[2] * img.width, b[3] * img.height]
    if ex.get("bbox_format", "xyxy") == "xywh":
        b = [b[0], b[1], b[0] + b[2], b[1] + b[3]]
    group = f'{ex.get("platform") or ex.get("data_source") or ex.get("group") or "all"}/{ex.get("data_type") or ex.get("ui_type") or "all"}'
    return img, q, b, group


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default="HongxinLi/GoClick-Base")
    ap.add_argument("--set", default="screenspot_v2")
    ap.add_argument("--style", default="desc")
    ap.add_argument("--zoom", type=float, default=1.0)
    ap.add_argument("--limit", type=int, default=None)
    ap.add_argument("--batch", type=int, default=8)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    g = Grounder.load(a.model)
    hits, totals = defaultdict(int), defaultdict(int)
    misses, n, t0 = [], 0, time.perf_counter()
    batch = []

    def flush():
        nonlocal n
        pts = g.locate([b[0] for b in batch], [b[1] for b in batch], a.style, a.zoom)
        for (img, q, box, grp), p in zip(batch, pts):
            ok = p is not None and box[0] <= p[0] <= box[2] and box[1] <= p[1] <= box[3]
            for k in (grp, grp.split("/")[0], "ALL"):
                totals[k] += 1
                hits[k] += ok
            if not ok and len(misses) < 200:
                misses.append({"q": q, "box": [round(v) for v in box], "pred": p and [round(v) for v in p],
                               "size": [img.width, img.height], "group": grp})
            n += 1
        batch.clear()

    for item in load_set(a.set, a.limit):
        batch.append(item)
        if len(batch) == a.batch:
            flush()
            if n % 80 == 0:
                print(f"{n} örnek, doğruluk {hits['ALL'] / totals['ALL']:.3f}", flush=True)
    if batch:
        flush()
    dt = time.perf_counter() - t0
    res = {"model": a.model, "set": a.set, "style": a.style, "zoom": a.zoom, "n": n,
           "acc": {k: round(100 * hits[k] / totals[k], 2) for k in sorted(totals)},
           "count": dict(totals), "sec_per_sample": round(dt / max(n, 1), 3), "device": g.device,
           "misses": misses}
    os.makedirs(os.path.dirname(a.out) or ".", exist_ok=True)
    json.dump(res, open(a.out, "w"), indent=1, ensure_ascii=False)
    print(json.dumps({k: v for k, v in res.items() if k != "misses"}, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
