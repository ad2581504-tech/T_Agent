import json, sys
from huggingface_hub import hf_hub_download, HfApi
out = {}
p = hf_hub_download("likaixin/ScreenSpot-Pro", "annotations/windows_common_windows.json", repo_type="dataset")
d = json.load(open(p)); out["sspro_windows_common"] = {"n": len(d), "first": d[:2]}
p = hf_hub_download("ServiceNow/GroundCUA", "README.md", repo_type="dataset"); out["groundcua_readme"] = open(p).read()[:5000]
files = [f for f in HfApi().list_repo_files("ServiceNow/GroundCUA", repo_type="dataset")]
out["groundcua_n_files"] = len(files)
out["groundcua_exts"] = sorted({f.rsplit(".", 1)[-1] for f in files})
out["groundcua_dirs"] = sorted({f.split("/")[0] + "/" + (f.split("/")[1] if f.count("/") > 1 else "") for f in files})[:200]
j = [f for f in files if f.endswith(".json") and f.startswith("data/")][0]
out["groundcua_json_sample"] = open(hf_hub_download("ServiceNow/GroundCUA", j, repo_type="dataset")).read()[:4000]
out["groundcua_other_files"] = [f for f in files if not f.startswith("data/")][:50]
json.dump(out, open(sys.argv[1], "w"), indent=1, ensure_ascii=False, default=str)
