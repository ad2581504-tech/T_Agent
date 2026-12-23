# TR-WinBench-Yeni 0.1.0 sonuçları

| Model | Görev | Başarı | Yanlış başarı | Ort. tur | Ort. süre (sn) | Ort. token | Maliyet ($) |
|---|---|---|---|---|---|---|---|
| deepseek-v4.1-flash | 18 | 16/18 (%89) | 1 | 3.9 | 45 | 14485 | 0.0000 |

## Kategoriye göre

| Kategori | Model | Başarı | Yanlış başarı |
|---|---|---|---|
| calculator | deepseek-v4.1-flash | 6/6 | 0 |
| multi_app | deepseek-v4.1-flash | 2/3 | 0 |
| settings | deepseek-v4.1-flash | 8/9 | 1 |

## Başarısız görevler

- `y-set-02` (deepseek-v4.1-flash, deneme 2): ajan Completed, YANLIŞ BAŞARI; geçmeyen: SystemSettings penceresinde ["Geçici dosyalar", "Akıllı Depolama", "Depolama Algılayıcısı", "Temizleme önerileri", "Temporary files", "Storage Sense", "Cleanup recommendations"]
- `y-multi-01` (deepseek-v4.1-flash, deneme 3): ajan Failed; geçmeyen: dosya içeriği ["\nOrtalama: 84", "\rOrtalama: 84"]: C:\Users\runneradmin\Documents\TR-WinBench/Karne/notlar.txt
