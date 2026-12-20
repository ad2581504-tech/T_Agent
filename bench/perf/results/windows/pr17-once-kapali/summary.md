# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| mimo-v2.6-pro | 30 | 25/30 (%83) | 4 | 4.8 | 67 | 33374 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | mimo-v2.6-pro | 3/3 | 0 |
| files | mimo-v2.6-pro | 7/9 | 1 |
| notepad | mimo-v2.6-pro | 15/15 | 0 |
| settings | mimo-v2.6-pro | 0/3 | 3 |

## Başarısız görevler

- `set-02` (mimo-v2.6-pro, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `set-02` (mimo-v2.6-pro, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-01` (mimo-v2.6-pro, deneme 3): ajan Timeout; geçmeyen: klasör var: C:\Users\runneradmin\Documents\TR-WinBench/Rapor
- `fs-05` (mimo-v2.6-pro, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (mimo-v2.6-pro, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
