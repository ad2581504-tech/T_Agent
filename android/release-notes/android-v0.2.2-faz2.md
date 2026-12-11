**T-Agent Android 0.2.2 (Faz 2): hizmet sorunu için tanılama ve dayanıklılık, sesle komut, yeni hazır komutlar**

### Erişilebilirlik hizmeti ("açık ama çalışmıyor") için
- **Görevdeki bir hata artık uygulamayı çökertmiyor.** Daha önce ekran okunurken veya bir eylemde beklenmeyen
  bir hata olursa uygulama süreci kapanıyor, Android de bunu "hizmet düzgün çalışmıyor" diye işaretliyordu.
  Artık görev "başarısız" olarak biter, hizmet çalışmaya devam eder. Ekran üstü panel de açılamazsa uygulama çökmez.
- **Görev başında hizmet 5 saniye bekleniyor:** uygulama yeni açıldıysa sistemin hizmeti bağlaması birkaç saniye
  sürebilir; artık hemen "hizmet gerekli" denmiyor.
- **Tanılama bilgisi:** hizmetin ne zaman oluşturulduğu/bağlandığı/kapandığı, sistemin hizmeti bağlı görüp
  görmediği ve uygulamanın son kapanma nedenleri (çökme, telefonun durdurması, donma) kaydediliyor.
  Ana ekrandaki kartta **"Tanılama bilgisini kopyala"** düğmesi var; kişisel bilgi içermez.

### Yaşlı kullanıcılar için kolaylıklar
- **Sesle söyleyin:** yazı kutusu boşken sağdaki düğme mikrofon olur; dokunup konuşun, komut hemen çalışır.
- **Sonucu sesli oku:** sonuç kartında "Sesli oku" düğmesi; Ayarlar'da "Sonuçları sesli oku" açılırsa her
  sonuç otomatik okunur (telefonun Türkçe sesi, internet gerekmez).
- Ana ekranda 8 hazır komut düğmesi ("Şarjım kaç?" ve "Hava nasıl?" eklendi).

### Yeni hazır komutlar (yapay zekâya sorulmaz)
- **Not yazma:** "Not Defteri'ne 'süt al' yaz", "not al: ilaç saat 9", "ekmek al diye not al",
  "Not Defteri'ni aç ve merhaba yaz". Not uygulaması yazıyla açılır (Google Keep, Xiaomi Notlar, Samsung Notes…);
  yazı panoya da kopyalanır.
- **İnternette arama:** "Google'da kahve tarifi ara", "'Ankara nöbetçi eczane' internette ara".
- **Hava durumu:** "Hava nasıl?", "Yarın hava nasıl olacak?".
- **Ayar panelleri:** parlaklığı artır/azalt, karanlık modu aç, rahatsız etmeyini aç, erişim noktasını (hotspot) aç.
- **Telefon düğmeleri** (yardımcı hizmet gerekir): "Bildirimleri göster", "Hızlı ayarları aç", "Telefonu kilitle".
- Kişilere mesaj ("Ahmet'e 'geliyorum' yaz") gibi işler bilerek yapay zekâya gider ve göndermeden önce onay sorulur.

Kurulum adımları 0.1.1 sürüm notlarındakiyle aynıdır.
