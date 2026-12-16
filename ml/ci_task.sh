#!/usr/bin/env bash
# Şu anki görev: GroundCUA'daki arşiv (gz) dosyalarını listele.
set -euo pipefail
mkdir -p ml/results
python - <<'PY'
from huggingface_hub import HfApi
fs = HfApi().list_repo_tree("ServiceNow/GroundCUA", repo_type="dataset", recursive=False)
out = [f"{f.path} {getattr(f, 'size', '')}" for f in fs]
fs2 = [f for f in HfApi().list_repo_files("ServiceNow/GroundCUA", repo_type="dataset") if not f.endswith((".png", ".json"))]
open("ml/results/groundcua_files.txt", "w").write("\n".join(out + ["---"] + fs2))
PY
