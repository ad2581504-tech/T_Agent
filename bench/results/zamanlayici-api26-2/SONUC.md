# API 26'da zamanlayıcı görevi neden 63 saniye görünüyordu? (30 Aralık 2026)

Bir neden araştırmasıdır, başarı oranı değildir. Yapay zekâ kullanılmadı.

5275c7c kodunun Android derlemesinde "5 dakikalık zamanlayıcı kur" görevi API 26 emülatöründe iki kez 63 saniyede "süresi doldu" sayıldı; uygulama kendi süresini 0 saniye yazıyordu.

| Kol (5'er tur, önce alarm görevi) | 60 sn bekleyen başlatma |
|---|---|
| T-Agent kapalı, düz `am start -W` ile Saat | **3/5** |
| T-Agent, `am start -W` | 0/5 |
| T-Agent, `-W` olmadan | 0/5 |

T-Agent on turun onunda isteği Saat uygulamasına 0,1 saniyenin altında iletti (sistem günlüğü). Bekleyen, ölçüm betiğinin `-W` seçeneğidir: ekran çizildi haberini bekler, haber eski Android'de bazen gelmez.
Betikten `-W` kaldırıldı; uygulamanın kodu değişmedi. Önceki [`../zamanlayici-api26`](../zamanlayici-api26) denemesi geri sayım ekranını suçlayan ilk açıklamayı çürüttü (12 turda takılma 0).
