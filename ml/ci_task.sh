#!/usr/bin/env bash
# Actions'ta çalışacak görev. Bu dosyayı değiştirip push etmek işi başlatır.
set -uo pipefail
mkdir -p ml/results
python ml/scripts/probe2.py ml/results/probe2.json || echo "probe2 başarısız"
python -m ml.eval.evaluate --model HongxinLi/GoClick-Base --set screenspot_v2 --style desc --out ml/results/base_ssv2.json
