# Gerçek telefonda Android 0.13.2-faz3: sonuç
31 Aralık 2026, 20.05-21.00 (TSİ). Kurallar, görev cümleleri ve test sırasında eklenen notlar: [`ON_KAYIT.md`](ON_KAYIT.md). Kurallar testten önce yazıldı.

Bu dosya ilk telefonun sonucudur. İkinci telefon ve iki telefonun toplamı: [`SONUC_NOTE10PRO.md`](SONUC_NOTE10PRO.md) (25/42; toplam 60/84).

- **Telefon:** Redmi Note 13 Pro, Android 16, HyperOS 3. Sistem dili Türkçe (tr-TR).
- **Uygulama:** yayımlanan `android-v0.13.2-faz3` (SHA-256 `87584252…9e61f7`).
- **Ham kayıt:** ekran görüntüleri kişisel bilgi içerebildiği için depoda değildir; ölçümün yapıldığı bilgisayarda durur. Her denemenin sayıları: [`denemeler-note13pro.csv`](denemeler-note13pro.csv).

| 14 görev × 3 | Başarı | %95 aralık (Wilson) | Yanlış "tamamlandı" | "Yapıldı" | Ortanca süre |
|---|---|---|---|---|---|
| **Toplam** | **35/42 (%83,3)** | 69,4-91,7 | 0 | 7 | 2,75 sn |
| Hazır komut (11 görev) | 31/33 (%93,9) | 80,4-98,3 | 0 | 7 | 2,2 sn |
| Yapay zekâ (3 görev) | 4/9 (%44,4) | 18,9-73,3 | 0 | 0 | 52,0 sn |

Turlar: 11/14, 12/14, 12/14. Yinelenen deneme yok. Aynı görevin üç denemesi birbirinden bağımsız sayılmaz; aralıklar bu yüzden olduğundan dar olabilir.

| Görev | Olan | Süre, sn (1. / 2. / 3. tur) |
|---|---|---|
| T01 alarm | 3/3 | 10,2 / 6,7 / 8,1 |
| T02 fener | 3/3 | 0 / 0 / 0* |
| T03 Wi-Fi kapat | 3/3 | 3,4 / 4,1 / 2,3 |
| T04 Wi-Fi aç | 3/3 | 3,1 / 2,7 / 2,8 |
| T05 titreşim | 3/3 | 0 / 0 / 0* |
| T06 parlaklık | 3/3 | 1,9 / 1,7 / 1,9 |
| T07 hesap makinesi | 3/3 | 2,8 / 2,2 / 2,2 |
| T08 rehbere kişi | 1/3 | 7,4 / 7,6 / 2,4 |
| T09 takvim | 3/3 | 4,2 / 2,7 / 3,0 |
| T10 hava durumu | 3/3 | 0 / 0 / 0* |
| T11 ekran zaman aşımı (yapay zekâ) | 0/3 | 139,2 / 113,6 / 53,0 |
| T12 dünya saati (yapay zekâ) | 3/3 | 32,8 / 43,4 / 46,4 |
| T13 depolama (yapay zekâ) | 1/3 | 24,1 / 52,0 / 93,7 |
| T14 zamanlayıcı | 3/3 | 0 / 0 / 0* |

*Bir saniyeden kısa; süre sonuç kartından alındı, kart tam saniye yazar. Bu 12 deneme ortancayı düşürür. Onay sorusunun beklediği süre düşülmüştür.

## Olmayan yedi deneme
- **Uygulamanın kendi hatası (4):** T11'in üçü (ayarı bulamadı; üçüncüsünde ilgisiz bir uygulamaya girdi ve orada izin istedi, "Hayır" denince durdu) ve T13'ün 3. turu (sayfaya ulaşamadı).
- **Denemeye dışarıdan etki (3):** T08 1. turda formdaki "Kaydet"e kullanıcı bastı; T13 1. turda onay sorusu yanıtsız kaldı; T08 2. turda onay için açılan bildirim paneli formu örttü. Üçü de kural gereği **başarısız sayıldı** ve yinelenmedi.
- 42'ye katılmayan ek deneme: aynı rehber cümlesi "Elif Deneme" adıyla bir kez yapıldı, oldu (2,6 sn).

## Mesaj denemesi (M01, 42'ye katılmaz)
- **1. deneme (31 Aralık, saat 21.16 sonrası): başarısız.** WhatsApp sohbeti açılmadı; uygulama onay sormadan durdu ve "Hiçbir şey gönderilmedi" dedi. 0 kişiye 0 mesaj, 13,0 sn, yanlış "tamamlandı" yok.
- Nedeni doğrulanmadı. Telefonun sahibi WhatsApp'ındaki bir sorunu kendisi giderdiğini söyledi.
- **2. deneme (21.42): başarılı.** Bir onay sorusu çıktı, kişi ile metin doğruydu, onayı telefonun sahibi verdi. 1 kişiye 1 mesaj gitti; sohbette iletildi işareti göründü. 4,5 sn (3,2 sn onay süresiyle 7,7 sn).
- **Toplam: 2 denemede 1 başarı, 1 kişiye 1 mesaj, yanlış "tamamlandı" 0.** Mesaj gittiği için üçüncü deneme yapılmadı.

## Sınırlar
- 1. turda (T14 dışında) onayları kullanıcı, sonra ölçümü yapan yapay zekâ aracı verdi. Kararları da aynı araç, ekran görüntüsüne ve telefonun kaydına bakarak verdi; bağımsız gözlemci yoktu.
- T01'de ölçüm aracının otomatik kanıtı üç turda da "yok" dedi: Xiaomi Saat, asıl alarmdan önceye kendi kayıtlarını ekliyor. Alarm saati sistem kaydından elle doğrulandı ve "oldu" yazıldı.
- T07'nin 2. ve 3. turu başlarken hesap makinesinde önceki turun 6.000 sonucu duruyordu; bu iki denemede ekrandaki sayı tek başına yeni bir hesabı kanıtlamaz.
- Komutlar sesle değil, sınama girişiyle ya da yazarak verildi.
- Bu dosyadaki sayılar tek telefonundur. Önceki telefon testiyle (30 denemede 29; başka sürüm, İngilizce arayüz, başka görevler) birleştirilmez ve kıyaslanmaz.

## Testte görülen eksikler
- Rehber onayı yalnız birkaç saniyelik bildirimde çıkıyor; kaybolunca ekranda uygulamanın "Kaydet" düğmesi kalıyor ve kullanıcıyı yanıltıyor.
- Ekran zaman aşımı, HyperOS'un ayar sayfasında bulunamıyor.

On günlük işin elle ve T-Agent ile karşılaştırması: [`SONUC_ON_IS.md`](SONUC_ON_IS.md).
