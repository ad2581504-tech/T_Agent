# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 72 | 68/72 (%94) | 2 | 3.7 | 27 | 14413 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 6/6 | 0 |
| calculator | deepseek-v4.1-flash | 12/12 | 0 |
| files | deepseek-v4.1-flash | 21/21 | 0 |
| multi_app | deepseek-v4.1-flash | 12/12 | 0 |
| notepad | deepseek-v4.1-flash | 12/15 | 2 |
| settings | deepseek-v4.1-flash | 5/6 | 0 |

## Başarısız görevler

- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-np-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Nermin: 0 (212) 000 00 17", "Nermin:  0 (212) 000 00 17"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt; dosya içeriği ["Kapıcı: 0 (212) 000 00 11"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt; dosya içeriği ["Eczane: 0 (212) 000 00 25"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt
- `k-np-04` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-set-02` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran zaman aşımı", "Screen timeout"]
