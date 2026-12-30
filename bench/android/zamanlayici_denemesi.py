#!/usr/bin/env python3
"""API 26 emülatöründe zamanlayıcı görevinin süresi neden 63 sn çıkıyor? T-Agent'sız ve T-Agent'lı kollar sırayla.

  zamanlayici_denemesi.py N  -> her kol N kez, alarm görevinden sonra (asıl betikteki sıra). Başlatma çağrısı (am start,
  -W ile ve -W olmadan) ayrı ölçülür: takılan görev mi, ölçüm aracının beklemesi mi? Yapay zekâ kullanılmaz; başarı oranı değildir, neden araştırmasıdır.
"""
import importlib.util, json, sys, time

spec = importlib.util.spec_from_file_location("g", ".github/scripts/android-gorevler.py")
g = importlib.util.module_from_spec(spec)
spec.loader.exec_module(g)

SERVICE = f"{g.PKG}/{g.PKG}.platform.accessibility.TAgentAccessibilityService"


def probe(seconds=60):
    """Sistem sorgusunun kaç saniyede döndüğü; 60 sn betiğin zaman aşımıdır."""
    took, end = [], time.time() + seconds
    while time.time() < end:
        t = time.time()
        g.sh(f"dumpsys activity services {g.PKG}/.app.agent.AgentTaskService")
        took.append(round(time.time() - t, 1))
        time.sleep(1)
    return took


g.setup()
rows = []


def timed(cmd):
    t = time.time()
    out = g.sh(cmd)
    return round(time.time() - t, 1), out[-400:]


def start_timer(wait):
    return timed(f"am start {wait} -n {g.PKG}/{g.PKG}.app.CommandGate -a {g.PKG}.COMMAND --es command '5 dakikalık zamanlayıcı kur'")


for i in range(int(sys.argv[1])):
    for arm in ("sade", "bekle", "bekleme"):
        # Asıl betikteki gibi: önce alarm görevi, ekran okuma, sonra süreç kapatılıp yeniden açılır.
        g.run(f"alarm-{i}-{arm}", "Sabah 7'ye alarm kur", lambda w: True, "", False, 60)
        if arm == "sade":
            g.sh(f"settings delete secure enabled_accessibility_services; am force-stop {g.PKG}")
            time.sleep(5)
            call, out = timed("am start -W -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH 300 --ez android.intent.extra.alarm.SKIP_UI false")
        else:
            g.restart()
            call, out = start_timer("-W" if arm == "bekle" else "")
        time.sleep(3)
        front, took = g.front(), probe(15)
        rows.append({"kol": arm, "tur": i + 1, "baslatma_sn": call, "baslatma_cikti": out, "sorgu_en_uzun_sn": max(took), "onde": front,
                     "gorev_hizmeti": g.running(), "gunluk": g.sh("logcat -d -t 400 | grep -iE 'ANR|not responding|Displayed|SET_TIMER|CommandGate' | tail -12")})
        print(json.dumps(rows[-1], ensure_ascii=False), flush=True)
        json.dump(rows, open(f"{g.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
