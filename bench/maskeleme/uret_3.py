"""Üçüncü maskeleme ölçümünün verisi: plaka ve etiketli doğum tarihi (Windows ve Android 0.14), eski türler yeni tohumla.
Değerler uydurmadır. kullanım: uret_3.py > veri.jsonl"""
import io, json, os, runpy, sys
from contextlib import redirect_stdout
os.environ["TOHUM"] = "20270102"
sys.argv = [sys.argv[0], "metin"]
with redirect_stdout(io.StringIO()):
    u = runpy.run_path(__file__.replace("uret_3.py", "uret_2.py"))
r, d, n, KALIP = u["r"], u["d"], u["n"], u["KALIP"]
AY = "Ocak Şubat Mart Nisan Mayıs Haziran Temmuz Ağustos Eylül Ekim Kasım Aralık".split()
il = lambda: f"{n(1, 81):02d}"
h = lambda k: "".join(r.choice("ABCDEFGHJKLMNPRSTUVYZ") for _ in range(k))
PLAKA = {
    "Plaka, 1 harf": lambda: f"{il()} {h(1)} {d(4)}",
    "Plaka, 2 harf": lambda: f"{il()} {h(2)} {d(r.choice([3, 4]))}",
    "Plaka, 3 harf": lambda: f"{il()} {h(3)} {d(r.choice([2, 3]))}",
    "Plaka, bitişik": lambda: f"{il()}{h(r.choice([2, 3]))}{d(3)}",
}
DOGUM = {
    "Doğum tarihi, gg.aa.yyyy": (lambda: f"{n(1, 28):02d}.{n(1, 12):02d}.{n(1935, 2012)}", ["Doğum Tarihi: {}", "DOĞUM TARİHİ: {}", "doğum tarihim {}", "Doğum tarihi {} olan hasta"]),
    "Doğum tarihi, gg/aa/yyyy": (lambda: f"{n(1, 28):02d}/{n(1, 12):02d}/{n(1935, 2012)}", ["Doğum Tarihi: {}", "Doğum günü: {}", "D. Tarihi: {}"]),
    "Doğum tarihi, ay adıyla": (lambda: f"{n(1, 28)} {r.choice(AY)} {n(1935, 2012)}", ["Doğum tarihi: {}", "Doğum tarihiniz: {}", "doğum günüm {}"]),
}
NEG = {
    "Depolama ve bellek": lambda: f"{r.choice([8, 12, 16, 32])} GB {r.choice([128, 256, 512])} GB",
    "Tarih, etiketsiz": lambda: f"{n(1, 28):02d}.{n(1, 12):02d}.2027",
    "Tarih, başka etiketli": lambda: f"Son ödeme tarihi: {n(1, 28):02d}.{n(1, 12):02d}.2027",
    "Fiyat ve adet": lambda: f"{n(10, 81)} TL {n(100, 999)} adet",
    "Uçuş ve otobüs seferi": lambda: f"{r.choice(['TK', 'PC', 'VF'])} {d(4)} kapı {n(10, 60)}",
    "Oda ve blok": lambda: f"{h(1)} Blok {n(1, 81)} no {d(3)}",
}


def yaz(tur, kapsam, v, kalip):
    print(json.dumps({"tur": tur, "kapsam": kapsam, "deger": v, "metin": kalip.format(v)}, ensure_ascii=False))


for tur, f in PLAKA.items():
    for i in range(500): yaz(tur, "kapsanan", f(), KALIP[i % len(KALIP)])
for tur, (f, k) in DOGUM.items():
    for i in range(500): yaz(tur, "kapsanan", f(), k[i % len(k)])
for tur, f in NEG.items():
    for i in range(500): yaz(tur, "yanlış alarm", f(), KALIP[i % len(KALIP)])
for tur, kapsam, v, kalip in u["metin"]():
    if kapsam != "kapsanmayan": yaz(tur, kapsam, v, kalip)
