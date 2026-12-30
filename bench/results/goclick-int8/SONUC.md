# Sonuç: sıkıştırılmış GoClick-TR (29 Aralık 2026)
Kural: `ON_KAYIT.md`. Model paketi `model-goclick-tr-r2` (sha256 `49184660…`), kod ba496a9, GitHub koşusu 52606808209, Linux işlemci.
Ham kayıt: `tam.jsonl`, `uygulama-960.jsonl`, `cikti.txt`. 400 örnek × 1 koşu; ekran açılamayan örnek yok.

| Model ve görüntü | Doğru | %95 Wilson | Ortanca süre |
|---|---|---|---|
| Sıkıştırılmamış, tam boyut (önceki ölçüm) | 168/400, %42,0 | 37,3–46,9 | örnek başına ortalama 4,4 sn |
| **Sıkıştırılmış (INT8), tam boyut** | **174/400, %43,5** | 38,7–48,4 | 1,3 sn |
| Sıkıştırılmış, uygulamanın gönderdiği 960 piksel JPEG | 160/400, %40,0 | 35,3–44,9 | 1,3 sn |

- **Geçti:** sıkıştırılmış model, sıkıştırılmamışın 3 puandan fazla altında değil.
- Eşleştirilmiş McNemar: sıkıştırılmamış modelin kaydı yalnız ilk 200 yanlışı tuttuğu için karşılaştırma ilk 342 örnekte yapılabildi
  (142 ve 149 doğru; yalnız biri doğru: 2 ve 9; p = 0,065). Fark gösterilememiştir; "sıkıştırma doğruluğu artırdı" denemez.
- **Küçültme zarar veriyor:** aynı modelde 960 piksele indirmek 400 örnekte 18 doğruyu kaybettirip 4'ünü kazandırdı (−3,5 puan, p = 0,004).
  Bunun üzerine uygulama kodu, yerel modele tam boyutlu ekranı verecek biçimde değiştirildi.
- "Yanlış başarı" bu ölçümde tanımlı değildir: model yalnız bir nokta söyler. Süreler farklı makinelerde ölçüldü, birbirine oranlanmaz.
