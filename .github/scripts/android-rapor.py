#!/usr/bin/env python3
"""Telefon deneme listesindeki 10 görevi emülatörde yapar: süre, sonuç ve ekran görüntüleri (rapor için).

  android-rapor.py yeni N  -> Android 16 görevleri, her biri N kez
  android-rapor.py eski N  -> Android 8 görevleri (hesap makinesi ve takvim yalnızca orada yerleşik)

Süre telefonun kendi kaydından okunur: görevin başladığı an ile T-Agent'ın görev hizmetinin bittiği ya da açılan
uygulamanın ekrana geldiği an (hangisi sonraysa) arası. Onaylar kendiliğinden "Evet" ile yanıtlanır, insan beklemesi yoktur.
"""
import datetime, importlib.util, json, os, re, subprocess, sys, time

spec = importlib.util.spec_from_file_location("gorevler", os.path.join(os.path.dirname(os.path.abspath(__file__)), "android-gorevler.py"))
g = importlib.util.module_from_spec(spec)
spec.loader.exec_module(g)
TR = datetime.timezone(datetime.timedelta(hours=3))
CLOCK = "com.google.android.deskclock"
sh, q, PKG, OUT = g.sh, g.q, g.PKG, g.OUT

# $1: başlatma komutu, $2: üst sınır (sn), $3: onaylardan önce beklenecek süre (sn; onay penceresini görüntülemek için), $4: onay numaraları
WATCH = f"""
( sleep $3; while :; do for i in $4; do am broadcast -n {PKG}/{PKG}.app.agent.AgentTaskService\\$ActionReceiver -a {PKG}.APPROVE --es consent $i; done; sleep 0.2; done ) >/dev/null 2>&1 &
A=$!
log -t RAPOR basla
eval "$1" >/dev/null 2>&1
S=$SECONDS; seen=0; gone=0
while [ $((SECONDS - S)) -lt $2 ]; do
  if dumpsys activity services {PKG}/.app.agent.AgentTaskService | grep -q 'ServiceRecord{{'; then log -t RAPOR var; seen=1; gone=0; else gone=$((gone + 1)); fi
  [ $seen = 1 ] && [ $gone -ge 5 ] && break
  [ $seen = 0 ] && [ $((SECONDS - S)) -ge 8 ] && break
done
[ $((SECONDS - S)) -ge $2 ] && log -t RAPOR sure-doldu
kill $A
"""


def shot(name):
    subprocess.run(f"adb exec-out screencap -p > {OUT}/{name}.png", shell=True)


def times():
    """Günlükten (saniye, bitti mi). Satır: '12-23 14:05:01.123  1  2 I RAPOR   : var'."""
    start = end = None
    shown = []
    timeout = False
    for line in sh("logcat -d -v threadtime -s RAPOR:I ActivityTaskManager:I ActivityManager:I").splitlines():
        m = re.match(r"(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})\s+\d+\s+\d+ \w (\S+?)\s*: (.*)", line)
        if not m:
            continue
        at = datetime.datetime.strptime("2026-" + m[1], "%Y-%m-%d %H:%M:%S.%f")
        if m[2] == "RAPOR":
            if m[3].startswith("basla"):
                start, end, shown, timeout = at, None, [], False
            elif m[3].startswith("var"):
                end = at
            else:
                timeout = True
        elif start and "START u0" in m[3] and ".CommandGate" in m[3]:
            start = at  # `am` aracının kendi açılış süresi sayılmaz
        elif start and "Displayed" in m[3] and PKG not in m[3]:
            shown.append((at, m[3]))
    ends = [t for t in [end] + [t for t, _ in shown] if t]
    return (round((max(ends) - start).total_seconds(), 1) if start and ends else None), not timeout, [s for _, s in shown]


def gate(cmd):
    lock = ' --es test_lock_to Aziz --es test_lock_text "bu bir test mesajıdır"' if "mesaj" in cmd else ""
    return f"am start -n {PKG}/{PKG}.app.CommandGate -a {PKG}.COMMAND --es command {q(cmd)}{lock}"


def typed(text):
    """Görevi ekrana yazar (adb Türkçe harf yazamaz) ve Başlat düğmesinin yerini döndürür."""
    g.app()
    time.sleep(3)
    g.tap(lambda n: n["cls"].endswith("EditText"))
    for _ in range(3):
        for word in re.findall(r"\S+\s*", text):  # tek seferde gönderilen uzun yazının sonu yavaş emülatörde kayboluyor
            sh("input text " + q(word.replace(" ", "%s")))
            time.sleep(0.7)
        time.sleep(1)
        seen = g.nodes()
        if any(n["text"] == text for n in seen):
            break
        sh("input keyevent KEYCODE_MOVE_END; input keyevent " + "67 " * 60)  # yarım yazıldıysa sil
        time.sleep(1)
    else:
        print("::error::görev yazılamadı: " + " | ".join(n["text"] for n in seen))
        sys.exit(1)
    go = next(n for n in seen if n["text"] == "Başlat")
    for _ in range(20):
        time.sleep(1)
        if g.bound():
            break
    time.sleep(3)
    return f"input tap {go['x']} {go['y']}"


def said():
    g.app()
    time.sleep(3)
    return [n["text"] for n in g.nodes() if len(n["text"]) > 15][:4]


def once(name, t, consent_shot=False):
    # Önceki denemenin izi (kurulu alarm, süren zamanlayıcı) sonucu kolaylaştırmasın, ekranı örtmesin.
    sh(f"pm clear {CLOCK}; pm grant {CLOCK} android.permission.POST_NOTIFICATIONS; " + t.get("once", "true"))
    g.restart()
    # Türkçe harfli komut kabuktan bozulmadan geçsin diye dosyayla verilir.
    launch = typed(t["yaz"]) if "yaz" in t else gate(t["gorev"])
    open("baslat.sh", "w").write(launch + "\n")
    subprocess.run(["adb", "push", "baslat.sh", "/data/local/tmp/baslat.sh"], capture_output=True)
    sh("logcat -c")
    limit = t.get("sinir", 60)
    proc = subprocess.Popen(["adb", "shell", f"sh /data/local/tmp/olc.sh 'sh /data/local/tmp/baslat.sh' {limit} {14 if consent_shot else 0} {q(t.get('onay', 'kaydet-1 mesaj-1'))}"],
                            stdout=subprocess.DEVNULL, stderr=subprocess.STDOUT)
    if consent_shot:
        time.sleep(11)
        shot(name)
        proc.wait(limit + 60)
        return None
    n = 0
    while proc.poll() is None:
        time.sleep(1)
        if t.get("izle") and (n := n + 1) % 6 == 0:
            shot(f"{name}-ara{n:03d}")
    sec, finished, shown = times()
    time.sleep(t.get("bekle", 3))
    where = g.front()
    shot(f"{name}-bitis")
    g.nodes()
    subprocess.run(["adb", "pull", "/sdcard/ui.xml", f"{OUT}/{name}.xml"], capture_output=True)
    ok, proof = t["denetim"]()
    log = sh(f"cat /data/data/{PKG}/files/gorev-gunlugu.txt")
    says = said()
    shot(f"{name}-tagent")
    # T-Agent'ın sonuç kutusu kapandıktan sonra aynı ekran: üstü örtülmeden kanıt.
    sh(t.get("kanit", "input keyevent KEYCODE_BACK"))
    time.sleep(2)
    sh(f"kill -9 $(pidof {PKG})")  # sonuç kutusu uygulamayla birlikte kapanır
    time.sleep(3)
    shot(f"{name}-kanit")
    own = re.search(r"· (\d+) saniye", " ".join(says))
    res = {"ad": name, "uygulamadaki_sn": int(own[1]) if own else None, "gorev": t.get("yaz") or t["gorev"], "oldu": bool(ok and finished), "sn": sec, "kanit": proof, "onde": where,
           "tagent": says, "ekrana_gelen": shown[-3:], "gunluk": log[-4000:]}
    print(json.dumps(res, ensure_ascii=False, indent=1), flush=True)
    return res


def text():
    return " ".join(n["text"] for n in g.nodes())


def screen(*words):
    def check():
        seen = text()
        return g.front() != PKG and all(w.lower() in seen.lower() for w in words), seen[:200]
    return check


def app_open(pkg):
    return lambda: (g.front() == pkg, f"önde {g.front()}")


def alarm():
    # Yarın 07.00: telefonun kendi alarm kaydı.
    raw = sh("dumpsys alarm | grep -A1 -i 'next alarm clock'")
    due = (datetime.datetime.now(TR) + datetime.timedelta(days=1)).replace(hour=7, minute=0, second=0, microsecond=0)
    return f"{int(due.timestamp())}000" in raw, " ".join(raw.split())[:200]


def timer():
    # Saat uygulaması temizlenmişti: kurulu bitiş saati ya da bildirimi varsa süren zamanlayıcınındır.
    front = g.front()
    sh("input keyevent KEYCODE_HOME")
    time.sleep(3)
    raw = sh("dumpsys alarm | grep -i 'deskclock.*timer' | head -3; dumpsys notification --noredact | grep 'NotificationRecord.*deskclock'")
    return front == CLOCK and "timer" in raw.lower(), " ".join(raw.split())[:300]


def says(*words):
    def check():
        s = " ".join(said())
        return all(w in s for w in words), s[:200]
    return check


def chrome():
    ok = g.front() == "com.android.chrome"
    raw = sh("logcat -d -s ActivityTaskManager:I | grep START | grep tubitak | tail -1")
    return ok and "tubitak" in raw, " ".join(raw.split())[:200]


def sms():
    raw = sh("content query --uri content://sms --projection address:body:type")
    # type=2: gönderildi. Emülatörün hattı sahtedir, mesaj hiçbir yere gitmez.
    return bool(re.search(r"body=bu bir test mesajıdır, type=[246]", raw)), raw.strip()[:200]


def calendar():
    raw = sh("content query --uri content://com.android.calendar/events --projection title:dtstart")
    if raw.count("Row:") <= calendar.before:  # eski denemenin etkinliği yenisi sayılmasın
        return False, "yeni etkinlik yok"
    calendar.before = raw.count("Row:")
    m = re.search(r"title=doktor randevusu, dtstart=(\d+)", raw, re.I)
    at = datetime.datetime.fromtimestamp(int(m[1]) / 1000, TR) if m else None
    return bool(at and at.weekday() == 4 and (at.hour, at.minute) == (15, 0)), f"{raw.strip()[:120]} -> {at}"


calendar.before = 0
YENI = {
    "02-alarm": {"gorev": "Yarın sabah 7'ye alarm kur", "denetim": alarm, "kanit": "am start -a android.intent.action.SHOW_ALARMS"},
    "03-zamanlayici": {"gorev": "5 dakikalık zamanlayıcı kur", "denetim": timer, "kanit": "am start -a android.intent.action.SHOW_TIMERS"},
    "04-hava": {"gorev": "Hava durumunu göster", "denetim": screen("hava"), "bekle": 20},
    "05-sms": {"gorev": 'Aziz\'e "bu bir test mesajıdır" diye mesaj gönder', "denetim": sms, "once": "content delete --uri content://sms"},
    "07-surum": {"gorev": "Ayarlardan telefonun Android sürümünü bul", "denetim": says("Android 16")},
    "08-not": {"yaz": 'Notes uygulamasina "sut, ekmek, yumurta" yaz', "gorev": "", "denetim": screen("sut, ekmek, yumurta"), "sinir": 240, "onay": "kaydet-1 onay-1 onay-2 onay-3",
               "once": "pm clear org.fossify.notes", "kanit": "monkey -p org.fossify.notes 1"},
    "09-chrome": {"gorev": "Chrome'da TÜBİTAK sitesini aç", "denetim": chrome, "bekle": 25, "once": "am force-stop com.android.chrome"},
}
ESKI = {
    "01-hesap-ac": {"gorev": "Hesap makinesini aç", "denetim": app_open("com.android.calculator2"), "once": "pm clear com.android.calculator2"},
    "06-carpma": {"gorev": "Hesap makinesinde 125x8 işlemini yap", "denetim": screen("1,000"), "once": "pm clear com.android.calculator2"},
    "10-takvim": {"gorev": "Takvime cuma günü saat 15'e doktor randevusu ekle", "denetim": calendar},
}


def main():
    tasks, n = {"yeni": YENI, "eski": ESKI}[sys.argv[1]], int(sys.argv[2])
    g.app()  # ilk açılış: ayar klasörünü uygulamanın kendisi oluştursun
    time.sleep(6)
    g.setup()
    sh("wm size reset; wm density reset")
    # Buradaki ekran kartı ayarıyla (swangle) Chrome sayfayı çizebiliyor: setup'ın kapattığı hızlandırma açılır.
    sh("echo 'chrome --disable-fre --no-first-run --no-default-browser-check' > /data/local/tmp/chrome-command-line")
    # Kullanılan bir telefonda konum sorusu çoktan yanıtlanmıştır: ilk açılış penceresi hava durumunu örtmesin.
    sh("for p in FINE COARSE; do P=\"com.google.android.googlequicksearchbox android.permission.ACCESS_${p}_LOCATION\"; pm revoke $P; pm set-permission-flags $P user-set user-fixed; done")
    sh("pm grant com.android.chrome android.permission.POST_NOTIFICATIONS; settings put system screen_off_timeout 1800000")
    sh("pm grant %s android.permission.READ_CONTACTS" % PKG)
    if "Aziz" not in sh("content query --uri content://com.android.contacts/contacts --projection display_name"):
        # Yalnızca emülatörde var olan sahte bir numara.
        base = "content insert --uri content://com.android.contacts/"
        sh(f"{base}raw_contacts --bind account_type:n: --bind account_name:n:")
        sh(f"{base}data --bind raw_contact_id:i:1 --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:Aziz")
        sh(f"{base}data --bind raw_contact_id:i:1 --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:5550100 --bind data2:i:2")
    print("rehber:", sh("content query --uri content://com.android.contacts/data/phones --projection display_name:data1"))
    open("olc.sh", "w").write(WATCH)
    subprocess.run(["adb", "push", "olc.sh", "/data/local/tmp/olc.sh"], check=True)
    only = os.environ.get("SADECE", "").split()
    tasks = {k: {**v, "izle": k == "08-not"} for k, v in tasks.items() if not only or k in only}
    results = []
    for i in range(1, n + 1):
        for name, t in tasks.items():
            results.append(once(f"{name}-{i}", t))
            json.dump(results, open(f"{OUT}/sonuc-{sys.argv[1]}.json", "w"), ensure_ascii=False, indent=1)
    # Ölçüm dışı: onay penceresinin görüntüsü; bir de WhatsApp yokken ne dendiği.
    for name in ("05-sms", "08-not", "06-carpma", "10-takvim"):
        if name in tasks:
            once(f"{name}-onay", tasks[name], consent_shot=True)
    if sys.argv[1] == "yeni" and not only:
        once("05-whatsapp-yok", {"gorev": 'WhatsApp\'tan Aziz adlı kişiye "bu bir test mesajıdır" yaz', "denetim": lambda: (False, "WhatsApp yüklü değil")})
    lines = [f"{'OK ' if r['oldu'] else 'YOK'} {r['ad']} {r['sn']} sn · {r['onde']} · {r['kanit'][:120]} · {' | '.join(r['tagent'])[:200]}" for r in results]
    print("::notice title=Rapor ölçümü::" + "\n".join(lines).replace("%", "%25").replace("\n", "%0A"))


main()
