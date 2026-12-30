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


z.rehber()
sh("am start -a android.intent.action.INSERT -t vnd.android.cursor.dir/raw_contact --es name 'Ayse Demir' --es phone 02120000017")
time.sleep(6)
x = dok("form")
if p := orta(x, "More details"):
    sh("input tap %d %d" % p); time.sleep(4); dok("form-ayrinti")
sh("input keyevent KEYCODE_HOME")
z.dosyalar()
for i, sure in enumerate((800, 1500)):
    sh("am force-stop com.google.android.documentsui; am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/document/primary%3ADownload -t vnd.android.document/directory")
    time.sleep(5)
    x = dok(f"dosya-{i}")
    if p := orta(x, "eski.txt"):
        for ad, dy in (("yazi", 0), ("resim", -250)):
            sh("input swipe %d %d %d %d %d" % (p[0], p[1] + dy, p[0], p[1] + dy, sure)); time.sleep(2)
            dok(f"dosya-{i}-{ad}")
            sh("input keyevent KEYCODE_BACK"); time.sleep(1)
            sh("am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/document/primary%3ADownload -t vnd.android.document/directory"); time.sleep(3)
