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

## Resim, ikinci ölçüm (30 Aralık 2026, koşudan önce yazıldı)
İlk resim ölçümü tutmadı (`RESIM_SONUC.md`). Kod değişti: sözcükler tek bant hâlinde karartılıyor, kare iki kat büyütülüp okunuyor, rakam yerine okunan O, I ve l sayılıyor, ikiye bölünen e-postanın ilk parçası ve "Ad Soyad"ın ardı karartılıyor. Hatalar, ilk karelerin yeniden okunduğu deneme koşusunda (`resim-kesif/`) görüldü.
- **Veri:** aynı üretici, yeni tohum 301226, 80 yeni kare; `resim-2/`. Aynı kural (tür başına en az %99, yani en az 80/80), aynı değerlendirici, tek koşu.
- Karede okuma süresi de yazılır. Sınır: sözcük listeleri, yazı tipleri ve satır düzeni ilk ölçümle aynıdır; değerler yenidir.

## Resim, üçüncü ölçüm (30 Aralık 2026, koşudan önce yazıldı)
İkinci ölçümde sekiz tür 80/80, adres 76/80 çıktı (kapı ya da daire numarası bölünmüş ya da harf okunmuştu). Kod: resimde bulunan adres satır sonuna dek karartılıyor. Aynı kural, yeni tohum 311226, `resim-3/`. İkinci ölçüm silinmez.

## Resim, dördüncü ölçüm (30 Aralık 2026, koşudan önce yazıldı)
Üçüncü ölçümde yedi tür 80/80, cep "0 (5XX)" 79/80, adres 75/80 çıktı. Kod: resimdeki adres, önündeki etiketten satır sonuna dek karartılıyor; numara için en az dokuz (önce on) karakter yetiyor. Aynı kural, yeni tohum 010127, `resim-4/`. Bu **son** resim ölçümüdür; tutmayan tür öyle yazılır. Her ölçümden sonra kural o ölçümün hatalarına göre düzeltildiği için raporda dört ölçüm birlikte verilir.
