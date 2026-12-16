#!/usr/bin/env bash
# Actions'ta çalışacak görev. Bu dosyayı değiştirip push etmek işi başlatır.
# Şu anki görev: taban modeli ONNX fp32/INT8'e çevir, uyum ve CPU hızını ölç.
set -euo pipefail
mkdir -p ml/results
pip install --quiet onnx==1.16.2 onnxruntime==1.19.2
python ml/export/export_onnx.py --model HongxinLi/GoClick-Base --out /tmp/onnx --check screenspot_v2 --n 60
cp /tmp/onnx/bench.json ml/results/onnx_bench_base.json
