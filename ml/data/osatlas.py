"""OS-Atlas (apache-2.0) mobil + web alt kümesi: unutmayı önlemek için genel veri.

  python ml/data/osatlas.py --out data/osatlas --n_screens 6000
  python ml/data/osatlas.py --probe   # biçimi yazdırır

Zip'ler 2-127 GB; tamamı indirilmez. HTTP Range ile zip'in sonundaki dizin okunur,
sonra yalnızca seçilen görüntüler çekilir. Bölünmüş zip'ler (…_aa, _ab …) tek dosya gibi okunur.
"""
from __future__ import annotations

import argparse
import io
import json
import random
import struct
import time
import zlib
import zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import requests
from PIL import Image

BASE = "https://huggingface.co/datasets/OS-Copilot/OS-Atlas-data/resolve/main/"
SOURCES = {  # ad: (json, [zip parçaları]); mobile = AndroidWorld, web = SeeClick
    "mobile": ("mobile_domain/aw_mobile.json", ["mobile_domain/mobile_images.zip"]),
    "web": ("web_domain/seeclick_web.json", [f"web_domain/seeclick_web_image_a{c}" for c in "abcd"]),
}


def _cdn(path):
    """resolve yönlendirmesini bir kez çöz (imzalı CDN adresi saatlerce geçerli)."""
    for _ in range(6):
        try:
            r = requests.head(BASE + path, allow_redirects=True, timeout=60)
            r.raise_for_status()
            return r.url, int(r.headers["Content-Length"])
        except Exception as e:
            print("head tekrar", path, str(e)[:80])
            import time; time.sleep(20)
    raise RuntimeError(path)


class RemoteParts(io.RawIOBase):
    """Birden çok URL'yi art arda tek, aranabilir dosya gibi okur."""

    def __init__(self, paths):
        self.parts = [_cdn(p) for p in paths]
        self.size = sum(n for _, n in self.parts)
        self.pos = 0

    def seekable(self): return True
    def readable(self): return True
    def tell(self): return self.pos

    def seek(self, off, whence=0):
        self.pos = {0: off, 1: self.pos + off, 2: self.size + off}[whence]
        return self.pos

    def read(self, n=-1):
        if n < 0:
            n = self.size - self.pos
        out = self.read_at(self.pos, n)
        self.pos += len(out)
        return out

    def read_at(self, pos, n):
        """Durumsuz okuma: iş parçacıkları aynı anda kullanabilir."""
        out, start = bytearray(), 0
        for url, sz in self.parts:
            lo, hi = max(pos, start), min(pos + n, start + sz)
            if lo < hi:
                for i in range(5):
                    try:
                        r = requests.get(url, headers={"Range": f"bytes={lo - start}-{hi - start - 1}"}, timeout=120)
                        r.raise_for_status()
                        out += r.content
                        break
                    except Exception:
                        if i == 4:
                            raise
            start += sz
        return bytes(out)

    def member(self, zi):
        """Tek zip üyesini kendi Range isteğiyle çeker (zipfile'ın ortak kilidi olmadan)."""
        head = self.read_at(zi.header_offset, 30 + 1024 + zi.compress_size)
        n, m = struct.unpack("<HH", head[26:30])
        raw = head[30 + n + m: 30 + n + m + zi.compress_size]
        return raw if zi.compress_type == zipfile.ZIP_STORED else zlib.decompress(raw, -15)

    def readinto(self, b):
        d = self.read(len(b)); b[:len(d)] = d; return len(d)


def load_json(path, out):
    dst = out / Path(path).name
    if not dst.exists():
        url, _ = _cdn(path)
        with requests.get(url, stream=True, timeout=600) as r, open(dst, "wb") as f:
            r.raise_for_status()
            for c in r.iter_content(1 << 20):
                f.write(c)
    return json.load(open(dst))


def norm_items(rec):
    """OS-Atlas kaydını (görüntü adı, [(talimat, bbox)]) biçimine çevirir; bbox 0-1 ya da 0-1000 olabilir."""
    img = rec.get("img_filename") or rec.get("image") or rec.get("img")
    els = rec.get("elements") or rec.get("element") or []
    out = []
    for e in els:
        t = (e.get("instruction") or e.get("text") or "").strip()
        b = e.get("bbox")
        if t and b and len(b) == 4 and len(t) <= 80:
            out.append((t, b))
    return img, out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="data/osatlas")
    ap.add_argument("--n_screens", type=int, default=6000, help="kaynak başına ekran")
    ap.add_argument("--per_screen", type=int, default=3)
    ap.add_argument("--workers", type=int, default=16)
    ap.add_argument("--probe", action="store_true")
    ap.add_argument("--max_minutes", type=float, default=40, help="süre dolunca elimizdekiyle devam")
    a = ap.parse_args()
    out = Path(a.out)
    (out / "images").mkdir(parents=True, exist_ok=True)
    rng = random.Random(0)
    end = time.time() + a.max_minutes * 60
    rows = []
    for name, (js, zips) in SOURCES.items():
        recs = load_json(js, out)
        rp = RemoteParts(zips)
        z = zipfile.ZipFile(io.BufferedReader(rp, 1 << 20))
        names = {Path(i.filename).name: i for i in z.infolist() if not i.filename.endswith("/")}
        if a.probe:
            print(name, type(recs), len(recs), json.dumps(recs[:2], ensure_ascii=False)[:1500])
            k = list(names)[:3]
            print(name, "zip", len(names), k)
            im = Image.open(io.BytesIO(rp.member(names[k[0]]))); print("görüntü", im.size)
            continue
        rng.shuffle(recs)
        recs = [r for r in recs if Path(str(norm_items(r)[0])).name in names][: a.n_screens]
        print(name, "seçilen", len(recs))

        def one(rec, name=name, rp=rp, names=names):
            img, items = norm_items(rec)
            if time.time() > end:
                return []
            try:
                im = Image.open(io.BytesIO(rp.member(names[Path(img).name]))).convert("RGB")
            except Exception as e:
                print("atlandı", img, str(e)[:80]); return []
            W, H = im.size
            s = min(1.0, 1920 / max(W, H))
            if s < 1:
                im = im.resize((round(W * s), round(H * s)), Image.LANCZOS)
            dst = f"{name}__{Path(img).stem}.jpg"
            im.save(out / "images" / dst, quality=90)
            res = []
            for t, b in random.Random(img).sample(items, min(a.per_screen, len(items))):
                k = 1.0 if max(b) <= 1.0 else (1000.0 if max(b) <= 1000 else None)
                bb = [b[0] / k * im.width, b[1] / k * im.height, b[2] / k * im.width, b[3] / k * im.height] if k else [v * s for v in b]
                res.append({"image": f"images/{dst}", "bbox": [round(v, 1) for v in bb], "instruction": t,
                            "style": "desc", "group": f"osatlas/{name}"})
            return res

        with ThreadPoolExecutor(a.workers) as ex:
            for r in ex.map(one, recs):
                rows += r
    if not a.probe:
        with open(out / "train.jsonl", "w", encoding="utf-8") as f:
            for r in rows:
                f.write(json.dumps(r, ensure_ascii=False) + "\n")
        print("örnek", len(rows))


if __name__ == "__main__":
    main()
