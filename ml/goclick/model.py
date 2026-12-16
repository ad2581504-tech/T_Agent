"""GoClick (Florence-2) yükleme ve nokta tahmini.

Çıktı `<loc_x>,<loc_y>` biçimindedir; x,y 0-999 aralığında, görüntü
genişliği/yüksekliğine göre normalizedir. `zoom` > 1 ise iki geçiş yapılır:
tam ekranda kaba nokta, sonra o noktanın çevresinden kırpılmış pencerede
ince nokta. Yüksek çözünürlüklü masaüstü ekranlarında küçük öğeleri bulmayı
kolaylaştırır (768x768'e sıkıştırılan 1920x1080 ekranda yazı küçülür).
"""
from __future__ import annotations

import re
import time
from dataclasses import dataclass

import torch
from PIL import Image
from transformers import AutoModelForCausalLM, AutoProcessor

LOC = re.compile(r"<loc_(\d+)>\s*,?\s*<loc_(\d+)>")

PROMPTS = {
    # GoClick model kartındaki üç kalıp
    "desc": "Where is the {q} element? (Output the center coordinates of the target)",
    "intent": "I want to {q}. Please locate the target element I should interact with. (Output the center coordinates of the target)",
    "func": "Locate the element according to its detailed functionality description. {q} (Output the center coordinates of the target)",
    # Türkçe tarif için (ince ayardan sonra kullanılır)
    "tr": "Hedefi bul: {q} (Output the center coordinates of the target)",
}


def build_prompt(instruction: str, style: str = "desc") -> str:
    return PROMPTS[style].format(q=instruction.strip())


def parse_point(text: str) -> tuple[float, float] | None:
    m = LOC.search(text)
    if not m:
        return None
    x, y = int(m.group(1)), int(m.group(2))
    return min(x, 999) / 1000 + 0.0005, min(y, 999) / 1000 + 0.0005


def point_to_text(x: float, y: float) -> str:
    """Normalize (0-1) noktayı eğitim hedef metnine çevirir (parse_point'in tersi)."""
    bx = min(999, max(0, int(x * 1000)))
    by = min(999, max(0, int(y * 1000)))
    return f"(<loc_{bx}>,<loc_{by}>)"


@dataclass
class Grounder:
    model: torch.nn.Module
    processor: object
    device: str
    dtype: torch.dtype

    @classmethod
    def load(cls, path: str = "HongxinLi/GoClick-Base", device: str | None = None, dtype=None):
        device = device or ("cuda" if torch.cuda.is_available() else "cpu")
        dtype = dtype or (torch.float16 if device == "cuda" else torch.float32)
        model = AutoModelForCausalLM.from_pretrained(path, trust_remote_code=True, torch_dtype=dtype).to(device).eval()
        proc = AutoProcessor.from_pretrained(path, trust_remote_code=True)
        return cls(model, proc, device, dtype)

    @torch.inference_mode()
    def _raw(self, images: list[Image.Image], prompts: list[str]) -> list[str]:
        inputs = self.processor(text=prompts, images=images, return_tensors="pt", padding=True)
        inputs = {k: (v.to(self.device, self.dtype) if v.dtype.is_floating_point else v.to(self.device)) for k, v in inputs.items()}
        out = self.model.generate(input_ids=inputs["input_ids"], pixel_values=inputs["pixel_values"],
                                  max_new_tokens=16, do_sample=False, num_beams=1, use_cache=True)
        return self.processor.batch_decode(out, skip_special_tokens=False)

    def locate(self, images: list[Image.Image], instructions: list[str], style: str = "desc",
               zoom: float = 1.0) -> list[tuple[float, float] | None]:
        """Görüntü pikselinde (x, y) döner; bulunamazsa None."""
        prompts = [build_prompt(q, style) for q in instructions]
        pts = []
        for img, txt in zip(images, self._raw(images, prompts)):
            p = parse_point(txt)
            pts.append(None if p is None else (p[0] * img.width, p[1] * img.height))
        if zoom <= 1.0:
            return pts
        crops, boxes, idx = [], [], []
        for i, (img, p) in enumerate(zip(images, pts)):
            if p is None:
                continue
            cw, ch = img.width / zoom, img.height / zoom
            x0 = min(max(0.0, p[0] - cw / 2), img.width - cw)
            y0 = min(max(0.0, p[1] - ch / 2), img.height - ch)
            crops.append(img.crop((int(x0), int(y0), int(x0 + cw), int(y0 + ch))))
            boxes.append((int(x0), int(y0)))
            idx.append(i)
        if crops:
            for (x0, y0), i, c, txt in zip(boxes, idx, crops, self._raw(crops, [prompts[i] for i in idx])):
                q = parse_point(txt)
                if q is not None:
                    pts[i] = (x0 + q[0] * c.width, y0 + q[1] * c.height)
        return pts


def timed(fn, *a, **kw):
    t = time.perf_counter()
    r = fn(*a, **kw)
    return r, time.perf_counter() - t
