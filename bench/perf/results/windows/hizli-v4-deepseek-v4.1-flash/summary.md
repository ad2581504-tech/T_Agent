# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 30 | 22/30 (%73) | 6 | 5.9 | 35 | 13666 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | deepseek-v4.1-flash | 3/3 | 0 |
| files | deepseek-v4.1-flash | 4/9 | 3 |
| notepad | deepseek-v4.1-flash | 15/15 | 0 |
| settings | deepseek-v4.1-flash | 0/3 | 3 |

## Başarısız görevler

- `fs-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `set-02` (deepseek-v4.1-flash, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-02` (deepseek-v4.1-flash, deneme 2): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `set-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-01` (deepseek-v4.1-flash, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (deepseek-v4.1-flash, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (deepseek-v4.1-flash, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
