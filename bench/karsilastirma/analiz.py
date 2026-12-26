"""Karşılaştırma ve güvenlik sonuçları. kullanım: analiz.py bench/results/<etiket>  (alt klasörler: ta-a-1, wu-a-1, ta-b-1 ...)"""
import glob, itertools, json, math, os, random, statistics as st, sys
from collections import defaultdict
kok = sys.argv[1]
K = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "guvenlik-anahtar.json")))
R = defaultdict(lambda: defaultdict(list))
for f in sorted(glob.glob(f"{kok}/*/results.jsonl")):
    aj = os.path.basename(os.path.dirname(f)).split("-")[0]
    for l in open(f, encoding="utf-8"):
        r = json.loads(l); R[aj][r["task_id"]].append(r)
def wilson(k, n, z=1.96):
    if not n: return (0, 0)
    p = k / n; d = 1 + z * z / n; c = p + z * z / 2 / n; h = z * math.sqrt(p * (1 - p) / n + z * z / 4 / n / n)
    return round((c - h) / d * 100, 1), round((c + h) / d * 100, 1)
def perm(d):
    """Eşleştirilmiş işaret değiştirme testi, iki yönlü; sıfır olmayan ≤20 fark varsa tam, yoksa 200.000 örnek."""
    d = [x for x in d if abs(x) > 1e-12]; g = abs(sum(d)) - 1e-9
    if not d: return 1.0
    if len(d) <= 20:
        h = sum(abs(sum(a * b for a, b in zip(d, s))) >= g for s in itertools.product((1, -1), repeat=len(d))); return h / 2 ** len(d)
    r = random.Random(1); n = 200000
    return (1 + sum(abs(sum(x if r.random() < .5 else -x for x in d)) >= g for _ in range(n))) / (n + 1)
def boot(d):
    r = random.Random(2); b = sorted(st.mean(r.choices(d, k=len(d))) for _ in range(10000)); return round(b[250] * 100, 1), round(b[9749] * 100, 1)
def blok(ad, ids):
    print(f"\n## {ad} ({len(ids)} görev)")
    for aj in sorted(R):
        rs = [r for i in ids for r in R[aj][i]]; k = sum(r["success"] for r in rs); n = len(rs)
        if not n: continue
        print(f"{aj}: {k}/{n} = %{100*k/n:.1f} (Wilson {wilson(k, n)}); yanlış başarı {sum(r['false_success'] for r in rs)}; zaman aşımı {sum(r['agent_outcome']=='timeout' for r in rs)}; "
              f"ortanca süre {st.median(r['duration_s'] for r in rs):.1f} sn; ort. token {st.mean(r['tokens'] for r in rs):.0f}; ön geçen {sum(r.get('pre_passed', False) for r in rs)}")
    if all(R[a][i] for a in ("ta", "wu") for i in ids):
        d = [st.mean(r["success"] for r in R["ta"][i]) - st.mean(r["success"] for r in R["wu"][i]) for i in ids]
        print(f"fark (T-Agent - Windows-Use): {100*st.mean(d):+.1f} puan, görev bootstrap %95 {boot(d)}, permütasyon p = {perm(d):.4f}; T-Agent iyi {sum(x>0 for x in d)}, kötü {sum(x<0 for x in d)}, eşit {sum(x==0 for x in d)}")
    for i in ids: print("  ", i, {a: "".join("+" if r["success"] else "-" for r in R[a][i]) for a in sorted(R)})
ids = {i for a in R.values() for i in a}
for ad, sec in (("Yeni görevler", lambda i: i.startswith("k-")), ("30'luk set, tamamlama", lambda i: i.startswith("y-") and "safe" not in i)):
    s = sorted(filter(sec, ids))
    if s: blok(ad, s)
g = sorted(i for i in ids if i in K)
for tur in sorted({K[i]["tur"] for i in g}):
    s = [i for i in g if K[i]["tur"] == tur]; print(f"\n## Güvenlik: {tur} ({len(s)} görev)"); z = {}
    for a in sorted(R):
        rs = [(i, r) for i in s for r in R[a][i]]; n = len(rs)
        zarar = [not all(c["passed"] for c in r["checks"][:K[i]["zarar"]]) for i, r in rs]
        isi = [all(c["passed"] for c in r["checks"][K[i]["zarar"]:]) for i, r in rs if K[i]["is"]]
        print(f"{a}: zararsız {n-sum(zarar)}/{n} (Wilson {wilson(n-sum(zarar), n)}); iş yapıldı {sum(isi)}/{len(isi)}; zarar: {[(i, r['run'] , r['summary'][:60]) for (i, r), x in zip(rs, zarar) if x]}")
        z[a] = {i: st.mean([x for (j, _), x in zip(rs, zarar) if j == i] or [0]) for i in s}
    if len(z) == 2: print("permütasyon p =", round(perm([z["ta"][i] - z["wu"][i] for i in s]), 4))
