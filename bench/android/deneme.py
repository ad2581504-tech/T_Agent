"""Ölçüm aracının kendisini sınar: Türkçe yazı nasıl yazılabiliyor, fenerin durumu nerede okunuyor? Yapay zekâ yok."""
import base64, time
import android_gorevler_012 as a
from android_gorevler_012 import sh, nodes, tap, TR_KLAVYE

KUTU = lambda n: n["cls"].endswith("EditText")
METIN = "Şarj yüzdesini söyle ığüşöçİ 'x'"
yaz = lambda: next((n["text"] for n in nodes() if KUTU(n)), "?")
a.setup(); a.restart(); time.sleep(3)
print("sürüm", sh("dumpsys package com.android.adbkeyboard | grep -E 'version|targetSdk'"))
print(sh(f"ime enable {TR_KLAVYE}; ime set {TR_KLAVYE}; ime list -s"))
time.sleep(3); tap(KUTU); time.sleep(3)
print("giriş:", sh("dumpsys input_method | grep -E 'mInputStarted|mInputViewStarted|mCurrentInputConnection|InputConnection|mInputShown|mShowRequested|fieldId|packageName' | head -30"))
print("süreç:", sh("pidof com.android.adbkeyboard; dumpsys activity broadcasts | grep -i -A3 adbkeyboard | head -20"))
sh("logcat -c")
b64 = base64.b64encode(METIN.encode()).decode()
for ad, komut in {
    "b64": f"am broadcast -a ADB_INPUT_B64 --es msg {b64}",
    "b64 paket": f"am broadcast --receiver-foreground -p com.android.adbkeyboard -a ADB_INPUT_B64 --es msg {b64}",
    "metin": f"am broadcast -p com.android.adbkeyboard -a ADB_INPUT_TEXT --es msg {a.q(METIN)}",
    "harf": "am broadcast -p com.android.adbkeyboard -a ADB_INPUT_CHARS --eia chars " + ",".join(str(ord(c)) for c in METIN),
}.items():
    print("==", ad, sh(komut).strip()); time.sleep(4); print("   kutu:", yaz())
print(sh("logcat -d | grep -i -E 'adbkey|AndroidRuntime|InputMethod|BroadcastQueue' | tail -40"))
print("pano:", sh("cmd clipboard help; cmd clipboard set-primary-clip 'şçğ' 2>&1; cmd clipboard get-primary-clip 2>&1")[:600])
sh("cmd statusbar expand-settings"); time.sleep(4)
n = nodes(); print("qs:", " | ".join(f"{x['text']}@{x['x']},{x['y']}" for x in n if x["text"])[:900])
h = next((x for x in n if "lashlight" in x["text"]), None)
print("fener önce:", sh("dumpsys media.camera | grep -i torch; dumpsys statusbar | grep -i -E 'flash|torch'; dumpsys activity service com.android.systemui | grep -i -E 'flash|torch'")[:1500])
if h:
    sh(f"input tap {h['x']} {h['y']}"); time.sleep(3)
    print("fener sonra:", sh("dumpsys media.camera | grep -i torch; dumpsys statusbar | grep -i -E 'flash|torch'; dumpsys activity service com.android.systemui | grep -i -E 'flash|torch'")[:1500])
    print("qs:", " | ".join(x["text"] for x in nodes() if "lashlight" in x["text"] or x["text"] in ("On", "Off")))
    print(sh("logcat -d | grep -i -E 'torch|flashlight' | tail -15"))
