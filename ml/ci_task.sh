#!/usr/bin/env bash
# Actions'ta çalışacak görev. Bu dosyayı değiştirip push etmek işi başlatır.
set -euo pipefail
mkdir -p ml/results
python ml/scripts/probe.py ml/results/probe.json
