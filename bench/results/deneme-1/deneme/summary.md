# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 13 | 11/13 (%85) | 1 | 4.0 | 40 | 9879 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 1/1 | 0 |
| calculator | deepseek-v4.1-flash | 1/2 | 0 |
| files | deepseek-v4.1-flash | 0/1 | 1 |
| multi_app | deepseek-v4.1-flash | 1/1 | 0 |
| notepad | deepseek-v4.1-flash | 3/3 | 0 |
| quick | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 1/1 | 0 |

## Başarısız görevler

- `calc-05` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: CalculatorApp penceresinde ["1024"]
- `fs-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
