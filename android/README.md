# T-Agent Android

T-Agent bilgisayar kullanıcısı ajanının Android sürümü (Kotlin + Jetpack Compose + Gradle).
TÜBİTAK 2204-A araştırma prototipidir; Google Play dışında APK olarak dağıtılır.
Plan ve gerekçeler: proje planı belgesi (Android geçiş planı).

## Modüller

| Modül | Tür | Görev |
| --- | --- | --- |
| `:app` | Android uygulaması | Compose arayüzü, ViewModel'ler (tek yönlü veri akışı), gezinme |
| `:core:model` | Saf Kotlin | `Action`, `AgentEvent`, `AgentState`, `TaskResult` (kotlinx.serialization) |
| `:core:safety` | Saf Kotlin | PII maskeleme, dayanıklı JSON çıkarma, uygulama izin listesi |
| `:core:agent` | Saf Kotlin | `AgentSession`, `KillSwitch`, Faz 1 senaryolu ajan |
| `:platform:accessibility` | Android kütüphanesi | Erişilebilirlik hizmeti (Faz 2'de ekran okuma ve eylemler) |
| `:data:store` | Android kütüphanesi | DataStore ayarları, Keystore ile şifreli API anahtarı |

## Derleme

JDK 17+ ve Android SDK (derleme API 37, hedef API 36) gerekir.

```bash
cd android
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/
./gradlew :core:model:test :core:safety:test :core:agent:test   # çekirdek testleri
./gradlew :app:testDebugUnitTest      # ViewModel + Robolectric arayüz/erişilebilirlik testleri
./gradlew :app:recordRoborazziDebug   # ekran görüntüleri: app/build/outputs/roborazzi/
```

Android SDK olmayan bir ortamda yalnızca saf Kotlin modüllerini derlemek için `-PjvmOnly`
kullanılabilir (kök `build.gradle.kts` dosyasındaki Android eklentileri yine de indirilir).

## Sürümler

Her faz `gradle.properties` içindeki `tagentVersion` artırılarak yayımlanır: main dalına gelen ilk başarılı derlemede GitHub Actions `android-v<sürüm>` adıyla APK'yı ve ekran görüntülerini
[Releases](../../releases) sayfasına ekler. APK'lar `keystore/` altındaki herkese açık prototip
anahtarıyla imzalanır (bkz. `keystore/README.md`).
