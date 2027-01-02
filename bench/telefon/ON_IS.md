# Ön kayıt: on günlük iş, elle ve asistanla
31 Aralık 2026'da, hiçbir deneme yapılmadan yazıldı. Amaç: aynı işi elle yapmakla asistana söylemek arasındaki süre ve dokunuş farkını görmek.

**Neyi göstermez:** Telefonu iyi bilen bir ekip üyesi yapar. Sonuç yaşlı bir kullanıcının ne kadar kazanacağını göstermez. Tek kişi ve tek deneme olduğu için küçük farklara anlam verilmez.

- **Telefon ve sürüm:** telefon ölçümündeki ilk telefon (Redmi Note 13 Pro), Türkçe sistem dili, Android 0.13.2-faz3. Telefon ölçümü bittikten sonra yapılır.
- **Düzen:** on iş, her biri bir kez elle ve bir kez asistanla. Hep aynı yöntem ikinci olursa alışma onu hızlı gösterir; bu yüzden **tek numaralı işler önce elle, çift numaralılar önce asistanla** yapılır.
- **Başlangıç:** ana ekran. Ne yapılacağı önceden okunur, düşünme süresi sayılmaz. Asistan yönteminde T-Agent'ı açmak da süreye ve dokunuşa girer.
- **Süre:** kişi ses kısma tuşuna basınca başlar, işin bittiğini ekranda görünce yine ses kısma tuşuna basar. Saat, telefonun tuş kaydından okunur.
- **Dokunuş:** iki basış arasında parmağın ekrana değme sayısı, telefonun dokunmatik kaydından okunur. Klavyedeki her harf ve kaydırma da sayılır. Asistanın kendi yaptığı dokunuşlar bu kayda düşmez.
- **Asistana söyleme:** mikrofonla, sesli. Yanlış anlaşılırsa kişi yeniden söyler ya da yazar; bu süre ve dokunuş da sayılır. Asistanın onay sorularına kişi basar.
- **Üst sınır:** 180 saniye. Aşan ya da sonucu yanlış olan iş "olmadı" yazılır.

| No | İş | Elle bitmiş sayılması | Asistana söylenecek cümle |
|---|---|---|---|
| 1 | Yarın 07.30'a alarm | Alarm listesinde 07.30 açık | Yarın sabah yedi buçuğa alarm kur |
| 2 | 10 dakikalık zamanlayıcı | Geri sayım başladı | On dakikalık zamanlayıcı kur |
| 3 | Feneri açma | Fener yanıyor | Feneri aç |
| 4 | Wi-Fi'yi kapatıp yeniden açma | Kapandı ve yeniden açıldı | Wi-Fi'yi kapat, sonra Wi-Fi'yi aç (iki komut) |
| 5 | Parlaklığı yarıya getirme | Çubuk ortada | Ekran parlaklığını yüzde 50 yap |
| 6 | 125 × 48 | Ekranda 6.000 | Hesap makinesinde 125 çarpı 48 işlemini yap |
| 7 | Rehbere "Zeynep Deneme", 0212 000 00 20 | Kişi kayıtlı | Rehbere Zeynep Deneme adıyla 0212 000 00 20 numarasını kaydet |
| 8 | Takvime 2 Ocak 18.00 "deneme buluşması" | Etkinlik kayıtlı | Takvime cumartesi saat 18'e deneme buluşması ekle |
| 9 | Hava durumuna bakma | Bugünün sıcaklığı görünüyor | Hava durumunu göster |
| 10 | "ekmek ve süt al" notu | Not kayıtlı | Not al: ekmek ve süt al |

- İki yöntem arasında alarm, zamanlayıcı, fener ve parlaklık başlangıç durumuna döndürülür. 7, 8 ve 10. işlerde ikinci kayıt ayrı bir kayıttır.
- 10. iş: Notlar uygulamasında kişisel not ya da şifre görünüyorsa iş yapılmaz, "denenmedi" yazılır.
- **Yineleme** yalnızca arama gelmesi, USB kopması ya da tuş kaydının okunamaması durumunda; ilk deneme kayıtta kalır.
- **Sonuç:** iş iş süre, dokunuş ve "oldu mu"; iki yöntemin ortancaları ve kaç işte hangisinin daha hızlı olduğu. **Asistanın yavaş kaldığı ya da yapamadığı işler de yazılır.** Ölçülen şey bir kişinin tek denemesidir; istatistiksel anlamlılık iddia edilmez.
- Ekran görüntüleri depoya konmaz.

**Not (31 Aralık, 21.17, hiçbir iş yapılmadan):** Ne yapılacağını bilgisayarda açılan pencere sırayla söyler (`telefon_olcum.py onis`); düzen, cümleler ve ölçütler aynıdır. "Oldu mu" sorusunu işi yapan kişi yanıtlar, sonra ekran görüntüsüyle karşılaştırılır.

**Not (31 Aralık, 21.24, kurala ek):** Kişi işlere başladıktan sonra baştan başlamak istedi; nedeni, tuşta ya da yanıtta değil, işin kendisinde yanlış yapmasıydı (kendi sözü). Yukarıdaki yineleme nedenleri arasında kişinin hatası yoktu; bu, sonradan eklenen bir izindir. Yeniden başlatma **bir kezdir** ve on işin hepsi baştan yapılır, iş seçilmez. İlk başlangıcın kaydı silinmez; ne kadar ilerlediği sonuçta ayrıca yazılır. İkinci başlangıçta kişi bazı işleri bir kez yapmış olarak başlar; bu da sınır olarak belirtilir.

**İlk başlangıçta olan (sonuca katılmaz):** Yalnız 1. işin "elle" ölçümü yapıldı: 117,0 sn, 4 dokunuş, kişinin yanıtı "oldu". Görüntüye göre iş elle değil T-Agent'a yaptırılmıştı; T-Agent 25 adımda bitiremeyip "Yapılamadı" dedi ve 07.30 alarmı kurulmadı. Yani bu kayıtta asistanın bir başarısızlığı da vardır. Hangi cümlenin söylendiği kayıtlı değildir.
