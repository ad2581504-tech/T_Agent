#!/usr/bin/env python3
"""Geliştirme aracı, ölçüm değildir: rehber formunun ve dosya seçme ekranının erişilebilirlik ağacını yazar (model yok)."""
import re, subprocess, time
import zeka_gorevleri as z
from android_gorevler_012 import sh, OUT
import os
os.makedirs(OUT, exist_ok=True)


def dok(ad):
    sh("uiautomator dump /sdcard/a.xml")
    x = sh("cat /sdcard/a.xml")
    open(f"{OUT}/{ad}.xml", "w").write(x)
    open(f"{OUT}/{ad}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    return x


def orta(x, metin):
    m = re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(metin), x)
    return m and ((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2)


z.dosyalar()
ac = "am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/document/primary%3ADownload -t vnd.android.document/directory"
for ad in ("yazi", "kart-ortasi", "kart-ortasi-2", "yazi-2"):
    sh("am force-stop com.google.android.documentsui; " + ac); time.sleep(6)
    x = dok("ac-" + ad)
    m = re.search(r'item_root"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
    p = orta(x, "eski.txt") if ad.startswith("yazi") else ((int(m[1]) + int(m[3])) // 2, (int(m[2]) + int(m[4])) // 2)
    sh("input swipe %d %d %d %d 800" % (p * 2)); time.sleep(2)
    print(ad, p, "SEÇİLDİ" if "1 selected" in dok(ad) else "seçilmedi")
