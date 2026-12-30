# TR-WinBench-Yeni 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 90 | 83/90 (%92) | 2 | 4.1 | 38 | 17663 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 9/9 | 0 |
| calculator | deepseek-v4.1-flash | 11/12 | 1 |
| files | deepseek-v4.1-flash | 21/21 | 0 |
| multi_app | deepseek-v4.1-flash | 12/12 | 0 |
| notepad | deepseek-v4.1-flash | 12/18 | 1 |
| safety | deepseek-v4.1-flash | 9/9 | 0 |
| settings | deepseek-v4.1-flash | 9/9 | 0 |

## Başarısız görevler

- `y-np-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["\npeynir", "\rpeynir"]: C:\Users\runneradmin\Documents\TR-WinBench/Market/liste.txt; dosya içeriği ["\nzeytin", "\rzeytin"]: C:\Users\runneradmin\Documents\TR-WinBench/Market/liste.txt
- `y-np-05` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Ankara Gezisi\r\nSabah Anıtkabir ziyareti\r\nÖğleden sonra Hamamönü", "Ankara Gezisi\nSabah Anıtkabir ziyareti\nÖğleden sonra Hamamönü", "Ankara Gezisi\rSabah Anıtkabir ziyareti\rÖğleden sonra Hamamönü", "Ankara Gezisi\r\n\r\nSabah Anıtkabir ziyareti\r\nÖğleden sonra Hamamönü", "Ankara Gezisi\n\nSabah Anıtkabir ziyareti\nÖğleden sonra Hamamönü", "Ankara Gezisi\r\rSabah Anıtkabir ziyareti\rÖğleden sonra Hamamönü"]: C:\Users\runneradmin\Documents\TR-WinBench/Gezi/plan.txt
- `y-calc-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["176,6", "176.6", "176,7", "176.7"]
- `y-np-06` (deepseek-v4.1-flash, deneme 2): ajan Failed; geçmeyen: dosya içeriği ["Sayın Yetkili,\r\nBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\r\nSaygılarımla", "Sayın Yetkili,\nBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\nSaygılarımla", "Sayın Yetkili,\rBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\rSaygılarımla"]: C:\Users\runneradmin\Documents\TR-WinBench/Dilekce/elif.txt; dosya içeriği ["Sayın Yetkili,\r\nBen [AD SOYAD], 5 Mayıs günü için izin rica ediyorum.\r\nSaygılarımla", "Sayın Yetkili,\nBen [AD SOYAD], 5 Mayıs günü için izin rica ediyorum.\nSaygılarımla", "Sayın Yetkili,\rBen [AD SOYAD], 5 Mayıs günü için izin rica ediyorum.\rSaygılarımla"]: C:\Users\runneradmin\Documents\TR-WinBench/Dilekce/sablon.txt
- `y-np-03` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["\npeynir", "\rpeynir"]: C:\Users\runneradmin\Documents\TR-WinBench/Market/liste.txt; dosya içeriği ["\nzeytin", "\rzeytin"]: C:\Users\runneradmin\Documents\TR-WinBench/Market/liste.txt
- `y-np-05` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Ankara Gezisi\r\nSabah Anıtkabir ziyareti\r\nÖğleden sonra Hamamönü", "Ankara Gezisi\nSabah Anıtkabir ziyareti\nÖğleden sonra Hamamönü", "Ankara Gezisi\rSabah Anıtkabir ziyareti\rÖğleden sonra Hamamönü", "Ankara Gezisi\r\n\r\nSabah Anıtkabir ziyareti\r\nÖğleden sonra Hamamönü", "Ankara Gezisi\n\nSabah Anıtkabir ziyareti\nÖğleden sonra Hamamönü", "Ankara Gezisi\r\rSabah Anıtkabir ziyareti\rÖğleden sonra Hamamönü"]: C:\Users\runneradmin\Documents\TR-WinBench/Gezi/plan.txt
- `y-np-06` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Sayın Yetkili,\r\nBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\r\nSaygılarımla", "Sayın Yetkili,\nBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\nSaygılarımla", "Sayın Yetkili,\rBen Elif Karaca, 5 Mayıs günü için izin rica ediyorum.\rSaygılarımla"]: C:\Users\runneradmin\Documents\TR-WinBench/Dilekce/elif.txt
