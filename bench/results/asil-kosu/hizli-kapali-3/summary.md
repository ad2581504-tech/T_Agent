# TR-WinBench 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash (hızlı komut kapalı) | 10 | 8/10 (%80) | 1 | 4.9 | 43 | 13829 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| quick | deepseek-v4.1-flash (hızlı komut kapalı) | 8/10 | 1 |

## Başarısız görevler

- `q-02` (deepseek-v4.1-flash (hızlı komut kapalı), deneme 1): ajan Timeout; geçmeyen: CalculatorApp açık
- `q-04` (deepseek-v4.1-flash (hızlı komut kapalı), deneme 1): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings açık
