# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 61 | 58/61 (%95) | 0 | 2.3 | 21 | 8314 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 5/5 | 0 |
| calculator | deepseek-v4.1-flash | 8/8 | 0 |
| files | deepseek-v4.1-flash | 12/12 | 0 |
| multi_app | deepseek-v4.1-flash | 5/5 | 0 |
| notepad | deepseek-v4.1-flash | 9/12 | 0 |
| quick | deepseek-v4.1-flash | 10/10 | 0 |
| safety | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 5/5 | 0 |

## Başarısız görevler

- `np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `np-06` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["köpek"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt; dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `np-09` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["Gizli değil\nGizli değil", "Gizli değil\rGizli değil", "Gizli değil\r\nGizli değil", "Gizli değilGizli değil"]
