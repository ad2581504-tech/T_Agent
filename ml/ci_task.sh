#!/usr/bin/env bash
# Actions'ta çalışacak görev. Bu dosyayı değiştirip push etmek işi başlatır.
# Şu anki görev: hattın tamamını CPU'da küçük ölçekte dene (eğitim + ölçüm + ONNX).
set -euo pipefail
mkdir -p ml/results /tmp/w
pip install --quiet playwright==1.48.0 accelerate==0.34.2 onnx==1.16.2 onnxruntime==1.19.2 sentencepiece sacremoses
python -m playwright install --with-deps chromium > /dev/null
python ml/data/synth/generate.py --out /tmp/w/synth --n 40 --seed 1
python ml/data/synth/generate.py --out /tmp/w/synth_eval --n 20 --seed 999 --eval
python ml/data/groundcua.py --out /tmp/w/gcua --n_screens 30 --translate 0.5 2>&1 | tail -20 || echo "groundcua başarısız"
python ml/train/train.py --data /tmp/w/synth/data.jsonl:1.0 --eval /tmp/w/synth_eval/data.jsonl --out /tmp/w/ckpt \
  --epochs 0.15 --bs 2 --accum 1 --workers 2 --eval_every 1000 2>&1 | tail -15
python -m ml.eval.evaluate --model /tmp/w/ckpt/final --set jsonl:/tmp/w/synth_eval/data.jsonl --style tr --out ml/results/smoke_after.json --limit 40 | tail -3
python ml/export/export_onnx.py --model HongxinLi/GoClick-Base --out /tmp/w/onnx --check screenspot_v2 --n 40
cp /tmp/w/onnx/bench.json ml/results/onnx_bench_base.json
