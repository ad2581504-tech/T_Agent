#!/usr/bin/env python3
"""Geliştirme aracı, ölçüm değildir: zeka_gorevleri.py'yi koşarken iki saniyede bir küçük ekran görüntüsü saklar.
Kullanım: iz.py TEKRAR ad1,ad2"""
import io, os, subprocess, threading, time

subprocess.run("pip install -q --break-system-packages pillow", shell=True, check=True)
from PIL import Image
import zeka_gorevleri as z


def cek():
    os.makedirs(f"{z.a.OUT}/iz", exist_ok=True)
    while True:
        try:
            ham = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=20).stdout
            r = Image.open(io.BytesIO(ham)).convert("RGB")
            r.resize((360, 360 * r.height // r.width)).save(f"{z.a.OUT}/iz/{time.strftime('%H%M%S')}.jpg", quality=60)
        except Exception as e:
            print("iz:", e)
        # Ölçüm betiği günlüğün yalnız sonunu saklar; başı da gerekiyor.
        g = z.sh(f"cat /data/data/{z.a.PKG}/files/gorev-gunlugu.txt")
        if g[:2].isdigit():
            open(f"{z.a.OUT}/gunluk-{g[:8].replace(':', '')}.txt", "w").write(g)
        time.sleep(2)


threading.Thread(target=cek, daemon=True).start()
z.main()
