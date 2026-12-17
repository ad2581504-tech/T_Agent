#!/usr/bin/env bash
# Şu anki görev: genel veri adaylarının dosya listesi ve lisansı (OS-Atlas, Wave-UI).
set -euo pipefail
mkdir -p ml/results
python - <<'PY'
from huggingface_hub import HfApi
api = HfApi(); out = []
for rid in ["OS-Copilot/OS-Atlas-data", "agentsea/wave-ui-25k", "agentsea/wave-ui"]:
    try:
        info = api.dataset_info(rid, files_metadata=True)
        out.append(f"## {rid} license={getattr(info,'card_data',None) and info.card_data.get('license')}")
        for s in info.siblings:
            out.append(f"{s.rfilename} {s.size}")
    except Exception as e:
        out.append(f"## {rid} ERR {e}")
open("ml/results/general_files.txt", "w").write("\n".join(out))
PY
