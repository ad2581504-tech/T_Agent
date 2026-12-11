#!/usr/bin/env bash
# Emülatörde T-Agent Yardımcı hizmetinin gerçek hayattaki kesintilerden sonra ne yaptığını gözler:
# hazır komut + ekran paneli, sürecin öldürülmesi (HyperOS benzeri), çökme ve güncelleme.
# Sonuçlar tanılama içindir; yalnızca uygulamanın çökmesi işi başarısız sayar.
set -u
PKG=tr.tubitak.tagent
API="${1:-?}"
APK=$(ls dist/*.apk | head -1)

state() {
  echo "-- pid: $(adb shell pidof $PKG | tr -d '\r') | bağlanma sayısı: $(count)"
  adb shell dumpsys accessibility | grep -E "Bound services|Crashed services|Binding services" | sed 's/^ */   /' | cut -c1-140
}
count() { adb logcat -d -s TAgent:V | grep -c "hizmet bağlandı" || true; }

echo "== Senaryo 1: hazır komut başka uygulamayı açar, ekran paneli görünür =="
adb shell "am start -n $PKG/$PKG.app.MainActivity -a $PKG.COMMAND --es command 'Alarmları göster'"
sleep 8
if ! adb shell pidof $PKG >/dev/null; then
  echo "::error::API $API: hazır komut/panel sırasında uygulama çöktü"
  adb logcat -d -s AndroidRuntime:E | tail -80
  exit 1
fi
state

echo "== Senaryo 2: telefon uygulama sürecini öldürür (HyperOS benzeri) =="
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
BEFORE=$(count)
OLD=$(adb shell pidof $PKG | tr -d '\r')
adb shell kill -9 "$OLD" 2>/dev/null || adb shell su 0 kill -9 "$OLD"
sleep 25
state
if [ "$(count)" -gt "$BEFORE" ]; then echo "SONUÇ: süreç öldürülünce sistem hizmeti kendisi yeniden bağladı."
else echo "::warning::API $API: süreç öldürülünce hizmet yeniden bağlanmadı"; fi

echo "== Senaryo 3: uygulama açılınca (süreç yeniden başlarken) hizmet =="
adb shell am start -W -n $PKG/$PKG.app.MainActivity >/dev/null
sleep 8
state

echo "== Senaryo 4: aynı APK üstüne güncelleme =="
BEFORE=$(count)
adb install -r "$APK" >/dev/null
sleep 25
state
if [ "$(count)" -gt "$BEFORE" ]; then echo "SONUÇ: güncellemeden sonra hizmet yeniden bağlandı."
else echo "::warning::API $API: güncellemeden sonra hizmet yeniden bağlanmadı"; fi

echo "== Hizmet günlüğü (uygulamanın kendi kaydı) =="
adb shell run-as $PKG cat files/hizmet-gunlugu.txt 2>/dev/null || adb shell cat /data/data/$PKG/files/hizmet-gunlugu.txt 2>/dev/null || true
echo "== TAgent logları =="
adb logcat -d -s TAgent:V | tail -30
adb logcat -d -s AndroidRuntime:E | grep -i -A20 tagent | head -40
exit 0
