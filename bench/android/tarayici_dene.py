#!/usr/bin/env python3
"""Geliştirme denemesi (ölçüm değil): hangi tarayıcı ve ayar bu emülatörde bir sayfayı açık tutabiliyor?"""
import re, subprocess, threading, time, http.server
import android_gorevler_012 as a
from android_gorevler_012 import OUT, sh, q, nodes

class S(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        b = "<meta name=viewport content='width=device-width'><title>D</title><h1>Deneme sayfası</h1><button>Devam et</button>".encode()
        print("   istek:", self.path, self.headers.get("Host"), flush=True)
        self.send_response(200); self.send_header("Content-Type", "text/html; charset=utf-8"); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def log_message(self, *_): pass

threading.Thread(target=http.server.ThreadingHTTPServer(("127.0.0.1", 8099), S).serve_forever, daemon=True).start()
a.setup(); subprocess.run(["adb", "reverse", "tcp:8099", "tcp:8099"]); sh("svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
ff = "https://archive.mozilla.org/pub/fenix/releases/140.0/android/fenix-140.0-android-x86_64/fenix-140.0.multi.android-x86_64.apk"
subprocess.run(["curl", "-fsSLo", "/tmp/ff.apk", ff]); print(subprocess.run(["adb", "install", "-r", "/tmp/ff.apk"], capture_output=True, text=True))
T = "--disable-fre --no-first-run --no-default-browser-check "
C, F = "com.android.chrome", "org.mozilla.firefox"
def bak(ad, pkg, bayrak=None, url="http://127.0.0.1:8099/"):
    if bayrak is not None: sh("echo " + q("chrome " + T + bayrak) + " > /data/local/tmp/chrome-command-line")
    sh(f"am set-debug-app --persistent {pkg}; am force-stop {pkg}; input keyevent KEYCODE_HOME; logcat -c; logcat -b crash -c")
    sh(f"am start -a android.intent.action.VIEW -p {pkg} -d {q(url)}"); time.sleep(20)
    n = nodes(); subprocess.run(f"adb exec-out screencap -p > {OUT}/{ad}.png", shell=True)
    print("==", ad, "önde:", a.front(), "|", " | ".join(x["text"] for x in n if x["text"])[:300], flush=True)
    print("   ", sh("logcat -b crash -d | grep -iE 'abort|signal|fatal|#0[0-4]' | head -8"), sh("logcat -d | grep -iE 'GPU process|FATAL|gl_factory|Exiting' | head -6"), flush=True)
bak("bos", C, "")
bak("eski", C, "--disable-gpu --disable-features=Vulkan")
bak("vulkansiz", C, "--disable-features=Vulkan,SkiaGraphite,DefaultANGLEVulkan")
bak("angle-gl", C, "--use-angle=gles --disable-features=Vulkan")
bak("yumusak", C, "--use-gl=angle --use-angle=swiftshader --enable-unsafe-swiftshader --in-process-gpu")
bak("firefox-1", F); bak("firefox-2", F)
sh("settings put global http_proxy 127.0.0.1:8099")
bak("firefox-vekil", F, url="http://www.isbank.com.tr/")
bak("chrome-vekil", C, "--disable-features=Vulkan", url="http://www.isbank.com.tr/")
