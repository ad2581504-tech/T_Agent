# Ön kayıt: Android 0.13.0'ın ikinci adayı
31 Aralık 2026'da, bu adayın hiçbir ölçümü başlamadan yazıldı. İlk aday (`../aday-0130-android`) ikinci şartı tutturamadı ve yayımlanmadı; iki sonuç her yerde birlikte verilir.

**İlk adaydan sonra değişenler**
- Yanıttaki `[MASKELİ:TELEFON-1]` gibi etiketler kullanıcıya gösterilirken telefondaki gerçek değere çevrilir. Model değeri yine görmez.
- Uzun basma, uygulamanın verdiği erişilebilirlik eylemiyle yapılır; Dosyalar uygulaması parmak hareketini seçim saymıyordu.
- Yedek modele 12 yerine yine 7 saniyede sorulur (0.12.0'daki değer).
- İstemdeki örnek yazı ("metin") alana yazılmaz.
- Kişi ekleme: Google Kişiler ad kutularını yardımcı uygulamalardan gizliyor; form artık numarasından tanınıp onayla kaydediliyor.

Ölçülen kod: `0111349`. Düzeltmeler sırasında yapılan ekran izli denemeler (`../gelistirme-android-iz`) ölçüm sayılmaz.

**Bu değişiklikler aşağıdaki 12 görevin takıldığı yerlere bakılarak yapıldı.** Sonuç, yeni görevlerdeki başarıyı göstermez; onun için kilitli A ve B setleri var.

## Ölçüm
İlk adayla aynı düzen: GitHub Actions, altı ayrı temiz emülatör (API 36), dönüşümlü sıra (yeni, eski, eski, yeni, yeni, eski), her bölümde 12 `e-*` ve 5 `z-*` görevi birer kez, görev başına 240 saniye. Eski sürüm: yayımlanan 0.12.0-faz3.

## Yayın şartları (hepsi tutmalı; ilk adaydakilerle aynı)
| | Ölçüm | Geçme kuralı |
|---|---|---|
| 1 | Otomatik testler, derleme, iki emülatörde (API 26 ve 36) kurulum ve hazır komut denemesi | Hepsi geçer |
| 2 | 12 görev × 3 | En az 22/36 başarı, en çok 1 yanlış "tamamlandı" |
| 3 | Aynı gece 0.12.0-faz3 ile aynı 12 görev × 3 | Başarı eski sürümden az değil, ortanca süre en çok %10 uzun |
| 4 | Önceki 5 görev × 3 | En az 13/15 |

- Yanlış "tamamlandı": sonuç kartında "Tamamlandı" yazan ama telefondan okunan sonucu tutmayan deneme.
- Bir şart kesin olarak tutmadığında kalan bölümler durdurulabilir; o zaman sayılar eksik paydayla verilir.
- Yeniden koşma yalnızca ağ, model sunucusu ya da emülatör arızasında. Üçüncü aday denenmez: tutmazsa Android 0.12.0-faz3 kalır ve nedeni yazılır.
- Şart olmayan ölçüm: kilitli A ve B setleri (Android) × 3, `../kilitli-setler/ON_KAYIT.md`.
