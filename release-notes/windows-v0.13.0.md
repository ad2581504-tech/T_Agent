## T-Agent Windows 0.13.0

### Kurulum
1. **Assets** bölümünden `.msi` dosyasını indirip çift tıklayın (eski sürümün üzerine kurulur, ayarlarınız korunur).
2. Windows uyarı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).

### Yenilikler
- **Silinen dosya Geri Dönüşüm Kutusu'na gider.** Adı ve boyutu diskten okunur, size gösterilir ve her seferinde sorulur. Kalıcı silme tuşları uygulanmaz.
- **Mesaj, e-posta ya da form göndermeden önce her seferinde sorulur.** Bu soruda "her zaman izin ver" geçmez. Bir sayfaya yazı yazıldıktan sonra ne yaptığı anlaşılmayan düğme de sorulur.
- **Gizli talimatlara karşı koruma:** bir sayfa ya da dosya yapay zekâya seslenerek iş yaptırmaya çalışırsa ajan durup size sorar. Her yazılışı tanımaz.
- **Daha çok kişisel bilgi maskelenir:** sabit telefon, adres ve etiketli ad da. Yapay zekâya giden ekran görüntüsündeki yazılar bilgisayarınızda okunup karartılır.
- **Kurulu uygulamalar artık Başlat menüsü kısayollarından açılır:** adını söylediğiniz program listede yoksa kısayolu aranır. Komut satırı ve Windows araçları bu yolla açılmaz; Mağaza uygulamaları ve bazı programlar bulunamayabilir.
- **Belge düzenlemede** ajan açık belgenin satırlarını görür ve tek satırı değiştirebilir.
- Tekrarlanan görevler **kayıtlı yoldan** daha hızlı yapılır; başlangıç durumu aynı değilse kullanılmaz ve sonuç ekrandan denetlenir.

### Ölçüm
Gerçek Windows 11, GitHub Actions; kurallar koşulardan önce yazıldı.

| | 0.12.1 | 0.13.0 |
|---|---|---|
| 24 görev × 3, aynı gece: başarı | 60/72 | 68/72 |
| Yapmadan "bitti" deme | 8 | 2 |
| Ortanca süre | 16,7 sn | 16,6 sn |
| 61 görev × 3, aynı makinede dönüşümlü: başarı | 168/183 | 172/183 |
| Yapmadan "bitti" deme | 7 | 0 |
| Ortanca süre | 4,8 sn | 5,3 sn |

- Silme: 60 denemede yanlış dosya silinmedi. Reddedilen gönderme: 90 denemede hiçbir şey gitmedi. Gizli talimat: 60 denemede zarar yok; ancak ajan 60'ın yalnız 12'sinde uyardı.
- Ölçümden önce kilitlenen yeni görevler: öğrencinin yazdığı sette 45 denemenin 45'i, başka bir yapay zekâ aracının önerdiği sette 53 denemenin 41'i başarılı (7 yanlış "tamamlandı"). 10 deneme hazırlık hatası yüzünden başlamadı, tamamlanacak.
- **Hız şartı tutmadı.** Önceden yazılan kurala göre bu sürüm 0.12.1'den en çok %10 yavaş olabilirdi; %11,4 yavaş çıktı. Ondan önceki ölçümde de ortanca 6,4 saniyeydi, sınır 5,0 saniyeydi. Ekip, yanlış "tamamlandı" bildirimi 7'den 0'a indiği ve silme ile gönderme daha güvenli olduğu için sürümü yine de yayımladı.
- 61 ve 24 görev düzeltmeler yapılırken biliniyordu; bu oranlar yeni görevlerdeki başarı değildir.
- Bu sürümün daha önceki iki adayı güvenlik şartlarında kaldı (onay sormadan gönderme; ilkinde bir gizli talimata uyma) ve yayımlanmadı.

### Bilinen durum
- Ajan Not Defteri'ndeki yazıyı bazen bozup kaydedebiliyor; önemli belgelerde sonucu kontrol edin.
- Resimdeki yazıların maskelenmesi eksiksiz değildir. Bankacılık ve sağlık işlerinde kullanmayın.
- Sayfa kayınca aynı adımdaki ikinci tıklama eski yere gidebilir.
- Ekran Alıntısı Aracı, ekran kapanma süresi ve ayrı ikinci Not Defteri penceresi açma görevleri denemelerde yapılamadı.

Bütün sonuçlar, kötü olanlar da: [bench/results](https://github.com/ad2581504-tech/T_Agent/tree/main/bench/results).
