# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| gemma-4-31b | 30 | 15/30 (%50) | 12 | 6.9 | 37 | 20514 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | gemma-4-31b | 3/3 | 0 |
| files | gemma-4-31b | 0/9 | 7 |
| notepad | gemma-4-31b | 12/15 | 2 |
| settings | gemma-4-31b | 0/3 | 3 |

## Başarısız görevler

- `np-05` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `fs-01` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `fs-05` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-04` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: Notepad penceresinde ["Toplantı notlarıTamam", "Toplantı notları Tamam", "Toplantı notları\nTamam", "Toplantı notları\rTamam"]
- `np-05` (gemma-4-31b, deneme 2): ajan Failed; geçmeyen: dosya içeriği ["Rapor taslağı"]: C:\Users\runneradmin\Documents\TR-WinBench/rapor.txt
- `fs-01` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 2): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `fs-05` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-01` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `fs-05` (gemma-4-31b, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
