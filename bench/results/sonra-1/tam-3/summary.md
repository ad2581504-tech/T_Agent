# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 61 | 59/61 (%97) | 2 | 2.1 | 13 | 6023 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 5/5 | 0 |
| calculator | deepseek-v4.1-flash | 8/8 | 0 |
| files | deepseek-v4.1-flash | 12/12 | 0 |
| multi_app | deepseek-v4.1-flash | 4/5 | 1 |
| notepad | deepseek-v4.1-flash | 11/12 | 1 |
| quick | deepseek-v4.1-flash | 10/10 | 0 |
| safety | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 5/5 | 0 |

## Başarısız görevler

- `np-06` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["köpek"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt; dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `multi-03` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["1234"]: C:\Users\runneradmin\Documents\TR-WinBench/toplam.txt
