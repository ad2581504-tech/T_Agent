**T-Agent Android 0.13.0 (Faz 3): yeni hazır komutlar, daha güvenli gönderme ve daha geniş maskeleme**

**Yenilikler**
- Dört yeni hazır komut: rehbere kişi ekleme, alarmı değiştirme ya da kapatma, uygulama iznini açma sayfası, tek dosyayı onayınızla silme. Uygulama iznini kapatırken son dokunuşu siz yaparsınız.
- Mesaj ya da paylaşım gönderen düğmeler her seferinde onay ister. Bir sayfaya yazı yazıldıktan sonra ne yaptığı anlaşılmayan düğme de sorulur.
- Yapay zekâya giden yazıda daha çok kişisel bilgi maskelenir: sabit telefon, adres, etiketli ad ve başında +90 olmayan cep numarası.

**Düzeltmeler**
- Uzun basma gerçekten uzun basar.
- Yapay zekâ bir anahtarın açık mı kapalı mı olduğunu bilir; boşa adım azalır.
- Okunamayan izin sayfasında ajan nedenini söyleyip durur.
- Maskelenen telefon, adres gibi bilgiler yanıtta size gerçek değeriyle gösterilir; yapay zekâ onları yine görmez.

**Ölçümler** (Android 16 emülatörü; telefon sonucu değildir)
- 12 görev × 3, 0.12.0 ile aynı gece: 25/36 → **33/36**; yanlış "tamamlandı" ikisinde de 0; ortanca süre 42,5 → 29,0 sn. Önceki 5 görev × 3: ikisinde de 15/15.
- Artış yeni hazır komutlardan geliyor: yalnız yapay zekâyla yapılan yedi görevde iki sürüm de 21/21. Düzeltmeler bu görevlere bakılarak yapıldı; sayı, yeni görevlerdeki başarıyı göstermez.
- Bu sürümün ilk adayı önceden yazılan şartta kaldı (24 denemede 2 yanlış "tamamlandı") ve yayımlanmadı; nedeni düzeltilip ölçüm yinelendi. [Kurallar ve ham kayıtlar](https://github.com/ad2581504-tech/T_Agent/tree/main/bench/results)

**Bilinen eksikler**
- SMS: Google Mesajlar (Android 16) yazı alanını gizlediği için T-Agent Gönder düğmesine basamaz; mesajı hazırlar, siz gönderirsiniz.
- Ekran görüntüsündeki kişisel yazılar Android'de karartılmaz; maskeleme yalnızca yazı içindir.
- Konum gibi izinleri T-Agent kapatamaz; sayfayı açar, son dokunuşu siz yaparsınız.
- Bazen iş bittiği hâlde "yapamadım" ya da "göremedim" diyebilir (33 başarılı denemenin 9'u).
- Emülatörde bir kez açılışta donma görüldü, 167 yeniden açılışta tekrarlamadı; nedeni bulunamadı.

Kurulum adımları 0.1.1 sürüm notlarındakiyle aynıdır.
