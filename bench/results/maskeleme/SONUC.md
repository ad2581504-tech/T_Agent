# Sonuç: metin maskeleme kuralları (2026-12-26)
Kural `ON_KAYIT.md` içinde önceden yazıldı. Yayımlanan Windows 0.12.1 ve Android 0.12.0-faz3 aynı 5.200 cümlede **birebir aynı** çıktıyı verdi. Üretilen kimlik, IBAN ve kart numaralarının geçerliliği bağımsız bir kütüphaneyle (python-stdnum) doğrulandı.

| Yazılış (200'er örnek) | Yayımlanan sürüm: tam gizlenen | Düzeltilmiş geliştirme kodu, yeni örnekler |
|---|---|---|
| T.C. kimlik no | **0** (189 hiç, 11 kısmen) | 200 |
| IBAN, bitişik | 200 | 200 |
| IBAN, dörderli boşluklu | **0** (182 hiç, 18 kısmen) | 200 |
| Kart, bitişik | 173 (27 kısmen, ilk 6 hane kaldı) | 200 |
| Kart, boşluklu / tireli | 200 / 200 | 200 / 200 |
| E-posta | 200 | 200 |
| Cep, 05XX XXX XX XX; 05XXXXXXXXX; 0 5XX XXX XXXX | 0 (600'ü kısmen: yalnızca baştaki 0 kaldı) | 600 |
| Cep, +90 5XX XXX XX XX | 200 | 200 |
| Cep, parantezli: 0(5XX), 0 (5XX) | **0** (400 hiç) | 400 |
| Servis anahtarı / parola eşi | 200 / 200 | 200 / 200 |
| Sabit telefon, ad soyad, adres, doğum tarihi, plaka | 0 (kural kapsamında değil) | 0 |

Yanlış alarm: 1.200 kişisel olmayan sayıdan 76'sı (%6,3) yanlışlıkla kısmen maskelendi; hedef %5'in altıydı, tutmadı. Düzeltmeden sonra 0.

**Karar:** Hedef (%99) 15 yazılıştan 7'sinde tuttu, 8'inde tutmadı. Bunların üçünde kalan yalnızca baştaki 0'dır, numara okunamaz; beşinde veri modele gider.

**Neden:** T.C. kimlik numarasının son hanesi, ilk 10 hanenin toplamının 10'a bölümünden kalandır; kod 11'e bölümünden kalanı hesaplıyordu. Testte kullanılan tek örnek (10000000146) iki hesapta da aynı sonucu verdiğinden hata görülmemişti. Telefon kuralının sol sınırı olmadığından uzun sayıların ortasını kesiyordu.

**Düzeltme:** Üç kural geliştirme kodunda düzeltildi (Rust ve Kotlin) ve ilk ölçümden farklı, yeni üretilmiş 5.200 cümlede yeniden ölçüldü. Yayımlanan sürümlerde hata sürüyor. Düzeltme, ilk ölçümde görülen yazılışlara göre yapıldı; aynı kalıplarla sınandığı için ikinci sonuç başka yazılışlara genellenmez.
