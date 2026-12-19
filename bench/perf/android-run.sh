#!/usr/bin/env bash
# Emülatörde: debug APK'yı kur, izinleri ver, erişilebilirlik hizmetini aç, görev setini koş.
set -u
mkdir -p out
P=tr.tubitak.tagent
adb install -r -g android/app/build/outputs/apk/debug/app-debug.apk
adb shell appops set $P SYSTEM_ALERT_WINDOW allow
adb shell pm grant $P android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell am start -W -n $P/.app.MainActivity
sleep 6
adb shell settings put secure enabled_accessibility_services $P/tr.tubitak.tagent.platform.accessibility.TAgentAccessibilityService
adb shell settings put secure accessibility_enabled 1
sleep 8
adb logcat -d -s TAgent:V | grep -q "hizmet bağlandı" && echo "erişilebilirlik hizmeti bağlandı" || echo "UYARI: hizmet bağlantısı görülmedi"
adb shell pm list packages | grep -i -E "deskclock|contacts|settings" | sort
adb logcat -c
label=$(python3 -c "import json;print(json.load(open('bench/perf/android-control.json'))['label'])")
repeat=$(python3 -c "import json;print(json.load(open('bench/perf/android-control.json')).get('repeat',3))")
python3 bench/perf/android_perf.py bench/perf/android-perf.json out "$repeat" "$label" 2>&1 | tee out/run.log
adb logcat -d -s TAgent:V AndroidRuntime:E | tail -80 >> out/run.log
