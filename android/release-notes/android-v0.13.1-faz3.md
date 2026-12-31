**T-Agent Android 0.13.1 (Faz 3): telefon ayarları artık sözle değişiyor**

> **Düzeltme (31 Aralık 2026):** "Uçak modu" bu sürümde yapılamıyor; sayfa açılır, son dokunuşu siz yaparsınız. Telefonun dili Türkçeyken Wi-Fi, konum ve karanlık mod da böyledir; bu 0.13.2-faz3'te düzeltildi.

**Yenilikler**
- Wi-Fi, konum, uçak modu, karanlık mod, pil tasarrufu, NFC ve otomatik döndürme: ayar sayfası açıldıktan sonra anahtara da dokunulur ve son durumu ekrandan okunur. Anahtar bulunamazsa sayfa açık kalır, son dokunuşu siz yaparsınız (Android 16'da Bluetooth böyledir).
- Ekran parlaklığı: "artır", "azalt" ya da "yüzde 20 yap".
- "Ses modunu titreşime al", "saati söyle", "bugünün tarihini söyle" ve "'Spor' etiketli alarm kur" hazır komutla yapılır.

**Düzeltmeler**
- "Saat uygulamasında kronometreyi başlat" gibi cümlelerde sözün başı uygulama adı sanılmaz.
- Şarj yüzdesi durum çubuğuyla aynı yerden okunur; boş okunan sayfada beklemek yerine geri dönülür.

**Ölçümler** (Android 16 emülatörü; telefon sonucu değildir)
- **Hız şartı tutmadı.** 12 görev × 3, 0.13.0 ile aynı koşuda: başarı 33/36 ve 33/36, yanlış "tamamlandı" 0 ve 0, ortanca süre 21,5 → 24,0 sn. Önceden yazılan sınır %10'du, %11,6 çıktı. Ekip sürümü yine de yayımladı.
- Ölçümden önce kilitlenen 60 deneme: 0.13.0'da 24/60, bu sürümde **58/60** (2 yanlış "tamamlandı"). Düzeltmeler bu görevlere bakılarak yapıldı; sayı, yeni görevlerdeki başarıyı göstermez. Artışın 6 denemesi deneme düzeninden gelir.
- [Kurallar ve ham kayıtlar](https://github.com/ad2581504-tech/T_Agent/tree/main/bench/results/aday-0131-android)

**Bilinen eksikler**
- Ayar sayfaları telefondan telefona değişir; Xiaomi, Samsung gibi telefonlarda denenmedi.
- Bir denemede etiketli alarm kuruldu denildi ama sonra alarm listesinde görünmedi. Önemli alarmları Saat uygulamasından kontrol edin.
- SMS: Google Mesajlar (Android 16) yazı alanını gizlediği için T-Agent Gönder düğmesine basamaz; mesajı hazırlar, siz gönderirsiniz.
- Ekran görüntüsündeki kişisel yazılar Android'de karartılmaz; maskeleme yalnızca yazı içindir.
- Konum gibi izinleri T-Agent kapatamaz; sayfayı açar, son dokunuşu siz yaparsınız.
- Bazen iş bittiği hâlde "yapamadım" ya da "göremedim" diyebilir.

Kurulum adımları 0.1.1 sürüm notlarındakiyle aynıdır.
