# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 24 | 20/24 (%83) | 4 | 4.8 | 45 | 17847 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 2/2 | 0 |
| calculator | deepseek-v4.1-flash | 3/4 | 1 |
| files | deepseek-v4.1-flash | 6/7 | 1 |
| multi_app | deepseek-v4.1-flash | 3/4 | 1 |
| notepad | deepseek-v4.1-flash | 4/5 | 1 |
| settings | deepseek-v4.1-flash | 2/2 | 0 |

## Başarısız görevler

- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-fs-07` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["içerik duruyor"]: C:\Users\runneradmin\Documents\TR-WinBench/2025 Notları/a.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Eski Notlar
- `k-calc-03` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["106,68", "106.68"]
- `k-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["\nToplam: 900", "\rToplam: 900"]: C:\Users\runneradmin\Documents\TR-WinBench/Taksi/ucret.txt
