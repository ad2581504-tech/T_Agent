# Sonuç: yavaş yanıtta yedek modele paralel istek açık ve kapalı
Run 52096631466, 27 Aralık 2026, 6 iş, hepsi tamamlandı; hiçbir iş yeniden koşulmadı, hiçbir görev çıkarılmadı. Kurallar: `ON_KAYIT.md`. Sayılar: depo kökünden `python3 bench/results/yedek-model/analiz.py`.

| 24 görev × 3 | Açık (yayımlanan 0.12.1) | Kapalı (deneme sürümü) |
|---|---|---|
| Başarı | 54/72 (%75,0; Wilson 63,9-83,6) | 61/72 (%84,7; Wilson 74,7-91,2) |
| Yanlış başarı | 14 | 5 |
| Bunlardan ilk turda "bitti" diyen | 9 | 0 |
| Ortanca süre | 21,7 sn | 28,7 sn |
| Deneme başına token | 15.342 | 18.259 |
| Yedek modelden gelen yanıt | 120/359 | 32/447 |

**Ana ölçüt (başarı):** Fark +9,7 puan (görev bootstrap %95: -2,8 ile +20,8), eşleştirilmiş permütasyon p = 0,20. Ön kayıttaki kurala göre fark **gösterilememiştir**. Bu, fark olmadığı anlamına gelmez; 24 görev böyle bir farkı güvenle ayırmaya yetmeyebilir.

**İkincil ölçüt (yanlış başarı):** 14 ve 5; aynı testle p = 0,020. Ön kayıtta karar ölçütü değildi, çoklu karşılaştırma düzeltmesi yapılmadı; yalnızca işaret sayılır.

## Okurken
- Kapalı kolda 9 görev daha iyi, 1 görev daha kötü (k-multi-02: açık 3/3, kapalı 0/3).
- Kapalı kolda da yedek model takılınca veya hatada devreye girebilir (32 yanıt).
- Açık kolun 54/72 ve 14 yanlış başarı sayıları önceki karşılaştırma koşusuyla aynı çıktı. Bu rastlantıdır; görev dağılımı ve kayıtlar farklıdır, önceki koşu bu hesaba katılmadı.
- Kapalı kol yayımlanmış bir sürüm değildir.
