# Ön kayıt: Android 0.13.1 adayı
31 Aralık 2026'da, bu adayın hiçbir ölçümü başlamadan yazıldı. Küçük bir düzeltme sürümüdür; kilitli setlerin 0.13.0-faz3 ile ilk sonucu (`../kilitli-setler-android`) **değişmez ve yerine geçilmez**.

**0.13.0-faz3'ten sonra değişenler** (kilitli A ve B setlerinde Android'in takıldığı yerlere bakılarak yapıldı)
- Wi-Fi, Bluetooth, konum, uçak modu, karanlık mod, pil tasarrufu, NFC ve otomatik döndürme: ayar sayfası açıldıktan sonra anahtara da dokunulur, son durumu ekrandan okunur.
- Ekran parlaklığı: artır, azalt ya da "yüzde 20 yap"; hızlı ayarlar panelindeki çubuktan yapılır ve geri okunur.
- "Ses modunu titreşime al", "saati söyle", "tarihini söyle", "'Spor' etiketli alarm" artık hazır komutla tanınır.
- "Saat uygulamasında kronometreyi başlat" bir uygulama adı sanılmaz; adı bulunamayan çok sözcüklü istek yapay zekâya geçer.
- Boş okunan sayfada beklemek yerine geri dönülür; Ayarlar her seferinde baştan açılır.
- Pil yüzdesi, durum çubuğunun okuduğu yerden okunur.

Ölçülen kod: `1533555`. Düzeltme sırasındaki denemeler (`../gelistirme-android-iz`) ölçüm sayılmaz.

## Ölçüm
GitHub Actions, her bölüm ayrı temiz emülatörde (API 36). Yeni ve eski sürüm (yayımlanan 0.13.0-faz3) dönüşümlü: yeni, eski, eski, yeni, yeni, eski; her bölümde 12 `e-*` ve 5 `z-*` görevi birer kez. Sonra kilitli A ve B setleri yeni sürümle × 3.

## Yayın şartları (hepsi tutmalı)
| | Ölçüm | Geçme kuralı |
|---|---|---|
| 1 | Otomatik testler, derleme, API 26 ve 36 kurulum denemesi | Hepsi geçer |
| 2 | 12 görev × 3, 0.13.0-faz3 ile aynı koşuda | Başarı eskiden az değil, yanlış "tamamlandı" en çok 1, ortanca süre en çok %10 uzun |
| 3 | Önceki 5 görev × 3 | En az 13/15 |
| 4 | Kilitli A ve B × 3 | Her sette başarı 0.13.0-faz3'ten az değil; yanlış "tamamlandı" fazla değil |

- Kilitli setler bu ölçümde artık **görülmüş** settir; sonuç "düzeltmeler bu görevlerde işe yaradı mı" sorusunu yanıtlar, yeni görevlerdeki başarıyı göstermez ve ilk sonucun yerine yazılmaz.
- A-A09 ve B-A01 "yarın sabah" alarmıdır. 0.13.0 ölçümü saat 05-06'da yapıldı; uygulama, saat bugün hâlâ ilerideyse alarmı kurmaz. Bu ölçüm sabah 8'den sonra yapılırsa bu iki görevdeki fark saatten de gelir; bu yüzden A ve B karşılaştırması bir de bu iki görev çıkarılarak yazılır ve 4. şart o hâliyle de tutmalıdır.
- Yeniden koşma yalnızca ağ, model sunucusu ya da emülatör arızasında. Tutmazsa 0.13.0-faz3 kalır, nedeni yazılır.
