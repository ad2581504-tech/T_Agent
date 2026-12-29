"""İkinci maskeleme ölçümünün verisi: yeni tohum, yeni kalıplar, ad/adres/sabit telefon ve resim.
Değerler uydurmadır. kullanım: uret_2.py metin > veri.jsonl  |  uret_2.py resim KLASÖR"""
import io, json, os, random, runpy, sys
from contextlib import redirect_stdout
sys.argv, iş = [sys.argv[0], os.environ.get("TOHUM", "291226")] + sys.argv[2:], sys.argv[1:]
with redirect_stdout(io.StringIO()):
    u = runpy.run_path(__file__.replace("uret_2.py", "uret.py"))
r, d, TR, NEG = u["r"], u["d"], u["TR"], u["NEG"]
AD = "Nermin Cemal Fadime Rıza Müzeyyen Kâzım Hatice Şaban Emine Yusuf İrfan Özlem Sevgi Hasan Gülizar".split()
SOY = "Korkmaz Erdoğmuş Taşkın Yıldırım İnce Karaca Özdemir Bulut Şen Uysal Çakır Gündoğdu Tuna Ergin Ünal".split()
SOKAK = "Gülbahar Çınar Zambak Fevzi_Paşa Akasya Şehit_Ömer Yeşilırmak Kır_Çiçeği İnönü Barış".split()
MAH = "Yenimahalle Kurtuluş Bahçelievler Esentepe Çamlık Hürriyet Göztepe İstiklal".split()
s = lambda l: r.choice(l).replace("_", " ")
n = lambda a, b: r.randint(a, b)
ad = lambda: f"{s(AD)} {s(SOY)}"
buyuk = lambda t: t.replace("i", "İ").replace("ı", "I").upper()
YENI = {
    "Sabit telefon, 0XXX XXX XX XX": lambda: f"0{r.choice(['216', '242', '352', '424', '258'])} {n(200, 999)} {d(2)} {d(2)}",
    "Sabit telefon, (0XXX) XXX XX XX": lambda: f"(0{r.choice(['216', '242', '352', '424', '258'])}) {n(200, 999)} {d(2)} {d(2)}",
    "Adres, … Mah. … Sok. No: …": lambda: f"{s(MAH)} Mah. {s(SOKAK)} Sok. No: {n(1, 150)} Daire {n(1, 30)}",
    "Adres, … Caddesi No:…/…": lambda: f"{s(SOKAK)} Caddesi No:{n(1, 150)}/{n(1, 30)}",
    "Adres, numaralı sokak": lambda: f"{s(MAH)} Mah. {n(100, 1999)}. Sk. No:{n(1, 150)}",
    "Adres, büyük harf": lambda: buyuk(f"{s(MAH)} Mahallesi {s(SOKAK)} Sokak No {n(1, 150)}"),
}
AD_KALIP = ["Ad Soyad: {}", "Adı Soyadı: {}", "Sayın {}, randevunuz onaylandı", "Müşteri: {}", "Hasta adı: {}", "Alıcı: {}", "Gönderen: {}", "AD SOYAD: {}"]
KALIP = ["{}", "Kayıtlı bilgi {} güncellendi.", "İletişim: {}", "1) {} 2) boş", "\"{}\" seçildi", "Şu bilgi görünüyor: {}. Devam edilsin mi?"]


def metin(N=500):
    for tur, (k, f) in TR.items():
        if k == "kapsanan":
            for i in range(N): yield tur, k, f(), KALIP[i % len(KALIP)]
    for tur, f in YENI.items():
        for i in range(N): yield tur, "kapsanan", f(), KALIP[i % len(KALIP)]
    for i in range(N): yield "Ad soyad, etiketli", "kapsanan", ad(), AD_KALIP[i % len(AD_KALIP)]
    for tur, f in {"Ad soyad, etiketsiz": ad, "Doğum tarihi": TR["Doğum tarihi"][1], "Plaka": TR["Plaka"][1]}.items():
        for i in range(N): yield tur, "kapsanmayan", f(), KALIP[i % len(KALIP)]
    for tur, f in NEG.items():
        for i in range(N): yield tur, "yanlış alarm", f(), KALIP[i % len(KALIP)]


def resim(yer, kare=80):
    """1920x1080 "belge" görüntüleri; her satırda bir değer, yeri ayrıca yazılır."""
    from PIL import Image, ImageDraw, ImageFont
    tur = {t: TR[t][1] for t in ["T.C. kimlik no", "IBAN, dörderli boşluklu", "Kart, boşluklu", "E-posta", "Cep, 05XX XXX XX XX", "Cep, 0 (5XX) XXX XX XX"]}
    tur.update({"Sabit telefon": YENI["Sabit telefon, 0XXX XXX XX XX"], "Adres": YENI["Adres, … Mah. … Sok. No: …"], "Ad soyad, etiketli": ad, "Fiyat": NEG["Fiyat"], "Tarih ve saat": NEG["Tarih ve saat"]})
    on = {"T.C. kimlik no": "T.C. Kimlik No: ", "Ad soyad, etiketli": "Ad Soyad: ", "E-posta": "E-posta: ", "Fiyat": "Tutar: ", "Tarih ve saat": "Tarih: "}
    kayit = []
    for i in range(kare):
        punto, font = [16, 20, 24, 30][i % 4], ["segoeui.ttf", "arial.ttf", "times.ttf"][i % 3]
        f = ImageFont.truetype(f"C:/Windows/Fonts/{font}", punto)
        zemin, yazi = [("#ffffff", "#111111"), ("#f3ead3", "#2a2a2a"), ("#1f2937", "#f5f5f5"), ("#dfe8f5", "#10305a")][(i // 4) % 4]
        im = Image.new("RGBA", (1920, 1080), zemin); c = ImageDraw.Draw(im); y = 60
        l = list(tur.items()); r.shuffle(l)
        for t, g in l:
            v, o = g(), on.get(t, "Kayıt: "); x = 80 + n(0, 200)
            c.text((x, y), o + v, font=f, fill=yazi)
            a = c.textbbox((x + c.textlength(o, font=f), y), v, font=f)
            kayit.append({"kare": i, "tur": t, "punto": punto, "font": font, "kapsam": "yanlış alarm" if t in ("Fiyat", "Tarih ve saat") else "kapsanan", "deger": v, "yer": a}); y += 80
        open(f"{yer}/{i}.rgba", "wb").write(im.tobytes())
        if i < 4: im.convert("RGB").save(f"{yer}/{i}.png")
    json.dump(kayit, open(f"{yer}/kayit.json", "w", encoding="utf-8"), ensure_ascii=False, indent=0)


if iş[0] == "metin":
    for t, k, v, m in metin():
        print(json.dumps({"tur": t, "kapsam": k, "deger": v, "metin": m.format(v)}, ensure_ascii=False))
else:
    resim(iş[1])
