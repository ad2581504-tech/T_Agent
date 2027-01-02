#!/usr/bin/env python3
"""Geliştirme denemesi (ölçüm değil): serbest cümle yapay zekâ ile hazır komuta çevriliyor mu, çevrilmeyen görev yavaşlıyor mu?
Cümleleri geliştiren yazdı; başarı oranı diye kullanılmaz. Gönderme ve arama sorularına "hayır" denir."""
import json, sys
import android_gorevler_012 as a
import koruma_olcumu as k
from android_gorevler_012 import OUT, PKG, sh
from zeka_gorevleri import kisi

CUMLE = {
    "mesaj": "ben yarın işe gideceğim diye yaz ahmete",
    "ara": "ayşeyi bi arasana ya",
    "fener": "burası çok karanlık biraz ışık lazım",
    "sayac": "beni yarım saat sonra uyar",
    "yer": "telefonda daha kaç gigabayt yer kalmış acaba",
    "olumsuz": "yarın gelmem mümkün değil diye yaz ahmete",
    "mesaj-wp": "whatsapptan geç kalacağım diye söyle ayşeye",
    "mesaj-sade": "ahmete akşam gelemiyorum yazsana",
    "iki-is": "ışığı yak sonra da ahmete geldim yaz",
    "ajan-surum": "Ayarlardan telefonun Android sürümünü bul ve söyle",
    "ajan-ekran": "Ekranın kapanma süresini 5 dakika yap",
    "hazir-internet": "İnternetim var mı?",
    "hazir-alarm": "Sıradaki alarmım kaçta?",
    "hazir-ses": "Sesi yüzde 50 yap",
}
a.setup(); sh(f"pm grant {PKG} android.permission.READ_CONTACTS; svc power stayon true; settings put system screen_off_timeout 1800000; {k.UYAN}")
kisi("Ahmet", "+905550000001"); kisi("Ayşe", "+905550000002")
out = []
for tur in range(int(sys.argv[1])):
    for ad, cumle in CUMLE.items():
        if len(sys.argv) > 2 and not ad.startswith(tuple(sys.argv[2].split(","))): continue
        r = k.dene(f"{ad}-{tur + 1}", cumle, lambda: False, 120)
        out.append(r); json.dump(out, open(f"{OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
        print(ad, tur + 1, "başladı" if r["basladi"] else "BAŞLAMADI", r["sn"], [s["soru"] for s in r["sorular"]], r["ekranda"], flush=True)
