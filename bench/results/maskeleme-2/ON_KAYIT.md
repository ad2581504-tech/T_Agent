# Ön kayıt: maskelemenin ikinci ölçümü (metin ve resim)

29 Aralık 2026'da, bu veriyle hiçbir ölçüm yapılmadan yazıldı. Ölçülen kod: bu dosyanın eklendiği commit.

- **Veri:** `bench/maskeleme/uret_2.py`, tohum 291226. Bütün değerler uydurmadır. Metin: tür başına 500 cümle, 15.500 satır.
  Resim: 80 adet 1920×1080 kare, her birinde 9 kişisel ve 2 kişisel olmayan satır; 16/20/24/30 punto, 3 yazı tipi, 4 renk düzeni.
- **Metin, Windows (Rust) ve Android (Kotlin):** Kapsanan her tür için tam gizlenen oran **en az %99** olmalı. "Tam", değerden hiçbir
  sözcük veya rakam kalmaması demektir. Yanlış alarm (kişisel olmayan sayının bozulması) türlerin toplamında **%5'in altında** olmalı.
- **Resim, Windows'un cihaz içi yazı tanıması (GitHub'daki Türkçe Windows 11):** Aynı %99 hedefi. "Tam", değerin yazıldığı yerin en az
  %95'inin karartılmasıdır. Gerçek yer, resmi çizen programdan bilinir; yazı tanımanın kendi çıktısına güvenilmez.
- Etiketsiz ad, doğum tarihi ve plaka kural kapsamında değildir; yine de ölçülür ve yazılır.
- Türler tek orana toplanmaz; tutmayan her tür adıyla yazılır. Tek koşu yapılır. Kod sonra değişirse yeni tohumla yeni ölçüm yapılır,
  bu sonucun yerine geçmez.
- **Sınırlar:** Maskeleme kurallarını ve bu veri üreticisini aynı yapay zekâ aracı yazdı; üretici, kuralların desteklediği yazılışları
  büyük ölçüde bilerek hazırlandı. Resimler ekran görüntüsü değil, düz zeminde basılı yazıdır; el yazısı ve eğik fotoğraf sınanmaz.
  Android'de resim maskelemesi yoktur: gizlilik modu açıkken ekran görüntüsü modele hiç gönderilmez.
