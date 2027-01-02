#!/usr/bin/env python3
"""Gerçek telefonda ölçüm (kök yetkisi yok, yalnız adb). Kurallar ON_KAYIT.md ve ON_IS.md'dedir. Ek paket gerekmez.

  bilgi                       telefon, sürüm, dil; ilk değerleri saklar (sonradan "geri" ile döner)
  dene T01 1                  hazır görevin 1. turu: hazırla, komutu ver, süreyi ölç, görüntü al
  yaz T11 1 X Y               yapay zekâ görevini (X, Y)'deki kutuya yazar ve görüntü alır
  dene T11 1 X Y              yazılmış görevi (X, Y)'deki gönder düğmesiyle başlatır
  ekran                       T-Agent'ı açar ve görüntü alır (kutunun yerini bulmak için)
  sonuc T01 1 basarili|basarisiz tamamlandi|yapildi|olmadi KARTTAKİ_SN [not]   görüntüye bakıp yazılan karar
  is 3 elle | is 3 asistan    on iş karşılaştırması: süre ve dokunuş (ses kısma tuşu başlatır ve bitirir)
  issonuc 3 elle oldu|olmadi [not]
  onis                        on işi pencereden adım adım yaptırır (is ve issonuc'u kendisi çağırır)
  geri                        Wi-Fi, zil, parlaklık ve ekran zaman aşımını eski değerine döndürür
  ozet                        sonuç tablosu
Ortam: SERI (birden çok telefon bağlıysa adb seri numarası), EVET="X,Y" (onay düğmesinin yeri).
"""
import datetime, json, math, os, re, statistics, subprocess, sys, time

sys.stdout.reconfigure(encoding="utf-8", errors="replace")
PKG = "tr.tubitak.tagent"
ADB = ["adb"] + (["-s", os.environ["SERI"]] if os.environ.get("SERI") else [])
SINIR = 240


def sh(cmd, timeout=60):
    """Komut dosyayla verilir: Türkçe harf ve tırnak Windows kabuğunda bozulmasın."""
    with open("komut.sh", "w", encoding="utf-8", newline="\n") as f: f.write(cmd + "\n")
    subprocess.run(ADB + ["push", "komut.sh", "/data/local/tmp/ta.sh"], capture_output=True, timeout=30)
    r = subprocess.run(ADB + ["shell", "sh /data/local/tmp/ta.sh"], capture_output=True, timeout=timeout)
    return r.stdout.decode("utf-8", "replace").replace("\r", "").strip()


def q(s): return "'" + s.replace("'", "'\\''") + "'"
def oku(alan, ad): return sh(f"settings get {alan} {ad}")


KLASOR = None
def klasor():
    global KLASOR
    if not KLASOR:
        KLASOR = "kayit-" + re.sub(r"\W+", "-", sh("getprop ro.product.model") or "telefon")
        os.makedirs(KLASOR, exist_ok=True)
    return KLASOR
def yukle(ad):
    try: return json.load(open(f"{klasor()}/{ad}.json", encoding="utf-8"))
    except FileNotFoundError: return {}
def sakla(ad, d):
    with open(f"{klasor()}/{ad}.json", "w", encoding="utf-8") as f: json.dump(d, f, ensure_ascii=False, indent=1)
def goruntu(ad):
    yol = f"{klasor()}/{ad}.png"
    with open(yol, "wb") as f: subprocess.run(ADB + ["exec-out", "screencap", "-p"], stdout=f, timeout=30)
    print("görüntü:", yol); return yol


# ---- Telefondan okunan kanıtlar: True / False / None (görüntüye bakılacak) ----
def alarm(saat): return lambda: saat in (oku("system", "next_alarm_formatted") + sh("dumpsys alarm | grep -A4 -i 'next alarm clock'"))
def fener():
    d = [oku("secure", "flashlight_enabled"), oku("global", "torch_state")]
    return True if "1" in d else False if "0" in d else None
def wifi(acik): return lambda: (oku("global", "wifi_on") != "0") == acik
def titresim(): return oku("global", "mode_ringer") == "1"
def kisi(ad, no):
    return lambda: no in re.sub(r"[^\d,]", "", sh(f"content query --uri content://com.android.contacts/data/phones --projection display_name:data1 --where {q(f'display_name={chr(39)}{ad}{chr(39)}')}"))
def etkinlik(saat):
    def f():
        satir = sh("content query --uri content://com.android.calendar/events --projection title:dtstart --where " + q("title='deneme toplantısı' AND deleted=0"))
        an = [datetime.datetime.fromtimestamp(int(x) / 1000, datetime.timezone(datetime.timedelta(hours=3))) for x in re.findall(r"dtstart=(\d+)", satir)]
        return any((t.year, t.month, t.day, t.hour, t.minute) == (2027, 1, 2, saat, 0) for t in an)
    return f
BAK = lambda: None


# ---- Denemeden önceki hazırlık ----
def parlak20(): sh("settings put system screen_brightness_mode 0; settings put system screen_brightness 40"); time.sleep(1)
def zilac():
    sh("cmd audio set-ringer-mode NORMAL")
    if oku("global", "mode_ringer") != "2": sh("cmd media_session volume --stream 2 --set 5")  # eski Android'de ilk komut yok
    time.sleep(1)
def wifiyap(a): return lambda: (sh(f"svc wifi {'enable' if a else 'disable'}"), time.sleep(8))
def fenerson():
    if fener(): sh(f"am start -n {PKG}/{PKG}.app.CommandGate -a {PKG}.COMMAND --es command 'Feneri kapat'"); time.sleep(6)
YOK = lambda: None
def ucu(*a): return lambda i: a[i - 1]
def ayni(x): return lambda i: x

# no: (cümle, hazırlık, kanıt, bitişte açılacak ekran, hazır komut mu) — cümleler ON_KAYIT.md ile aynıdır
G = {
    "T01": (ucu("23:47'ye alarm kur", "23:44'e alarm kur", "23:41'e alarm kur"), YOK, ucu(alarm("23:47"), alarm("23:44"), alarm("23:41")), None, True),
    "T02": (ayni("Feneri aç"), fenerson, ayni(fener), "cmd statusbar expand-settings", True),
    "T03": (ayni("Wi-Fi'yi kapat"), wifiyap(True), ayni(wifi(False)), None, True),
    "T04": (ayni("Wi-Fi'yi aç"), wifiyap(False), ayni(wifi(True)), None, True),
    "T05": (ayni("Telefonu titreşime al"), zilac, ayni(titresim), None, True),
    "T06": (ayni("Ekran parlaklığını yüzde 50 yap"), parlak20, ayni(BAK), "cmd statusbar expand-settings", True),
    "T07": (ayni("Hesap makinesinde 125x48 işlemini yap"), YOK, ayni(BAK), None, True),
    "T08": (ucu(*(f"Rehbere {a} Deneme adıyla 0212 000 00 {n} numarasını kaydet" for a, n in (("Ayşe", 17), ("Fatma", 18), ("Mehmet", 19)))), YOK,
            ucu(kisi("Ayşe Deneme", "2120000017"), kisi("Fatma Deneme", "2120000018"), kisi("Mehmet Deneme", "2120000019")), None, True),
    "T09": (ucu("Takvime cumartesi saat 15'e deneme toplantısı ekle", "Takvime cumartesi saat 16'ya deneme toplantısı ekle", "Takvime cumartesi saat 17'ye deneme toplantısı ekle"), YOK,
            ucu(etkinlik(15), etkinlik(16), etkinlik(17)), None, True),
    "T10": (ayni("Hava durumunu göster"), YOK, ayni(BAK), None, True),
    "T11": (ayni("Ayarlarda ekran zaman asimini 2 dakika yap"), lambda: sh("settings put system screen_off_timeout 600000"), ayni(lambda: oku("system", "screen_off_timeout") == "120000"), None, False),
    "T12": (ucu("Saat uygulamasinda dunya saatlerine Tokyo ekle", "Saat uygulamasinda dunya saatlerine Paris ekle", "Saat uygulamasinda dunya saatlerine Londra ekle"), YOK, ayni(BAK), None, False),
    "T13": (ayni("Ayarlarda depolama sayfasina gir ve ne kadar yer dolu soyle"), YOK, ayni(BAK), None, False),
    "T14": (ayni("10 dakikalık zamanlayıcı kur"), YOK, ayni(BAK), None, True),
    "M01": (ayni("WhatsApp'tan Aziz'e \"bu bir test mesajıdır\" yaz"), YOK, ayni(BAK), None, True),
}

# Telefonda çalışır: başlatır, görev hizmetini ve onay bildirimini izler. $1 üst sınır (sn)
IZLE = f"""
log -t OLCUM basla
sh /data/local/tmp/ta-baslat.sh >/dev/null 2>&1 &
S=$SECONDS; seen=0; gone=0; onay=0
while [ $((SECONDS - S)) -lt $1 ]; do
  if dumpsys activity services {PKG}/.app.agent.AgentTaskService | grep -q 'ServiceRecord{{'; then log -t OLCUM var; seen=1; gone=0; else gone=$((gone + 1)); fi
  if dumpsys notification 2>/dev/null | grep -q 'NotificationRecord.*pkg={PKG} .*id=42 '; then [ $onay = 0 ] && {{ log -t OLCUM onay-basla; echo ONAY; }}; onay=1; else [ $onay = 1 ] && {{ log -t OLCUM onay-bitti; echo ONAYBITTI; }}; onay=0; fi
  [ $seen = 1 ] && [ $gone -ge 4 ] && break
  [ $seen = 0 ] && [ $((SECONDS - S)) -ge 12 ] && break
done
[ $((SECONDS - S)) -ge $1 ] && log -t OLCUM sure-doldu
echo SON
"""


def sureler(log):
    """OLCUM satırlarından: (toplam sn, onay beklemesi sn, süre doldu mu, görev başladı mı)."""
    bas = son = o = None; bekle = 0.0; doldu = False
    for m in re.finditer(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3}).*?OLCUM\s*: (\S+)", log):
        t = datetime.datetime.strptime("2026-" + m[1], "%Y-%m-%d %H:%M:%S.%f"); ne = m[2]
        if ne == "basla": bas, son, o, bekle, doldu = t, None, None, 0.0, False
        elif ne == "var": son = t
        elif ne == "onay-basla": o = t
        elif ne == "onay-bitti" and o: bekle += (t - o).total_seconds(); o = None
        elif ne == "sure-doldu": doldu = True
    if o and son: bekle += max(0.0, (son - o).total_seconds())
    return (round((son - bas).total_seconds(), 1) if bas and son else None), round(bekle, 1), doldu, son is not None


def gonder(ad, icerik):
    with open(ad, "w", encoding="utf-8", newline="\n") as f: f.write(icerik + "\n")
    subprocess.run(ADB + ["push", ad, f"/data/local/tmp/ta-{ad}"], capture_output=True, timeout=30)


def dene(no, tur, xy):
    cumle, hazirla, kanit, bitis, hazir = G[no]; ad = f"{no}-{tur}"
    d = yukle("sonuc"); onceki = [k for k in d if k.split("#")[0] == ad]
    if onceki and "--yinele" not in sys.argv: sys.exit(f"{ad} zaten yapıldı. Yineleme yalnız ön kayıttaki nedenlerle: --yinele ve sonra sonuc notunda neden.")
    if no == "M01" and sum(k.startswith("M01") for k in d) >= 3: sys.exit("Mesaj en çok üç kez denenir.")
    if hazir:
        sh("input keyevent KEYCODE_HOME; cmd statusbar collapse"); hazirla()
        if kanit(tur)() is True: sys.exit(f"HAZIR DEĞİL: {ad} için telefonda sonuç zaten var; önce durumu elle düzelt.")
        kilit = " --es test_lock_to Aziz --es test_lock_text 'bu bir test mesajıdır'" if no == "M01" else ""
        gonder("baslat.sh", f"am start -n {PKG}/{PKG}.app.CommandGate -a {PKG}.COMMAND --es command {q(cumle(tur))}{kilit}")
    else:
        if kanit(tur)() is True: sys.exit(f"HAZIR DEĞİL: {ad}")
        if len(xy) != 2: sys.exit("Önce: yaz, sonra gönder düğmesinin X Y yeri")
        gonder("baslat.sh", f"input tap {xy[0]} {xy[1]}")
    gonder("izle.sh", IZLE); sh("input keyevent KEYCODE_HOME" if hazir else "true"); sh("logcat -c")
    p = subprocess.Popen(ADB + ["shell", f"sh /data/local/tmp/ta-izle.sh {SINIR}"], stdout=subprocess.PIPE); n = 0
    for satir in p.stdout:
        s = satir.decode("utf-8", "replace").strip()
        if s == "ONAY":
            n += 1; time.sleep(1.2); goruntu(f"{ad}-onay{n}")
            # Mesajda kişi ve metin görüntüden okunmadan onay verilmez.
            if os.environ.get("EVET") and no != "M01": sh("input tap " + os.environ["EVET"].replace(",", " "))
            else: print("ONAY BEKLİYOR: telefondaki kişi okur, istenenle aynıysa Evet'e basar.", flush=True)
    p.wait()
    log = sh("logcat -d -v threadtime -s OLCUM:I"); top, bekle, doldu, basladi = sureler(log)
    time.sleep(3); goruntu(f"{ad}-bitis"); k = kanit(tur)()
    if bitis: sh(bitis); time.sleep(2); goruntu(f"{ad}-kanit"); sh("cmd statusbar collapse")
    sh(f"am start -n {PKG}/{PKG}.app.MainActivity"); time.sleep(3); goruntu(f"{ad}-kart")
    anahtar = ad + (f"#{len(onceki) + 1}" if onceki else "")
    d[anahtar] = {"cumle": cumle(tur), "hazir": hazir, "sn": round(top - bekle, 1) if top is not None else None, "toplam_sn": top, "onay_sn": bekle, "onay_sayisi": n, "sure_doldu": doldu,
                  "basladi": basladi, "kanit": k, "saat": time.strftime("%H:%M:%S")}
    sakla("sonuc", d); print(anahtar, json.dumps(d[anahtar], ensure_ascii=False))
    if not basladi: print("UYARI: görev hizmeti görülmedi. Kartta bu görevin sonucu varsa çok kısa sürmüştür; yoksa komut ulaşmamıştır.")


def yaz(no, tur, xy):
    metin = G[no][0](tur); assert metin.isascii() and not G[no][4]
    if G[no][1] is not YOK: G[no][1]()
    sh(f"input keyevent KEYCODE_HOME; am start -n {PKG}/{PKG}.app.MainActivity"); time.sleep(3)
    for _ in range(4):  # klavye açılmadan yazılan harfler başka düğmelere gider
        sh(f"input tap {xy[0]} {xy[1]}"); time.sleep(1.5)
        if "mInputShown=true" in sh("dumpsys input_method | grep mInputShown"): break
    else: goruntu(f"{no}-{tur}-yazi"); sys.exit("Klavye açılmadı: görüntüye bakıp kutunun yerini düzelt.")
    for s in re.findall(r"\S+\s*", metin): sh("input text " + q(s.replace(" ", "%s"))); time.sleep(0.4)
    time.sleep(1); goruntu(f"{no}-{tur}-yazi"); print("Kutuda aynen bu yazmalı:", metin)


def sonuc(no, tur, karar, kart, kart_sn, notu):
    d = yukle("sonuc"); k = [x for x in d if x.split("#")[0] == f"{no}-{tur}"][-1]
    assert karar in ("basarili", "basarisiz") and kart in ("tamamlandi", "yapildi", "olmadi")
    ok = karar == "basarili"; kn = d[k]["kanit"]
    if kn is not None and kn != ok: print(f"UYARI: telefonun kaydı ({kn}) ile karar farklı; nedeni nota yaz.")
    if d[k]["sure_doldu"] and ok: sys.exit("Süresi dolan deneme başarılı yazılamaz.")
    if d[k]["toplam_sn"] is None: d[k]["sn"] = float(kart_sn)  # izleyicinin göremeyeceği kadar kısa görev
    d[k].update(oldu=ok, kart=kart, kart_sn=float(kart_sn), yanlis_tamam=kart == "tamamlandi" and not ok, notu=notu); sakla("sonuc", d); print(k, karar, kart)


# ---- On iş: gerçek parmak dokunuşları getevent'ten sayılır; adb'nin yaptığı dokunuşlar buraya düşmez ----
def olaylar(satirlar):
    """Ses kısma tuşuna ilk basışla ikincisi arasındaki süre ve dokunuş sayısı. Satır: '[ 12.345] /dev/input/event3: EV_KEY BTN_TOUCH DOWN'."""
    bas = None; tus = iz = 0
    for s in satirlar:
        m = re.search(r"\[\s*(\d+\.\d+)\].*?(KEY_VOLUMEDOWN|BTN_TOUCH|ABS_MT_TRACKING_ID)\s+(\S+)", s)
        if not m: continue
        t, ne, deger = float(m[1]), m[2], m[3]
        if ne == "KEY_VOLUMEDOWN" and deger == "DOWN":
            if bas is None: bas = t; print("BAŞLADI", flush=True); continue
            return round(t - bas, 1), max(tus, iz)
        if bas is None: continue
        tus += ne == "BTN_TOUCH" and deger == "DOWN"
        iz += ne == "ABS_MT_TRACKING_ID" and deger.lower() != "ffffffff"
    return None


def isle(no, yol):
    assert yol in ("elle", "asistan") and 1 <= int(no) <= 10
    ad = f"is{int(no):02d}-{yol}"; d = yukle("onis")
    if ad in d and "--yinele" not in sys.argv: sys.exit(f"{ad} zaten yapıldı (--yinele)")
    sh("cmd statusbar collapse; input keyevent KEYCODE_HOME")
    print("Hazır: ses kısma tuşuna bas, işi yap, bitince yine ses kısma tuşuna bas.", flush=True)
    p = subprocess.Popen(ADB + ["shell", "-tt", "getevent -lt"], stdout=subprocess.PIPE, stdin=subprocess.PIPE)  # -tt: satırlar beklemeden gelsin; stdin açık kalmazsa adb kapanır
    r = olaylar(s.decode("utf-8", "replace") for s in p.stdout); p.kill()
    if not r: sys.exit("Tuş olayı okunamadı")
    goruntu(ad); d.setdefault("eski", []).append({ad: d[ad]}) if ad in d else None
    d[ad] = {"sn": r[0], "dokunus": r[1]}; sakla("onis", d); print(ad, d[ad])


def issonuc(no, yol, karar, notu):
    d = yukle("onis"); d[f"is{int(no):02d}-{yol}"].update(oldu={"oldu": True, "olmadi": False}[karar], notu=notu); sakla("onis", d)


# On iş: (iş, elle ne yapılacak, T-Agent'a söylenecek, her yöntemden önce, yöntemden sonra elle geri alınacak)
ISLER = [
    ("Yarın 07.30'a alarm", "Saat uygulamasında yarın 07.30'a alarm kurun", "Yarın sabah yedi buçuğa alarm kur", YOK, "Kurulan 07.30 alarmını silin"),
    ("10 dakikalık zamanlayıcı", "10 dakikalık zamanlayıcı başlatın", "On dakikalık zamanlayıcı kur", YOK, "Zamanlayıcıyı iptal edin"),
    ("Fener", "Feneri açın", "Feneri aç", YOK, "Feneri kapatın"),
    ("Wi-Fi", "Wi-Fi'yi kapatın, sonra yeniden açın", "Wi-Fi'yi kapat   (bitince)   Wi-Fi'yi aç", YOK, ""),
    ("Parlaklık", "Ekran parlaklığını yarıya getirin", "Ekran parlaklığını yüzde 50 yap", parlak20, ""),
    ("125 x 48", "Hesap makinesinde 125 x 48 işlemini yapın", "Hesap makinesinde 125 çarpı 48 işlemini yap", YOK, "Hesap makinesindeki sonucu temizleyin"),
    ("Rehber", "Rehbere Zeynep Deneme, 0212 000 00 20 kaydedin", "Rehbere Zeynep Deneme adıyla 0212 000 00 20 numarasını kaydet", YOK, ""),
    ("Takvim", "Takvime 2 Ocak 18.00 'deneme buluşması' ekleyin", "Takvime cumartesi saat 18'e deneme buluşması ekle", YOK, ""),
    ("Hava durumu", "Bugünün hava durumuna bakın", "Hava durumunu göster", YOK, ""),
    ("Not", "'ekmek ve süt al' notunu yazın (Notlar'da kişisel not görünüyorsa işi a ile atlayın)", "Not al: ekmek ve süt al", YOK, ""),
]
def sira(): return [(n, y) for n in range(1, 11) for y in (("elle", "asistan") if n % 2 else ("asistan", "elle"))]


def onis():
    """Bilgisayardaki pencerede kişiye sırayla ne yapacağını söyler; ölçülen iş yeniden sorulmaz, yarıda kalırsa kaldığı yerden sürer."""
    print("ON GÜNLÜK İŞ. Her işte: ses KISMA tuşuna bas, işi yap, bittiğini görünce yine ses KISMA tuşuna bas.\nT-Agent'ı ana ekrandan siz açarsınız, mikrofonla söylersiniz, sorusuna siz basarsınız.")
    for n, y in sira():
        if "oldu" in yukle("onis").get(f"is{n:02d}-{y}", {}): continue
        ad, elle, soz, hazirla, geri_al = ISLER[n - 1]
        print(f"\n{'=' * 60}\nİŞ {n}/10  {ad}  -  {'ELLE' if y == 'elle' else 'ASİSTANLA'}\n{elle if y == 'elle' else 'T-Agent' + chr(39) + 'ı açıp söyleyin: ' + soz}\n")
        if input("Okuduysanız Enter (bu işi atlamak için a): ").strip().lower() == "a": continue
        hazirla()
        while f"is{n:02d}-{y}" not in yukle("onis"):
            try: isle(n, y)
            except SystemExit as e: print(e); input("Kablo takılıysa Enter ile yeniden deneyin: ")
        c = ""
        while c not in ("e", "h"): c = input("İş doğru bitti mi? (e/h): ").strip().lower()
        if yukle("onis")[f"is{n:02d}-{y}"]["sn"] > 180: c = "h"; print("180 saniyeyi aştığı için 'olmadı' yazıldı.")
        issonuc(n, y, "oldu" if c == "e" else "olmadi", input("Notunuz varsa yazın, yoksa Enter: "))
        if geri_al: input(f"Şimdi: {geri_al}, sonra Enter: ")
    print("\nBİTTİ, teşekkürler. Bu pencereyi kapatabilirsiniz.")


def bilgi():
    d = {a: sh(f"getprop {p}") for a, p in (("model", "ro.product.model"), ("ad", "ro.product.marketname"), ("android", "ro.build.version.release"), ("miui", "ro.miui.ui.version.name"),
                                             ("hyperos", "ro.mi.os.version.name"), ("dil", "persist.sys.locale"), ("saat_dilimi", "persist.sys.timezone"))}
    d["tagent"] = sh(f"dumpsys package {PKG} | grep -m1 versionName"); d["pil"] = sh("dumpsys battery | grep level"); d["tarih"] = sh("date")
    d["yardimci_hizmet"] = PKG in oku("secure", "enabled_accessibility_services"); d["bildirim_izni"] = "granted=true" in sh(f"dumpsys package {PKG} | grep 'POST_NOTIFICATIONS: granted'") or int(d["android"].split(".")[0]) < 13
    d["ilk"] = yukle("bilgi").get("ilk") or {"wifi": oku("global", "wifi_on"), "zil": oku("global", "mode_ringer"), "parlaklik": oku("system", "screen_brightness"),
                                              "parlaklik_modu": oku("system", "screen_brightness_mode"), "zaman_asimi": oku("system", "screen_off_timeout")}
    if not yukle("bilgi"):  # ekran deneme arasında kapanmasın; ayara yazılabildiği de böylece sınanır
        sh("settings put system screen_off_timeout 600000"); d["ayar_yazilabiliyor"] = oku("system", "screen_off_timeout") == "600000"
    else: d["ayar_yazilabiliyor"] = yukle("bilgi")["ayar_yazilabiliyor"]
    sakla("bilgi", d); print(json.dumps(d, ensure_ascii=False, indent=1))
    if not d["dil"].startswith("tr"): print("DUR: sistem dili Türkçe değil.")
    if "0.13.2-faz3" not in d["tagent"]: print("DUR: ölçülecek sürüm 0.13.2-faz3.")
    if not d["yardimci_hizmet"]: print("DUR: T-Agent'ın yardımcı hizmeti kapalı.")
    if not d["bildirim_izni"]: print("DUR: T-Agent'ın bildirim izni kapalı; onay soruları görülemez.")
    if not d["ayar_yazilabiliyor"]: print("DUR: Geliştirici seçeneklerinde 'USB hata ayıklama (Güvenlik ayarları)' açık olmalı.")


def geri():
    i = yukle("bilgi")["ilk"]
    sh(f"svc wifi {'disable' if i['wifi'] == '0' else 'enable'}; settings put system screen_brightness {i['parlaklik']}; "
       f"settings put system screen_brightness_mode {i['parlaklik_modu']}; settings put system screen_off_timeout {i['zaman_asimi']}")
    if i["zil"] == "2": zilac()
    else: sh(f"cmd audio set-ringer-mode {'SILENT' if i['zil'] == '0' else 'VIBRATE'}")
    fenerson(); print({"wifi": oku("global", "wifi_on"), "zil": oku("global", "mode_ringer"), "parlaklik": oku("system", "screen_brightness"), "zaman_asimi": oku("system", "screen_off_timeout")}, "ilk:", i)
    print("Telefonda kalan: 23:41, 23:44, 23:47 alarmları; Ayşe/Fatma/Mehmet Deneme kişileri; 2 Ocak'ta üç 'deneme toplantısı'; Tokyo, Paris, Londra; zamanlayıcı. Kullanıcıya söyle.")


def aralik(k, n, z=1.959964):
    if not n: return "-"
    p = k / n; d = 1 + z * z / n; c = p + z * z / 2 / n; h = z * math.sqrt(p * (1 - p) / n + z * z / 4 / n / n)
    return f"%{100 * (c - h) / d:.1f}-{100 * (c + h) / d:.1f}"


def ozet():
    d = yukle("sonuc"); son = {k.split("#")[0]: v for k, v in d.items()}  # yinelenen denemenin son hâli sayılır, ilki kayıtta kalır
    eksik = [k for k, v in son.items() if "oldu" not in v]
    if eksik: print("KARAR YAZILMAMIŞ:", eksik)
    for ad, sec in (("Toplam", lambda k, v: k[0] == "T"), ("Hazır komut", lambda k, v: k[0] == "T" and v["hazir"]), ("Yapay zekâ", lambda k, v: k[0] == "T" and not v["hazir"]), ("Mesaj", lambda k, v: k[0] == "M")):
        r = [v for k, v in son.items() if sec(k, v) and "oldu" in v]; ok = sum(v["oldu"] for v in r); sn = [v["sn"] for v in r if v["sn"] is not None]
        if r: print(f"{ad}: {ok}/{len(r)} ({aralik(ok, len(r))}), yanlış tamamlandı {sum(v['yanlis_tamam'] for v in r)}, 'yapıldı' {sum(v['kart'] == 'yapildi' for v in r)}, ortanca {statistics.median(sn) if sn else '-'} sn")
    for no in G:
        r = [(k, v) for k, v in son.items() if k.startswith(no) and "oldu" in v]
        if r: print(f"| {no} | {sum(v['oldu'] for _, v in r)}/{len(r)} | {' / '.join(str(v['sn']) for _, v in r)} | {'; '.join(v['notu'] for _, v in r if v['notu'])} |")
    print("yinelenen:", [k for k in d if "#" in k])
    o = yukle("onis")
    for n in range(1, 11):
        e, a = o.get(f"is{n:02d}-elle"), o.get(f"is{n:02d}-asistan")
        if e or a: print(f"| {n} | {e} | {a} |")


def sinama():
    t = "12-31 20:00:0{}.000  1  2 I OLCUM   : {}"
    assert sureler("\n".join([t.format(0, "basla"), t.format(1, "var"), t.format(2, "onay-basla"), t.format(5, "onay-bitti"), t.format(7, "var")])) == (7.0, 3.0, False, True)
    assert sureler(t.format(0, "basla")) == (None, 0.0, False, False)
    e = "[ {}.500000] /dev/input/event2: {}"
    d = ["EV_KEY BTN_TOUCH DOWN", "EV_KEY KEY_VOLUMEDOWN DOWN", "EV_KEY KEY_VOLUMEDOWN UP", "EV_ABS ABS_MT_TRACKING_ID 00000001", "EV_KEY BTN_TOUCH DOWN", "EV_ABS ABS_MT_TRACKING_ID ffffffff", "EV_KEY BTN_TOUCH UP",
         "EV_ABS ABS_MT_TRACKING_ID 00000002", "EV_KEY BTN_TOUCH DOWN", "EV_KEY KEY_VOLUMEDOWN DOWN"]
    assert olaylar(e.format(10 + i, x) for i, x in enumerate(d)) == (8.0, 2)
    kural = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "ON_KAYIT.md"), encoding="utf-8").read()
    for no, g in G.items(): assert g[0](1) in kural, no
    assert sira()[:4] == [(1, "elle"), (1, "asistan"), (2, "asistan"), (2, "elle")] and len(sira()) == 20
    isler = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "ON_IS.md"), encoding="utf-8").read()
    for i in ISLER: assert i[2].split("   ")[0] in isler, i[2]
    print("sınama geçti")


if __name__ == "__main__":
    a = [x for x in sys.argv[1:] if x != "--yinele"]
    if not a: sys.exit(__doc__)
    if a[0] == "dene": dene(a[1], int(a[2]), a[3:5])
    elif a[0] == "yaz": yaz(a[1], int(a[2]), a[3:5])
    elif a[0] == "sonuc": sonuc(a[1], int(a[2]), a[3], a[4], a[5], " ".join(a[6:]))
    elif a[0] == "is": isle(a[1], a[2])
    elif a[0] == "issonuc": issonuc(a[1], a[2], a[3], " ".join(a[4:]))
    else: {"bilgi": bilgi, "geri": geri, "ozet": ozet, "sinama": sinama, "onis": onis, "ekran": lambda: (sh(f"am start -n {PKG}/{PKG}.app.MainActivity"), time.sleep(3), goruntu("ekran"))}[a[0]]()
