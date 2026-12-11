**T-Agent Android 0.1.1 (Faz 1): kurulum düzeltmesi** (TÜBİTAK 2204-A araştırma prototipi)

> Bu sürüm hâlâ bir **deneme sürümüdür**: telefonda gerçek işlem yapmaz. Ekranları, kurulum akışını
> ve güvenlik kurallarını senaryolu (sahte) bir ajanla gösterir.

### Neler değişti
- En düşük Android sürümü 11'den **8.0'a** indirildi (minSdk 26).
- APK artık v1 + v2 + v3 imza şemalarının üçüyle de imzalı.
- Her sürümden önce APK, GitHub Actions'ta **Android 8 ve Android 16 emülatörüne kurulup açılarak** test ediliyor.

### "Uygulama yüklenmedi" / "Uygulama, cihazınızı korumak için engellendi" uyarısı
APK bozuk değil: emülatörlerde sorunsuz kuruluyor. Uyarıyı **Google Play Protect** veriyor. Play Protect,
Play Store dışından gelen ve erişilebilirlik hizmeti isteyen uygulamaları, dolandırıcılık uygulamalarına
benzediği için engelliyor. T-Agent'ın çalışması için erişilebilirlik hizmeti gerekiyor; bu yüzden uyarı
bu tür bir araştırma prototipinde beklenen bir durum. Güvenli kurulum yolları:

**Yol 1: Play Protect taramasını geçici olarak kapatmak**
1. Play Store → sağ üstte profil resmi → **Play Protect** → sağ üstte ⚙ (ayarlar).
2. **"Uygulamaları Play Protect ile tara"** seçeneğini kapatın.
3. APK'yı açıp kurun.
4. Kurulumdan sonra aynı seçeneği **tekrar açın**.

**Yol 2: Bilgisayardan USB ile kurmak (adb)**
1. Telefonda Geliştirici seçenekleri → **USB hata ayıklama** açık olsun.
2. Bilgisayarda: `adb install T-Agent-0.1.1-faz1.apk`

**Xiaomi / Redmi (HyperOS) için ek adım:** APK'yı açtığınız uygulamaya (Chrome veya Dosyalar)
"Bilinmeyen uygulamaları yükle" izni verin. HyperOS ek bir güvenlik taraması gösterirse "Yine de yükle" seçilebilir.

**Erişilebilirlik hizmetini açarken (kısıtlı ayarlar):** Android 13 ve üstünde, Play dışından kurulan
uygulamalarda erişilebilirlik anahtarı gri görünür. Ayarlar → Uygulamalar → T-Agent → sağ üstte ⋮ →
**"Kısıtlanmış ayarlara izin ver"** seçin, sonra erişilebilirlik hizmetini açın.

**İndirilen dosyayı doğrulama:** `SHA256SUMS.txt` içindeki değer ile `sha256sum T-Agent-0.1.1-faz1.apk`
(Windows'ta `certutil -hashfile T-Agent-0.1.1-faz1.apk SHA256`) çıktısı aynı olmalı.

### Dosyalar
- `T-Agent-0.1.1-faz1.apk`: kurulabilir uygulama (herkese açık prototip anahtarıyla imzalı).
- `ekran-goruntuleri-0.1.1-faz1.zip`: testlerin otomatik aldığı ekran görüntüleri.
- `SHA256SUMS.txt`: dosya özetleri.
