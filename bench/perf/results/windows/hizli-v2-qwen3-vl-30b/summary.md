# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| qwen3-vl-30b | 30 | 7/30 (%23) | 16 | 9.7 | 46 | 18846 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | qwen3-vl-30b | 3/3 | 0 |
| files | qwen3-vl-30b | 0/9 | 8 |
| notepad | qwen3-vl-30b | 4/15 | 6 |
| settings | qwen3-vl-30b | 0/3 | 2 |

## Başarısız görevler

- `np-03` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `np-06` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["köpek"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt; dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `fs-01` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (qwen3-vl-30b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-03` (qwen3-vl-30b, deneme 2): ajan Failed; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `np-04` (qwen3-vl-30b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `np-05` (qwen3-vl-30b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `np-06` (qwen3-vl-30b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `fs-01` (qwen3-vl-30b, deneme 2): ajan Failed; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (qwen3-vl-30b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (qwen3-vl-30b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (qwen3-vl-30b, deneme 2): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-01` (qwen3-vl-30b, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["Merhaba"]
- `np-03` (qwen3-vl-30b, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `np-04` (qwen3-vl-30b, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `np-05` (qwen3-vl-30b, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `np-06` (qwen3-vl-30b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `fs-01` (qwen3-vl-30b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (qwen3-vl-30b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (qwen3-vl-30b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (qwen3-vl-30b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
