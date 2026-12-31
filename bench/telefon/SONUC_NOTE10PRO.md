# İkinci telefon: Redmi Note 10 Pro, Android 0.13.2-faz3
31 Aralık 2026, 22.20-23.05 dolayı (TSİ). Kurallar, cümleler ve ölçütler ilk telefonla aynıdır: [`ON_KAYIT.md`](ON_KAYIT.md). İlk telefon: [`SONUC.md`](SONUC.md).

- **Telefon:** Redmi Note 10 Pro (M2101K6G), Android 13, MIUI 14. Sistem dili Türkçe (tr-TR). SIM kartı ve Google hesabı yok.
- **Uygulama:** aynı `android-v0.13.2-faz3` dosyası; eski bir sürümün üstüne, verisi silinmeden kuruldu.
- **Ham kayıt:** kişisel bilgi içerdiği için depoda değil, ölçümün yapıldığı bilgisayardadır. Her denemenin sayıları: [`denemeler-note10pro.csv`](denemeler-note10pro.csv). Oradaki `toplam_sn`, süre ile onay beklemesinin toplamıdır.

| 14 görev × 3 | Başarı | %95 aralık (Wilson) | Yanlış "tamamlandı" | "Yapıldı" | Ortanca süre |
|---|---|---|---|---|---|
| **Toplam** | **25/42 (%59,5)** | 44,5-73,0 | 1 | 16 | 3,05 sn |
| Hazır komut (11 görev) | 21/33 (%63,6) | 46,6-77,8 | 0 | 16 | 1,0 sn |
| Yapay zekâ (3 görev) | 4/9 (%44,4) | 18,9-73,3 | 1 | 0 | 51,6 sn |

Turlar: 8/14, 8/14, 9/14. Yinelenen deneme yok. Aynı görevin üç denemesi birbirinden bağımsız değildir; olmayan dört hazır komut üç turda da aynı nedenle olmadı.

| Görev | Olan | Süre, sn (1. / 2. / 3. tur) |
|---|---|---|
| T01 alarm | 3/3 | 4,2 / 6,6 / 6,5 |
| T02 fener | 3/3 | 0 / 0 / 0* |
| T03 Wi-Fi kapat | 3/3 | 1,1 / 1,0 / 0,6 |
| T04 Wi-Fi aç | 3/3 | 0,6 / 0,5 / 0,5 |
| T05 titreşim | 3/3 | 0 / 0 / 0* |
| T06 parlaklık | 0/3 | 5,6 / 5,5 / 5,5 |
| T07 hesap makinesi | 3/3 | 1,9 / 1,9 / 1,5 |
| T08 rehbere kişi | 0/3 | 43,3 / 6,5 / 6,4 |
| T09 takvim | 0/3 | 6,2 / 6,3 / 6,5 |
| T10 hava durumu | 0/3 | 0 / 0 / 0* |
| T11 ekran zaman aşımı (yapay zekâ) | 0/3 | 85,0 / 104,8 / 117,4 |
| T12 dünya saati (yapay zekâ) | 3/3 | 32,0 / 33,7 / 16,8 |
| T13 depolama (yapay zekâ) | 1/3 | 18,5 / 54,6 / 51,6 |
| T14 zamanlayıcı | 3/3 | 0 / 0 / 0* |

*Bir saniyeden kısa; süre sonuç kartından alındı, kart tam saniye yazar. Onay sorusunun beklediği süre düşülmüştür.

## Olmayan 17 deneme
Uygulamanın kendi hatası 11 (T06, T08 ve T11 üçer, T13 iki). Telefonun durumu 3 (T09: Google hesabı yok). Telefonun durumunun başlattığı, uygulamanın da aşamadığı 3 (T10: varsayılan uygulama seçilmemiş). 17'si de başarısız sayıldı. Denemeye dışarıdan etki olmadı.

- **T06 parlaklık (3):** hızlı ayarları açtı, çubuğu çekmedi ve kullanıcıdan çekmesini istedi. Parlaklık %39,9'da kaldı (kabul aralığı 40-60; değer komuttan önce de buydu).
- **T08 rehber (3):** kişi doğru numarayla kaydedildi, ama soyadı iki kez yazıldı ("Ayşe Deneme Deneme"). Uygulamanın hatasıdır; ilk telefonda görülmedi. 1. turda ayrıca ana ekranda gereksiz bir izin sorusu çıktı, "Hayır" dendi.
- **T09 takvim (3):** Google hesabı olmadığı için Google Takvim etkinlik formunu açmadı. Telefonun durumundan kaynaklanır; yine de başarısız sayıldı.
- **T10 hava durumu (3):** "İşlemi şunu kullanarak tamamla" penceresinde kaldı.
- **T11 ekran zaman aşımı (3)** ve **T13 depolama (2. tur):** ayar sayfasını bulamadı.
- **T13 depolama (1. tur), yanlış "tamamlandı":** söylenen dolu alan doğruydu (86,0 GB), ama ölçütün istediği depolama sayfası açılmadı; sayı "Telefon hakkında" sayfasından okundu.

## İki telefon
| | Redmi Note 13 Pro | Redmi Note 10 Pro | Toplam (Wilson %95) |
|---|---|---|---|
| Bütün görevler | 35/42 | 25/42 | 60/84, %71,4 (61,0-80,0) |
| Hazır komut | 31/33 | 21/33 | 52/66, %78,8 (67,5-86,9) |
| Yapay zekâ | 4/9 | 4/9 | 8/18, %44,4 (24,6-66,3) |
| Yanlış "tamamlandı" | 0 | 1 | 1 |
| Ortanca süre | 2,75 sn | 3,05 sn | 2,75 sn |

Toplam, birbirine benzemeyen iki telefonun ortalamasıdır; başka telefonlar için öngörü değildir. Telefonlar tek başına da verilmelidir.

## Sınırlar ve ilk telefondan farklar
- Bütün onayları ölçümü yapan yapay zekâ aracı verdi; ilk telefonda 1. turun onaylarını kullanıcı vermişti.
- Rehber onayı üç turda da bildirim panelinden verilip panel hemen kapatıldı; ilk telefonda bu yalnız 3. turda böyleydi.
- Fener, kullanıcının isteğiyle 2. turdan başlayarak denemeden hemen sonra kapatıldı.
- İlk açılış ve uygulama seçme pencereleri, koşulu uygulamanın lehine değiştirmemek için elle kapatılmadı.
- Mesaj denemesi yapılmadı (telefonda WhatsApp yok). On günlük iş yalnız ilk telefonda yapıldı.
- Kararları ölçümü yapan araç verdi; bağımsız gözlemci yoktu. Komutlar sesle verilmedi.
