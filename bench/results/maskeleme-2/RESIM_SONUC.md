# Resimde maskeleme: ilk ölçüm (Windows, 29 Aralık 2026)
Kural: `ON_KAYIT.md` (tür başına en az %99 "tam"). Koşu 52610701518, 80 kare; ham kayıt `resim/`. Tek koşu.

| Tür | Tam gizlenen | Kısmen | Hiç |
|---|---|---|---|
| T.C. kimlik no | 80/80 | 0 | 0 |
| Etiketli ad soyad | 71/80 | 2 | 7 |
| E-posta | 66/80 | 7 | 7 |
| Kart | 32/80 | 48 | 0 |
| Adres | 31/80 | 49 | 0 |
| IBAN | 22/80 | 58 | 0 |
| Cep, 05XX … | 18/80 | 61 | 1 |
| Sabit telefon | 14/80 | 64 | 2 |
| Cep, 0 (5XX) … | 0/80 | 79 | 1 |

**Tutmadı:** dokuz türden yalnız T.C. kimlik no %99'a ulaştı. Yanlış alarm 3/160 (16 punto Arial'da üç tarih; %1,9).

- "Kısmen" kayıtlarının çoğunda sözcüklerin hepsi örtülü, aradaki boşluklar açıktır; uygulama sözcükleri tek tek karartıyordu. Sonradan yapılan (kuralda olmayan) sayım: en az bir karakteri açık kalan değer IBAN 3, adres 5, sabit telefon 2, cep 05XX 1, ad 7, e-posta 14, kart 0, T.C. 0, cep 0 (5XX) 80 (her tür 80 değer).
- "0 (5XX)" yazılışında baştaki 0 hiçbir karede örtülmedi. Beş adresin bir sözcüğü açık kaldı. İkisi de gerçek eksiktir.
- Hiç gizlenmeyen 18 değerin 11’i 16 punto Times yazısındadır (ad 6, e-posta 5).

Bu sonuç, kod düzeltildikten sonra yapılacak yeni tohumlu ölçümün yanında durur; yerine geçilmez.

# İkinci ölçüm (30 Aralık 2026, düzeltilmiş kod, yeni 80 kare)
Koşu 52619165186, ham kayıt `resim-2/`. T.C. kimlik no, IBAN, kart, e-posta, sabit telefon, iki cep yazılışı ve etiketli ad **80/80**; adres **76/80** (%95; Wilson 87,8-98,0). Yanlış alarm 1/160. Okuma süresi kare başına ortanca 160 ms (GitHub ARM makinesi; büyütmeden önce 40 ms).

**Adres tutmadı, öteki sekiz tür tuttu.** Dört adresin kapı ya da daire numarası açık kaldı ("11", "1 1" ya da "1", "I" okunduğu için).
80/80 için Wilson alt sınırı %95,4'tür; ölçüm %99'u kanıtlamaz, bu örnekte eksik bulunmadığını gösterir.

# Üçüncü ölçüm (30 Aralık 2026, yeni 80 kare)
Koşu 52621725585, ham kayıt `resim-3/`. Yedi tür **80/80**, cep "0 (5XX)" **79/80**, adres **75/80** (%93,8). Yanlış alarm 0/160.

**Adres ve bir cep yazılışı tutmadı.** Beş adresin hepsinde ilk sözcük "İstiklal", küçük harfle "istiklal" okunduğu için açık kaldı. Bir telefonun sonundaki "11" ayrı satır sanıldı ve kalan sekiz rakam numara sayılmadı.

# Dördüncü ve son ölçüm (30 Aralık 2026, yeni 80 kare)
Koşu 52623832155, ham kayıt `resim-4/`. Sekiz tür **80/80** (adres ve cep "0 (5XX)" dahil), e-posta **77/80** (%96,3). Yanlış alarm 0/160. Okuma süresi kare başına ortanca 164 ms.

**E-posta tutmadı.** Üç adresin kendisini Windows'un yazı tanıması hiç okumadı, yalnız önündeki "E-posta:" etiketini okuyabildi (ikisi 16 punto Segoe UI, biri 20 punto Times), bu yüzden kural da çalışamadı. Kural tarafında açık kalan değer yoktur.

# Dört ölçüm birlikte
| Tür | 1. | 2. | 3. | 4. (adaydaki kod) |
|---|---|---|---|---|
| T.C. kimlik no | 80 | 80 | 80 | 80 |
| Etiketli ad soyad | 71 | 80 | 80 | 80 |
| E-posta | 66 | 80 | 80 | **77** |
| Kart | 32 | 80 | 80 | 80 |
| Adres | 31 | 76 | 75 | 80 |
| IBAN | 22 | 80 | 80 | 80 |
| Cep, 05XX … | 18 | 80 | 80 | 80 |
| Sabit telefon | 14 | 80 | 80 | 80 |
| Cep, 0 (5XX) … | 0 | 80 | 79 | 80 |
| Yanlış alarm (160 değerde) | 3 | 1 | 0 | 0 |

Her sayı 80 değerdendir. "Her türde en az %99" kuralı **dört ölçümün hiçbirinde bütünüyle tutmadı**. Dördüncü ölçümde toplam 717/720 (%99,6); toplam için önceden kural yazılmamıştı. Yazı tanımanın hiç görmediği yazı gizlenemez: resimde maskeleme zararı azaltır, eksiksiz koruma sağlamaz.

**Sonraki sürüm için:** üç karede de "E-posta:" etiketi okunmuş, değeri okunmamış. Değeri okunmayan etiketin sağını karartmak bu üçünü kapatırdı. Ölçülen kod ile yayımlanacak kod aynı kalsın diye adaya eklenmedi.
