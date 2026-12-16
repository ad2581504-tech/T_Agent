"""Veri setlerinin şemasını yazdırır (Actions'ta bir kez çalışır)."""
import json, sys, urllib.request
from huggingface_hub import HfApi, hf_hub_url

api = HfApi()
out = {}
for repo in ["HongxinLi/ScreenSpot_v2", "OS-Copilot/ScreenSpot-v2", "likaixin/ScreenSpot-Pro",
             "HongxinLi/GoClick_sft_data", "ServiceNow/GroundCUA", "OS-Copilot/OS-Atlas-data"]:
    try:
        info = api.dataset_info(repo, files_metadata=True)
        files = [(s.rfilename, s.size) for s in info.siblings]
        out[repo] = {"license": (info.card_data or {}).get("license") if info.card_data else None,
                     "n_files": len(files), "files": files[:40]}
    except Exception as e:
        out[repo] = {"error": str(e)[:300]}
for repo in ["HongxinLi/GoClick-Base"]:
    info = api.model_info(repo, files_metadata=True)
    out[repo] = [(s.rfilename, s.size) for s in info.siblings]
# ilk satırlar
def head(repo, path, n=6000):
    url = hf_hub_url(repo, path, repo_type="dataset")
    req = urllib.request.Request(url, headers={"Range": f"bytes=0-{n}"})
    return urllib.request.urlopen(req).read().decode("utf-8", "replace")
try:
    out["goclick_jsonl_head"] = head("HongxinLi/GoClick_sft_data", "GoClick_CoreSet-v2_3814k_florence.jsonl")
except Exception as e:
    out["goclick_jsonl_head"] = str(e)
from datasets import load_dataset
for repo in ["HongxinLi/ScreenSpot_v2", "likaixin/ScreenSpot-Pro"]:
    try:
        ds = load_dataset(repo, split="test", streaming=True)
        ex = next(iter(ds))
        out[repo + "#example"] = {k: (str(v)[:200]) for k, v in ex.items()}
    except Exception as e:
        out[repo + "#example"] = str(e)[:500]
json.dump(out, open(sys.argv[1], "w"), indent=1, ensure_ascii=False, default=str)
