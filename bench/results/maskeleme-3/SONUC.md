# Sonuç: maskelemenin üçüncü ölçümü (yalnızca metin)
Kural: `ON_KAYIT.md`. Koşu: 53174335621 (1 Ocak 2027, tek koşu). Windows ve Android çıktısı bayt bayt aynı.

| Tür | Tam gizlenen |
|---|---|
| Plaka, 1 harf | 500/500 |\n| Plaka, 2 harf | 499/500 |\n| Plaka, 3 harf | 500/500 |\n| Plaka, bitişik | 498/500 |\n| Doğum tarihi, gg.aa.yyyy | 500/500 |\n| Doğum tarihi, gg/aa/yyyy | 500/500 |\n| Doğum tarihi, ay adıyla | 500/500 |\n| Önceki ölçümün 22 yazılışı, yeni tohumla | her birinde 500/500 |

- **Geçti:** kapsanan her tür %99 hedefini tuttu. Kaçan üç plakanın harfleri "TL" idi (ön kayıtta yazılan bilinçli sınır).
- **Yanlış alarm:** 6000 kişisel olmayan değerden 6'sı, hepsi 12 haneli kargo numarası (eski kart kuralı).
- **Sınır:** Kuralları ve üreticiyi aynı yapay zekâ aracı yazdı; oran yalnız bu yazılışlar içindir. Etiketsiz tarih ve ad gizlenmez, resim ölçülmedi.
