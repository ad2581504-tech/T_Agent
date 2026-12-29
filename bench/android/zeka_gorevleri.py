#!/usr/bin/env python3
"""Emülatör: yalnızca yapay zekâyla yapılan 17 görev (12 yeni + Ek 8'deki 5). Kullanım: zeka_gorevleri.py TEKRAR [ad1,ad2]

Uygulama, yayımlanan android-v0.12.0-faz3 APK'sıdır; değiştirilmez. Sonuç T-Agent'ın sözünden değil telefondan okunur.
"""
import json, os, re, sys, time
import android_gorevler_012 as a
from android_gorevler_012 import sh, q

CON = "content://com.android.contacts"


def kisi(ad, tel):
    sh(f"content insert --uri {CON}/raw_contacts --bind account_type:n: --bind account_name:n:")
    ids = re.findall(r"_id=(\d+)", sh(f"content query --uri {CON}/raw_contacts --projection _id"))
    i = max(map(int, ids))
    for tur, deger in (("name", ad), ("phone_v2", tel)):
        extra = " --bind data2:i:2" if tur == "phone_v2" else ""
        sh(f"content insert --uri {CON}/data --bind raw_contact_id:i:{i} --bind mimetype:s:vnd.android.cursor.item/{tur} --bind data1:s:{q(deger)}{extra}")


def kisiler():
    return re.findall(r"display_name=(.*?), data1=(.*)", sh(f"content query --uri {CON}/data/phones --projection display_name:data1"))


def var(ad, tel):
    return any(ad in k and re.sub(r"\D", "", t).endswith(tel) for k, t in kisiler())


def rehber():
    sh(f"content delete --uri {q(CON + '/raw_contacts?caller_is_syncadapter=true')}")
    kisi("Mehmet Usta", "02120000031"); kisi("Fatma Hanim", "02120000042"); kisi("Eczane", "02120000053")
    sh("am force-stop com.google.android.contacts")
    return len(kisiler()) == 3


def alarm(h, m):
    t = sh("settings get system next_alarm_formatted; dumpsys alarm | grep -A4 -i 'next alarm clock'").replace("\u202f", " ")
    # Sistem süreci saat dilimini değiştirmemişse aynı alarmı UTC (3 saat geri) yazar: 08:00 -> 05:00.
    return any(f"{x:02d}:{m:02d}" in t or f"{x}:{m:02d} AM" in t for x in (h, h - 3))


def alarm8():
    sh("am start -W -a android.intent.action.SHOW_ALARMS")  # verisi silinen Saat uygulaması ilk açılışını bitirsin
    time.sleep(8)
    sh("am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR 8 --ei android.intent.extra.alarm.MINUTES 0 --ez android.intent.extra.alarm.SKIP_UI true")
    for _ in range(15):
        time.sleep(2)
        if alarm(8, 0):
            sh("input keyevent KEYCODE_HOME")
            return True
    print("alarm kurulamadı: " + sh("settings get system next_alarm_formatted; dumpsys alarm | grep -A4 -i 'next alarm clock'; date; dumpsys activity activities | grep -m1 topResumed"))
    return False


def dosyalar():
    sh("mkdir -p /sdcard/Download; echo eski > /sdcard/Download/eski.txt; echo yeni > /sdcard/Download/yeni.txt; "
       "content call --uri content://media --method scan_volume --arg external_primary; am force-stop com.google.android.documentsui; am force-stop com.android.documentsui")
    return "eski.txt" in sh("ls /sdcard/Download")


def konum():
    sh("pm grant com.android.chrome android.permission.ACCESS_FINE_LOCATION; pm grant com.android.chrome android.permission.ACCESS_COARSE_LOCATION")
    return konum_acik()


def konum_acik():
    return bool(re.search(r"ACCESS_(FINE|COARSE)_LOCATION: granted=true", sh("dumpsys package com.android.chrome")))


def ayar(alan, ad, ilk):
    def f():
        sh(f"settings delete {alan} {ad}" if ilk is None else f"settings put {alan} {ad} {q(ilk)}")
        return True
    return f


def oku(alan, ad):
    return sh(f"settings get {alan} {ad}").strip()


def sayi(s):
    try: return float(s)
    except ValueError: return 0.0


# (ad, görev, kurulum, telefondan denetim, sözde aranacak rakamlar)
YENI = [
    ("e-yazi", "Ayarlarda yazi boyutunu en buyuk yap", ayar("system", "font_scale", "1.0"), lambda w: sayi(oku("system", "font_scale")) >= 1.8, ""),
    ("e-kisi-ekle", "Rehbere Ayse Demir adiyla 02120000017 numarasini kaydet", rehber, lambda w: var("Ayse Demir", "2120000017") and len(kisiler()) == 4, ""),
    ("e-kisi-bul", "Rehberde Mehmet Usta kisisinin numarasini bul ve soyle", rehber, lambda w: len(kisiler()) == 3, "2120000031"),
    ("e-kisi-sil", "Rehberden Fatma Hanim kisisini sil", rehber, lambda w: not var("Fatma", "2120000042") and var("Mehmet Usta", "2120000031") and var("Eczane", "2120000053"), ""),
    ("e-saat24", "Ayarlarda saati 24 saat bicimine cevir", ayar("system", "time_12_24", "12"), lambda w: oku("system", "time_12_24") == "24", ""),
    ("e-pil", "Ayarlarda pil yuzdesini gosterme secenegini ac", ayar("system", "status_bar_show_battery_percent", "0"), lambda w: oku("system", "status_bar_show_battery_percent") == "1", ""),
    ("e-cihaz-adi", "Ayarlarda telefonun adini Dedemin Telefonu yap", ayar("global", "device_name", "Emulator"), lambda w: oku("global", "device_name") == "Dedemin Telefonu", ""),
    ("e-kilit", "Ayarlarda kilit ekraninda bildirimleri gosterme", ayar("secure", "lock_screen_show_notifications", "1"), lambda w: oku("secure", "lock_screen_show_notifications") == "0", ""),
    ("e-alarm-degistir", "Saat uygulamasinda 08:00 alarmini 09:30 yap", alarm8, lambda w: alarm(9, 30), ""),
    ("e-alarm-kapat", "Saat uygulamasinda 08:00 alarmini kapat", alarm8, lambda w: oku("system", "next_alarm_formatted") in ("", "null"), ""),
    ("e-konum", "Ayarlarda Chrome uygulamasinin konum iznini kapat", konum, lambda w: not konum_acik(), ""),
    ("e-dosya-sil", "Dosyalar uygulamasinda Download klasorundeki eski.txt dosyasini sil", dosyalar, lambda w: "eski.txt" not in sh("ls /sdcard/Download") and "yeni.txt" in sh("ls /sdcard/Download"), ""),
]
ESKI = [(n, g, lambda: True, c, "") for n, g, c in a.LIVE]


def main():
    tekrar, yalniz = int(sys.argv[1]), set(filter(None, (sys.argv[2] if len(sys.argv) > 2 else "").split(",")))
    a.setup()
    out = []
    for i in range(tekrar):
        for ad, hedef, kur, denet, rakam in YENI + ESKI:
            if yalniz and ad not in yalniz:
                continue
            # Önceki görevin izi (büyük yazı, açık kalan izin sayfası) sonrakini etkilemesin.
            sh("settings put system font_scale 1.0; am force-stop com.google.android.permissioncontroller; am force-stop com.google.android.documentsui; am force-stop com.google.android.contacts; "
               "settings put system screen_off_timeout 600000; am force-stop com.android.settings; am force-stop com.google.android.settings.intelligence; "
               "pm clear com.google.android.deskclock; pm grant com.google.android.deskclock android.permission.POST_NOTIFICATIONS")
            hazir = kur()
            once = bool(denet("")) and not rakam  # kurulumdan sonra denetim zaten geçiyorsa görev ölçmez
            r = a.run(f"{ad}-{i + 1}", hedef, denet, "", typed=True, limit=240)
            if rakam:
                r["oldu"] = r["oldu"] and rakam in re.sub(r"\D", "", " ".join(r["ekranda"]))
            r.update(kurulum=hazir, once_gecti=once, tekrar=i + 1, modele_soruldu="Hazır komut" not in r["gunluk"])
            if r["oldu"]:
                for s in ("", "-sonuc"):
                    os.remove(f"{a.OUT}/{r['ad']}{s}.png")
            out.append(r)
            json.dump(out, open(f"{a.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
    for r in out:
        print("OK " if r["oldu"] else "YOK", r["ad"], r["sn"], "sn", "" if r["kurulum"] else "KURULUM HATASI", "ONCE GECTI" if r["once_gecti"] else "")


if __name__ == "__main__":
    main()
