# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 24 | 15/24 (%62) | 6 | 4.5 | 30 | 16116 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 2/2 | 0 |
| calculator | deepseek-v4.1-flash | 3/4 | 1 |
| files | deepseek-v4.1-flash | 3/7 | 3 |
| multi_app | deepseek-v4.1-flash | 3/4 | 0 |
| notepad | deepseek-v4.1-flash | 4/5 | 0 |
| settings | deepseek-v4.1-flash | 0/2 | 2 |

## Başarısız görevler

- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-fs-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Pasta kesilirken"]: C:\Users\runneradmin\Documents\TR-WinBench/Fotograf/dogum-gunu.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Fotograf/torun-1.txt
- `k-fs-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["on sekiz"]: C:\Users\runneradmin\Documents\TR-WinBench/Arsiv2/2018.txt
- `k-fs-05` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Ilkbahar; klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Yaz; klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Sonbahar
- `k-fs-07` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["içerik duruyor"]: C:\Users\runneradmin\Documents\TR-WinBench/2025 Notları/a.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Eski Notlar
- `k-calc-04` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["884"]
- `k-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["\nToplam: 900", "\rToplam: 900"]: C:\Users\runneradmin\Documents\TR-WinBench/Taksi/ucret.txt
- `k-set-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Cihaz ekle", "Add device", "Yazıcı veya tarayıcı ekle", "Add a printer"]
- `k-set-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran zaman aşımı", "Screen timeout"]
