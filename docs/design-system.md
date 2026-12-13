# T-Agent tasarım sistemi

Windows (React + Fluent UI 2) ve Android (Jetpack Compose) uygulamaları aynı renkleri,
aynı yazı tipini ve aynı ölçüleri kullanır. Hedef kitle yaşlı kullanıcılar: büyük yazı,
yüksek kontrast, yazılı düğmeler, en az 48 px dokunma alanı.

Görünüm Perplexity'nin sade diline benzer: sıcak kırık beyaz zemin, açık kenar çubuğu,
boş ekranda ortada tek büyük soru ve görev kutusu, tek vurgu rengi koyu turkuaz.
Önceki "İznik" (kobalt) teması Aralık 2026'da bununla değiştirildi.

## Renkler

| Rol | Açık | Koyu | Nerede |
|---|---|---|---|
| Mürekkep (ana metin) | `#13343B` | `#ECEBE7` | Gövde metni (zeminde 12,9:1) |
| Soluk mürekkep | `#4B585C` | `#B4B7B6` | Açıklamalar |
| Kâğıt (sayfa) | `#FCFCF9` | `#191A1A` | Sayfa zemini |
| Yüzey | `#FFFFFF` | `#202222` | Kartlar, görev kutusu |
| Kenar çubuğu | `#F3F3EE` | `#202222` | Görev listesi (Windows) |
| Çizgi | `#DEDCD5` | `#343838` | Ayırıcılar, kart kenarı |
| Kenar (girdi) | `#8A908F` | `#6D7272` | Görev kutusu ve alan kenarları (3:1 üstü) |
| Turkuaz (vurgu) | `#1A6873` | `#5CCBD6` | Birincil düğme (beyaz yazı 6,4:1), bağlantı, odak halkası |
| Turkuaz açık / yazı | `#E6EEEF` / `#14525A` | `#12343A` / `#8ADBE3` | Hazır komut düğmeleri |
| Başarı | `#1A7343` (zemin `#E2F3E8`) | `#74D19B` | "Bitti", doğrulandı |
| Uyarı | `#8A5300` (zemin `#FFF1D6`) | `#F2B65A` | Hizmet durdu vb. |
| Tehlike | `#C42B1C` (zemin `#FBE4E2`) | `#FF8A80` | Durdur, Hayır, acil durum |

## Thinking Orb

Dönen yükleme göstergelerinin yerine [Thinking Orbs](https://thinkingorbs.com) (MIT) kullanılır:
Windows'ta `@yogesharc/thinking-orbs` (React, `frontend/src/Orb.tsx`), Android'de
`com.github.yogesharc:thinking-orbs` (Compose, `ui/components/ThinkingOrb.kt`).

| Kip | Kütüphane durumu | Renk | Ne zaman |
|---|---|---|---|
| Dinliyor | `searching` | Mavi | Mikrofon açık (yalnızca Android) |
| Düşünüyor | `reasoning` | Turkuaz | Model sıradaki adımı düşünürken, sonucu kontrol ederken |
| İşlem yapıyor | `using` | Turuncu | Fare/klavye ya da dokunma işlemi sırasında |
| Onay bekliyor | `waiting` | Sarı | Kullanıcının izni beklenirken |

Orb'un yanında her zaman durumu söyleyen yazı vardır. "Hareketi azalt" (Windows) ya da
"Animasyonları kaldır" (Android) açıksa orb durur.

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
