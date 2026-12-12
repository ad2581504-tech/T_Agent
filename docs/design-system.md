# T-Agent tasarım sistemi: "İznik"

Windows (React + Fluent UI 2) ve Android (Jetpack Compose) uygulamaları aynı renkleri,
aynı yazı tipini ve aynı ölçüleri kullanır. Hedef kitle yaşlı kullanıcılar: büyük yazı,
yüksek kontrast, yazılı düğmeler, en az 48 px dokunma alanı.

Adı İznik çinilerinin kobalt mavisi ile turkuazından gelir. Kobalt ana renktir;
turkuaz yalnızca "hazır komutlar" (internet beklemeden yapılan işler) ve odak halkası içindir.

## Renkler

| Rol | Açık | Koyu | Nerede |
|---|---|---|---|
| Mürekkep (ana metin) | `#15213B` | `#E8EDF7` | Gövde metni (beyaz üstünde 16:1) |
| Soluk mürekkep | `#4A5670` | `#A9B4C9` | Açıklamalar (6,8:1) |
| Kâğıt (sayfa) | `#F5F7FB` | `#0D1424` | Sayfa zemini |
| Yüzey | `#FFFFFF` | `#16203A` | Kartlar, görev kutusu |
| Çizgi | `#D5DCE8` | `#2B3756` | Ayırıcılar, kart kenarı |
| Kenar (girdi) | `#7D89A3` | `#56627F` | Görev kutusu ve alan kenarları (3:1 üstü) |
| Kobalt (ana) | `#1C3F94` | `#9DB7F5` | Başlık, birincil düğme, bağlantı |
| Kobalt açık | `#E3EAF8` | `#1D2B52` | "Şu an" kartı, seçili öğe |
| Şerit (Windows kenar çubuğu) | `#14306F` | `#0F1D45` | Görev listesi |
| Turkuaz | `#0B7A80` | `#5FD0CF` | Hazır komut simgesi, odak halkası |
| Turkuaz açık / yazı | `#DDF2F1` / `#075A5F` | `#11323A` / `#8BE0DF` | Hazır komut düğmeleri |
| Başarı | `#1A7343` (zemin `#E2F3E8`) | `#74D19B` | "Bitti", doğrulandı |
| Uyarı | `#8A5300` (zemin `#FFF1D6`) | `#F2B65A` | Hizmet durdu vb. |
| Tehlike | `#B3261E` (zemin `#FBE4E2`) | `#FF8A80` | Durdur, Hayır, acil durum |

Renk tek başına anlam taşımaz: her durumda yanında simge veya yazı vardır
(ör. seçili görevin solunda turkuaz çizgi + daha açık zemin).

## Yazı

Atkinson Hyperlegible Next (Braille Institute, SIL OFL 1.1). Az gören okurlar için
tasarlandı: I, l, 1 ve O, 0 birbirinden kolayca ayrılır (sıfır çizgilidir). Değişken
kalınlık (200–800); Türkçe harflerin tamamı var.

| Rol | Windows (px) | Android (sp) | Kalınlık |
|---|---|---|---|
| Karşılama başlığı | 30–44 | 34 | 800 |
| Görev başlığı | 26 | 24 | 700 |
| Bölüm başlığı | 19–22 | 19–22 | 700 |
| Gövde | 17 (görev kutusu 19) | 18 | 400 |
| Açıklama | 15 | 15–17 | 400 |
| Düğme | 17–19 | 17 | 700 |

Satır aralığı gövdede 1.5–1.6. Satır uzunluğu en fazla ~60 karakter.

## Ölçüler

- Boşluk: 4'ün katları (4, 8, 12, 16, 20, 24, 32).
- Köşe: düğme 12, kart 16, görev kutusu 20, hazır komut çipi tam yuvarlak (Windows) / 16 (Android).
- Dokunma alanı: en az 48 px; birincil düğmeler 52–64.
- Kenar kalınlığı: etkileşimli kutularda 2 px; odakta 3 px turkuaz halka.

## Bileşenler

- **Görev kutusu**: beyaz, 2 px kenar, iri yazı. Yanında yazılı **Başlat** düğmesi
  (yalnızca simge değil). Örnek yer tutucu: "Ne yapayım? Örneğin: Not Defteri'ni aç".
- **Örnek görev**: beyaz kart, imleç simgesi; dokununca kutuya yazılır.
- **Hazır komut**: turkuaz açık zemin, koyu turkuaz kalın yazı.
- **Adım rayı**: numaralı / işaretli adımlar, biten adımlar yeşil çizgiyle bağlı.
- **Şu an kartı**: kobalt açık zemin, 2 px kobalt kenar, yanında kırmızı **Durdur**.
- **Sonuç**: yeşil (Bitti), sarı (uyarı), kırmızı (olmadı) kart; "Sesli oku" düğmesi.
- **Durdur / Hayır**: her zaman dolu kırmızı.

## Metin kuralları (ux-copy)

- Kullanıcıya "siz" diye seslenilir; uygulama birinci tekil konuşur ("size sorarım").
- Düğme ne yapacağını söyler: "Başlat", "Durdur", "Evet, gönder", "Uygulamaya dön".
- İşaretler yerine kelimeler: "128 çarpı 46" (`*` değil).
- Aynı şeyin adı her yerde aynı: "görev" (Windows'ta eski "sohbet" yerine).
