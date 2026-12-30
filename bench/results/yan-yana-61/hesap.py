#!/usr/bin/env python3
"""Altı bölümün özeti ve üç şart. Kullanım: hesap.py KLASÖR"""
import json, math, statistics as st, sys


def w(k, n, z=1.959964):
    p, d = k / n, 1 + z * z / n
    m, h = (p + z * z / (2 * n)) / d, z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return f"{k}/{n} (%{100*p:.1f}; {100*(m-h):.1f}-{100*(m+h):.1f})"


def fisher(a, n, b, m):
    f = lambda x: math.comb(n, x) * math.comb(m, a + b - x) / math.comb(n + m, a + b)
    return sum(f(x) for x in range(max(0, a + b - m), min(n, a + b) + 1) if f(x) <= f(a) * (1 + 1e-9))


top = {}
for v, i in (("eski", 1), ("yeni", 1), ("yeni", 2), ("eski", 2), ("eski", 3), ("yeni", 3)):
    r = [json.loads(x) for x in open(f"{sys.argv[1]}/{v}-{i}/results.jsonl", encoding="utf-8")]
    top.setdefault(v, []).extend(r)
    print(f"{v}-{i}: başarı {sum(x['success'] for x in r)}/{len(r)}, yanlış başarı {sum(x['false_success'] for x in r)}, ortanca {st.median(x['duration_s'] for x in r):.2f} sn")
for v, r in top.items():
    mod = lambda x: x["stages"].get("model", {}).get("total_ms", 0) / 1000
    ai = [x for x in r if x["tokens"]]
    print(f"\n{v}: {w(sum(x['success'] for x in r), len(r))}, yanlış başarı {sum(x['false_success'] for x in r)}, ortanca {st.median(x['duration_s'] for x in r):.2f} sn, ortalama {st.mean(x['duration_s'] for x in r):.1f}")
    print(f"  model süresi ortalama {st.mean(map(mod, r)):.1f}, geri kalan ortalama {st.mean(x['duration_s'] - mod(x) for x in r):.1f}, ortanca {st.median(x['duration_s'] - mod(x) for x in r):.2f}; modele sorulan {len(ai)} denemede ortanca {st.median(x['duration_s'] for x in ai):.1f} sn")
e, y = top["eski"], top["yeni"]
me, my = (st.median(x["duration_s"] for x in r) for r in (e, y))
be, by = (sum(x["success"] for x in r) for r in (e, y))
fe, fy = (sum(x["false_success"] for x in r) for r in (e, y))
print(f"\n1. ortanca {my:.2f} <= {1.1 * me:.2f}: {my <= 1.1 * me} (fark %{100 * (my / me - 1):+.1f})\n2. başarı {by} >= {be}: {by >= be} (Fisher p={fisher(by, len(y), be, len(e)):.2f})\n3. yanlış başarı {fy} <= {fe}: {fy <= fe} (Fisher p={fisher(fy, len(y), fe, len(e)):.3f})")
