# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 24 | 19/24 (%79) | 3 | 4.1 | 46 | 14152 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 2/2 | 0 |
| calculator | deepseek-v4.1-flash | 4/4 | 0 |
| files | deepseek-v4.1-flash | 6/7 | 0 |
| multi_app | deepseek-v4.1-flash | 2/4 | 2 |
| notepad | deepseek-v4.1-flash | 4/5 | 0 |
| settings | deepseek-v4.1-flash | 1/2 | 1 |

## Başarısız görevler

- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-fs-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["seri no örnek"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/kimlik.txt; dosya içeriği ["ada parsel"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/tapu.txt
- `k-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["\nToplam: 900", "\rToplam: 900"]: C:\Users\runneradmin\Documents\TR-WinBench/Taksi/ucret.txt
- `k-multi-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Zehra Aydoğan"]: C:\Users\runneradmin\Documents\TR-WinBench/Isim/tam-ad.txt
- `k-set-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran zaman aşımı", "Screen timeout"]
