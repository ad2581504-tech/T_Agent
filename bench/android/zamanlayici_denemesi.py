#!/usr/bin/env python3
"""API 26 emülatöründe Saat geri sayarken sistem neden takılıyor? T-Agent'sız ve T-Agent'lı kollar sırayla.

  zamanlayici_denemesi.py N  -> her kol N kez. Yapay zekâ kullanılmaz; başarı oranı değildir, neden araştırmasıdır.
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
for i in range(int(sys.argv[1])):
    for arm in ("sade", "t-agent") if i % 2 == 0 else ("t-agent", "sade"):
        g.sh("input keyevent KEYCODE_HOME; pm clear com.android.deskclock")
        if arm == "sade":
            g.sh(f"settings delete secure enabled_accessibility_services; am force-stop {g.PKG}")
            time.sleep(5)
            g.sh("am start -a android.intent.action.SET_TIMER --ei android.intent.extra.alarm.LENGTH 300 --ez android.intent.extra.alarm.SKIP_UI false")
        else:
            g.restart()
            g.app(f"-a {g.PKG}.COMMAND --es command '5 dakikalık zamanlayıcı kur'", "CommandGate")
        time.sleep(3)
        took = probe()
        rows.append({"kol": arm, "tur": i + 1, "en_uzun_sn": max(took), "10_sn_ustu": sum(t > 10 for t in took), "sureler": took,
                     "onde": g.front(), "islemci": g.sh("top -n 1 -m 8 | head -16")})
        print(json.dumps(rows[-1], ensure_ascii=False), flush=True)
        json.dump(rows, open(f"{g.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
