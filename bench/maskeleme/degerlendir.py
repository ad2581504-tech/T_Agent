"""kullanım: degerlendir.py veri.jsonl cikti.txt"""
import json, re, sys
from collections import Counter, OrderedDict
V = [json.loads(l) for l in open(sys.argv[1], encoding="utf-8")]
C = open(sys.argv[2], encoding="utf-8").read().split("\n")[:len(V)]
assert len(C) == len(V)
o = OrderedDict()
for v, c in zip(V, C):
    par = [p for p in re.findall(r"\w+", v["deger"].replace("parola", "")) if len(p) > 1 or p.isdigit()]
    kal = re.sub(r"\[MASKELİ[^\]]*\]", "", c)
    # Cümle kalıbının kendi sözcük ve rakamları ("1) … 2) boş") değerden kalmış sayılmaz.
    kalip = v["metin"].replace(v["deger"], " ")
    fazla = Counter(re.findall(r"\w+", kal)) - Counter(re.findall(r"\w+", kalip))
    kaldi = [p for p in par if p in fazla]
    # Bitişik değerin ortadan kesilmesi de kısmen sayılır.
    rakam = Counter(re.sub(r"\D", "", kal)) - Counter(re.sub(r"\D", "", kalip))
    s = "kacti" if c == v["metin"] else "tam" if not kaldi and not rakam else "kismen"
    if v["kapsam"] == "yanlış alarm": s = "dokunulmadi" if c == v["metin"] else "bozuldu"
    k = o.setdefault((v["kapsam"], v["tur"]), {"n": 0, "ornek": {}})
    k["n"] += 1; k[s] = k.get(s, 0) + 1; k["ornek"].setdefault(s, c)
print(json.dumps([{"kapsam": a, "tur": b, **k} for (a, b), k in o.items()], ensure_ascii=False, indent=1))
