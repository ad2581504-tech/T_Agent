# Sonuç: maskelemenin ikinci ölçümü
Kural: `ON_KAYIT.md`. Kod: 94f5532. Ham kayıt: `veri.jsonl.gz`, `cikti.txt`, `windows-ozet.json`, `android-ozet.json`; not: `NOT.md`.

## Metin (29 Aralık 2026)
15.500 uydurma cümle, 1 koşu. Windows ve Android kodunun çıktısı bayt bayt aynı.

| Tür | Tam gizlenen | %95 Wilson |
|---|---|---|
| T.C. kimlik no; IBAN (2 yazılış); kart (3); e-posta; cep telefonu (6); servis anahtarı; parola | her birinde 500/500 | 99,2–100 |
| **Yeni:** sabit telefon (2 yazılış), adres (4), etiketli ad soyad | her birinde 500/500 | 99,2–100 |
| Etiketsiz ad soyad, doğum tarihi, plaka (kapsam dışı) | 0/500 | 0–0,8 |

- Yanlış alarm: 3.000 kişisel olmayan sayıdan 10'u (%0,3), hepsi 12 haneli kargo numarası. Hedef %5'in altıydı.
- **Geçti:** kapsanan 22 yazılışın hepsi %99 hedefini tuttu.
- **Sınır:** Kuralları ve veri üreticisini aynı yapay zekâ aracı yazdı. Oran yalnız bu yazılışlar için geçerlidir; "Ayşe Hanım yarın gelecek"
  gibi etiketsiz bir ad gizlenmez.
