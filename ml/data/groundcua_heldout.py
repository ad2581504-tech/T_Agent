"""2. koşunun (GoClick-TR) eğitiminde hiç seçilmemiş GroundCUA ekranlarından Türkçe test seti.

  python ml/data/groundcua_heldout.py --out data/heldout --n_screens 200

Eğitimdeki ekran listesi groundcua.py ile aynı tohumdan (seed 0, 8000 ekran) yeniden hesaplanır;
bu listede olmayan ekranlardan örnek alınır. Talimatlar aynı translate() ile çevrilir.
"""
from __future__ import annotations

import argparse
import json
import random
import sys
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from groundcua import REPO, fetch, retry, samples, translate  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--n_screens", type=int, default=200)
    ap.add_argument("--train_screens", type=int, default=8000)
    a = ap.parse_args()
    from huggingface_hub import HfApi

    files = [f for f in retry(lambda: HfApi().list_repo_files(REPO, repo_type="dataset")) if f.startswith("data/") and f.endswith(".json")]
    by_plat = defaultdict(list)
    for f in files:
        by_plat[f.split("/")[1]].append(f[5:-5])
    # groundcua.py main() ile aynı seçim: aynı tohum, aynı sıra.
    r = random.Random(0)
    per = max(1, a.train_screens // len(by_plat))
    chosen = set()
    for plat, lst in sorted(by_plat.items()):
        lst = list(lst)
        r.shuffle(lst)
        chosen.update(lst[:per])
    rest = sorted({x for lst in by_plat.values() for x in lst} - chosen)
    rh = random.Random(1)
    pick = rh.sample(rest, min(len(rest), int(a.n_screens * 1.3)))
    print(f"{len(files)} ekran, eğitim listesi {len(chosen)}, dışarıda {len(rest)}, denenecek {len(pick)}")
    out = Path(a.out)
    (out / "images").mkdir(parents=True, exist_ok=True)
    rows, used = [], 0
    with ThreadPoolExecutor(4) as ex:
        for res in ex.map(fetch, [(c, out) for c in pick]):
            if res is None or used >= a.n_screens:
                continue
            rel, name, s, size, ann = res
            got = list(samples(rh, name, s, size, ann, 2))
            if got:
                used += 1
                rows += got
    with open(out / "test.jsonl", "w", encoding="utf-8") as f:
        f.writelines(json.dumps(x, ensure_ascii=False) + "\n" for x in rows)
    with open(out / "test_tr.jsonl", "w", encoding="utf-8") as f:
        f.writelines(json.dumps(x, ensure_ascii=False) + "\n" for x in translate(rows, 1.0, rh))
    print(f"{used} ekran, {len(rows)} örnek")


if __name__ == "__main__":
    main()
