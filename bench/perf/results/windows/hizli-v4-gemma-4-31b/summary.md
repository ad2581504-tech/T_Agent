# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| gemma-4-31b | 30 | 17/30 (%57) | 10 | 5.8 | 33 | 16345 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | gemma-4-31b | 3/3 | 0 |
| files | gemma-4-31b | 0/9 | 9 |
| notepad | gemma-4-31b | 14/15 | 0 |
| settings | gemma-4-31b | 0/3 | 1 |

## Başarısız görevler

- `fs-01` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `fs-05` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-01` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `fs-05` (gemma-4-31b, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 2): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-01` (gemma-4-31b, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["Merhaba"]
- `fs-01` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-02` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya var: C:\Users\runneradmin\Documents\TR-WinBench/yeni.txt
- `fs-05` (gemma-4-31b, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (gemma-4-31b, deneme 3): ajan Failed; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
