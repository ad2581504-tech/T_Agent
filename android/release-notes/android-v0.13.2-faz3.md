**T-Agent Android 0.13.2 (Faz 3): Türkçe telefonda Wi-Fi, konum ve karanlık mod**

**Düzeltmeler**
- Telefonun dili Türkçeyken "Wi-Fi'yi kapat", "Wi-Fi'yi aç", "konumu kapat" ve "karanlık modu aç" artık anahtara da dokunur. Türkçe Android bu sayfada "Wi-Fi" yerine "Kablosuz" yazdığı için 0.13.1 anahtarı bulamıyor, son dokunuşu size bırakıyordu.

Başka bir şey değişmedi; yapay zekâ görevlerinin ölçümleri 0.13.1'inkidir.

**Ölçüm** (Android 16 emülatörü; telefon sonucu değildir)
- Türkçe arayüzde sekiz ayar komutu × 3: 0.13.1 **0/24**, bu sürüm **12/24**; yanlış "tamamlandı" 0 ve 0. Yukarıdaki dört komutun hepsi oldu (12/12).
- [Kurallar ve ham kayıtlar](https://github.com/ad2581504-tech/T_Agent/tree/main/bench/results/aday-0132-android)

**Bilinen eksikler**
- Uçak modu, Bluetooth, pil tasarrufu ve otomatik döndürme: bu ölçümde hiç olmadı. Sayfa açılır, son dokunuşu siz yaparsınız. 0.13.1 notundaki "uçak modu" sözü yanlıştı.
- Ayar sayfaları telefondan telefona değişir; Xiaomi, Samsung gibi telefonlarda henüz denenmedi.
- Bir denemede etiketli alarm kuruldu denildi ama sonra alarm listesinde görünmedi. Önemli alarmları Saat uygulamasından kontrol edin.
- SMS: Google Mesajlar (Android 16) yazı alanını gizlediği için T-Agent Gönder düğmesine basamaz; mesajı hazırlar, siz gönderirsiniz.
- Ekran görüntüsündeki kişisel yazılar Android'de karartılmaz; maskeleme yalnızca yazı içindir.
- Bazen iş bittiği hâlde "yapamadım" ya da "göremedim" diyebilir.

Kurulum adımları 0.1.1 sürüm notlarındakiyle aynıdır.
