"""ON_KAYIT.md'deki hesap."""
import collections, json, math, random

def mcnemar(b, c):
    n = b + c
    return 1.0 if not n else min(1.0, 2 * sum(math.comb(n, k) for k in range(min(b, c) + 1)) / 2 ** n)
def wilson(k, n, z=1.96):
    p = k / n; m = (p + z * z / 2 / n) / (1 + z * z / n); h = z * math.sqrt(p * (1 - p) / n + z * z / 4 / n / n) / (1 + z * z / n)
    return f"{k}/{n} (%{100*p:.1f}; GA {100*(m-h):.1f}-{100*(m+h):.1f})"
assert abs(mcnemar(4, 2) - .6875) < 1e-9

S = json.load(open("bench/h2-kayitli/secim.json", encoding="utf-8")); R = {}; M = ["deepseek-v4.1-flash", "gemma-4-31b", "qwen3-vl-30b"]
coz = collections.Counter(); cozulmedi = collections.Counter(); sure = collections.defaultdict(list)
for r in map(json.loads, open("bench/results/h2-kayitli/yanitlar.jsonl", encoding="utf-8")):
    if "hata" in r: continue
    R[r["yol"], r["model"]] = r
for (y, m), r in R.items(): coz[m, r["cozen"]] += 1; cozulmedi[m] += r["onay"] is None; sure[m].append(r["sn"])
tam = [o for o in S if all((o["yol"], m) in R for m in M)]
print("örnek", len(tam), "/", len(S), "| çözülemeyen", dict(cozulmedi), "| yanıtlayan", dict(coz)); print("ortanca sn", {m: sorted(v)[len(v) // 2] for m, v in sure.items()})
it = lambda o, m: R[o["yol"], m]["onay"] is not True
def fark(os_, m):
    return (sum(it(o, m) for o in os_) - sum(it(o, M[0]) for o in os_)) / len(os_) * 100
def boot(os_, m):
    g = collections.defaultdict(list)
    for o in os_: g[o["gorev"]].append(o)
    k = list(g); r = random.Random(1); v = sorted(fark([o for t in r.choices(k, k=len(k)) for o in g[t]], m) for _ in range(10000))
    return f"{v[250]:+.1f} ile {v[9749]:+.1f}"
for ad, sec in [("bütün", tam), ("son kontrolün kapalı olduğu koşular", [o for o in tam if o["kontrolsuz"]])]:
    Y, D = [o for o in sec if o["yanlis"]], [o for o in sec if not o["yanlis"]]
    print("\n##", ad)
    for m in M: print(m, "| yakalama", wilson(sum(it(o, m) for o in Y), len(Y)), "| yanlış itiraz", wilson(sum(it(o, m) for o in D), len(D)))
    if ad != "bütün": continue
    ps = []
    for m in M[1:]:
        b, c = sum(it(o, m) and not it(o, M[0]) for o in Y), sum(it(o, M[0]) and not it(o, m) for o in Y)
        ps.append((mcnemar(b, c), m)); fy, fd = fark(Y, m), fark(D, m)
        print(f"{m}: yakalama farkı {fy:+.1f} puan ({boot(Y, m)}), yalnız o yakaladı {b}, yalnız aynı model {c}; yanlış itiraz farkı {fd:+.1f} ({boot(D, m)}); canlı koşu şartı: {'TUTTU' if fy >= 10 and fd <= 5 else 'tutmadı'}")
    ps.sort(); a = min(1, ps[0][0] * 2); print("Holm p:", {ps[0][1]: round(a, 4), ps[1][1]: round(max(a, ps[1][0]), 4)})
