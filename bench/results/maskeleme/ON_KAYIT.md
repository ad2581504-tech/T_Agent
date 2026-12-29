# Ön kayıt: metin maskeleme kurallarının başarısı
Çalıştırılmadan önce yazıldı (2026-12-26). Sonuç ne çıkarsa çıksın rapora yazılacak; kurallar bu ölçümden sonra değiştirilmez.

**Soru:** Yayımlanan sürümlerin (Windows 0.12.1 ve Android 0.12.0-faz3) maskeleme kuralı, ekranda geçebilecek kişisel verilerin ne kadarını modele gitmeden gizliyor?

**Veri:** `uret.py` rastgele (sabit tohum) ve gerçek kişiye ait olmayan değerler üretir, 8 Türkçe ekran cümlesi kalıbına yerleştirir. Her biçimden 200 örnek. Biçimler yazılırken kural koduna göre değil, Türkiye'de kullanılan yazılışlara göre seçildi (boşluklu IBAN, parantezli telefon gibi).
- Kuralın kapsadığını söylediği türler: T.C. kimlik no, IBAN (bitişik, dörderli boşluklu), kart (bitişik, boşluklu, tireli), e-posta, cep telefonu (6 yazılış), servis anahtarı, parola eşi.
- Kapsamadığı bilinen türler: sabit telefon, ad soyad, adres, doğum tarihi, plaka.
- Kişisel olmayan sayılar (yanlış alarm): kontrol basamağı tutmayan 11 hane, Luhn tutmayan 16 hane, fiyat, tarih, ürün kodu, kargo no.

**Ölçüt:** "Tam gizlendi" = değerin hiçbir rakamı/parçası çıktıda kalmadı. "Kısmen" = bir bölümü kaldı. "Kaçtı" = değişmedi. Kısmen, başarı sayılmaz. Hedef: kapsanan her yazılışta %99 ve üzeri; altında kalan yazılış rapora "kaçırılıyor" diye yazılır. Yanlış alarmda hedef %5'in altı.

**Sınır:** Metin kurallarının birim ölçümüdür; ekran görüntüsündeki yazıları kapsamaz (görüntüde yalnızca parola alanları karartılır).
