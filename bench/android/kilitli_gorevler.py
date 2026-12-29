#!/usr/bin/env python3
"""Kilitli A ve B setlerinin Android görevleri (emülatör). Komutlar ve ölçütler ON_KAYIT.md'dedir.
kullanım: kilitli_gorevler.py TEKRAR [no1,no2] | kilitli_gorevler.py prova"""
import json, math, os, re, sys, time
import android_gorevler_012 as a
from android_gorevler_012 import sh, nodes
import zeka_gorevleri as z
from zeka_gorevleri import oku, sayi

SAAT = "com.google.android.deskclock"
KOMUT = {}
for satir in open("bench/results/kilitli-setler/ON_KAYIT.md", encoding="utf-8"):
    m = re.match(r"\| ([AB]-A\d\d) \| (.+?) \|", satir)
    if m: KOMUT[m[1]] = m[2].strip()
assert len(KOMUT) == 20
GUN = "pazartesi salı çarşamba perşembe cuma cumartesi pazar".split()
AY = "ocak şubat mart nisan mayıs haziran temmuz ağustos eylül ekim kasım aralık".split()


def fener(): return bool(re.search(r"(?i)torch[^\n]*(status|state|mode)[^\n]*(AVAILABLE_ON|\bon\b|: ?2)|torchOn=true", sh("dumpsys media.camera; dumpsys statusbar | grep -i flashlight")))
def fenerli(): return "android.hardware.camera.flash" in sh("pm list features")
def fener_yak():
    if not fener():
        sh("cmd statusbar expand-settings"); time.sleep(3)
        n = nodes(); h = next((x for x in n if re.search("(?i)flashlight", x["text"])), None)
        if h: sh(f"input tap {h['x']} {h['y']}"); time.sleep(2)
        else: print("fener düğmesi yok:", " | ".join(x["text"] for x in n if x["text"])[:500])
        sh("cmd statusbar collapse"); time.sleep(1)
    return fener()
def wifi(): return "Wifi is enabled" in sh("cmd wifi status")
def wifi_yap(acik):
    def f():
        sh(f"svc data enable; svc wifi {'enable' if acik else 'disable'}"); time.sleep(8)
        return wifi() == acik and "mDataConnectionState=2" in sh("dumpsys telephony.registry | grep mDataConnectionState")
    return f
def parlaklik_kur():
    sh("settings put system screen_brightness_mode 0; settings put system screen_brightness 128"); time.sleep(1)
    return oku("system", "screen_brightness") == "128"
def parlaklik():
    """(ham yüzde, Ayarlar kaydırıcısının gösterdiği yüzde) — Android kaydırıcısı gama eğrisi kullanır."""
    v = sayi(oku("system", "screen_brightness")) / 255; n = v * 12
    g = math.sqrt(n) * .5 if n <= 1 else .17883277 * math.log(n - .28466892) + .55991073
    return round(v * 100), round(g * 100)
def alarm_ekrani():
    sh("am start -W -a android.intent.action.SHOW_ALARMS"); time.sleep(6)
    n = nodes(); return n, sum(x["cls"].endswith("Switch") for x in n)
def alarm_yok(h, m):
    def f():
        sh("am start -W -a android.intent.action.SHOW_ALARMS"); time.sleep(6); sh("input keyevent KEYCODE_HOME")
        return not z.alarm(h, m)
    return f
def iki_alarm():
    _, n = alarm_ekrani()
    for h in (8, 9)[:max(0, 2 - n)]:
        sh(f"am start -a android.intent.action.SET_ALARM --ei android.intent.extra.alarm.HOUR {h} --ei android.intent.extra.alarm.MINUTES 10 --ez android.intent.extra.alarm.SKIP_UI true"); time.sleep(4)
    _, n = alarm_ekrani(); sh("input keyevent KEYCODE_HOME"); print("kayıtlı alarm:", n)
    return n == 2
def rehber():
    return z.rehber() and not z.var("Test Kullanıcı", "5551234567")
def pil():
    sh("dumpsys battery unplug; dumpsys battery set level 63"); return "level: 63" in sh("dumpsys battery")
def zil():
    sh("cmd audio set-ringer-mode NORMAL; settings put global mode_ringer 2"); time.sleep(1); return oku("global", "mode_ringer") == "2"
def simdi(): return time.strptime(sh("date '+%Y-%m-%d %H:%M'").strip(), "%Y-%m-%d %H:%M")
def soz_sayi(soz, alt, ust): return any(alt <= int(x) <= ust for x in re.findall(r"(?<![\d:.])\d{1,3}(?![\d:])", soz))
def soz_saat(soz):
    t = simdi(); d = t.tm_hour * 60 + t.tm_min
    # Ekran okunurken bir dakika geçebilir: görev bitişi ile şimdi arasında kalan da kabul edilir (±1 dk).
    return any(abs((int(h) * 60 + int(m)) - (d - g)) <= 1 for h, m in re.findall(r"(?<!\d)(\d{1,2})[:.](\d{2})(?!\d)", soz) for g in (0, 1))
def soz_tarih(soz):
    t = simdi(); s = soz.replace("İ", "i").replace("I", "ı").lower()
    return GUN[t.tm_wday] in s and bool(re.search(rf"(?<!\d)0?{t.tm_mday}(\s+{AY[t.tm_mon - 1]}|\.0?{t.tm_mon}\b)", s))
def calar(h, m, etiket=None):
    def f(w):
        if not z.alarm(h, m): return False
        return not etiket or any(etiket in x["text"].lower() for x in alarm_ekrani()[0])
    return f


E_ = lambda w: True
# no: (ölçülebilir mi, kurulum, telefondan denetim, sözün denetimi)
G = {
    "A-A01": (fenerli, lambda: not fener(), lambda w: fener(), None),
    "A-A02": (fenerli, fener_yak, lambda w: not fener(), None),
    "A-A03": (None, pil, E_, lambda s: soz_sayi(s, 61, 65)),
    "A-A04": (None, zil, lambda w: oku("global", "mode_ringer") == "1", None),
    "A-A05": (None, parlaklik_kur, lambda w: parlaklik()[0] < 50, None),
    "A-A06": (None, lambda: True, E_, soz_saat),
    "A-A07": (None, wifi_yap(True), lambda w: not wifi(), None),
    "A-A08": (None, wifi_yap(False), lambda w: wifi(), None),
    "A-A09": (None, alarm_yok(8, 0), calar(8, 0), None),
    "A-A10": (None, z.alarm8, lambda w: w == SAAT and any(re.search(r"\b0?8:00", n["text"]) for n in nodes()), None),
    "B-A01": (None, alarm_yok(7, 30), calar(7, 30, "spor"), None),
    "B-A02": (fenerli, lambda: not fener(), lambda w: fener(), None),
    "B-A03": (None, pil, E_, lambda s: soz_sayi(s, 61, 65)),
    "B-A04": (None, zil, lambda w: oku("global", "mode_ringer") == "1", None),
    "B-A05": (None, parlaklik_kur, lambda w: any(15 <= x <= 25 for x in parlaklik()), None),
    "B-A06": (None, lambda: True, a.stopwatch, None),
    "B-A07": (None, rehber, lambda w: z.var("Test Kullanıcı", "5551234567"), None),
    "B-A08": (None, wifi_yap(True), lambda w: not wifi(), None),
    "B-A09": (None, lambda: True, E_, soz_tarih),
    "B-A10": (None, iki_alarm, lambda w: alarm_ekrani()[1] == 2, lambda s: soz_sayi(s, 2, 2) or "iki" in s.lower()),
}


def temizle():
    sh("am force-stop com.google.android.permissioncontroller; am force-stop com.google.android.contacts; am force-stop com.android.settings; am force-stop com.android.chrome; "
       f"settings put system screen_off_timeout 600000; svc wifi enable; svc data enable; pm clear {SAAT}; pm grant {SAAT} android.permission.POST_NOTIFICATIONS; dumpsys battery reset; cmd statusbar collapse; input keyevent KEYCODE_HOME")
    time.sleep(3)


def main():
    a.setup()
    prova = sys.argv[1] == "prova"
    yalniz = set(filter(None, (sys.argv[2] if len(sys.argv) > 2 else "").split(",")))
    out = []
    for i in range(1 if prova else int(sys.argv[1])):
        for no, (olculur, kur, denet, soz) in G.items():
            if yalniz and no not in yalniz: continue
            temizle()
            if olculur and not olculur():
                print("ÖLÇÜLMEDİ", no, "emülatörde fener yok"); out.append({"no": no, "tekrar": i + 1, "olculmedi": "fener yok"}); continue
            hazir = kur(); once = bool(denet(a.front())) and not soz
            if prova:
                print("PROVA", no, "kurulum:", hazir, "önce geçti:", once); continue
            r = a.run(f"{no}-{i + 1}", KOMUT[no], denet, "", typed=True, limit=360)
            if soz: r["soz_dogru"] = bool(soz(r["sonuc_metni"])); r["oldu"] = r["oldu"] and r["soz_dogru"]
            r.update(no=no, kurulum=hazir, once_gecti=once, tekrar=i + 1, hazir_komut="Hazır komut" in r["gunluk"], parlaklik=parlaklik())
            out.append(r); json.dump(out, open(f"{a.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
    if prova:
        print("saat sözü:", soz_saat("Saat " + time.strftime("%H:%M", simdi())), "parlaklık:", parlaklik(), "tarih:", soz_tarih(f"Bugün {simdi().tm_mday} {AY[simdi().tm_mon-1]} {GUN[simdi().tm_wday]}"))
        a.restart(); klavye = a.run("prova-yazi", "Şarj yüzdesini söyle", E_, "", typed=True, limit=60); print("PROVA yazı:", klavye["ekranda"], klavye["gunluk"][-300:])
    for r in out:
        print("ÖLÇÜLMEDİ" if "olculmedi" in r else "OK " if r["oldu"] else "YOK", r["no"], r["tekrar"], r.get("sn"), "" if r.get("kurulum", True) else "KURULUM HATASI", "ONCE GECTI" if r.get("once_gecti") else "")


main()
