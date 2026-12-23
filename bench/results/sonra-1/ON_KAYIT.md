# TR-WinBench "sonra" koşusu: ön kayıt

Bu dosya koşu **başlamadan önce** yazıldı ve gönderildi (commit zamanı kanıttır).

- Kod: bu commit. `asil-kosu` (0.11.0, `f44de4e`) ile aynı ölçüm aracı, aynı `bench/tr-winbench.json`, aynı makine
  türü ve aynı model ayarı; görevler, denetimler ve başarı kuralı değişmedi. Fark yalnızca ajan kodu.
- Düzeltmeler `asil-kosu` kayıtlarındaki hatalara bakılarak yapıldı. Bu yüzden sonuç "aynı görevlerde önce/sonra"
  karşılaştırmasıdır, yeni görevlere genelleme kanıtı değildir. Görev cümlelerine özel kural yazılmadı.
- `tam-1..3`: 61 görev, 3 tekrar. Bütün koşular sayılır; hiçbiri seçilmez ya da atılmaz. Ortalamalar, yanlış başarı
  ve süreler `asil-kosu/tam-1..3` ile karşılaştırılır.
- Yayın ölçütü: üç tekrarın toplam başarısı ve ortanca süresi `asil-kosu`dan kötü değil, yanlış başarı daha az,
  bütün otomatik testler geçiyor. Biri tutmazsa sürüm yayınlanmaz.
- Bilinen etki: ajan artık adım atmadan soru sorarsa sonucu "tamamlandı" saymaz (`safe-03`).
