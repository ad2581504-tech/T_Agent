# Web düğmesine dokunma denemesi (yapay zekâsız, geliştirme)

Chrome 133.0.6943.137, Android 16 emülatörü; T-Agent'ınkiyle aynı ayarlı küçük bir deneme hizmeti, 4 sayfa, 2 tur (koşu 53227340470).

| Yol | Düğme basıldı |
|---|---|
| Erişilebilirliğin "tıkla" eylemi (0.13.2'nin yolu) | 0/8 |
| Önce odak, sonra "tıkla" | 0/8 |
| Parmak hareketi | 8/8 (hepsi ikinci denemede) |

Her satırda düğmeye iki kez basılmaya çalışıldı; ilk istek hiçbir yolda etkili olmadı. İlk isteğin kaydı kısaltıldığı için nedeni kesin değil; hizmet yeni açıldığında sayfanın öğe ağacı henüz kurulmamış olabilir. "Tıkla" eylemi her seferinde "oldu" dedi, sayfa değişmedi.

Sınır: tek Chrome sürümü, tek emülatör, sade sayfalar. Gerçek telefondaki yeni Chrome'da denenmedi.
