#!/usr/bin/env python3
"""Ayar anahtarı komutları (yapay zekâ yok): ayar_anahtarlari.py tr|en N. Kurallar: bench/results/aday-0132-android/ON_KAYIT.md"""
import json, re, sys, time
import android_gorevler_012 as a

G = lambda alan, ad: a.sh(f"settings get {alan} {ad}").strip()
# (ad, komut, hazırlık, telefondan kanıt)
ISLER = [
    ("wifi-kapat", "Wi-Fi'yi kapat", "svc wifi enable", lambda: G("global", "wifi_on") == "0"),
    ("wifi-ac", "Wi-Fi'yi aç", "svc wifi disable", lambda: G("global", "wifi_on") != "0"),
    ("bluetooth-kapat", "Bluetooth'u kapat", "svc bluetooth enable", lambda: G("global", "bluetooth_on") == "0"),
    ("konum-kapat", "Konumu kapat", "cmd location set-location-enabled true", lambda: G("secure", "location_mode") == "0"),
    ("ucak-ac", "Uçak modunu aç", "cmd connectivity airplane-mode disable", lambda: G("global", "airplane_mode_on") == "1"),
    ("karanlik-ac", "Karanlık modu aç", "cmd uimode night no", lambda: "yes" in a.sh("cmd uimode night")),
    ("pil-ac", "Pil tasarrufunu aç", "dumpsys battery unplug; settings put global low_power 0", lambda: G("global", "low_power") == "1"),
    ("dondurme-kapat", "Otomatik döndürmeyi kapat", "settings put system accelerometer_rotation 1", lambda: G("system", "accelerometer_rotation") == "0"),
]
a.setup()
if sys.argv[1] == "tr":
    a.sh("setprop persist.sys.locale tr-TR; setprop ctl.restart zygote"); time.sleep(20)
    for _ in range(60):
        if a.sh("getprop sys.boot_completed").strip() == "1" and "mCurrentFocus" in a.sh("dumpsys window | grep mCurrentFocus"): break
        time.sleep(3)
    time.sleep(15); a.sh("input keyevent 82")
a.sh("svc power stayon true"); son = []
for tur in range(1, int(sys.argv[2]) + 1):
    for ad, komut, hazirla, kanit in ISLER:
        a.sh(hazirla); time.sleep(4)
        if kanit(): son.append({"ad": f"{ad}-{tur}", "gecersiz": "hazırlık tutmadı"}); print(son[-1]); continue
        r = a.run(f"{ad}-{tur}", komut, lambda w: kanit(), "", False, 60)
        m = re.search(r"· (\d+) saniye", " ".join(n["text"] for n in a.nodes()))
        r["kart_sn"] = int(m[1]) if m else None; r["tamamlandi"] = "Tamamlandı" in r["sonuc_metni"]; r["yanlis_tamam"] = r["tamamlandi"] and not r["oldu"]
        r.pop("gunluk"); son.append(r); json.dump(son, open(f"{a.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
        a.sh("cmd connectivity airplane-mode disable; cmd uimode night no; settings put global low_power 0; dumpsys battery reset")
for r in son: print("OZET", r["ad"], r.get("oldu"), r.get("kart_sn"), r.get("tamamlandi"), r.get("gecersiz", ""))
