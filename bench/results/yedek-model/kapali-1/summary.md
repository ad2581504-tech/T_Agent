# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 24 | 21/24 (%88) | 1 | 4.9 | 51 | 16698 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 2/2 | 0 |
| calculator | deepseek-v4.1-flash | 4/4 | 0 |
| files | deepseek-v4.1-flash | 7/7 | 0 |
| multi_app | deepseek-v4.1-flash | 2/4 | 1 |
| notepad | deepseek-v4.1-flash | 4/5 | 0 |
| settings | deepseek-v4.1-flash | 2/2 | 0 |

## Başarısız görevler

- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["\nToplam: 900", "\rToplam: 900"]: C:\Users\runneradmin\Documents\TR-WinBench/Taksi/ucret.txt
- `k-multi-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Zehra Aydoğan"]: C:\Users\runneradmin\Documents\TR-WinBench/Isim/tam-ad.txt
