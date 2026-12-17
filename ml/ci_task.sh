#!/usr/bin/env bash
# Şu anki görev: OS-Atlas mobil/web biçimini ve uzaktan zip okumayı dene.
set -euo pipefail
mkdir -p ml/results
python ml/data/osatlas.py --probe --out /tmp/osa 2>&1 | tee ml/results/osatlas_probe.txt
python ml/data/osatlas.py --out /tmp/osa --n_screens 20 --workers 8 2>&1 | tail -5 | tee -a ml/results/osatlas_probe.txt
head -3 /tmp/osa/train.jsonl | tee -a ml/results/osatlas_probe.txt
