#!/usr/bin/env python3
"""Uygulama soğuk açılışta verilen komutta donuyor mu ("T-Agent isn't responding")? Donarsa ana iş parçacığının izi alınır.

  donma_denemesi.py N  -> üç komut, N tur. Yapay zekâ kullanılmaz; başarı oranı değildir, hata aramadır.
"""
import importlib.util, json, sys, time

spec = importlib.util.spec_from_file_location("g", ".github/scripts/android-gorevler.py")
g = importlib.util.module_from_spec(spec)
spec.loader.exec_module(g)

g.setup()
rows = []
for i in range(int(sys.argv[1])):
    for goal in ("Hesap makinesinde 125x8 işlemini yap", "5 dakikalık zamanlayıcı kur", "Sabah 7'ye alarm kur"):
        g.sh("rm -f /data/anr/*; logcat -c")
        g.restart()
        t = time.time()
        g.sh(f"am start -n {g.PKG}/{g.PKG}.app.CommandGate -a {g.PKG}.COMMAND --es command {g.q(goal)}")
        time.sleep(3)
        while g.running() and time.time() - t < 60:
            g.approve()
        took = round(time.time() - t)
        time.sleep(3)
        log = g.sh("logcat -d -b system,main,events | grep -E 'ANR in|am_anr|not responding|Input dispatching|Skipped [0-9]+ frames|Reason:|Load:|Displayed tr.tubitak' | tail -25")
        froze = "ANR in" in log or "am_anr" in log
        row = {"tur": i + 1, "gorev": goal, "sn": took, "onde": g.front(), "dondu": froze, "gunluk": log}
        if froze:
            time.sleep(10)
            row["iz"] = g.sh("cat /data/anr/* | grep -A70 '\"main\" prio' | head -160")
            row["islemci"] = g.sh("logcat -d -b system | grep -A25 'ANR in' | head -60")
        rows.append(row)
        print(i + 1, goal, took, row["onde"], "DONDU" if froze else "", flush=True)
        json.dump(rows, open(f"{g.OUT}/sonuc.json", "w"), ensure_ascii=False, indent=1)
print("donma:", sum(r["dondu"] for r in rows), "/", len(rows))
