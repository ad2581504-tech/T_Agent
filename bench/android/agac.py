#!/usr/bin/env python3
"""Geliştirme aracı, ölçüm değildir: ayar sayfalarının ve hızlı ayarlar panelinin erişilebilirlik ağacını yazar (model yok)."""
import os, re, subprocess, time
from android_gorevler_012 import sh, OUT
os.makedirs(OUT, exist_ok=True)


def dok(ad):
    sh("rm -f /sdcard/a.xml; uiautomator dump --windows /sdcard/a.xml || uiautomator dump /sdcard/a.xml")
    x = sh("cat /sdcard/a.xml")
    open(f"{OUT}/{ad}.xml", "w").write(x)
    open(f"{OUT}/{ad}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    print("==", ad, len(x), "checkable:", re.findall(r'<node[^>]*checkable="true"[^>]*>', x)[:6])


sh("settings put system screen_off_timeout 600000")
for ad, ac in {"wifi": "android.settings.panel.action.WIFI", "bluetooth": "android.settings.BLUETOOTH_SETTINGS", "konum": "android.settings.LOCATION_SOURCE_SETTINGS",
               "ucak": "android.settings.AIRPLANE_MODE_SETTINGS", "karanlik": "android.settings.DARK_THEME_SETTINGS", "pil": "android.settings.BATTERY_SAVER_SETTINGS",
               "nfc": "android.settings.NFC_SETTINGS", "dondurme": "android.settings.AUTO_ROTATE_SETTINGS"}.items():
    sh(f"input keyevent KEYCODE_HOME; am start -W -a {ac}"); time.sleep(4); dok(ad)
sh("input keyevent KEYCODE_HOME")
for i in (1, 2):
    sh("cmd statusbar expand-settings"); time.sleep(3); dok(f"hizli-{i}")
