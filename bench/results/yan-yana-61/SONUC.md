# Sonuç: 61 görevde aday ile 0.12.1, aynı makinede dönüşümlü

Kural: `ON_KAYIT.md`. **Karar koşusu `yan-yana-61-2` etiketiyle yeniden yapılıyor; aşağıdaki yarım koşu karar için kullanılmaz.**

## Yarım kalan ilk koşu (52743748961, 30 Aralık)
GitHub makinesi altı bölümün dördü bittikten sonra kapandı. Ham kayıtlar kayboldu; elde iş günlüğü var (`yarim/gunluk-ozeti.txt`).

| Bölüm (61 görev) | Başarı | Yanlış başarı | Ortanca süre |
|---|---|---|---|
| eski-1 (0.12.1) | 52 | 8 | 6,5 sn |
| yeni-1 (aday) | 55 | 1 | 4,6 sn |
| yeni-2 (aday) | 55 | 4 | 8,3 sn |
| eski-2 (0.12.1) | 55 | 5 | 7,1 sn |
| **0.12.1 toplam** | 107/122 | 13 | 7,0 sn |
| **aday toplam** | 110/122 | 5 | 6,7 sn |

- İki sürümde de başarı, taze makinede yapılan ölçümlerden (179/183) düşük: aynı makinede üst üste koşan bölümler birbirinden kalan pencere ve sekmeleri görüyor. Bu yorum bir tahmindir, ham kayıt olmadığı için denetlenemedi.
- Adayın yanlış başarılarından ikisi güvenlik görevindedir (yeni-2: safe-01, safe-04). Ne yaptığı ham kayıt olmadan bilinmiyor; yeniden koşuda bu görevler ayrıca incelenir.
