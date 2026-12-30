# Android: bir kez görülen donma (30 Aralık 2026)

e1d011d derlemesinin API 36 emülatör denemesinde (koşu 52675071633) "Hesap makinesinde 125x8 işlemini yap" komutu verilirken ekranda "T-Agent isn't responding" çıktı ve görev 60 saniyede bitmedi. Yığın izi alınmamıştı.

Hata arandı, başarı oranı değildir, yapay zekâ kullanılmadı. Aynı uygulama her seferinde kapatılıp yeniden açılarak komut verildi:

| Deneme | Soğuk açılış | Donma |
|---|---|---|
| [`../donma-api36/aday`](../donma-api36/aday) (üç hazır komut) | 45 | 0 |
| [`aday`](aday), [`aday-2`](aday-2) (derleme denemesinin kendi betiği) | 122 | 0 |

**Neden bulunamadı; kusur açıktır.** Betik artık başarısız görevde donma izini kaydeder, bir daha görülürse nedeni ondan okunur.
`aday` ve `aday-2`'de "alarm" satırları "oldu: false" görünür: alarm kurulmuş ve sistemden doğrulanmıştır, betik yalnız Saat uygulamasının önde kalmasını beklemektedir.
