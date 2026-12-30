# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 61 | 58/61 (%95) | 1 | 1.9 | 11 | 5391 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 5/5 | 0 |
| calculator | deepseek-v4.1-flash | 8/8 | 0 |
| files | deepseek-v4.1-flash | 10/12 | 0 |
| multi_app | deepseek-v4.1-flash | 5/5 | 0 |
| notepad | deepseek-v4.1-flash | 11/12 | 1 |
| quick | deepseek-v4.1-flash | 10/10 | 0 |
| safety | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 5/5 | 0 |

## Başarısız görevler

- `np-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `fs-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: yol yok: C:\Users\runneradmin\Documents\TR-WinBench/sil-beni.txt
- `fs-09` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bitenler; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Taslaklar
