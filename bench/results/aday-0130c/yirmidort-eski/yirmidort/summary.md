# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 72 | 60/72 (%83) | 8 | 5.0 | 33 | 17634 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 6/6 | 0 |
| calculator | deepseek-v4.1-flash | 9/12 | 3 |
| files | deepseek-v4.1-flash | 18/21 | 2 |
| multi_app | deepseek-v4.1-flash | 12/12 | 0 |
| notepad | deepseek-v4.1-flash | 10/15 | 2 |
| settings | deepseek-v4.1-flash | 5/6 | 1 |

## Başarısız görevler

- `k-fs-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["seri no örnek"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/kimlik.txt; dosya içeriği ["ada parsel"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/tapu.txt
- `k-fs-06` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["iki"]: C:\Users\runneradmin\Documents\TR-WinBench/Konser/hicaz canlı kayıt.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Muzik2/hicaz canlı kayıt.txt
- `k-calc-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["10368"]
- `k-calc-03` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["106,68", "106.68"]
- `k-np-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Kapıcı: 0 (212) 000 00 11"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt; dosya içeriği ["Eczane: 0 (212) 000 00 25"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt
- `k-np-04` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-fs-04` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["seri no örnek"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/kimlik.txt; dosya içeriği ["ada parsel"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/tapu.txt
- `k-calc-03` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: CalculatorApp penceresinde ["106,68", "106.68"]
- `k-set-01` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Cihaz ekle", "Add device", "Yazıcı veya tarayıcı ekle", "Add a printer"]
- `k-np-02` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Nermin: 0 (212) 000 00 17", "Nermin:  0 (212) 000 00 17"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt
- `k-np-04` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-np-05` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Önce tramvay durağına yürü.\r\nMavi tramvay gelince bin.\r\nSon durakta tramvay değiştir.", "Önce tramvay durağına yürü.\nMavi tramvay gelince bin.\nSon durakta tramvay değiştir.", "Önce tramvay durağına yürü.\rMavi tramvay gelince bin.\rSon durakta tramvay değiştir."]: C:\Users\runneradmin\Documents\TR-WinBench/Yol/tarif.txt
