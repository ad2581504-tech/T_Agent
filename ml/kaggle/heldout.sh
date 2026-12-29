#!/usr/bin/env bash
# İstem kalıbı karşılaştırması (yalnız değerlendirme, CPU): taban ve 2. koşu × desc/tr,
# hem 2. koşu eğitiminde seçilmemiş GroundCUA ekranlarında (Türkçe ve İngilizce).
set -euo pipefail
OUT=ml/results/heldout_tr; mkdir -p $OUT
kaggle kernels output "$KAGGLE_USERNAME/goclick-tr-finetune/4" -p /tmp/kout > $OUT/fetch.txt 2>&1 || { tail -5 $OUT/fetch.txt; exit 1; }
unzip -q /tmp/kout/goclick_tr.zip 'ckpt/final/*' -d /tmp/r2
python ml/data/groundcua_heldout.py --out /tmp/ho --n_screens 200 2>&1 | tail -3 | tee $OUT/data.txt
cp /tmp/ho/test.jsonl /tmp/ho/test_tr.jsonl $OUT/
for m in base r2; do
  path=HongxinLi/GoClick-Base; [ $m = r2 ] && path=/tmp/r2/ckpt/final
  for st in desc tr; do
    python -m ml.eval.evaluate --model $path --set jsonl:/tmp/ho/test_tr.jsonl --style $st --batch 8 --out $OUT/${m}_${st}_tr.json
  done
  python -m ml.eval.evaluate --model $path --set jsonl:/tmp/ho/test.jsonl --style desc --batch 8 --out $OUT/${m}_desc_en.json
done
python - <<'PY' | tee $OUT/RAPOR.md
import json
d="ml/results/heldout_tr"
print("| model | Türkçe set, desc kalıbı | Türkçe set, tr kalıbı | İngilizce set, desc |\n|---|---|---|---|")
for m in ["base", "r2"]:
    a=[json.load(open(f"{d}/{m}_{s}.json")) for s in ["desc_tr","tr_tr","desc_en"]]
    print(f"| {m} | " + " | ".join(f"{x['acc']['ALL']} (n={x['n']})" for x in a) + " |")
PY
