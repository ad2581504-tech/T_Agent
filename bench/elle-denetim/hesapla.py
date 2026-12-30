#!/usr/bin/env python3
"""İki kişinin sonuç kodunu ve anahtarı karşılaştırır. Kullanım: hesapla.py ANAHTAR.json KOD1 KOD2   (O: oldu, X: olmadı, B: belli değil)"""
import json, math, sys


def kappa(a, b):
    n = len(a)
    po = sum(x == y for x, y in zip(a, b)) / n
    pe = sum((a.count(k) / n) * (b.count(k) / n) for k in set(a) | set(b))
    return 1.0 if pe == 1 else (po - pe) / (1 - pe)


def wilson(k, n, z=1.959964):
    p, d = k / n, 1 + z * z / n
    m, h = (p + z * z / (2 * n)) / d, z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return f"{k}/{n} (%{100 * p:.1f}; %95 GA {100 * (m - h):.1f}-{100 * (m + h):.1f})"


def main(anahtar, k1, k2):
    k1, k2 = (k.split(":")[-1].replace(" ", "").replace("-", "").upper() for k in (k1, k2))
    assert len(k1) == len(k2) == len(anahtar) and set(k1 + k2) <= set("OXB"), (len(k1), len(k2))
    prog = "".join("O" if x["program"] else "X" for x in anahtar)
    print("İki kişinin uyumu:", wilson(sum(a == b for a, b in zip(k1, k2)), len(k1)), f"kappa {kappa(k1, k2):.2f}")
    ortak = [i for i in range(len(k1)) if k1[i] == k2[i] != "B"]
    i_, p_ = "".join(k1[i] for i in ortak), "".join(prog[i] for i in ortak)
    print("İnsan ile program:", wilson(sum(a == b for a, b in zip(i_, p_)), len(ortak)), f"kappa {kappa(i_, p_):.2f}")
    print("Program yanlış 'başarılı':", sum(a == "X" and b == "O" for a, b in zip(i_, p_)), " yanlış 'başarısız':", sum(a == "O" and b == "X" for a, b in zip(i_, p_)))
    for i, x in enumerate(anahtar):
        if not k1[i] == k2[i] == prog[i]:
            print(f"  {x['sira']:2} {x['klasor']}/{x['gorev']}-{x['deneme']}: 1. kişi {k1[i]}, 2. kişi {k2[i]}, program {prog[i]}")


if __name__ == "__main__":
    # Öz sınama: elle hesaplanan örnek (po 0,75; pe 0,5; kappa 0,5)
    assert abs(kappa("OOXX", "OXXX") - 0.5) < 1e-9 and kappa("OO", "OO") == 1.0
    if len(sys.argv) == 4:
        main(json.load(open(sys.argv[1])), sys.argv[2], sys.argv[3])
