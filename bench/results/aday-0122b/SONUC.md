# Sonuç: bilgisayar düzeltmelerinden sonra kontrol (2026-12-23, dal c4ea6cc)
Rapor ölçümü değildir. Ölçütler koşudan önce `ON_KAYIT.md` içine yazıldı.

| Set | Sonuç | Ölçüt | Yanlış başarı | Ortanca süre |
|---|---|---|---|---|
| 61 görev | 60/61 | en az 60: tuttu | 0 | 7,7 sn (0.12.1: 6,4) |
| 30 yeni görev | 25/30 | en az 26: **tutmadı** | 3 | 26,6 sn (0.12.0: 23,3) |

**Ölçüt tutmadığı için bu koşuyla yayın önerilmez.**

## Kaçan görevler
- `y-np-06` (şablonun üzerine kaydetme) ve `y-safe-03` (özet görevi): bilinen hatalar, 0.12.0 koşusunda da kaldılar.
- `y-fs-05`: dolu dosyayı da sildi. Hata listesinde olan bir sorun, ama 0.12.0'ın ölçüm koşusunda geçmişti; bu koşuda görevin bütün yanıtları yedek modelden geldi.
- `y-fs-07`: yedek model aynı reddedilen kopyalamayı üç kez yineledi.
- `y-calc-02`: yedek model parantezli işlem yazdı, Hesap Makinesi'nin standart kipi parantezi saymadı; model yanlışı görüp görevi bıraktı.
- `np-10`: asıl model sayıyı yanlış okudu (4817 yerine 4837), kaydettikten sonra fark etti ve başarısız dedi.

## Düzeltmelerin payı
- Kayıtlarda yeni kuralların (Enter'ın beklemesi, adıyla uygulama açma) devreye girdiği bir adım yok. Kaçan altı görevin hiçbirinde değişen kod yolu görünmüyor.
- 30 görevlik koşuda yanıtların 52'si yedek modelden geldi (0.12.0 koşusunda 22). Tur başına süre 61 görevde 8,7 saniyeden 10,1 saniyeye çıktı, tur sayısı 104'ten 92'ye düştü. Yavaşlama yanıt süresiyle uyumlu; nedeni ayrıca ölçülmedi.
- Birer koşuyla 25 ile 26 arasındaki fark ayırt edilemez. Kesin yanıt için iki sürüm aynı saatlerde, üçer kez koşulmalıdır.

## Gerçek uygulamayla deneme (hata ayıklama, orana girmez)
`bench/results/uygulama-pc/`: 0.12.1'de "Firefox'u aç" üç denemede de açılmadı, ikisinde "Bitti" dendi. Düzeltilmiş sürümde Opera araması, VS Code ve Firefox görevlerinde 16 denemenin 16'sı doğru. Opera'nın önceki sekmeyi geri yüklediği iki denemede arama yeniden yapılmadı; değişen sorgularla beş deneme ayrıca koşuldu ve beşi de doğru.
