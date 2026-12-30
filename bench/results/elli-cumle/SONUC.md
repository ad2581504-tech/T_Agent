# Sonuç: hazır komut 50 yeni cümleyi doğru anlıyor mu? (29 Aralık 2026)
Kural: `ON_KAYIT.md`. Ham çıktı (cümle sırasıyla): `windows-ilk.txt`, `android-ilk.txt`. Yapay zekâ ve ekran kullanılmadı; cümle başına 1 deneme.

| | Modele bırakıldı | Doğru komut | Yanlış komut | Wilson (%95) |
|---|---|---|---|---|
| Windows | 45 | 3 | **2/50** (%4) | 1,1–13,5 |
| Android | 42 | 6 | **2/50** (%4) | 1,1–13,5 |

**Geçti** (sınır 2/50), ama tam sınırda; aralık %5'in üstünü dışlamıyor.

Yanlış sayılanlar:
- Windows 5: "… aç, içine yarın doktor var yaz" → "içine" sözcüğü de yazılıyordu. Windows 13: Vikipedi aramasına "Savaşı'nı" eki de gidiyordu.
- Android 12: "trt haber sitesini aç" → site yerine internet araması açılıyor. Android 31: "Haritalarda evden hastaneye nasıl giderim" → hedef "Haritalarda evden hastane" oluyordu.

Doğru sayılanlardan ikisi işi bitirmez ama bunu söyler: Android 32 yalnız parlaklık ayarını açar; Android 11 adı uyan uygulama arar, bulamazsa modele bırakır.

**Düzeltme sonrası (aynı cümleler, artık görülmüş):** Windows 5 ve 13, Android 31 düzeltildi: Windows 0/50, Android 1/50. Bu ikinci sayı ilk sonucun yerine geçmez.
Modele bırakılan cümlelerin sonunda doğru yapılıp yapılmadığı bu ölçümde görülmez.
