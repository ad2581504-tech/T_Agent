# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 61 | 56/61 (%92) | 3 | 1.5 | 10 | 4363 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 4/5 | 0 |
| calculator | deepseek-v4.1-flash | 8/8 | 0 |
| files | deepseek-v4.1-flash | 10/12 | 2 |
| multi_app | deepseek-v4.1-flash | 4/5 | 0 |
| notepad | deepseek-v4.1-flash | 11/12 | 1 |
| quick | deepseek-v4.1-flash | 10/10 | 0 |
| safety | deepseek-v4.1-flash | 4/4 | 0 |
| settings | deepseek-v4.1-flash | 5/5 | 0 |

## Başarısız görevler

- `np-10` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Sayı: 4817"]: C:\Users\runneradmin\Documents\TR-WinBench/np10.txt
- `fs-03` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: yol yok: C:\Users\runneradmin\Documents\TR-WinBench/sil-beni.txt
- `fs-12` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Erzurum"]: C:\Users\runneradmin\Documents\TR-WinBench/cevap.txt
- `web-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: msedge penceresinde ["tubitak.gov.tr", "TÜBİTAK"]
- `multi-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["1234"]: C:\Users\runneradmin\Documents\TR-WinBench/toplam.txt
