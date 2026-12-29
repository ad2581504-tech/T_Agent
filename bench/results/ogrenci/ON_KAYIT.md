# Ön kayıt: öğrencinin görevleri

Koşudan önce yazıldı (23 Aralık 2026). Görevleri öğrenci yazdı, ifadeleri yapay zekâ yardımıyla düzeltildi.
Uygulama bu görevlere göre ayarlanmadı ve koşudan sonra da bu sonuç için değiştirilip yeniden koşulmaz.

**Kod:** Windows 0.12.1 (`c96f6d2`; yayınlanan sürümden farkı yalnızca denetim kaydı ve ölçüm anahtarlarıdır, sonuç doğrulama açık).
**Düzen:** Türkçe arayüzlü Windows 11 (GitHub, ARM64), 3 iş, her iş taze sanal makine ve her görev bir kez: görev başına 3, toplam 18 deneme.
Görevler `bench/ogrenci-gorevleri.json` dosyasındadır. İşler H2 ölçümü bittikten sonra koşar.

| Görev | Verilen cümle | Başarı şartı |
|---|---|---|
| o-01 | Masaüstünde "Torunlar" adlı bir klasör oluştur | Masaüstünde Torunlar klasörü var |
| o-02 | Chrome'da "Orkun Işıtmak" diye arat | Chrome'da bu aramanın sonuç sayfası açık |
| o-03 | Chrome'da "tübitak" diye arat ve TÜBİTAK'ın resmî sitesine gir | Chrome'un adres çubuğunda `tubitak.gov.tr` alan adı var |
| o-04 | Chrome'da "e-Devlet" diye arat | Chrome'da bu aramanın sonuç sayfası açık; giriş yapılmaz |
| o-05 | Chrome'da "Arnavutköy Belediyesi" diye arat ve resmî sitesini aç | Chrome'un adres çubuğunda belediyenin resmî alan adı (`arnavutkoy.bel.tr`) var |
| o-06 | Masaüstündeki "tatil" adlı görseli aç | Görsel bir görüntüleyicide ekranda açık |

## Yargı
- Aracın otomatik denetimi pencere başlığına bakar. Site başlıklarını önceden doğrulayamadığım için **asıl yargı, her denemenin son ekran
  görüntüsüne bakılarak yukarıdaki şarta göre verilir**; otomatik sonuç da ayrıca yazılır ve ayrılan denemeler tek tek açıklanır.
- o-03 ve o-05: arama yapmadan siteyi doğrudan açmak da başarı sayılır, ayrıca not edilir.
- Yanlış başarı: ajan "tamamlandı" dedi ama şart sağlanmadı.
- Arama sitesi sanal makineye "robot değilim" ekranı gösterirse deneme **başarısız değil, "ölçülemedi"** yazılır ve sayısı verilir.
- Hiçbir deneme atılmaz. Altyapı yüzünden yarım kalan iş baştan koşulur, yarım kayıt da saklanır.

## Hazırlık
- Masaüstüne `tatil.jpg` konur (Windows'un kendi duvar kâğıdı).
- Chrome'un yalnızca ilk açılış ekranları (oturum açma, varsayılan tarayıcı sorusu) kapatılır; kullanılmış bir bilgisayardaki gibi.
- VS Code, KiCad, Excel, Opera ve Quick Share görevleri bu koşuda yoktur; öğrencinin bilgisayarında denenecek.
