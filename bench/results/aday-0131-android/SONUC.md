# Android 0.13.1 adayı: sonuç
Koşu [52901477812](https://github.com/ad2581504-tech/T_Agent/actions/runs/52901477812), kod `1533555`, 31 Aralık 2026, GitHub Actions, Android 16 emülatörü (İngilizce arayüz), her bölüm ayrı temiz emülatörde. Kurallar koşudan önce yazıldı: `ON_KAYIT.md`. Yeniden koşulan bölüm yok.

**Süre şartı tutmadı (%11,6 uzun; sınır %10). Aday kural gereği kendiliğinden yayımlanmadı.** Öteki şartlar tuttu. Sonuç kullanıcıya soruldu; aynı gün onun kararıyla 0.13.1-faz3 olarak yayımlandı.

| Şart | Yeni (0.13.1 adayı) | Eski (0.13.0-faz3) | Kural |
|---|---|---|---|
| 1. Testler, derleme, API 26 ve 36 kurulum | geçti (iş akışı 52894478200) | | tuttu |
| 2. 12 görev × 3, başarı | **33/36** (%78,2-97,1) | 33/36 (%78,2-97,1) | tuttu |
| 2. Yanlış "tamamlandı" | 0 | 0 | tuttu |
| 2. Ortanca süre | **24,0 sn** | 21,5 sn | **tutmadı: %11,6 uzun** |
| 3. Önceki 5 görev × 3 | 15/15 | 15/15 | tuttu |
| 4. Kilitli A seti × 3 | **29/30** (%83,3-99,4), 1 yanlış, ortanca 3,0 sn | 12/30 (%24,6-57,7), 4 yanlış, 3,0 sn | tuttu |
| 4. Kilitli B seti × 3 | **29/30** (%83,3-99,4), 1 yanlış, ortanca 3,0 sn | 12/30 (%24,6-57,7), 3 yanlış, 10,5 sn | tuttu |
| 4. A-A09 ve B-A01 çıkarılınca | A 26/27, B 27/27 | A 12/27, B 12/27 | tuttu |

Kilitli setlerin eski sürüm sütunu aynı günün daha erken bir koşusudur (52882930533); yan yana değildir.

## Bu sayılar neyi göstermez
- **29/30, yeni görevlerdeki başarı değildir.** Düzeltmeler bu görevlerde takılınan yerlere bakılarak yapıldı. Sürümün görmediği işlerdeki ilk sonuç 12/30 ve 12/30'dur; o sonuç yerinde durur.
- Artışın altı denemesi (şarj yüzdesi) deneme düzeninden gelir: yeni sürüm şarjı, denemenin değiştirdiği yerden okur. Gerçek telefonda iki sürüm de aynı değeri söyler.
- Artış yeni hazır komutlardan gelir (60 denemenin 51'i), yapay zekânın iyileşmesinden değil. Görevler başka sözlerle söylenirse oran düşebilir.
- Telefonda denenmedi. Ayar sayfaları Xiaomi'de farklıdır.

## Süre neden uzadı
İki sürüm 36 denemede neredeyse aynı sayıda yapay zekâ çağrısı yaptı (189 ve 192), ama çağrı başına yanıt yeni sürümün bölümlerinde ortalama 2,2 sn, eskininkilerde 1,7 sn sürdü; yavaş yanıt yüzünden yedek modele 19 ve 10 kez soruldu. Toplam fark (yaklaşık 100 sn) deneme başına 2,8 sn eder. Bu, farkın model sunucusundan geldiğini **düşündürür ama kanıtlamaz**. Kural değiştirilmedi, ölçüm yinelenmedi.

## Başarısız denemeler
- **e-konum-1 (iki sürümde de 0/3):** "Chrome'un konum iznini kapat". Android başka bir uygulamanın izin düğmesine dokunmasına izin vermiyor; iki sürüm de sayfayı açıp son dokunuşu kullanıcıya bıraktı ve bunu söyledi.
- **A-A10/3 alarm listesi, yanlış "tamamlandı":** liste ekrandaydı, denetimin aradığı 08.00 alarmı listede yoktu. 0.13.0 ölçümünde de bir kez oldu.
- **B-A01/3 "Spor" alarmı, yanlış "tamamlandı":** telefon "Alarm set for 21 hours and 31 minutes" dedi ve sıradaki alarm 07.30 göründü, ama birkaç saniye sonra açılan listede bu alarm yoktu. Alarmın silinip silinmediği ya da listenin geç mi yenilendiği belirlenemedi; başarısız sayıldı.
