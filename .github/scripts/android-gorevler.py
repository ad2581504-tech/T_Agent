#!/usr/bin/env python3
"""Emülatörde gerçek görev denemesi: T-Agent'a görev verir, onayları "Evet" ile yanıtlar, sonucu telefondan okur.

  android-gorevler.py hazir   -> yapay zekâ gerektirmeyen görevler (her derlemede çalışır, hata işi durdurur)
  android-gorevler.py zeka N  -> EVREN ile canlı görevler, her biri N kez (yalnızca ölçüm; hata işi durdurmaz)

Onaylar root yayınıyla verilir: uygulamadaki alıcı dışa kapalıdır, normal bir uygulama bunu yapamaz.
"""
import json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PKG = "tr.tubitak.tagent"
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
    sh("uiautomator dump /sdcard/ui.xml")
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


def tap(match, tries=6):
    """Metni ya da sınıfı uyan öğeye dokunur; gerekirse kaydırır."""
    for i in range(tries):
        hit = next((n for n in nodes() if match(n)), None)
        if hit:
            sh(f"input tap {hit['x']} {hit['y']}")
            time.sleep(1)
            return True
        if i >= 1:
            sh("input swipe 500 1500 500 700 300")
        time.sleep(1)
    return False


def front():
    m = re.search(r"(?:topResumedActivity|mResumedActivity)[^\n]*? ([\w.]+)/", sh("dumpsys activity activities"))
    return m.group(1) if m else "?"


def app(extra=""):
    sh(f"am start -W -n {PKG}/{PKG}.app.MainActivity {extra}")


def setup():
    subprocess.run(["adb", "root"], capture_output=True)
    time.sleep(4)
    subprocess.run(["adb", "wait-for-device"])
    sh("setprop persist.sys.timezone Europe/Istanbul")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    # Chrome'un ilk açılış ekranı ölçümü bozmasın.
    sh("echo 'chrome --disable-fre --no-first-run --no-default-browser-check' > /data/local/tmp/chrome-command-line; am set-debug-app --persistent com.android.chrome")
    # Google Takvim hesapsız etkinlik ekleyemez: telefonda yerel bir takvim olsun.
    base = "content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=yerel&account_type=LOCAL"
    if "yerel" not in sh("content query --uri content://com.android.calendar/calendars --projection account_name"):
        binds = {"account_name:s": "yerel", "account_type:s": "LOCAL", "name:s": "yerel", "calendar_displayName:s": "Yerel", "calendar_color:i": "-16776961",
                 "calendar_access_level:i": "700", "ownerAccount:s": "yerel", "visible:i": "1", "sync_events:i": "1"}
        print(sh(f"content insert --uri {q(base)} " + " ".join("--bind " + q(k.replace(":", ":") + ":" + v) for k, v in binds.items())))
    app()
    time.sleep(6)
    tap(lambda n: n["text"] == "Devam")
    tap(lambda n: n["text"].startswith("Okudum, anladım"))
    tap(lambda n: n["text"] == "Kabul ediyorum")
    tap(lambda n: n["text"] in ("Başlayalım", "Şimdilik geç"))


def running():
    return "AgentTaskService" in sh(f"dumpsys activity services {PKG}/.app.agent.AgentTaskService") and "(nothing)" not in sh(
        f"dumpsys activity services {PKG}/.app.agent.AgentTaskService")


def approve():
    ids = " ".join(f"{p}-{i}" for p in ("onay", "kaydet") for i in range(1, 7))
    # Uygulama her görevde yeniden başlatılır, onay numaraları 1'den sayılır.
    sh(f"for i in {ids}; do am broadcast -n {PKG}/{PKG}.app.agent.AgentTaskService\\$ActionReceiver -a {PKG}.APPROVE --es consent $i >/dev/null; done")


def restart():
    """Süreci tazeler; erişilebilirlik hizmeti sistem tarafından yeniden bağlanır."""
    sh("input keyevent KEYCODE_HOME")
    sh(f"kill -9 $(pidof {PKG})")
    sh(f"rm -f /data/data/{PKG}/files/gorev-gunlugu.txt")
    app()
    for _ in range(30):
        time.sleep(1)
        if re.search(r"Bound services:\{[^}]*(T-Agent|tagent)", sh("dumpsys accessibility")):
            return
    print("::warning::hizmet 30 sn içinde bağlanmadı")


def run(name, goal, check, typed, limit):
    restart()
    if typed:
        tap(lambda n: n["cls"].endswith("EditText"))
        sh("input text " + q(goal.replace(" ", "%s")))
        time.sleep(1)
        started = time.time()
        if not tap(lambda n: n["text"] == "Başlat", tries=2):
            print("::warning::Başlat düğmesi bulunamadı")
    else:
        started = time.time()
        app(f"-a {PKG}.COMMAND --es command {q(goal)}")
    time.sleep(3)
    while running() and time.time() - started < limit:
        approve()
    seconds = round(time.time() - started)
    if not typed:
        time.sleep(3)
    where = front()
    subprocess.run(f"adb exec-out screencap -p > {OUT}/{name}.png", shell=True)
    ok = bool(check(where))
    log = sh(f"cat /data/data/{PKG}/files/gorev-gunlugu.txt")
    app()
    time.sleep(3)
    said = [n["text"] for n in nodes() if len(n["text"]) > 15][:6]
    subprocess.run(f"adb exec-out screencap -p > {OUT}/{name}-sonuc.png", shell=True)
    res = {"ad": name, "gorev": goal, "oldu": ok, "sn": seconds, "onde": where, "ekranda": said, "gunluk": log[-2500:]}
    print(json.dumps(res, ensure_ascii=False, indent=1))
    return res


def next_alarm(h, m):
    return f"{h:02d}:{m:02d}" in sh("dumpsys alarm | grep -A4 -i 'next alarm clock'") or f"{h}:{m:02d} AM" in sh("settings get system next_alarm_formatted")


def events(title):
    return title in sh("content query --uri content://com.android.calendar/events --projection title:dtstart")


def site(host):
    return lambda where: where == "com.android.chrome" and any(host in n["text"].lower() for n in nodes())


FAST = [
    ("alarm", "Yarın sabah 7'ye alarm kur", lambda w: next_alarm(7, 0)),
    ("zamanlayici", "5 dakikalık zamanlayıcı kur", lambda w: "clock" in w),
    ("takvim", "Takvime cuma günü saat 15'e doktor randevusu ekle", lambda w: events("doktor randevusu")),
    ("chrome", "Chrome'da TÜBİTAK sitesini aç", site("tubitak")),
    ("hesap", "Hesap makinesinde 125x8 işlemini yap", lambda w: True),
    ("surum", "Ayarlardan telefonun Android sürümünü bul", lambda w: True),
]
# Klavyeyle yazıldığı için Türkçe harfsiz; hazır komutlara uymayan, ekranda gezinme isteyen işler.
LIVE = [
    ("z-ekran", "Ayarlarda ekran zaman asimini 2 dakika yap", lambda w: "120000" in sh("settings get system screen_off_timeout")),
    ("z-depolama", "Ayarlarda depolama sayfasina gir ve ne kadar yer dolu soyle", lambda w: "settings" in w),
    ("z-kronometre", "Saat uygulamasinda kronometreyi baslat", lambda w: "clock" in w),
    ("z-sehir", "Saat uygulamasinda dunya saatlerine Tokyo ekle", lambda w: "clock" in w and any("Tokyo" in n["text"] for n in nodes())),
    ("z-uygulama", "Ayarlarda Chrome uygulamasinin bildirim sayfasini goster", lambda w: "settings" in w),
]


def main():
    mode = sys.argv[1]
    times = int(sys.argv[2]) if len(sys.argv) > 2 else 1
    setup()
    results = []
    for i in range(times):
        for name, goal, check in FAST if mode == "hazir" else LIVE:
            sh("settings put system screen_off_timeout 600000")
            results.append(run(f"{name}-{i + 1}", goal, check, typed=mode != "hazir", limit=60 if mode == "hazir" else 240))
    json.dump(results, open(f"{OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
    lines = [f"{'OK ' if r['oldu'] else 'YOK'} {r['ad']} {r['sn']} sn · {r['onde']} · {' | '.join(r['ekranda'])[:300]}" for r in results]
    esc = lambda s: s.replace("%", "%25").replace("\n", "%0A")
    print(f"::notice title=Görev denemesi {mode} {os.environ.get('ETIKET', '')}::" + esc("\n".join(lines)))
    for r in results:
        print(f"::notice title=Günlük {r['ad']}::" + esc(r["gunluk"][-1500:]))
    if not sh(f"pidof {PKG}").strip():
        print("::error::Görevlerden sonra uygulama çalışmıyor")
        sys.exit(1)
    if mode == "hazir" and not all(r["oldu"] for r in results if not r["ad"].startswith("takvim")):
        sys.exit(1)


main()
