"""kullanım: resim_degerlendir.py kayit.json kutular.jsonl — değerin yazıldığı yerin ne kadarı karartıldı?
Tam: değerin yatayda en az %95'i, yüksekliğinin en az yarısını örten kutularla kaplı."""
import json, sys
from collections import OrderedDict
K = json.load(open(sys.argv[1], encoding="utf-8"))
B = {j["kare"]: j["kutular"] for j in map(json.loads, open(sys.argv[2], encoding="utf-8"))}
o = OrderedDict()
for k in K:
    x0, y0, x1, y1 = k["yer"]
    araliklar = sorted((max(x0, x), min(x1, x + w)) for x, y, w, h in B[k["kare"]]
                       if min(y1, y + h) - max(y0, y) >= (y1 - y0) / 2 and x < x1 and x + w > x0)
    kapali, son = 0, x0
    for a, b in araliklar:
        a = max(a, son)
        if b > a: kapali += b - a; son = b
    oran = kapali / (x1 - x0)
    s = "tam" if oran >= .95 else "kismen" if oran > .05 else "hic"
    t = o.setdefault((k["kapsam"], k["tur"]), {"n": 0, "tam": 0, "kismen": 0, "hic": 0, "tam_olmayan": []})
    t["n"] += 1; t[s] += 1
    if (s != "tam") == (k["kapsam"] == "kapsanan"): t["tam_olmayan"].append([k["kare"], k["punto"], k["font"], round(oran, 2)])
print(json.dumps([{"kapsam": a, "tur": b, **t} for (a, b), t in o.items()], ensure_ascii=False, indent=1))
