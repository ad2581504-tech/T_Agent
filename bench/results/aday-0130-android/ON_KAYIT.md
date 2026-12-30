# Ön kayıt: Android 0.13.0 adayının ölçümleri
29 Aralık 2026'da, koşulardan önce yazıldı. Ortam: Android 16 (API 36) emülatörü, İngilizce arayüz (`deney-android.yml`). Ölçülen APK'nın özeti ve commit'i her işin `run.txt` dosyasında yazar. Bütün sonuçlar "emülatör" diye verilir; telefon sonucu değildir.

## Yayın şartları (hepsi tutmalı)
| | Ölçüm | Geçme kuralı |
|---|---|---|
| 1 | Otomatik testler, derleme, iki emülatörde (API 26 ve 36) kurulum ve hazır komut denemesi | Hepsi geçer |
| 2 | Yalnızca yapay zekâ ile yapılan aynı 12 görev × 3 (`zeka_gorevleri.py`, `e-*`) | En az 22/36 başarı (0.12.0: 22/36), en çok 1 yanlış "tamamlandı" (0.12.0: 0) |
| 3 | Aynı gece 0.12.0-faz3 ile aynı 12 görev × 3 | Başarı eski sürümden az değil, ortanca süre en çok %10 uzun (27 Aralık'ta 60,5 sn) |
| 4 | Önceki 5 görev × 3 (`z-*`) | En az 13/15 (0.12.0: 14/15) |

Rapordaki hedef (12 görevde en az %90, yani 33/36) yayın şartı değildir; tutup tutmadığı ayrıca yazılır.

## Şart olmayan ölçüm
Kilitli A ve B setleri (Android) × 3, kurallar `../kilitli-setler/ON_KAYIT.md`. Eski sürümde ölçülmedi.

## Kurallar ve sınırlar
- Yeniden koşma yalnızca ağ, model sunucusu ya da emülatör arızasında; ilk kayıt silinmez. En iyi koşu seçilmez.
- 12 görev düzeltmeler yapılırken görülmüştü. Düzeltmeler uygulamanın genel davranışındadır ama sonuç "yeni görevde başarı" diye yazılmaz.
- Google Messages'ta SMS gönderme düğmesine basma, gerçek WhatsApp ve gerçek kişilere mesaj denenmez.

**Ek, 30 Aralık 19.30 (hiçbir ölçüm başlamadan):** ölçülen APK `635993b`; o günden beri `android/` klasöründe değişiklik yok. Üç tekrar tek emülatörde art arda değil, altı ayrı taze emülatörde dönüşümlü koşar: aday, eski, eski, aday, aday, eski (her biri 12 `e-*` ve 5 `z-*` görev, birer kez). Neden: model sunucusunun hızı saat içinde değişiyor; Windows'ta aynı kodun iki bölümü 4,6 ve 8,3 sn ortanca verdi. Görevler, tekrar sayısı ve eşikler aynıdır.
