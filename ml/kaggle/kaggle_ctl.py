"""GitHub Actions'tan Kaggle not defterini başlatır ve izler (kaggle CLI).

Gizli değerler: KAGGLE_API_TOKEN, KAGGLE_USERNAME (depo secret'ları; koda yazılmaz).
  python ml/kaggle/kaggle_ctl.py push   -> not defterini GPU T4 x2 ile çalıştırır
  python ml/kaggle/kaggle_ctl.py status -> durumu yazar; bittiyse çıktıyı ml/results/kaggle/ altına alır
"""
import json
import os
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "ml" / "results" / "kaggle"
SLUG = "goclick-tr-finetune"


def kid():
    return f"{os.environ['KAGGLE_USERNAME']}/{SLUG}"


def run(cmd):
    r = subprocess.run(cmd, shell=True, capture_output=True, text=True)
    print(r.stdout[-4000:], r.stderr[-4000:])
    return r


def push(smoke: bool):
    d = Path("/tmp/kpush")
    shutil.rmtree(d, ignore_errors=True)
    d.mkdir()
    nb = json.load(open(ROOT / "ml/kaggle/goclick_tr_finetune.ipynb"))
    src = nb["cells"][1]["source"]
    nb["cells"][1]["source"] = src.replace("SMOKE = True", f"SMOKE = {smoke}")
    assert f"SMOKE = {smoke}" in nb["cells"][1]["source"]
    json.dump(nb, open(d / "nb.ipynb", "w"))
    json.dump({"id": kid(), "title": SLUG, "code_file": "nb.ipynb", "language": "python", "kernel_type": "notebook",
               "is_private": "true", "enable_gpu": "true", "enable_internet": "true", "machine_shape": "NvidiaTeslaT4",
               "dataset_sources": [], "competition_sources": [], "kernel_sources": [], "model_sources": []},
              open(d / "kernel-metadata.json", "w"))
    r = run(f"kaggle kernels push -p {d}")
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "status.txt").write_text(f"push smoke={smoke}\n{r.stdout}\n{r.stderr}")
    sys.exit(r.returncode)


def status():
    OUT.mkdir(parents=True, exist_ok=True)
    r = run(f"kaggle kernels status {kid()}")
    txt = r.stdout + r.stderr
    (OUT / "status.txt").write_text(txt)
    low = txt.lower()
    if "complete" in low or "error" in low or "cancel" in low:
        d = Path("/tmp/kout")
        shutil.rmtree(d, ignore_errors=True)
        run(f"kaggle kernels output {kid()} -p {d}")
        for p in d.rglob("*"):
            if p.name.endswith(".log"):
                lines = p.read_text(errors="replace").splitlines()
                (OUT / (p.name + ".txt")).write_text("\n".join(lines[-400:]))  # *.log gitignore'da
            elif p.parent.name == "results" and p.suffix in (".json", ".md"):
                (OUT / p.name).write_text(p.read_text(errors="replace"))
            elif p.name == "goclick_tr.zip":
                with zipfile.ZipFile(p) as z:
                    for n in z.namelist():
                        if not n.endswith("/") and (n.startswith("results/") or n.endswith("bench.json")):
                            (OUT / Path(n).name).write_bytes(z.read(n))
        (OUT / "files.txt").write_text("\n".join(f"{p.relative_to(d)} {p.stat().st_size}" for p in d.rglob("*") if p.is_file()))


if __name__ == "__main__":
    ctl = json.load(open(ROOT / "ml/kaggle/control.json"))
    act = sys.argv[1] if len(sys.argv) > 1 else ctl["action"]
    if act == "push":
        push(bool(ctl.get("smoke", True)))
    elif act == "status":
        status()
