"""GoClick-Base ince ayarı (SFT).

Tek GPU: python ml/train/train.py --data a.jsonl:1.0 b.jsonl:0.5 --out ckpt
Çift GPU (Kaggle 2xT4): accelerate launch --multi_gpu --num_processes 2 ml/train/train.py ...

Veri satırı (jsonl, görüntü yolu jsonl'e göre göreli ya da mutlak):
  {"image": "...", "bbox": [x1,y1,x2,y2], "instruction": "...", "style": "tr|desc|intent|func"}
  ya da hazır istem: {"image": "...", "prompt": "...", "target": "(<loc_1>,<loc_2>)"}
`--data yol:ağırlık` her kaynaktan bir epokta kaç kat örnekleneceğini belirler.
"""
from __future__ import annotations

import argparse
import io
import json
import math
import os
import random
import sys
import time

import torch
from PIL import Image
from torch.utils.data import DataLoader, Dataset

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))))
from ml.goclick.model import build_prompt, point_to_text  # noqa: E402


def read_sources(specs: list[str]) -> list[dict]:
    rows = []
    for spec in specs:
        path, _, w = spec.rpartition(":") if not os.path.exists(spec) else (spec, "", "")
        w = float(w or 1.0)
        root = os.path.dirname(os.path.abspath(path))
        src = [json.loads(l) for l in open(path, encoding="utf-8")]
        for r in src:
            if not os.path.isabs(r["image"]):
                r["image"] = os.path.join(root, r["image"])
        k = int(len(src) * w)
        rows += (src * math.ceil(w))[:k] if w >= 1 else random.Random(0).sample(src, k)
        print(f"{path}: {len(src)} satır, {k} kullanılıyor")
    return rows


class GroundingSet(Dataset):
    def __init__(self, rows, processor, train: bool, max_len: int = 256):
        self.rows, self.proc, self.train, self.max_len = rows, processor, train, max_len

    def __len__(self):
        return len(self.rows)

    def crop_keep(self, img: Image.Image, box):
        """Hedefi içeren rastgele kırpma: yakınlaştırma geçişine ve farklı çözünürlüklere alıştırır."""
        W, H = img.size
        s = random.uniform(0.35, 0.9)
        cw, ch = W * s, H * s
        if box[2] - box[0] > cw * 0.8 or box[3] - box[1] > ch * 0.8:
            return img, box
        x0 = random.uniform(max(0, box[2] - cw), min(box[0], W - cw))
        y0 = random.uniform(max(0, box[3] - ch), min(box[1], H - ch))
        img = img.crop((int(x0), int(y0), int(x0 + cw), int(y0 + ch)))
        return img, [box[0] - int(x0), box[1] - int(y0), box[2] - int(x0), box[3] - int(y0)]

    def __getitem__(self, i):
        r = self.rows[i]
        img = Image.open(r["image"]).convert("RGB")
        if "prompt" in r:
            prompt, target = r["prompt"], r["target"]
        else:
            box = list(r["bbox"])
            if self.train and random.random() < 0.3:
                img, box = self.crop_keep(img, box)
            if self.train and random.random() < 0.2:  # JPEG/ölçek bozulması
                buf = io.BytesIO()
                img.save(buf, "JPEG", quality=random.randint(40, 85))
                img = Image.open(buf).convert("RGB")
            cx = (box[0] + box[2]) / 2 / img.width
            cy = (box[1] + box[3]) / 2 / img.height
            prompt = build_prompt(r["instruction"], r.get("style", "tr"))
            target = point_to_text(cx, cy)
        return img, prompt, target, r


def make_collate(processor):
    tok = processor.tokenizer

    def collate(batch):
        imgs, prompts, targets, rows = zip(*batch)
        enc = processor(text=list(prompts), images=list(imgs), return_tensors="pt", padding=True)
        lab = tok(list(targets), return_tensors="pt", padding=True, return_token_type_ids=False).input_ids
        lab[lab == tok.pad_token_id] = -100
        return {"input_ids": enc["input_ids"], "pixel_values": enc["pixel_values"], "labels": lab,
                "rows": rows, "sizes": [im.size for im in imgs]}

    return collate


@torch.no_grad()
def quick_eval(model, processor, rows, device, dtype, bs=16):
    """Nokta-kutuda doğruluğu (yakınlaştırmasız) — eğitim sırasında izleme için."""
    from ml.goclick.model import parse_point
    model.eval()
    hit = 0
    for i in range(0, len(rows), bs):
        chunk = rows[i:i + bs]
        imgs = [Image.open(r["image"]).convert("RGB") for r in chunk]
        prompts = [build_prompt(r["instruction"], r.get("style", "tr")) for r in chunk]
        enc = processor(text=prompts, images=imgs, return_tensors="pt", padding=True)
        out = model.generate(input_ids=enc["input_ids"].to(device), pixel_values=enc["pixel_values"].to(device, dtype),
                             max_new_tokens=16, do_sample=False, num_beams=1)
        for r, im, t in zip(chunk, imgs, processor.batch_decode(out, skip_special_tokens=False)):
            p = parse_point(t)
            b = r["bbox"]
            hit += p is not None and b[0] <= p[0] * im.width <= b[2] and b[1] <= p[1] * im.height <= b[3]
    model.train()
    return 100 * hit / max(1, len(rows))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", default="HongxinLi/GoClick-Base")
    ap.add_argument("--data", nargs="+", required=True)
    ap.add_argument("--eval", nargs="*", default=[], help="izleme için jsonl (ilk 300 satır)")
    ap.add_argument("--out", required=True)
    ap.add_argument("--epochs", type=float, default=1.0)
    ap.add_argument("--bs", type=int, default=4)
    ap.add_argument("--accum", type=int, default=6)
    ap.add_argument("--lr", type=float, default=3e-5)
    ap.add_argument("--vision_lr", type=float, default=1e-5, help="0 = görüntü kodlayıcı donuk")
    ap.add_argument("--warmup", type=float, default=0.03)
    ap.add_argument("--eval_every", type=int, default=1000)
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--max_hours", type=float, default=10.5, help="Kaggle 12 sa sınırından önce kaydet")
    a = ap.parse_args()

    from accelerate import Accelerator
    from transformers import AutoModelForCausalLM, AutoProcessor, get_cosine_schedule_with_warmup

    acc = Accelerator(mixed_precision="fp16" if torch.cuda.is_available() else "no", gradient_accumulation_steps=a.accum)
    random.seed(0)
    model = AutoModelForCausalLM.from_pretrained(a.model, trust_remote_code=True, torch_dtype=torch.float32)
    processor = AutoProcessor.from_pretrained(a.model, trust_remote_code=True)

    vis = [p for n, p in model.named_parameters() if n.startswith(("vision_tower", "image_projection", "image_pos_embed", "visual_temporal_embed"))]
    vis_ids = {id(p) for p in vis}
    rest = [p for p in model.parameters() if id(p) not in vis_ids]
    groups = [{"params": rest, "lr": a.lr}]
    if a.vision_lr > 0:
        groups.append({"params": vis, "lr": a.vision_lr})
    else:
        for p in vis:
            p.requires_grad_(False)
    opt = torch.optim.AdamW(groups, weight_decay=0.05, betas=(0.9, 0.98))

    rows = read_sources(a.data)
    random.shuffle(rows)
    eval_rows = []
    for e in a.eval:
        eval_rows += read_sources([e])[:300]
    dl = DataLoader(GroundingSet(rows, processor, True), batch_size=a.bs, shuffle=True, num_workers=a.workers,
                    collate_fn=make_collate(processor), drop_last=True, persistent_workers=a.workers > 0)
    steps = int(len(dl) * a.epochs / a.accum)
    sched = get_cosine_schedule_with_warmup(opt, int(steps * a.warmup), steps)
    model, opt, dl, sched = acc.prepare(model, opt, dl, sched)
    # prepare veriyi GPU'lara böler ve sched her adımda num_processes kez ilerler: bitiş süreç başına steps/num_processes.
    # (v4'te bu yoktu: kosinüs yarıda sıfırlanıp yeniden yükseldi, eğitim yüksek lr ile max_hours'ta kesildi.)
    steps = math.ceil(steps / acc.num_processes)
    acc.print(f"{len(rows)} örnek, {steps} optimizasyon adımı, {acc.num_processes} GPU")

    def save(tag):
        acc.wait_for_everyone()
        if acc.is_main_process:
            path = os.path.join(a.out, tag)
            acc.unwrap_model(model).save_pretrained(path, safe_serialization=True)
            processor.save_pretrained(path)
            # Florence-2 bilinen hata: vision_config.model_type kaydedilirken boş kalıyor, yükleme patlıyor.
            cfg_path = os.path.join(path, "config.json")
            cfg = json.load(open(cfg_path))
            cfg.setdefault("vision_config", {})["model_type"] = "davit"
            json.dump(cfg, open(cfg_path, "w"), indent=2)
            acc.print(f"kaydedildi: {path}")

    t0, step, ema = time.time(), 0, None
    log = None
    if acc.is_main_process:
        os.makedirs(a.out, exist_ok=True)
        log = open(os.path.join(a.out, "train_log.jsonl"), "a")
    if eval_rows and acc.is_main_process:
        e0 = quick_eval(acc.unwrap_model(model), processor, eval_rows, acc.device, torch.float32)
        acc.print(f"başlangıç izleme doğruluğu: {e0:.1f}")
        log.write(json.dumps({"step": 0, "eval": e0}) + "\n")
    model.train()
    done = False
    epoch = 0
    while not done:
        for batch in dl:
            with acc.accumulate(model):
                out = model(input_ids=batch["input_ids"], pixel_values=batch["pixel_values"], labels=batch["labels"])
                acc.backward(out.loss)
                if acc.sync_gradients:
                    acc.clip_grad_norm_(model.parameters(), 1.0)
                opt.step()
                sched.step()
                opt.zero_grad()
            if not acc.sync_gradients:
                continue
            step += 1
            l = out.loss.item()
            ema = l if ema is None else 0.98 * ema + 0.02 * l
            if step % 50 == 0:
                acc.print(f"adım {step}/{steps} kayıp {ema:.4f} lr {sched.get_last_lr()[0]:.2e} {(time.time() - t0) / 60:.1f} dk")
                if log:
                    log.write(json.dumps({"step": step, "loss": ema}) + "\n"); log.flush()
            if eval_rows and step % a.eval_every == 0 and acc.is_main_process:
                e = quick_eval(acc.unwrap_model(model), processor, eval_rows, acc.device, torch.float32)
                acc.print(f"adım {step}: izleme doğruluğu {e:.1f}")
                log.write(json.dumps({"step": step, "eval": e}) + "\n"); log.flush()
            if step >= steps or (time.time() - t0) / 3600 > a.max_hours:
                done = True
                break
        epoch += 1
    save("final")


if __name__ == "__main__":
    main()
