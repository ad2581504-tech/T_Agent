# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash (hızlı komut kapalı) | 10 | 7/10 (%70) | 1 | 4.0 | 35 | 10675 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| quick | deepseek-v4.1-flash (hızlı komut kapalı) | 7/10 | 1 |

## Başarısız görevler

- `q-04` (deepseek-v4.1-flash (hızlı komut kapalı), deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings açık
- `q-06` (deepseek-v4.1-flash (hızlı komut kapalı), deneme 1): ajan Failed; geçmeyen: SystemSettings penceresinde ["Bluetooth"]
- `q-08` (deepseek-v4.1-flash (hızlı komut kapalı), deneme 1): ajan Timeout; geçmeyen: Notepad penceresinde ["Merhaba TÜBİTAK"]
