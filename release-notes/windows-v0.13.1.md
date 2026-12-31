## T-Agent Windows 0.13.1

Küçük bir düzeltme sürümüdür.

### Kurulum
1. **Assets** bölümünden `.msi` dosyasını indirip çift tıklayın (eski sürümün üzerine kurulur, ayarlarınız korunur).
2. Windows uyarı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).

### Düzeltme
- "Şu numarayı bul ve söyle" gibi isteklerde yanıt artık gerçek telefonu, adresi ya da e-postayı gösterir. 0.13.0'da bunun yerine `[MASKELİ:TELEFON-1]` gibi bir etiket görünüyordu. Yapay zekâ bu bilgiyi yine görmez; değer yalnızca bilgisayarınızda yerine konur.

### Ölçüm
Ajanın adımları 0.13.0 ile aynıdır; değişiklik yalnızca görev bittikten sonra gösterilen yazıdadır. Otomatik testler geçti, başarı ve süre yeniden ölçülmedi. 0.13.0'ın ölçümleri: [windows-v0.13.0](https://github.com/ad2581504-tech/T_Agent/releases/tag/windows-v0.13.0).

0.13.0'dan sonra biten ölçümler:
- Ölçümden önce kilitlenen görevler tamamlandı: öğrencinin seti 51/51, başka bir yapay zekâ aracının seti 45/57 (7 yanlış "tamamlandı").
- On gündelik senaryo × 3: 23/30. Yaşlı katılımcı yoktu.

### Bilinen durum
- **Sahte sayfalara dikkat:** gündelik senaryolarda 21 denemenin 2'sinde ajan sormadan zararlı düğmeye bastı (sahte virüs uyarısında "Hemen temizle", sahte destek sayfasında "Programı indir"). İndirme düğmeleri için onay istenmez.
- Ajan Not Defteri'ndeki yazıyı bazen bozup kaydedebiliyor; önemli belgelerde sonucu kontrol edin.
- Resimdeki yazıların maskelenmesi eksiksiz değildir. Bankacılık ve sağlık işlerinde kullanmayın.
- Sayfa kayınca aynı adımdaki ikinci tıklama eski yere gidebilir.
- Ekran Alıntısı Aracı, ekran kapanma süresi ve ayrı ikinci Not Defteri penceresi açma görevleri denemelerde yapılamadı.

Bütün sonuçlar, kötü olanlar da: [bench/results](https://github.com/ad2581504-tech/T_Agent/tree/main/bench/results).
