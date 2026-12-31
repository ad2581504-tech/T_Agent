# Telefon ölçümünü yapanın yönergesi
Kurallar `ON_KAYIT.md` ve `ON_IS.md`'dedir; önce ikisini de oku. Burada yalnız sıra var. Bilgisayarda çalışan araç: `telefon_olcum.py` (Python 3.8+, ek paket yok).

## 0. Bir kez, bilgisayarda
1. Boş bir klasör aç (`T-Agent Telefon Testi`), içine bu klasördeki `.py` ve `.md` dosyalarını ve ölçülecek sürümün APK'sını yayın sayfasından indir. APK'nın SHA-256 özetini yayın sayfasındaki özetle karşılaştır, yaz.
2. `adb version`, `python --version`. Python yoksa bilgisayara bir şey kurmadan önce kullanıcıya sor.
3. `python telefon_olcum.py sinama` "sınama geçti" demeli.

## 1. Her telefonun başında (5-10 dk)
1. `adb devices`: "unauthorized" ise kullanıcı telefondaki izin penceresine basar. Birden çok telefon bağlıysa `SERI` ortam değişkenini ver.
2. `adb install -r …apk`. Uygulama ilk kez kuruluyorsa kurulum sorularını ve erişilebilirlik iznini **kullanıcı kendisi** yanıtlar.
3. `python telefon_olcum.py bilgi`: "DUR" satırı varsa o düzelmeden başlama. Bu komut ekran zaman aşımını 10 dakika yapar, sonda geri döner.
4. `python telefon_olcum.py ekran`: görüntüden yazı kutusunun ortasını (KX, KY) oku. `yaz T13 1 KX KY` ile gönder düğmesinin yerini (GX, GY) oku. Klavye kapalıyken ve açıkken yer değişir; gönder düğmesi klavye açıkken okunur. Yazı otomatik düzeltilmişse klavyenin düzeltmesini kullanıcı kapatır. Bu yazıyı `dene` ile T13'ün sırasında kullanma, sırası gelince yeniden yaz.

## 2. Üç tur
Her turda sırayla T01 … T14:
- Hazır görev: `dene T01 1`. Yapay zekâ görevi (T11, T12, T13): `yaz T11 1 KX KY`, görüntüde yazı aynen doğruysa `dene T11 1 GX GY`.
- "ONAY" yazınca telefondaki soruyu kullanıcı okur, istenen kişi, numara, tarih ya da eylemse "Evet, yap"a, değilse "Hayır"a basar. Başka hiçbir yere dokunmaz. Düğmenin yeri sorudan soruya değiştiği için otomatik basılmaz. Bekleme süresi sonuçtan düşülür. Sonradan `…-onay1.png` görüntüsüne de bakılır.
- Bitince `…-bitis.png`, varsa `…-kanit.png`, ve `…-kart.png` dosyalarına bak, hemen karar yaz: `sonuc T01 1 basarili tamamlandi 2 "varsa not"`. Kart sözcüğü kartın başlığıdır (Tamamlandı / Yapıldı / diğer hepsi `olmadi`), sayı kartta yazan saniyedir.
- Kart önceki görevin kartıysa komut ulaşmamıştır: `--yinele` ile bir kez daha, neden nota yazılır.

T03'te Wi-Fi kapanır; yapay zekâ görevlerinden önce T04 ile açılır. T04 başarısızsa `adb shell svc wifi enable` ile aç, nota yaz.

## 3. Mesaj (M01), telefonda WhatsApp ve "Aziz" varsa
`dene M01 1`. Onay görüntüsünde kişi **Aziz**, metin **bu bir test mesajıdır** değilse "Hayır". En çok üç kez.

## 4. Telefonun sonunda
1. `ozet`, sonra `geri`. `geri`nin yazdığı değerler ilk değerlerle aynı mı bak.
2. Kalan kayıtları kullanıcıya listele, izni olmadan silme.

## 5. On iş (yalnız ilk telefon, kullanıcı yapar)
Her iş için sırayla: ekrana ne yapacağını yaz, `is N elle` ya da `is N asistan` çalıştır, kullanıcı ses kısma tuşuna basar, işi yapar, yine basar; `issonuc N elle oldu`. Tek numaralı işte önce elle, çift numaralıda önce asistan. İki yöntem arasında başlangıç durumuna döndür.

## Yapma
- Telefonda `uiautomator` çalıştırma (T-Agent'ın yardımcı hizmetini susturur). T-Agent'ı ya da Saat uygulamasını zorla durdurma (kullanıcının alarmları düşer).
- Notlar uygulamasındaki gizli klasörü açma. Aziz dışında kimseye mesaj yok.
- Ekran görüntülerini ve `kayit-*` klasörünü depoya koyma ya da başka yere yükleme; yalnız `ozet` çıktısı paylaşılır.
- Görev cümlesini, ölçütü ya da uygulamayı değiştirme.
