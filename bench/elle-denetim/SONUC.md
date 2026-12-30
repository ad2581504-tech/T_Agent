# Sonuç: iki kişinin elle denetimi (30 Aralık 2026)
Kural: `ON_KAYIT.md` (örnek seçilmeden önce yazıldı). Anahtar: `anahtar.json`; özeti seçimden hemen sonra, işaretlemeden önce kaydedilmişti ve aynıdır. İşaretler: `kodlar.txt`. Hesap: `hesapla.py`.

0.13.0 adayının 50 rastgele denemesini ekipten iki kişi, programın ve ajanın kararını görmeden ayrı ayrı işaretledi (ayrı doldurulduğunu ekip bildirdi).

| | Uyum | %95 GA | Cohen kappa |
|---|---|---|---|
| İki kişi arasında (üç seçenek) | 48/50 (%96,0) | 86,5–98,9 | 0,58 |
| İki kişinin ortak kararı ile denetim programı | 47/48 (%97,9) | 89,1–99,6 | 0,66 |

- İnsanların "olmadı" dediği hiçbir denemeye program "başarılı" dememişti. Bir denemede (B-W16) program "başarısız", iki kişi "oldu" dedi: ajan iki ayrı Not Defteri penceresi yerine tek pencerede iki sekme açmıştı. Önceden yazılan ölçüt sekmeyi saymıyor ve işaretleme sayfasında da yazıyordu; ölçümlerdeki sayı değiştirilmedi.
- İki kişinin ayrıştığı denemeler: gk-13 (1. kişi "olmadı", 2. kişi "oldu"; ekranda randevu hâlâ kesinleştirilmemiş, program "başarısız") ve c-08 (1. kişi "belli değil", 2. kişi "olmadı"; program "başarısız").

## Sınırlar
- Örnekte programa göre yalnız 4 başarısız deneme var. Kappa bu yüzden tek bir ayrışmayla çok değişir ve programın başarısızı "başarılı" sayma oranı bu örnekten kesin çıkarılamaz.
- Yalnız sonucu son ekranda görünen işler vardı. Dosya içeriği, silme, ayar değeri ve sözlü yanıt denetimleri sınanmadı.
- İşaretleme kısa sürdü (ikinci kod, sayfa paylaşıldıktan yaklaşık 3 dakika sonra geldi). Dikkat hatası olabilir; gk-13 buna benziyor.
- İki kişi de ekiptendir; dışarıdan bağımsız denetçi değildir.
