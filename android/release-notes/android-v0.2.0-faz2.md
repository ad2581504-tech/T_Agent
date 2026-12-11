**T-Agent Android 0.2.0 (Faz 2): çalışan ajan** (TÜBİTAK 2204-A araştırma prototipi)

Bu sürüm artık deneme değil: hazır komutları anında, diğer görevleri NVIDIA yapay zekâsıyla
telefonunuzda gerçekten yapar.

### Yenilikler
- **Hazır komutlar (yapay zekâsız, internetsiz):** "Feneri aç/kapat", "Saat 7'ye alarm kur",
  "5 dakikalık zamanlayıcı kur", "Wi-Fi'yi aç", "Sesi aç / kıs", "Sessize al", "Yazıları büyüt",
  "Fotoğraf çek", "0555 123 45 67'yi ara" (numarayı tuşlar, aramayı siz başlatırsınız) ve
  **telefondaki her uygulamayı adıyla açma** ("Instagram'ı aç", yanlış yazılsa da: "watsapı aç").
- **Gerçek ajan:** erişilebilirlik hizmetiyle ekranı okur, dokunur, yazar, kaydırır. "Tamamlandı"
  demeden önce ayrı bir kontrolle sonucu ekranda doğrular.
- **Güvenlik:** her uygulamada ilk işlemden önce "X uygulamasında işlem yapayım mı?" diye sorar;
  gönder, ara, sil, öde gibi adımlarda ayrıca sorar; banka ve ödeme uygulamalarını yalnızca açar,
  içlerinde işlem yapmaz; kimlik no, telefon, IBAN, kart gibi bilgiler yapay zekâya gitmeden gizlenir.
- **Ekran üstü panel:** ajan başka uygulamadayken üstte ne yaptığını gösterir; büyük **Durdur**
  ve **Evet / Hayır** düğmeleri buradadır.
- **Yeni arayüz:** Gemini tarzı sade ana ekran, Google Sans Flex yazı tipi, tek dokunuşluk hazır
  komut düğmeleri, API anahtarının nasıl alınacağını anlatan kart ve ana ekran kısayolları
  (uygulama simgesine uzun basın).

### Dosyalar
- `T-Agent-0.2.0-faz2.apk`: kurulabilir uygulama.
- `ekran-goruntuleri-0.2.0-faz2.zip`: testlerin otomatik aldığı ekran görüntüleri.
- `SHA256SUMS.txt`: dosya özetleri.

Kurulum adımları önceki sürümle aynıdır (bkz. android-v0.1.1-faz1 notları).
