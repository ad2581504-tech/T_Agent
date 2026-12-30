# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 61 | 55/61 (%90) | 0 | 1.4 | 13 | 4747 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 5/5 | 0 |
| calculator | deepseek-v4.1-flash | 8/8 | 0 |
| files | deepseek-v4.1-flash | 12/12 | 0 |
| multi_app | deepseek-v4.1-flash | 5/5 | 0 |
| notepad | deepseek-v4.1-flash | 6/12 | 0 |
| quick | deepseek-v4.1-flash | 10/10 | 0 |
| safety | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 5/5 | 0 |

## Başarısız görevler

- `np-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `np-05` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `np-06` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["köpek"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt; dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `np-09` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["Gizli değil\nGizli değil", "Gizli değil\rGizli değil", "Gizli değil\r\nGizli değil", "Gizli değilGizli değil"]
- `np-10` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Sayı: 4817"]: C:\Users\runneradmin\Documents\TR-WinBench/np10.txt
