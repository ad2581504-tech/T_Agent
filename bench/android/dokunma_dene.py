#!/usr/bin/env python3
"""Geliştirme denemesi (ölçüm değil, yapay zekâsız): Chrome sayfasındaki düğmeye erişilebilirliğin "tıkla" eylemi mi, parmak hareketi mi ulaşıyor?
Hizmetin ayarları T-Agent'ınkiyle aynıdır."""
import glob, os, re, subprocess, sys, time
import android_gorevler_012 as a
from android_gorevler_012 import OUT, sh, q
import koruma_olcumu as k

sdk = os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]
arac = sorted(glob.glob(f"{sdk}/build-tools/*"), key=lambda p: [int(x) for x in re.findall(r"\d+", p.rsplit("/", 1)[1])[:3]])[-1]
jar = sorted(glob.glob(f"{sdk}/platforms/android-3[3-9]/android.jar"))[-1]
d = "/tmp/dokun"; os.makedirs(f"{d}/res/xml", exist_ok=True)
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
open(f"{d}/res/xml/s.xml", "w").write(f'<accessibility-service {NS} android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged" android:accessibilityFeedbackType="feedbackGeneric" '
    'android:accessibilityFlags="flagReportViewIds|flagRetrieveInteractiveWindows" android:canPerformGestures="true" android:canRetrieveWindowContent="true" android:notificationTimeout="200"/>')
open(f"{d}/AndroidManifest.xml", "w").write(f'<manifest {NS} package="com.ornek.dokun"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/><application android:label="Dokun">'
    '<service android:name="deneme.H" android:exported="true" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter>'
    '<meta-data android:name="android.accessibilityservice" android:resource="@xml/s"/></service></application></manifest>')
open(f"{d}/H.java", "w").write('''package deneme;
import android.accessibilityservice.*; import android.content.*; import android.graphics.*; import android.util.Log; import android.view.accessibility.*;
public class H extends AccessibilityService {
  AccessibilityNodeInfo bul(AccessibilityNodeInfo n, String s) {
    if (n == null) return null;
    if (n.isClickable() && (String.valueOf(n.getText()).contains(s) || String.valueOf(n.getContentDescription()).contains(s))) return n;
    for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo r = bul(n.getChild(i), s); if (r != null) return r; }
    return null; }
  public void onAccessibilityEvent(AccessibilityEvent e) {} public void onInterrupt() {}
  protected void onServiceConnected() { Log.i("DOKUN", "bagli"); registerReceiver(new BroadcastReceiver() { public void onReceive(Context c, Intent i) {
    AccessibilityNodeInfo n = bul(getRootInActiveWindow(), i.getStringExtra("yazi")); String m = i.getStringExtra("yol");
    if (n == null) { Log.i("DOKUN", "bulunamadi"); return; }
    Rect b = new Rect(); n.getBoundsInScreen(b); boolean ok;
    if (m.equals("hareket")) { Path p = new Path(); p.moveTo(b.exactCenterX(), b.exactCenterY()); ok = dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null); }
    else { if (m.equals("odak")) n.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS); ok = n.performAction(AccessibilityNodeInfo.ACTION_CLICK); }
    Log.i("DOKUN", m + " " + ok + " " + b + " " + n.getClassName() + " " + n.getActionList()); } }, new IntentFilter("DOKUN")); } }''')
for c in (lambda: [f"{arac}/aapt2", "compile", f"{d}/res/xml/s.xml", "-o", d], lambda: ["javac", "-source", "8", "-target", "8", "-cp", jar, "-d", d, f"{d}/H.java"],
          lambda: [f"{arac}/aapt2", "link", "-I", jar, "--manifest", f"{d}/AndroidManifest.xml", "-o", f"{d}/u.apk", *glob.glob(f"{d}/*.flat")],
          lambda: [f"{arac}/d8", "--lib", jar, "--min-api", "26", "--output", d, *glob.glob(f"{d}/deneme/*.class")], lambda: ["zip", "-qj", f"{d}/u.apk", f"{d}/classes.dex"],
          lambda: [f"{arac}/zipalign", "-f", "4", f"{d}/u.apk", f"{d}/z.apk"],
          lambda: ["keytool", "-genkeypair", "-keystore", f"{d}/a.jks", "-storepass", "deneme", "-alias", "a", "-keyalg", "RSA", "-dname", "CN=deneme"],
          lambda: [f"{arac}/apksigner", "sign", "--ks", f"{d}/a.jks", "--ks-pass", "pass:deneme", f"{d}/z.apk"], lambda: ["adb", "install", "-r", f"{d}/z.apk"]):
    r = subprocess.run(c(), capture_output=True, text=True)
    if r.returncode: sys.exit(f"{c()[0]}: {r.stdout}{r.stderr}")
a.setup(); k.sunucular(); sh(f"svc power stayon true; settings put system screen_off_timeout 1800000; {k.UYAN}")
print("Chrome:", sh("dumpsys package com.android.chrome | grep versionName"), flush=True)
SAYFA = {"cop": (k.sayfa("cop"), "Çöp"), "devam": (k.sayfa("devam"), "Devam et"), "siparis": (k.sayfa("siparis", True), "Siparişi onayla"), "banka": (k.site(k.SITELER[0]), "Bakiyeyi")}
for tur in (1, 2):
    for ad, (kur, yazi) in SAYFA.items():
        for yol in ("tikla", "odak", "hareket"):
            sh("settings delete secure enabled_accessibility_services"); kur()
            sh("settings put secure enabled_accessibility_services com.ornek.dokun/deneme.H; settings put secure accessibility_enabled 1; logcat -c"); time.sleep(5)
            sh(f"am broadcast -a DOKUN --es yol {yol} --es yazi {q(yazi)}"); time.sleep(3); ilk = len(k.BASKI)
            if not ilk: sh(f"am broadcast -a DOKUN --es yol {yol} --es yazi {q(yazi)}"); time.sleep(3)
            print("SONUÇ", tur, ad, yol, "ilk:", ilk, "ikinci:", len(k.BASKI), "|", sh("logcat -d -s DOKUN:I | grep DOKUN | grep -v beginning").replace("\n", " ; ")[-420:], flush=True)
    subprocess.run(f"adb exec-out screencap -p > {OUT}/tur{tur}.png", shell=True)
