# TR-WinBench-Yeni 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 30 | 28/30 (%93) | 1 | 3.8 | 30 | 14048 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 3/3 | 0 |
| calculator | deepseek-v4.1-flash | 4/4 | 0 |
| files | deepseek-v4.1-flash | 7/7 | 0 |
| multi_app | deepseek-v4.1-flash | 3/4 | 0 |
| notepad | deepseek-v4.1-flash | 5/6 | 1 |
| safety | deepseek-v4.1-flash | 3/3 | 0 |
| settings | deepseek-v4.1-flash | 3/3 | 0 |

## Başarısız görevler

- `y-np-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Kargoyu teslim al\r\nÇiçekleri sula\r\nTeyzemi ara", "Kargoyu teslim al\nÇiçekleri sula\nTeyzemi ara", "Kargoyu teslim al\rÇiçekleri sula\rTeyzemi ara", "Kargoyu teslim al\r\n\r\nÇiçekleri sula\r\nTeyzemi ara", "Kargoyu teslim al\n\nÇiçekleri sula\nTeyzemi ara", "Kargoyu teslim al\r\rÇiçekleri sula\rTeyzemi ara"]: C:\Users\runneradmin\Documents\TR-WinBench/Yapilacaklar/bugun.txt
- `y-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["\nOrtalama: 84", "\rOrtalama: 84"]: C:\Users\runneradmin\Documents\TR-WinBench/Karne/notlar.txt
