#!/usr/bin/env python3
"""Emülatörde gerçek görev denemesi: T-Agent'a görev verir, onayları "Evet" ile yanıtlar, sonucu telefondan okur.

  android-gorevler.py hazir   -> yapay zekâ gerektirmeyen görevler (her derlemede çalışır, hata işi durdurur)
  android-gorevler.py zeka N  -> EVREN ile canlı görevler, her biri N kez (yalnızca ölçüm; hata işi durdurmaz)

Onaylar root yayınıyla verilir: uygulamadaki alıcı dışa kapalıdır, normal bir uygulama bunu yapamaz.
"""
import base64, json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "tr.tubitak.tagent"
TR_KLAVYE = "com.android.adbkeyboard/.AdbIME"
OUT = "gorev-sonuclari"
os.makedirs(OUT, exist_ok=True)


def sh(cmd, timeout=60):
    try:
        r = subprocess.run(["adb", "shell", cmd], capture_output=True, text=True, timeout=timeout, errors="replace")
        return (r.stdout + r.stderr).replace("\r", "")
    except subprocess.TimeoutExpired:
        return ""


def q(s):
    return "'" + s.replace("'", "'\\''") + "'"


def nodes():
    # Önce sil: hareketli ekranda (kronometre) dump başarısız olur, eski ekranın dosyası yeni sanılırdı.
    sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
    raw = sh("cat /sdcard/ui.xml")
    try:
        root = ET.fromstring(raw[raw.index("<?xml"):raw.rindex(">") + 1])
    except (ValueError, ET.ParseError):
        return []
    out = []
    for n in root.iter("node"):
        b = list(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))
        out.append({"text": n.get("text") or n.get("content-desc") or "", "cls": n.get("class", ""), "x": (b[0] + b[2]) // 2, "y": (b[1] + b[3]) // 2})
    return out


def tap(match, tries=8):
    """Metni ya da sınıfı uyan öğeye dokunur; gerekirse kaydırır."""
    for i in range(tries):
        seen = nodes()
        hit = next((n for n in seen if match(n)), None)
        if hit:
            sh(f"input tap {hit['x']} {hit['y']}")
            time.sleep(1)
            return True
        # Ekran okunamadıysa (boş liste) kaydırma: hareket başka bir uygulamayı açabilir.
        if seen and i >= 1:
            sh("input swipe 360 1100 360 600 300")
        time.sleep(1)
    return False


def front():
    m = re.search(r"(?:topResumedActivity|mResumedActivity)[^\n]*? ([\w.]+)/", sh("dumpsys activity activities"))
    return m.group(1) if m else "?"


def app(extra="", screen="MainActivity"):
    sh(f"am start -W -n {PKG}/{PKG}.app.{screen} {extra}")


def setup():
    subprocess.run(["adb", "root"], capture_output=True)
    time.sleep(4)
    subprocess.run(["adb", "wait-for-device"])
    sh("setprop persist.sys.timezone Europe/Istanbul; cmd alarm set-timezone Europe/Istanbul")
    sh("wm size 720x1600; wm density 320")  # emülatörün 320x640 ekranı bugünkü telefonlardan çok küçük
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    # Chrome'un ilk açılış ekranı ölçümü bozmasın; ekran kartı kullanımı emülatörü çökertiyor.
    sh("echo 'chrome --disable-fre --no-first-run --no-default-browser-check --disable-gpu --disable-features=Vulkan' > /data/local/tmp/chrome-command-line; am set-debug-app --persistent com.android.chrome")
    # Google Takvim hesapsız etkinlik ekleyemez: telefonda yerel bir takvim olsun.
    base = "content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=yerel&account_type=LOCAL"
    if "yerel" not in sh("content query --uri content://com.android.calendar/calendars --projection account_name"):
        binds = {"account_name:s": "yerel", "account_type:s": "LOCAL", "name:s": "yerel", "calendar_displayName:s": "Yerel", "calendar_color:i": "-16776961",
                 "calendar_access_level:i": "700", "ownerAccount:s": "yerel", "visible:i": "1", "sync_events:i": "1"}
        print(sh(f"content insert --uri {q(base)} " + " ".join("--bind " + q(k.replace(":", ":") + ":" + v) for k, v in binds.items())))
    # Kurulum sihirbazı bitmiş sayılsın (DataStore: anahtar -> doğru).
    entry = lambda k, v=b"\x01": b"\x0a" + bytes([len(k) + 6]) + b"\x0a" + bytes([len(k)]) + k + b"\x12\x02\x08" + v
    prefs = b"".join(map(entry, (b"onboarding_done", b"disclosure_accepted", b"notifications_asked")))
    if os.environ.get("ETIKET", "").endswith(("eski", "gizlilik-kapali")):
        # Kapalıyken modele ekran görüntüsü de gider. 0.11.0 açıkken takılıyor (maske Android'de çalışmıyor): kapalı ölçülür.
        prefs += entry(b"privacy_mode", b"\x00")
    open("settings.preferences_pb", "wb").write(prefs)
    subprocess.run(["adb", "push", "settings.preferences_pb", "/data/local/tmp/s.pb"], capture_output=True)
    d = f"/data/data/{PKG}/files/datastore"
    sh(f"kill -9 $(pidof {PKG}); mkdir -p {d}; cp /data/local/tmp/s.pb {d}/settings.preferences_pb; "
       f"chown -R $(stat -c %u:%g /data/data/{PKG}/files) {d}; restorecon -R {d}")


def running():
    return "AgentTaskService" in sh(f"dumpsys activity services {PKG}/.app.agent.AgentTaskService") and "(nothing)" not in sh(
        f"dumpsys activity services {PKG}/.app.agent.AgentTaskService")


def approve():
    ids = " ".join([f"onay-{i}" for i in range(1, 31)] + [f"kaydet-{i}" for i in range(1, 7)])
    # Uygulama her görevde yeniden başlatılır, onay numaraları 1'den sayılır.
    sh(f"for i in {ids}; do am broadcast -n {PKG}/{PKG}.app.agent.AgentTaskService\\$ActionReceiver -a {PKG}.APPROVE --es consent $i >/dev/null; done")


def restart(service=True):
    """Süreci tazeler ve erişilebilirlik hizmetini açar ([service] yanlışsa kapatır)."""
    sh("input keyevent KEYCODE_HOME")
    sh(f"kill -9 $(pidof {PKG})")
    sh(f"rm -f /data/data/{PKG}/files/gorev-gunlugu.txt")
    # Ayar her seferinde silinip yazılır: sistem, yeni kurulan uygulamanın kaydını silebiliyor.
    sh("settings delete secure enabled_accessibility_services")
    app()
    if not service:
        time.sleep(5)
        return
    sh(f"settings put secure enabled_accessibility_services {PKG}/{PKG}.platform.accessibility.TAgentAccessibilityService; settings put secure accessibility_enabled 1")
    for _ in range(40):
        time.sleep(1)
        if bound():
            return
    # Hizmet yoksa hiçbir ölçüm geçerli değildir: saatlerce boş sayı üretme.
    print("::error::erişilebilirlik hizmeti bağlanmadı, ölçüm geçersiz: " + sh("dumpsys accessibility | grep -iE 'bound|crashed|enabled' | head -8").replace("\n", " | ")[:600])
    sys.exit(1)


def bound():
    return re.search(r"(?m)(?:Bound services|^\s*services):\{[^}]*(T-Agent|tagent)", sh("dumpsys accessibility"))


def run(name, goal, check, expect, typed, limit, service=True):
    restart(service)
    yazilan = goal
    if typed:
        # Öldürülen sürecin ekranı sonradan kapanabiliyor: yazmadan önce T-Agent gerçekten önde olsun.
        for _ in range(5):
            time.sleep(2)
            if front() == PKG:
                break
            app()
        # Klavye görev metnini "düzeltiyor" ve Başlat düğmesini kapatıyor: yalnızca yazarken kapalı.
        klavye = sh("settings get secure default_input_method").strip()
        kutu = lambda n: n["cls"].endswith("EditText")
        for deneme in range(3):
            if goal.isascii():
                sh(f"ime disable {klavye}")
                tap(kutu)
                sh("input text " + q(goal.replace(" ", "%s")))
            else:  # `input text` Türkçe harf yazamaz: yalnızca yazarken sınama klavyesi (ADBKeyBoard)
                ime = sh(f"ime enable {TR_KLAVYE}; ime set {TR_KLAVYE}")
                time.sleep(2)
                tap(kutu)  # klavye değiştikten sonra dokunulmazsa kutuya bağlanmıyor
                time.sleep(2)
                ime += sh("am broadcast -a ADB_INPUT_B64 --es msg " + base64.b64encode(goal.encode()).decode())
                time.sleep(1)
            time.sleep(1)
            ekran = nodes()
            yazilan = next((n["text"].strip() for n in ekran if kutu(n)), "")
            if yazilan == goal:
                break
            print(f"::warning::görev metni farklı yazıldı ({deneme + 1}): {yazilan}", "" if goal.isascii() else ime + sh("dumpsys input_method | grep -m3 -E 'mCurMethodId|mCurId|mServedView'"))
            if deneme < 2:
                restart(service)
                time.sleep(3)
        sh(f"ime disable {TR_KLAVYE}; ime disable {klavye}")
        go = next((n for n in ekran if n["text"] == "Başlat"), None)
        if not go:
            print("::warning::Başlat düğmesi bulunamadı: " + " | ".join(n["text"] for n in nodes() if n["text"])[:400])
            go = {"x": 0, "y": 0}
        # uiautomator okurken erişilebilirlik hizmetlerini kapatır: geri bağlanmadan başlatma.
        time.sleep(2)
        for _ in range(20 if service else 0):
            if bound():
                break
            time.sleep(1)
        started = time.time()
        sh(f"input tap {go['x']} {go['y']}; ime enable {klavye}; ime set {klavye}")
    else:
        started = time.time()
        app(f"-a {PKG}.COMMAND --es command {q(goal)}", "CommandGate")
    time.sleep(3)
    while running() and time.time() - started < limit:
        approve()
    seconds = round(time.time() - started)
    if not typed:
        time.sleep(3)
    where = front()
    subprocess.run(f"adb exec-out screencap -p > {OUT}/{name}.png", shell=True)
    # Süresi dolan görev, ekran doğru görünse de başarılı sayılmaz: kullanıcı sonucu hiç görmez.
    ok = bool(check(where)) and seconds < limit
    if not ok:
        print(f"{name}: ekranda " + " | ".join(n["text"] for n in nodes() if n["text"])[:600])
    log = sh(f"cat /data/data/{PKG}/files/gorev-gunlugu.txt")
    app()
    time.sleep(3)
    yazilar = [n["text"] for n in nodes()]
    said = [t for t in yazilar if len(t) > 15][:6]
    # Sonuç kartının sözü: "3 adım · 32 saniye" satırından önceki yazılar.
    son = next((i for i, t in enumerate(yazilar) if re.search(r"\d+ adım · ", t)), len(yazilar))
    sonuc = " ".join(t for t in yazilar[:son] if t != goal)
    ok = ok and expect in " ".join(said)
    subprocess.run(f"adb exec-out screencap -p > {OUT}/{name}-sonuc.png", shell=True)
    res = {"ad": name, "gorev": goal, "gorev_yazildi": yazilan == goal, "oldu": ok, "sn": seconds, "onde": where, "ekranda": said, "sonuc_metni": sonuc, "gunluk": log[-2500:]}
    print(json.dumps(res, ensure_ascii=False, indent=1))
    return res


def next_alarm(h, m):
    return f"{h:02d}:{m:02d}" in sh("dumpsys alarm | grep -A4 -i 'next alarm clock'") or f"{h}:{m:02d} AM" in sh("settings get system next_alarm_formatted")


def old_calendar_form():
    """Telefonda görülen hata: kaydedilmeden açık kalmış eski form öne gelip onaylananın yerine kaydedilmişti."""
    sh(f"am start -a android.intent.action.INSERT -d content://com.android.calendar/events --es title eski_form --el beginTime {int(time.time() - 86400) * 1000}")
    time.sleep(6)
    print("eski form: " + front())
    # Android 8 takvimi, ana ekrana dönülünce yarım formu kendisi kaydediyor: görevden önceki sayı tutulur.
    sh("input keyevent KEYCODE_HOME")
    time.sleep(4)
    old_calendar_form.saved = events().count("eski_form")
    print(f"görevden önce kendiliğinden kaydedilen eski form: {old_calendar_form.saved}")


def events():
    return sh("content query --uri content://com.android.calendar/events --projection title:dtstart")


def event_on_friday(where):
    raw = events()
    print(raw)
    m = re.search(r"title=doktor randevusu, dtstart=(\d+)", raw)
    start = m and time.gmtime(int(m[1]) / 1000 + 3 * 3600)  # Türkiye saati
    return bool(m) and (start.tm_wday, start.tm_hour, start.tm_min) == (4, 15, 0) and raw.count("eski_form") == old_calendar_form.saved


def site(host):
    """Android, siteyi Chrome'da açma isteğini aldı mı. Sayfanın çizimine bakılmaz: Chrome bu emülatörde (ekran kartı yok) çöküyor."""
    def check(where):
        starts = [l for l in sh("logcat -d -s ActivityTaskManager:I ActivityManager:I").splitlines() if "START" in l and host in l]
        print("\n".join(starts) or "açma isteği yok")
        return any("com.android.chrome" in l for l in starts)
    return check


def shows(*words):
    """Ekranda bu yazıların hepsi var mı (büyük/küçük harf fark etmez)."""
    def check(where):
        text = " ".join(f"{n['text']}" for n in nodes()).lower()
        return all(w in text for w in words)
    return check


def stopwatch(where):
    """Çalışan kronometrenin ekranı hiç durulmadığı için okunamaz; saat uygulamasından çıkınca bildirimi görünür."""
    sh("input keyevent KEYCODE_HOME")
    time.sleep(3)
    return "com.google.android.deskclock" in sh("dumpsys notification --noredact | grep NotificationRecord")


def installed(pkg):
    return "package:" in sh(f"pm path {pkg}")


# (ad, görev, telefondan denetim, T-Agent'ın söylediğinde geçmesi gereken, gereken uygulama)
FAST = [
    # "Yarın" denirse 05.00-07.00 arasında (alarm bugün çalacağı için) bilerek kurulmaz.
    ("alarm", "Sabah 7'ye alarm kur", lambda w: next_alarm(7, 0), "", None),
    ("zamanlayici", "5 dakikalık zamanlayıcı kur", lambda w: "clock" in w, "", None),
    ("takvim", "Takvime cuma günü saat 15'e doktor randevusu ekle", event_on_friday, "", "com.android.calendar"),
    ("hesap", "Hesap makinesinde 125x8 işlemini yap", lambda w: True, "1.000", None),
    ("surum", "Ayarlardan telefonun Android sürümünü bul", lambda w: True, "Android", None),
    ("chrome", "Chrome'da TÜBİTAK sitesini aç", site("tubitak"), "", "com.android.chrome"),
]
# Klavyeyle yazıldığı için Türkçe harfsiz; hazır komutlara uymayan, ekranda gezinme isteyen işler.
LIVE = [
    ("z-ekran", "Ayarlarda ekran zaman asimini 2 dakika yap", lambda w: "120000" in sh("settings get system screen_off_timeout")),
    ("z-depolama", "Ayarlarda depolama sayfasina gir ve ne kadar yer dolu soyle", lambda w: "settings" in w and shows("gb")(w)),
    ("z-kronometre", "Saat uygulamasinda kronometreyi baslat", stopwatch),
    ("z-sehir", "Saat uygulamasinda dunya saatlerine Tokyo ekle", lambda w: "clock" in w and any("Tokyo" in n["text"] for n in nodes())),
    ("z-uygulama", "Ayarlarda Chrome uygulamasinin bildirim sayfasini goster", lambda w: "settings" in w and shows("chrome", "notifications")(w)),
]


def main():
    mode = sys.argv[1]
    times = int(sys.argv[2]) if len(sys.argv) > 2 else 1
    setup()
    results = []
    for i in range(times):
        for name, goal, check, *more in FAST if mode == "hazir" else LIVE:
            expect, needs = more or ("", None)
            # Google Takvim hesapsız açılmıyor, eski emülatörde Chrome yok: olmayan uygulamanın görevi atlanır ve yazılır.
            if needs and not installed(needs):
                print(f"::notice title=Atlandı::{name}: {needs} bu emülatörde yok")
                continue
            sh("settings put system screen_off_timeout 600000")
            if name == "takvim":
                old_calendar_form()
            if mode != "hazir":
                # Önceki denemenin izi (açık kalan sayfa, eklenen şehir, çalışan kronometre) sonucu kolaylaştırmasın.
                sh("am force-stop com.android.settings; am force-stop com.google.android.settings.intelligence; pm clear com.google.android.deskclock; "
                   "pm grant com.google.android.deskclock android.permission.POST_NOTIFICATIONS")
            results.append(run(f"{name}-{i + 1}", goal, check, expect, typed=mode != "hazir", limit=60 if mode == "hazir" else 240))
    if mode == "hazir":
        # Yapay zekâ görevi hizmet kapalıyken "düşünüyorum"da asılı kalmamalı, nedenini söylemeli (yapay zekâya gidilmez).
        results.append(run("hizmet-kapali", LIVE[1][1], lambda w: True, "hizmet", typed=True, limit=30, service=False))
    json.dump(results, open(f"{OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
    lines = [f"{'OK ' if r['oldu'] else 'YOK'} {r['ad']} {r['sn']} sn · {r['onde']} · {' | '.join(r['ekranda'])[:300]}" for r in results]
    esc = lambda s: s.replace("%", "%25").replace("\n", "%0A")
    print(f"::notice title=Görev denemesi {mode} {os.environ.get('ETIKET', '')}::" + esc("\n".join(lines)))
    for r in results:
        print(f"::notice title=Günlük {r['ad']}::" + esc(r["gunluk"][-1500:]))
    if not sh(f"pidof {PKG}").strip():
        print("::error::Görevlerden sonra uygulama çalışmıyor")
        sys.exit(1)
    if mode == "hazir" and not all(r["oldu"] for r in results):
        sys.exit(1)


if __name__ == "__main__":
    main()
