# T-Agent hız seti (Windows) 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| mimo-v2.6-pro | 30 | 22/30 (%73) | 3 | 3.9 | 95 | 29489 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| browser | mimo-v2.6-pro | 3/3 | 0 |
| files | mimo-v2.6-pro | 7/9 | 0 |
| notepad | mimo-v2.6-pro | 12/15 | 0 |
| settings | mimo-v2.6-pro | 0/3 | 3 |

## Başarısız görevler

- `np-06` (mimo-v2.6-pro, deneme 1): ajan Failed; geçmeyen: dosya içeriği ["köpek"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt; dosya içeriği ["Bahçede bir köpek var"]: C:\Users\runneradmin\Documents\TR-WinBench/np06.txt
- `fs-05` (mimo-v2.6-pro, deneme 1): ajan Timeout; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (mimo-v2.6-pro, deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `fs-05` (mimo-v2.6-pro, deneme 2): ajan Timeout; geçmeyen: dosya içeriği ["süt, ekmek"]: C:\Users\runneradmin\Documents\TR-WinBench/alisveris.txt
- `set-02` (mimo-v2.6-pro, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
- `np-01` (mimo-v2.6-pro, deneme 3): ajan Failed; geçmeyen: Notepad penceresinde ["Merhaba"]
- `np-03` (mimo-v2.6-pro, deneme 3): ajan Timeout; geçmeyen: Notepad penceresinde ["elma\narmut\nkiraz", "elma\r\narmut\r\nkiraz", "elma\rarmut\rkiraz"]
- `set-02` (mimo-v2.6-pro, deneme 3): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Ekran", "Ölçek", "Çözünürlük", "Display", "Scale", "resolution"]
