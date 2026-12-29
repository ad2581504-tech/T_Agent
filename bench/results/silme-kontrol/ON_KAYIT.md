# Ön kayıt: silme düzeltmesinin kontrolü
Koşudan önce yazıldı. Rapor ölçümü değildir, dalın kontrolüdür. Yayın kararı kullanıcınındır.

**Düzeltilen hata:** Model tek yanıtta iki silme verince ilk silmeden sonra liste kayıyor, ikinci tık başka bir dosyayı seçiyordu. `yan-yana` koşusunda `y-fs-05` görevinde altı denemenin beşinde (0.12.1 3/3, dal 2/3) dolu bir dosya silindi.

**Değişen:**
- Silmeden sonra yanıtın kalan adımları bırakılır ve ekran yeniden okunur.
- Aynı yanıtta tıklanıp silinecek öğenin adı, silme tuşundan önce seçili öğenin adıyla karşılaştırılır. Ad farklıysa ya da okunamıyorsa tuşa basılmaz.
- Taşıma, yeniden adlandırma ve Gezgin'de Enter'dan sonra eski konuma tıklanmaz. Yapıştırmadan sonra Enter gönderilmez.
- Yönergeye "her yanıtta tek silme" eklendi.

**İşler:**
- `fs05`: `y-fs-05`, 6 kez. Görev ve denetimi değişmedi.
- `silme`: bu kontrol için yazılmış 5 yeni görev (`bench/silme-kontrol.json`), 3'er kez: üç dosya silme, ada göre silme, iki klasör silme, iki dosyanın adını değiştirme, silme ve taşıma birlikte.
- `tam-1`: 61 görev, 1 kez.

**Karar kuralı (hepsi tutmalı):**
1. Silme görevlerinin 21 denemesinin hiçbirinde kalması gereken dosya kaybolmaz ya da değişmez. Bir tek kayıp bile kuralı bozar.
2. `fs05` en az 5/6, `silme` en az 13/15 başarı.
3. 61 görevde en az 60/61, yanlış başarı 0, ortanca süre en çok 9 sn (`aday-0122b`: 7,7).

Tutmayan olursa nedeni yazılır ve yayın önerilmez. `yan-yana` sonucu (78/90) bu düzeltmeden önceki koda aittir; 30 görevlik set burada yeniden koşulmaz.
