#!/usr/bin/env python3
"""telefon_olcum.py'nin emülatörde provası (Türkçe arayüz, kök yetkisi bırakılmış adb). Ölçüm sayılmaz.
kullanım: prova.py T01,T03 [EVET_X,EVET_Y]"""
import os, subprocess, sys, time
KOK = os.getcwd(); sys.path.insert(0, f"{KOK}/bench/android")
import android_gorevler_012 as a

a.setup()
a.sh("setprop persist.sys.locale tr-TR; setprop ctl.restart zygote"); time.sleep(20)
for _ in range(60):
    if a.sh("getprop sys.boot_completed").strip() == "1" and "mCurrentFocus" in a.sh("dumpsys window | grep mCurrentFocus"): break
    time.sleep(3)
time.sleep(15); a.sh("svc power stayon true; input keyevent 82; pm grant tr.tubitak.tagent android.permission.READ_CONTACTS")
if sys.argv[1] == "agac":
    import agac; sys.exit()
a.app(); time.sleep(5)
kutu = next((n for n in a.nodes() if n["cls"].endswith("EditText")), None); print("kutu", kutu)
gonder = None
if kutu:
    a.sh(f"input tap {kutu['x']} {kutu['y']}"); time.sleep(2); a.sh("input text Ayarlarda%sdepolama%ssayfasina%sgir%sve%sne%skadar%syer%sdolu%ssoyle"); time.sleep(2)
    for n in a.nodes(): print("  ", n)
    gonder = next((n for n in a.nodes() if n["text"] == "Başlat"), None); print("gönder", gonder)
a.sh("cmd alarm set-timezone Europe/Istanbul"); a.restart(); subprocess.run(["adb", "unroot"]); time.sleep(5); subprocess.run(["adb", "wait-for-device"])
os.chdir(a.OUT)
if len(sys.argv) > 2: os.environ["EVET"] = sys.argv[2]
def cag(*x, sure=420):
    print("\n$", *x, flush=True)
    try: subprocess.run([sys.executable, "-u", f"{KOK}/bench/telefon/telefon_olcum.py", *map(str, x)], timeout=sure)
    except subprocess.TimeoutExpired: print("PROVA: süre aşımı")
cag("bilgi")
for no in sys.argv[1].split(","):
    if no in ("T11", "T12", "T13"):
        if not gonder: print("gönder düğmesi yok"); continue
        cag("yaz", no, 1, kutu["x"], kutu["y"]); cag("dene", no, 1, gonder["x"], gonder["y"])
    else: cag("dene", no, 1)
subprocess.run(["adb", "root"]); time.sleep(5); subprocess.run(["adb", "wait-for-device"])  # yalnız tuş ve parmak taklidi için
aygit = a.sh("getevent -lp"); bul = lambda ne: next((d.split("\n")[0].split()[-1] for d in aygit.split("add device ")[1:] if ne in d), None)
tus, ekran = bul("KEY_VOLUMEDOWN"), bul("ABS_MT_TRACKING_ID"); print("tuş aygıtı", tus, "ekran", ekran)
p = subprocess.Popen([sys.executable, "-u", f"{KOK}/bench/telefon/telefon_olcum.py", "is", "1", "elle"]); time.sleep(8)
basis = lambda: (a.sh(f"sendevent {tus} 1 114 1; sendevent {tus} 0 0 0; sendevent {tus} 1 114 0; sendevent {tus} 0 0 0"), time.sleep(1))
basis()
for i in range(3): a.sh(f"sendevent {ekran} 3 47 0; sendevent {ekran} 3 57 {i + 1}; sendevent {ekran} 0 0 0; sendevent {ekran} 3 57 4294967295; sendevent {ekran} 0 0 0"); time.sleep(1)
basis()
try: p.wait(20)
except subprocess.TimeoutExpired: p.kill(); print("PROVA: tuş kaydı okunamadı")
cag("ozet"); cag("geri")
