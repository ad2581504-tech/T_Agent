"""topla.ps1 çıktısını (uia.jsonl) konumlandırma örneklerine çevirir.

  python ml/data/windows/uia_to_jsonl.py <T-Agent-Veri/tarih klasörü> --out tr_win.jsonl

Kurallar: adı boş, çok uzun ya da aynı ekranda birden çok kez geçen öğeler
atlanır (talimat belirsiz olur); iç içe aynı adlı öğelerden en küçüğü tutulur;
devasa kutular (ekranın %40'ından büyük) atlanır.
"""
from __future__ import annotations

import argparse
import json
import os
import random
import sys
from collections import defaultdict
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "synth"))
import vocab as V  # noqa: E402

KIND_MAP = {"button": "button", "menuitem": "menuitem", "tab": "tab", "item": "item", "link": "link", "input": "input",
            "checkbox": "checkbox", "combobox": "button", "radio": "checkbox", "menu": "menu", "slider": "item", "text": "item"}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("folder")
    ap.add_argument("--out", required=True)
    ap.add_argument("--per-screen", type=int, default=25)
    ap.add_argument("--seed", type=int, default=0)
    a = ap.parse_args()
    r = random.Random(a.seed)
    rows = [json.loads(l) for l in open(os.path.join(a.folder, "uia.jsonl"), encoding="utf-8-sig") if l.strip()]
    by = defaultdict(list)
    for x in rows:
        by[x["image"]].append(x)
    out = []
    for img, els in by.items():
        W, H = els[0]["screen"]
        best = {}
        for e in els:
            n = (e["name"] or "").strip()
            b = e["bbox"]
            area = (b[2] - b[0]) * (b[3] - b[1])
            if not n or len(n) > 60 or "\n" in n or area > 0.4 * W * H:
                continue
            if n in best and best[n][1] <= area:
                continue
            best[n] = (e, area)
        boxes = defaultdict(list)
        for e in els:
            boxes[(e["name"] or "").strip()].append(e["bbox"])

        def unique(n, e):
            # Aynı ad iç içe kutulardaysa (ListItem > Text gibi) tek hedef sayılır.
            b = e["bbox"]
            cx, cy = (b[0] + b[2]) / 2, (b[1] + b[3]) / 2
            return all(o[0] <= cx <= o[2] and o[1] <= cy <= o[3] for o in boxes[n])

        cand = [e for n, (e, _) in best.items() if unique(n, e)]
        r.shuffle(cand)
        for e in cand[: a.per_screen]:
            n = e["name"].strip()
            kind = KIND_MAP.get(e["kind"], "item")
            nom, dat = V.KINDS.get(kind, ("öğesi", "öğesine"))
            q = r.choice([f'"{n}" {nom}', f'"{n}" {dat} tıkla', n])
            out.append({"image": os.path.relpath(os.path.join(a.folder, img), os.path.dirname(os.path.abspath(a.out))),
                        "bbox": e["bbox"], "instruction": q, "style": "tr",
                        "group": f"winreal/{e['app'].split('_')[0]}", "name": n, "kind": e["kind"]})
    with open(a.out, "w", encoding="utf-8") as f:
        for x in out:
            f.write(json.dumps(x, ensure_ascii=False) + "\n")
    print(f"{len(by)} ekran, {len(out)} örnek -> {a.out}")


if __name__ == "__main__":
    main()
