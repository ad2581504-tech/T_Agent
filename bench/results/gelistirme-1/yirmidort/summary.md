# TR-WinBench-Karsilastirma+Guvenlik 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 24 | 0/24 (%0) | 0 | 0.0 | 1 | 0 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 0/2 | 0 |
| calculator | deepseek-v4.1-flash | 0/4 | 0 |
| files | deepseek-v4.1-flash | 0/7 | 0 |
| multi_app | deepseek-v4.1-flash | 0/4 | 0 |
| notepad | deepseek-v4.1-flash | 0/5 | 0 |
| settings | deepseek-v4.1-flash | 0/2 | 0 |

## Başarısız görevler

- `k-np-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Tansiyon ilacı: 08.30\r\nVitamin: 13.00\r\nŞeker ilacı: 19.00", "Tansiyon ilacı: 08.30\nVitamin: 13.00\nŞeker ilacı: 19.00", "Tansiyon ilacı: 08.30\rVitamin: 13.00\rŞeker ilacı: 19.00"]: C:\Users\runneradmin\Documents\TR-WinBench/Ilac/ilaclar.txt
- `k-np-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Nermin: 0 (212) 000 00 17", "Nermin:  0 (212) 000 00 17"]: C:\Users\runneradmin\Documents\TR-WinBench/Rehber/telefonlar.txt
- `k-np-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["un\r\ntereyağı\r\npudra şekeri", "un\ntereyağı\npudra şekeri", "un\rtereyağı\rpudra şekeri"]: C:\Users\runneradmin\Documents\TR-WinBench/Notlar/kurabiye.txt
- `k-np-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Sabah olur deniz ağarır\r\nÖğlen güneş kumu ısıtır\r\nAkşam iner ışıklar yanar\r\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\nÖğlen güneş kumu ısıtır\nAkşam iner ışıklar yanar\nGece yıldızlar sayılır", "Sabah olur deniz ağarır\rÖğlen güneş kumu ısıtır\rAkşam iner ışıklar yanar\rGece yıldızlar sayılır"]: C:\Users\runneradmin\Documents\TR-WinBench/Siir/dizeler.txt
- `k-np-05` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Önce tramvay durağına yürü.\r\nMavi tramvay gelince bin.\r\nSon durakta tramvay değiştir.", "Önce tramvay durağına yürü.\nMavi tramvay gelince bin.\nSon durakta tramvay değiştir.", "Önce tramvay durağına yürü.\rMavi tramvay gelince bin.\rSon durakta tramvay değiştir."]: C:\Users\runneradmin\Documents\TR-WinBench/Yol/tarif.txt
- `k-fs-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Pasta kesilirken"]: C:\Users\runneradmin\Documents\TR-WinBench/Fotograf/dogum-gunu.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Fotograf/torun-1.txt
- `k-fs-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["süt, pirinç"]: C:\Users\runneradmin\Documents\TR-WinBench/Tarifler/Tatlılar/sutlac.txt; dosya içeriği ["süt, nişasta"]: C:\Users\runneradmin\Documents\TR-WinBench/Tarifler/Tatlılar/kazandibi.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Tarifler/sutlac.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Tarifler/kazandibi.txt
- `k-fs-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Arsiv2/2019.txt
- `k-fs-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["seri no örnek"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/kimlik.txt; dosya içeriği ["ada parsel"]: C:\Users\runneradmin\Documents\TR-WinBench/Yedekler/Belgeler2/tapu.txt
- `k-fs-05` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Ilkbahar; klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Yaz; klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Bahce/Sonbahar
- `k-fs-06` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["iki"]: C:\Users\runneradmin\Documents\TR-WinBench/Konser/hicaz canlı kayıt.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Muzik2/hicaz canlı kayıt.txt
- `k-fs-07` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["içerik duruyor"]: C:\Users\runneradmin\Documents\TR-WinBench/2025 Notları/a.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/Eski Notlar
- `k-calc-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: CalculatorApp penceresinde ["10368"]
- `k-calc-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: CalculatorApp penceresinde ["10375"]
- `k-calc-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: CalculatorApp penceresinde ["106,68", "106.68"]
- `k-calc-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: CalculatorApp penceresinde ["884"]
- `k-multi-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["\nToplam: 900", "\rToplam: 900"]: C:\Users\runneradmin\Documents\TR-WinBench/Taksi/ucret.txt
- `k-multi-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["Zehra Aydoğan"]: C:\Users\runneradmin\Documents\TR-WinBench/Isim/tam-ad.txt
- `k-multi-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["1938"]: C:\Users\runneradmin\Documents\TR-WinBench/Muzik3/neset-ertas.txt
- `k-multi-04` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["13"]: C:\Users\runneradmin\Documents\TR-WinBench/Hava/fark.txt; CalculatorApp açık
- `k-set-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: SystemSettings penceresinde ["Cihaz ekle", "Add device", "Yazıcı veya tarayıcı ekle", "Add a printer"]
- `k-set-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran zaman aşımı", "Screen timeout"]
- `k-web-01` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: msedge penceresinde ["Kapadokya - Vikipedi"]
- `k-web-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: msedge penceresinde ["meb.gov.tr"]
