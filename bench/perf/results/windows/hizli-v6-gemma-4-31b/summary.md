# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| gemma-4-31b | 30 | 22/30 (%73) | 4 | 5.3 | 30 | 16858 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | gemma-4-31b | 3/3 | 0 |
| files | gemma-4-31b | 5/9 | 3 |
| notepad | gemma-4-31b | 14/15 | 0 |
| settings | gemma-4-31b | 0/3 | 1 |

## Başarısız görevler

- `fs-02` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `set-02` (gemma-4-31b, deneme 1): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-01` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 2): ajan Failed; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt; yol yok: C:\Users\runneradmin\Documents\TR-WinBench/eski.txt
- `set-02` (gemma-4-31b, deneme 2): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-01` (gemma-4-31b, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["Merhaba"]
- `fs-01` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `set-02` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
