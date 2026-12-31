# Sonuç: Android 0.13.0'ın ikinci adayı (`0111349`)
Kurallar: `ON_KAYIT.md`. 31 Aralık 2026, koşu 52863695589. Ham kayıt: `aday-1..3`, `eski-1..3`.

**Karar: dört şart da tuttu; Android 0.13.0-faz3 olarak yayımlanır.** İlk aday kalmıştı (`../aday-0130-android`: 15/24, 2 yanlış "tamamlandı"); iki sonuç birlikte verilir.

| | Yeni aday | 0.12.0-faz3, aynı gece | Şart |
|---|---|---|---|
| 12 yeni görev × 3 | **33/36** (%91,7; aralık 78,2-97,1) | 25/36 (%69,4; aralık 53,1-82,0) | en az 22, eskiden az değil: tuttu |
| Yanlış "tamamlandı" | **0** | 0 | en çok 1: tuttu |
| Ortanca süre | **29,0 sn** | 42,5 sn | en çok %10 uzun: tuttu |
| Önceki 5 görev × 3 | 15/15 | 15/15 | en az 13: tuttu |
| Testler, derleme, API 26 ve 36 | geçti | | tuttu |

## Bu sonuç nasıl okunmalı
- **Artış yeni hazır komutlardan geliyor, yapay zekânın iyileşmesinden değil.** Yapay zekâyla yapılan yedi görevde iki sürüm de 21/21; ortanca 38 ve 40 sn. Fark; kişi ekleme (3/3, eski 1/3), alarm değiştirme (3/3, eski 0/3) ve dosya silmeden (3/3, eski 0/3). Alarm kapatma ikisinde de 3/3, yeni sürümde 7 sn.
- Düzeltmeler bu 12 görevin takıldığı yerlere bakılarak yapıldı. Sayı, yeni görevlerdeki başarıyı göstermez; onun için kilitli A ve B setleri var.
- Aralıklar Wilson %95'tir ve denemeleri bağımsız sayar; aynı görevin tekrarları bağımsız olmadığından gerçek belirsizlik daha büyüktür.
- Tek emülatör türü (Android 16, İngilizce arayüz); telefon sonucu değildir.

## Kalan kusurlar
- **Konum izni kapatma 0/3** (eski 0/3): Android 16 izin düğmelerini yardımcı uygulamalara kapatıyor. Uygulama sayfayı açar, son dokunuşu kullanıcıya bırakır.
- **Yaptığı işi söyleyemiyor:** başarılı 33 denemenin 9'unda (yazı boyutu, kişi ekleme, kişi silme; üçer kez) iş olmuştu, kart "Tamamlandı" demedi. Eski sürümde 25'in 7'si.
