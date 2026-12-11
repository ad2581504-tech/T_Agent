**T-Agent Android — Faz 1: iskelet, arayüz ve derleme hattı** (TÜBİTAK 2204-A araştırma prototipi)

> Bu sürüm bir **deneme sürümüdür**: telefonda gerçek işlem yapmaz. Ekranları, kurulum akışını ve
> güvenlik kurallarını göstermek için senaryolu (sahte) bir ajanla çalışır. Gerçek ekran okuma ve
> dokunma Faz 2'de gelir.

### Kurulum
1. `T-Agent-0.1.0-faz1.apk` dosyasını telefona indirin ve açın (Android 11 veya üstü).
2. "Bilinmeyen kaynaklardan yükleme" izni istenirse verin.
3. Uygulamadaki kurulum adımlarını izleyin. Erişilebilirlik hizmetini açmak bu sürümde isteğe bağlıdır.

### Bu sürümde olanlar
- Jetpack Compose ile yazılmış ekranlar: kurulum sihirbazı (açıklama + onay), görev ekranı,
  canlı "şu an" kartı ve Durdur düğmesi, riskli adım onay penceresi, doğrulanmış sonuç kartı, ayarlar.
- Yaşlı kullanıcılar için büyük yazı (gövde metni 18–20 sp), en az 48 dp (birincil düğmelerde 64 dp)
  dokunma alanları, ekran okuyucu duyuruları, koyu tema, %200 yazı boyutu desteği, tablet için iki bölme.
- Windows sürümünden taşınan güvenlik çekirdeği (saf Kotlin, birim testli): PII maskeleme
  (TCKN, IBAN, kart, telefon, e-posta, API anahtarı), dayanıklı JSON ayrıştırma, uygulama izin listesi.
- "Tamamlandı" yalnızca doğrulama adımından sonra; onay zaman aşımı = ret; Durdur her adım arasında.
- API anahtarı Android Keystore ile şifreli saklanır.
- GitHub Actions: birim testleri, Robolectric ekran testleri ve erişilebilirlik kontrolleri, lint, imzalı APK.

### Dosyalar
- `T-Agent-0.1.0-faz1.apk`: kurulabilir uygulama (prototip anahtarıyla imzalı).
- `ekran-goruntuleri-0.1.0-faz1.zip`: testlerin otomatik aldığı ekran görüntüleri.

### Sonraki faz
Faz 0/2: gerçek telefonda erişilebilirlik hizmeti ile ekran okuma, dokunma ve yazma; ajan döngüsü ve doğrulama.
