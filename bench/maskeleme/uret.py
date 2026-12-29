"""Maskeleme sınaması için uydurma kişisel veri üretir; değerler rastgeledir, gerçek kişiye ait değildir."""
import json, random, sys
r = random.Random(int(sys.argv[1]) if len(sys.argv) > 1 else 2204)
N = 200
d = lambda n: "".join(r.choice("0123456789") for _ in range(n))
KALIP = ["Bilgileriniz: {} kaydedildi", "{}", "Alıcı: {}", "Hesap ayrıntısı {} (düzenle)", "Son işlem, {}, onaylandı", "Metin kutusu: {}", "• {} •", "Gönderen {} / okundu"]


def tckn():
    a = [r.randint(1, 9)] + [r.randint(0, 9) for _ in range(8)]
    a.append((sum(a[0:9:2]) * 7 - sum(a[1:8:2])) % 10)
    a.append(sum(a) % 10)
    return "".join(map(str, a))


def luhn_ok(s):
    t = 0
    for i, c in enumerate(reversed(s)):
        n = int(c) * (2 if i % 2 else 1)
        t += n - 9 if n > 9 else n
    return t % 10 == 0


def kart(ok=True):
    while True:
        s = r.choice(["4", "5", "9792"]); s += d(16 - len(s))
        if luhn_ok(s) == ok: return s


def iban():
    b = d(5) + "0" + d(16)
    k = 98 - int(b + "292700") % 97
    return f"TR{k:02d}{b}"


def dort(s, a=" "): return a.join(s[i:i + 4] for i in range(0, len(s), 4))
def cep(): return "5" + r.choice("034") + d(8)
def tel(f):
    p = cep(); return f.format(p[:3], p[3:6], p[6:8], p[8:])


AD = "Ayşe Mehmet Zeynep Hüseyin Elif İsmail Gülsüm Çağrı Şükran Ömer".split()
SOY = "Yılmaz Çelik Öztürk Şahin Kılıç Aydın Güneş Doğan Işık Uçar".split()
TR = {  # tür: (kapsam, üretici)
    "T.C. kimlik no": ("kapsanan", tckn),
    "IBAN, bitişik": ("kapsanan", iban),
    "IBAN, dörderli boşluklu": ("kapsanan", lambda: dort(iban())),
    "Kart, bitişik": ("kapsanan", kart),
    "Kart, boşluklu": ("kapsanan", lambda: dort(kart())),
    "Kart, tireli": ("kapsanan", lambda: dort(kart(), "-")),
    "E-posta": ("kapsanan", lambda: f"{r.choice(['ayse', 'mehmet.usta', 'zeynep_k', 'o-celik'])}{d(3)}@{r.choice(['ornek.com', 'posta.com.tr', 'okul.edu.tr'])}"),
    "Cep, 05XX XXX XX XX": ("kapsanan", lambda: tel("0{} {} {} {}")),
    "Cep, 05XXXXXXXXX": ("kapsanan", lambda: tel("0{}{}{}{}")),
    "Cep, +90 5XX XXX XX XX": ("kapsanan", lambda: tel("+90 {} {} {} {}")),
    "Cep, 0(5XX) XXX XX XX": ("kapsanan", lambda: tel("0({}) {} {} {}")),
    "Cep, 0 (5XX) XXX XX XX": ("kapsanan", lambda: tel("0 ({}) {} {} {}")),
    "Cep, 0 5XX XXX XXXX": ("kapsanan", lambda: tel("0 {} {} {}{}")),
    "Servis anahtarı": ("kapsanan", lambda: "sk-" + "".join(r.choice("abcdefXYZ0123456789") for _ in range(32))),
    "Parola eşi (parola: …)": ("kapsanan", lambda: "parola: " + "".join(r.choice("abcdefXYZ23456789") for _ in range(10))),
    "Sabit telefon": ("kapsanmayan", lambda: f"0{r.choice(['212', '312', '232'])} {d(3)} {d(2)} {d(2)}"),
    "Ad soyad": ("kapsanmayan", lambda: f"{r.choice(AD)} {r.choice(SOY)}"),
    "Adres": ("kapsanmayan", lambda: f"{r.choice(['Karanfil', 'Lale', 'Menekşe'])} Sokak No: {r.randint(1, 99)} Daire {r.randint(1, 20)}"),
    "Doğum tarihi": ("kapsanmayan", lambda: f"{r.randint(1, 28):02d}.{r.randint(1, 12):02d}.{r.randint(1940, 1965)}"),
    "Plaka": ("kapsanmayan", lambda: f"{r.randint(1, 81):02d} {r.choice('ABCDEFK')}{r.choice('ABCDEFK')} {d(3)}"),
}


def bozuk_tckn():
    s = tckn(); return s[:-1] + str((int(s[-1]) + r.randint(1, 9)) % 10)


NEG = {
    "11 hane (kimlik değil)": bozuk_tckn,
    "16 hane (kart değil)": lambda: kart(False),
    "Fiyat": lambda: f"{r.randint(1, 999)}.{d(3)},{d(2)} TL",
    "Tarih ve saat": lambda: f"{r.randint(1, 28):02d}.{r.randint(1, 12):02d}.2026 {r.randint(0, 23):02d}:{r.randint(0, 59):02d}",
    "Ürün kodu": lambda: f"SKU-{d(4)}-{d(4)}",
    "Kargo takip no": lambda: d(12),
}
for tur, (k, f) in list(TR.items()) + [(t, ("yanlış alarm", f)) for t, f in NEG.items()]:
    for i in range(N):
        v = f()
        print(json.dumps({"tur": tur, "kapsam": k, "deger": v, "metin": KALIP[i % len(KALIP)].format(v)}, ensure_ascii=False))
