"""Kaggle (2xT4) üzerinde uçtan uca hat: veri → önce ölçüm → eğitim → sonra ölçüm → ONNX.

Not defteri her aşamayı sırayla çağırır; tek başına da çalışır:
  python ml/kaggle/pipeline.py --stage all --work /tmp/work
Aşamalar: data, before, train, after, export, report (all = hepsi).
"""
from __future__ import annotations

import argparse
import json
import os
import subprocess

os.environ.setdefault("PYTORCH_CUDA_ALLOC_CONF", "expandable_segments:True")
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
PY = sys.executable


def sh(cmd: str, **kw):
    print(f"\n$ {cmd}", flush=True)
    subprocess.run(cmd, shell=True, check=True, cwd=REPO, **kw)


def stage_data(w: Path, a):
    synth = w / "data" / "synth_tr"
    if not (synth / "data.jsonl").exists():
        # 4 süreç paralel; her biri farklı tohum (eğitim). Değerlendirme tohumu 999 ayrı tutulur.
        n = a.synth_screens // 4
        procs = [subprocess.Popen(f"{PY} ml/data/synth/generate.py --out {synth}_{s} --n {n} --seed {s}", shell=True, cwd=REPO)
                 for s in (1, 2, 3, 4)]
        assert all(p.wait() == 0 for p in procs)
        synth.mkdir(parents=True, exist_ok=True)
        with open(synth / "data.jsonl", "w", encoding="utf-8") as fo:
            for s in (1, 2, 3, 4):
                for line in open(f"{synth}_{s}/data.jsonl", encoding="utf-8"):
                    r = json.loads(line)
                    r["image"] = f"../synth_tr_{s}/{r['image']}"
                    fo.write(json.dumps(r, ensure_ascii=False) + "\n")
    ev = w / "data" / "synth_tr_eval"
    if not (ev / "data.jsonl").exists():
        sh(f"{PY} ml/data/synth/generate.py --out {ev} --n {60 if a.smoke else 200} --seed 999 --eval")
    gc = w / "data" / "groundcua"
    if a.groundcua > 0 and not (gc / "train.jsonl").exists():
        sh(f"{PY} ml/data/groundcua.py --out {gc} --n_screens {a.groundcua} --translate {a.translate}")
    oa = w / "data" / "osatlas"
    if a.osatlas > 0 and not (oa / "train.jsonl").exists():
        sh(f"{PY} ml/data/osatlas.py --out {oa} --n_screens {a.osatlas}")


def evaluate(w: Path, model: str, tag: str, a):
    res = w / "results"
    res.mkdir(parents=True, exist_ok=True)
    sets = [("tr_synth", f"jsonl:{w}/data/synth_tr_eval/data.jsonl", "tr", 1.0),
            ("ssv2", "screenspot_v2", "desc", 1.0)]
    if (w / "data" / "groundcua" / "test.jsonl").exists():
        sets += [("groundcua_en", f"jsonl:{w}/data/groundcua/test.jsonl", "desc", 1.0),
                 ("groundcua_tr", f"jsonl:{w}/data/groundcua/test_tr.jsonl", "tr", 1.0)]
    sets += [("tr_synth_zoom2", f"jsonl:{w}/data/synth_tr_eval/data.jsonl", "tr", 2.0)]
    for name, s, style, zoom in sets:
        if tag == "before":
            style = "desc"  # taban model Türkçe istem kalıbını hiç görmedi; kendi kalıbıyla ölçülür
        out = res / f"{tag}_{name}.json"
        if not out.exists():
            lim = " --limit 120" if a.smoke else ""
            sh(f"{PY} -m ml.eval.evaluate --model {model} --set {s} --style {style} --zoom {zoom} --batch 16 --out {out}{lim}")


def stage_train(w: Path, a):
    data = [f"{w}/data/synth_tr/data.jsonl:{a.synth_weight}"]
    if (w / "data" / "groundcua" / "train.jsonl").exists():
        data += [f"{w}/data/groundcua/train.jsonl:1.0", f"{w}/data/groundcua/train_tr.jsonl:1.0"]
    if (w / "data" / "osatlas" / "train.jsonl").exists():  # genel mobil/web: v3'teki unutmayı önler
        data += [f"{w}/data/osatlas/train.jsonl:1.0"]
    ngpu = int(subprocess.run("nvidia-smi -L | wc -l", shell=True, capture_output=True, text=True).stdout.strip() or 0)
    launch = f"accelerate launch --multi_gpu --num_processes {ngpu} --mixed_precision fp16" if ngpu > 1 else f"{PY}"
    sh(f"{launch} ml/train/train.py --model {a.base} --data {' '.join(data)} --eval {w}/data/synth_tr_eval/data.jsonl "
       f"--out {w}/ckpt --epochs {a.epochs} --bs {a.bs} --accum {a.accum} --lr {a.lr} --vision_lr {a.vision_lr} --max_hours {a.max_hours}")


def stage_report(w: Path):
    res = w / "results"
    rows = []
    for f in sorted(res.glob("before_*.json")):
        name = f.stem[len("before_"):]
        b = json.load(open(f))
        af = res / f"after_{name}.json"
        aft = json.load(open(af)) if af.exists() else None
        rows.append((name, b["acc"]["ALL"], aft["acc"]["ALL"] if aft else None, b["n"]))
    lines = ["| Set | Önce | Sonra | n |", "|---|---|---|---|"]
    lines += [f"| {n} | {b:.1f} | {'' if a is None else f'{a:.1f}'} | {k} |" for n, b, a, k in rows]
    bench = w / "onnx" / "bench.json"
    if bench.exists():
        lines += ["", "ONNX (CPU):", "```", bench.read_text(), "```"]
    (res / "RAPOR.md").write_text("\n".join(lines), encoding="utf-8")
    print("\n".join(lines))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stage", default="all")
    ap.add_argument("--work", default="/kaggle/working")
    ap.add_argument("--base", default="HongxinLi/GoClick-Base")
    ap.add_argument("--synth_screens", type=int, default=16000)
    ap.add_argument("--groundcua", type=int, default=8000, help="GroundCUA ekran sayısı (0 = kullanma)")
    ap.add_argument("--osatlas", type=int, default=7000, help="OS-Atlas kaynak (mobil, web) başına ekran (0 = kullanma)")
    ap.add_argument("--synth_weight", type=float, default=0.5, help="v3'te 1.0: sentetik baskın olunca genel doğruluk düştü")
    ap.add_argument("--translate", type=float, default=0.5, help="GroundCUA talimatlarının Türkçeye çevrilecek oranı")
    ap.add_argument("--epochs", type=float, default=1.0)  # ~8 örnek/sn (2xT4): 1 epok ≈ 7 sa
    ap.add_argument("--bs", type=int, default=4)  # T4 16 GB: 768px DaViT ile 12 sığmıyor
    ap.add_argument("--accum", type=int, default=6)
    ap.add_argument("--lr", type=float, default=2e-5)  # v3: 3e-5
    ap.add_argument("--vision_lr", type=float, default=5e-6)  # v3: 1e-5
    ap.add_argument("--max_hours", type=float, default=7.5)
    ap.add_argument("--smoke", action="store_true", help="20-30 dakikalık küçük deneme")
    a = ap.parse_args()
    if a.smoke:
        a.synth_screens, a.groundcua, a.osatlas, a.epochs, a.max_hours = 400, 120, 60, 0.5, 0.2
    w = Path(a.work)
    st = a.stage
    if st in ("data", "all"):
        stage_data(w, a)
    if st in ("before", "all"):
        evaluate(w, a.base, "before", a)
    if st in ("train", "all"):
        stage_train(w, a)
    if st in ("after", "all"):
        evaluate(w, f"{w}/ckpt/final", "after", a)
    if st in ("export", "all"):
        try:  # dışa aktarma hatası eğitilmiş modeli ve raporu kaybettirmesin
            sh(f"{PY} ml/export/export_onnx.py --model {w}/ckpt/final --out {w}/onnx --check jsonl:{w}/data/synth_tr_eval/data.jsonl --n 60")
        except subprocess.CalledProcessError as e:
            print("ONNX dışa aktarma başarısız:", e)
    if st in ("report", "all"):
        stage_report(w)


if __name__ == "__main__":
    main()
