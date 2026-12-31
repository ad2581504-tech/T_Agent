# Ön kayıt: Android 0.13.2, ikinci aday
31 Aralık 2026'da, bu adayın hiçbir ölçümü başlamadan ve gerçek telefonda hiçbir deneme yapılmadan yazıldı. Birinci adayın kuralları ve sonucu: `../aday-0132-android`.

**Birinci adaydan farkı:** ayar anahtarı aranırken Android'in "önemsiz" diye gizlediği görünümler de okunur. Liste satırındaki anahtar (ör. "Uçak modu") böyledir. Yalnız bu arama sırasında açıktır; yapay zekânın gördüğü ekran, onay ve güvenlik kodu değişmedi. Ölçülen kod: `63feac1`.

Ölçüm birinci adayınkiyle aynıdır: sekiz komut × 3; yeni ve yayımlanan 0.13.1-faz3 Türkçe arayüzle, yeni sürüm bir de İngilizce arayüzle.

## Yayın şartları (hepsi tutmalı)
| | Geçme kuralı |
|---|---|
| 1 | Otomatik testler, derleme, API 26 ve 36 kurulum denemesi geçer |
| 2 | Türkçe arayüz: Wi-Fi kapat, Wi-Fi aç, konum kapat, karanlık mod aç komutlarında en az 11/12; toplam 0.13.1'den fazla; yanlış "tamamlandı" 0 |
| 3 | Bu dört komutta sonuç kartındaki ortanca süre 0.13.1'inkinden uzun değil |
| 4 | İngilizce arayüz: aynı dört komutta en az 11/12, yanlış "tamamlandı" 0 |

- "Uçak modunu aç" olmazsa yayın durmaz, ama sürüm notuna yapılamadığı yazılır ve 0.13.1 notundaki yanlış cümle düzeltilir.
- 12 görevlik yapay zekâ ölçümü yinelenmez: o görevlerin kodu değişmedi.
- Üçüncü aday yapılmaz. Şartlar tutmazsa telefon testi 0.13.1-faz3 ile yapılır, hatalar bilinen hata olarak yazılır.
