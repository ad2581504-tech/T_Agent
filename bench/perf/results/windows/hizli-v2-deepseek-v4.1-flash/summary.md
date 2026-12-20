# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 30 | 15/30 (%50) | 8 | 10.7 | 60 | 20399 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 3/3 | 0 |
| files | deepseek-v4.1-flash | 1/9 | 4 |
| notepad | deepseek-v4.1-flash | 11/15 | 1 |
| settings | deepseek-v4.1-flash | 0/3 | 3 |

## Başarısız görevler

- `np-03` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `fs-01` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (deepseek-v4.1-flash, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-03` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `np-05` (deepseek-v4.1-flash, deneme 2): ajan Failed; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `fs-01` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-05` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `fs-02` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (deepseek-v4.1-flash, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
