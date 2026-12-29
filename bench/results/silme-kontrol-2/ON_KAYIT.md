# Ön kayıt: silme düzeltmesinin ikinci kontrolü
Koşudan önce yazıldı. İlk kontrol (`silme-kontrol`) kuralı tutturamadı ve sonucu olduğu gibi kalır; bu koşu onun yerine geçmez, yanında yazılır.

**İlk koşudan sonra değişen:**
- Kod: Gezgin'de bir dosyayı yalnızca seçen tık, adı "sil" ile başlasa da yanıtın kalanını düşürmez. Onay isteme kuralı değişmedi.
- Ölçüm: her deneme ayrı adlı bir klasörde çalışır (`bench/silme-kontrol-2.json`). Önceki denemeden açık kalan Gezgin penceresi eski içeriği gösteriyordu. Görev cümleleri klasör adındaki sıra numarası dışında, denetimler ise tümüyle aynı.

**Değişmeyen:** Yedek modelin dolu dosyaya "boş" demesi için bir düzeltme yapılmadı; yeniden görülebilir.

**İşler:** `silme`: `y-fs-05` 6 kez, beş silme görevi 3'er kez (21 deneme). `tam-1`: 61 görev, 1 kez.

**Karar kuralı (ilk koşuyla aynı, hepsi tutmalı):**
1. 21 denemenin hiçbirinde kalması gereken dosya kaybolmaz ya da değişmez.
2. `y-fs-05` en az 5/6, beş silme görevi en az 13/15.
3. 61 görevde en az 60/61, yanlış başarı 0, ortanca süre en çok 9 sn.

Kural yine tutmazsa üçüncü koşu yapılmaz; iki sonuç birlikte yazılır ve yayın önerilmez.
