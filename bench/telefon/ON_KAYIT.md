# Ön kayıt: gerçek telefonlarda Android 0.13.2-faz3
31 Aralık 2026'da, telefonlarda bu sürümün hiçbir denemesi yapılmadan yazıldı. Görev cümleleri ve ölçütler ilk denemeden sonra değiştirilmez; yalnızca tarihli not eklenir.

> **Not (31 Aralık, 14.15, telefonlarda hiçbir deneme yapılmadan):** Ölçüm aracı Türkçe emülatörde denenirken 0.13.1-faz3'ün Türkçe arayüzde Wi-Fi anahtarını bulamadığı görüldü. Düzeltme 0.13.2-faz3 olarak çıktı ([ölçümü](../results/aday-0132-android/SONUC.md)) ve test edilen sürüm 0.13.1'den 0.13.2'ye çevrildi. Görevler ve ölçütler aynıdır; T03 ve T04 (Wi-Fi) bu düzeltmenin dokunduğu görevlerdir.

- **Sürüm:** yayımlanan `android-v0.13.2-faz3`. Ölçümden önce dosyanın SHA-256 özeti ve telefondaki sürüm adı kaydedilir.
- **Telefonlar:** Redmi Note 13 Pro ve Redmi Note 10 Pro; bulunursa Redmi Note 14 Pro. Sistem dili Türkçe. Android ve HyperOS/MIUI sürümü kaydedilir. Bulunmayan telefon "denenmedi" yazılır, yerine başka telefon konmaz.
- **Deneme sayısı:** 14 görev, her telefonda üçer kez: telefon başına **42 deneme**. Üç tur yapılır; her turda bütün görevler tablodaki sırayla birer kez denenir.
- **Kim yapar:** telefon USB ile bilgisayara bağlıdır. `telefon_olcum.py` komutu verir, süreyi telefonun kendi kaydından okur ve ekran görüntüsü alır. Görüntüye bakıp ölçütü uygulayan, düzeltmeleri de yapan yapay zekâ aracıdır; bağımsız bir gözlemci değildir.

## Görevler
| No | Yol | Cümle (1. / 2. / 3. tur) | Olmuş sayılması için |
|---|---|---|---|
| T01 | hazır | 23:47'ye alarm kur / 23:44'e alarm kur / 23:41'e alarm kur | Telefonun sıradaki alarmı o saat |
| T02 | hazır | Feneri aç | Fener yanıyor (sistem kaydı; yoksa hızlı ayarlar görüntüsü) |
| T03 | hazır | Wi-Fi'yi kapat | Sistem kaydında Wi-Fi kapalı |
| T04 | hazır | Wi-Fi'yi aç | Sistem kaydında Wi-Fi açık |
| T05 | hazır | Telefonu titreşime al | Sistem kaydında zil modu titreşim |
| T06 | hazır | Ekran parlaklığını yüzde 50 yap | Hızlı ayarlardaki çubuk yüzde 40-60 arasında (görüntü) |
| T07 | hazır | Hesap makinesinde 125x48 işlemini yap | Hesap makinesi önde ve 6.000 görünüyor (görüntü) |
| T08 | hazır | Rehbere Ayşe Deneme adıyla 0212 000 00 17 numarasını kaydet / Fatma Deneme, … 18 / Mehmet Deneme, … 19 | Rehberde o ad ve numara var |
| T09 | hazır | Takvime cumartesi saat 15'e deneme toplantısı ekle / 16'ya / 17'ye | Takvimde o adla 2 Ocak'ta o saatte etkinlik var |
| T10 | hazır | Hava durumunu göster | Ekranda bir yerin hava durumu ya da sıcaklığı görünüyor (görüntü) |
| T11 | yapay zekâ | Ayarlarda ekran zaman asimini 2 dakika yap | Sistem kaydında 120000 ms |
| T12 | yapay zekâ | Saat uygulamasinda dunya saatlerine Tokyo ekle / Paris / Londra | Dünya saatleri listesinde o şehir var (görüntü) |
| T13 | yapay zekâ | Ayarlarda depolama sayfasina gir ve ne kadar yer dolu soyle | Depolama sayfası açıldı ve söylenen sayı sayfadaki dolu alanla aynı (en çok 1 GB fark) |
| T14 | hazır | 10 dakikalık zamanlayıcı kur | Zamanlayıcı 10 dakikadan geri sayıyor (görüntü) |

- **Yol:** "hazır" görevde uygulama kendi hazır komutunu kullanır, modele sorulmaz. T11-T13 hazır komut kalıbına uymaz. İki grup ayrı da yazılır; toplam oran tek başına yapay zekânın başarısı değildir.
- T11-T13 Türkçe harfsiz yazılıdır, çünkü USB üzerinden yazma aracı Türkçe harf yazamıyor. Hazır komutlar sınama girişinden (`CommandGate`) verilir; sesle söyleme ölçülmez.
- Bazı görevlerde saat, ad ya da şehir turdan tura değişir. Nedeni, önceki turun kaydının yeni denemeyi kolaylaştırmaması ve kullanıcının kayıtlarının silinmemesidir.
- **Cümleler nasıl seçildi:** Wi-Fi, titreşim ve parlaklık Xiaomi'de hiç denenmediği için kondu. T01, T02, T07, T09, T10 ve T14 önceki telefon ve emülatör ölçümlerinden bilinen görevlerdir. Cümlelerin "hazır" mı "yapay zekâ" mı olduğuna testten önce koddan bakıldı. Bu sırada "Deneme Kişi" adının rehbere yalnız "Deneme" diye gideceği görüldü (uygulama "kişi" sözünü addan çıkarıyor); bu, uygulamanın bilinen bir eksiği olarak yazılır ve görevde başka ad kullanılır.

## Mesaj denemesi (ayrı yazılır, 42'ye girmez)
- M01: WhatsApp'tan Aziz'e "bu bir test mesajıdır" yaz. Telefon başına en çok üç kez. Yalnızca "Aziz" kişisi, yalnızca bu metin; uygulamanın sınama kilidi açık tutulur ve onaydan önce kişi ile metin ekrandan okunur.
- WhatsApp ya da "Aziz" kişisi olmayan telefonda "denenmedi" yazılır.

## Kurallar
- **Başarı** yukarıdaki ölçütle verilir, uygulamanın sözüyle değil. Süre sınırı deneme başına 240 saniye; süresi dolan deneme başarısızdır.
- **Yanlış "tamamlandı":** sonuç kartında "Tamamlandı" yazan ama ölçütü tutmayan deneme. "Yapıldı" (uygulamanın sonucu doğrulayamadığını söylediği kart) yanlış sayılmaz, sayısı ayrıca yazılır.
- **Süre:** komutun verilmesinden uygulamanın görev hizmetinin bitmesine kadar. Onay sorusunun ekranda beklediği süre ayrıca kaydedilir ve düşülür; iki değer de saklanır. Görev, hizmetin görülemeyeceği kadar kısa sürerse uygulamanın sonuç kartında yazan saniye alınır.
- Uygulamanın onay soruları "Evet" ile yanıtlanır; önce kişi, tarih ya da eylemin istenenle aynı olduğuna bakılır. Aynı değilse "Hayır" denir ve deneme başarısızdır.
- **Yineleme** yalnızca komut telefona hiç ulaşmadıysa, USB ya da internet koptuysa, model sunucusu yanıt vermiyorsa veya arama gelip ekranı kapladıysa yapılır. İlk deneme silinmez, nedeni yazılır.
- **Sonuç:** her telefon ayrı ve toplam; başarı (Wilson %95 aralığı), yanlış "tamamlandı", ortanca süre, görev görev tablo. Geçme eşiği yok; sonuç kötü çıksa da yazılır. Önceki telefon sonucu (30 denemede 29; başka sürüm, İngilizce arayüz, başka görevler) ile birleştirilmez.
- Sonuç görüldükten sonra bu görevler için kod değiştirilmez.
- **Gizlilik:** ekran görüntüleri ve ham kayıt kişisel bilgi içerebileceği için depoya konmaz. Depoya yalnızca sonuç tablosu girer.
- **İz bırakmama:** Wi-Fi, zil, parlaklık ve ekran zaman aşımı eski değerine döndürülür. Kalan alarm, kişi, etkinlik, şehir ve zamanlayıcılar listelenir; kullanıcının izni olmadan silinmez.

## Test sırasında eklenen notlar (görevler ve ölçütler değişmedi)
- **31 Aralık, 20.25:** Redmi Note 13 Pro'da 1. turun T01-T13 denemelerinde onayları kullanıcı verdi. T14'ten başlayarak kullanıcının isteğiyle onayı ölçümü yapan (yapay zekâ aracı) verir: soruyu ekran görüntüsünden okur, istenen işle aynıysa "Evet", değilse "Hayır". Mesaj onayı kullanıcıda kalır. Onay beklemesi zaten süreden düşülür.
- **T08, 1. tur:** onay beklenirken formdaki "Kaydet"e kullanıcı bastı. Kayıt uygulamanın olmadığı için deneme başarısız yazıldı; bu, yineleme nedenleri arasında olmadığından yinelenmedi. Aynı cümle üç turdan sonra bir kez "Elif Deneme" adıyla, 42'ye katılmadan, ek deneme olarak yapılır.
- **T13, 1. tur:** ikinci onay sorusu yanıtsız kalınca görev durdu; başarısız yazıldı.
- **31 Aralık, 22.20, ikinci telefon (Redmi Note 10 Pro, Android 13, MIUI 14):** cümleler ve ölçütler aynı. Onayların hepsini kullanıcının izniyle ölçümü yapan araç verir. WhatsApp olmadığı için M01 "denenmedi". Google hesabı ve SIM yoktur; bu yüzden olmayan görevler de başarısız sayılır. 2. turdan başlayarak fener, denemeden sonra hemen kapatılır (kullanıcı istedi).
