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


def fetch(version: int, name: str):
    """Belirli sürümün çıktısından uygulamanın kullanacağı model paketini (dist/<name>.zip) çıkarır."""
    d = Path("/tmp/kout")
    shutil.rmtree(d, ignore_errors=True)
    run(f"kaggle kernels output {kid()}/{version} -p {d}")
    OUT.mkdir(parents=True, exist_ok=True)
    zips = list(d.rglob("goclick_tr.zip"))
    (OUT / "fetch.txt").write_text(f"version={version}\n" + "\n".join(f"{p.relative_to(d)} {p.stat().st_size}" for p in d.rglob("*") if p.is_file()))
    assert zips, "goclick_tr.zip yok"
    want = {"onnx/vision_encoder_int8.onnx", "onnx/text_encoder_int8.onnx", "onnx/decoder_int8.onnx", "onnx/meta.json",
            "ckpt/final/tokenizer.json", "results/RAPOR.md"}
    dist = ROOT / "dist"
    dist.mkdir(exist_ok=True)
    with zipfile.ZipFile(zips[0]) as z, zipfile.ZipFile(dist / f"{name}.zip", "w", zipfile.ZIP_STORED) as o:
        names = set(z.namelist())
        assert want <= names, f"eksik: {want - names}"
        for n in sorted(want):
            o.writestr(Path(n).name, z.read(n))  # düz klasör: uygulama dosyaları adlarıyla bulur
    # Windows uygulaması onnxruntime'ı paketten yükler (ort load-dynamic, API 1.22).
    w = Path("/tmp/ortwhl")
    run(f"pip download -q onnxruntime==1.22.0 --no-deps --only-binary=:all: --python-version 3.11 --platform win_amd64 -d {w}")
    with zipfile.ZipFile(next(w.glob("*.whl"))) as z, zipfile.ZipFile(dist / f"{name}.zip", "a") as o:
        o.writestr("onnxruntime.dll", z.read("onnxruntime/capi/onnxruntime.dll"))
    with open(OUT / "fetch.txt", "a") as f:
        f.write(f"\npaket {name}.zip {(dist / f'{name}.zip').stat().st_size}\n")


if __name__ == "__main__":
    ctl = json.load(open(ROOT / "ml/kaggle/control.json"))
    act = sys.argv[1] if len(sys.argv) > 1 else ctl["action"]
    if act == "push":
        push(bool(ctl.get("smoke", True)))
    elif act == "status":
        status()
    elif act == "fetch":
        fetch(int(ctl["version"]), ctl["name"])
