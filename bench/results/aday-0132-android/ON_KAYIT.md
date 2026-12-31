# Ön kayıt: Android 0.13.2 adayı
31 Aralık 2026'da, bu adayın hiçbir ölçümü başlamadan ve gerçek telefonda hiçbir deneme yapılmadan yazıldı.

**Neden var?** Akşamki telefon testinin ölçüm aracı Türkçe arayüzlü emülatörde denenirken (`../gelistirme-telefon-prova`, ölçüm değildir) yayımlanan 0.13.1-faz3'ün "Wi-Fi'yi kapat" ve "Wi-Fi'yi aç" komutlarında anahtarı bulamadığı görüldü: Türkçe Android bu sayfada "Wi-Fi" değil "Kablosuz" yazıyor. Önceki emülatör ölçümlerinin hepsi İngilizce arayüzle yapılmıştı, hata bu yüzden görülmemişti.

**0.13.1-faz3'ten sonra değişen tek şey:** ayar anahtarının aranan adlarına Android'in kendi Türkçe metinleri eklendi (Kablosuz, Kablosuz bağlantıyı kullan, Konumu kullan, Koyu temayı kullan, Pil tasarrufunu kullan, Pil Tasarrufu'nu kullan, Otomatik döndürmeyi kullan). Yapay zekâ yolu, onay ve güvenlik kodu değişmedi. Ölçülen kod: `41be541`.

## Ölçüm
GitHub Actions, API 36 emülatörü, yapay zekâ kullanılmaz. Sekiz komut (`bench/android/ayar_anahtarlari.py`) × 3: Wi-Fi kapat, Wi-Fi aç, Bluetooth kapat, konum kapat, uçak modu aç, karanlık mod aç, pil tasarrufu aç, otomatik döndürme kapat. Yeni ve eski sürüm Türkçe arayüzle, yeni sürüm bir de İngilizce arayüzle; her biri ayrı temiz emülatörde. Başarı telefonun kendi ayar kaydından okunur, süre sonuç kartında yazan saniyedir.

## Yayın şartları (hepsi tutmalı)
| | Geçme kuralı |
|---|---|
| 1 | Otomatik testler, derleme, API 26 ve 36 kurulum denemesi geçer |
| 2 | Türkçe arayüz: başarı eskiden fazla, yanlış "tamamlandı" 0 |
| 3 | Türkçe arayüz: iki sürümün de başardığı komutlarda ortanca süre en çok 1 sn uzun (kart tam saniye yazar) |
| 4 | İngilizce arayüz: yanlış "tamamlandı" 0 ve Türkçe arayüzde başarılan her komut burada da en az bir kez başarılı |

- 12 görevlik yapay zekâ ölçümü yinelenmez: o görevlerin kodu 0.13.1-faz3 ile aynıdır, oranları da 0.13.1-faz3'ündür.
- Yeniden koşma yalnızca ağ ya da emülatör arızasında. Şartlar tutmazsa telefon testi 0.13.1-faz3 ile yapılır ve bu hata bilinen hata olarak yazılır.
