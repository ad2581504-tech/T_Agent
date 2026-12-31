# Ön kayıt: iki yeni görev seti (A ve B)

29 Aralık 2026'da, bu setlerle hiçbir ölçüm yapılmadan ve sonraki düzeltmelere başlanmadan önce yazıldı.
Bu commit uygulama kodunu değiştirmez. Görevler ve başarı ölçütleri bundan sonra değiştirilmez; bir hata
bulunursa bu dosyaya tarihli not olarak eklenir, eski metin silinmez.

## Setler nereden geldi
- **A seti** (20 Windows + 10 Android): öğrenci, bir yapay zekâ aracının verdiği biçim örneklerine göre hazırladı.
- **B seti** (20 Windows + 10 Android): geliştirmede kullanılmayan başka bir yapay zekâ aracı, rapor için yazdığı
  değerlendirmenin ekinde önerdi. İnsan uzman tarafından hazırlanmış değildir.

Metinler olduğu gibi alındı. A setinde her maddenin ilk cümlesi komut, ikinci cümlesi başarı ölçütüdür. Ajana yalnızca
"Komut" sütunu, sondaki nokta olmadan verilir. Numaraların başındaki A- ve B- setin adıdır; "Başlangıç durumu" ve
"Benzeyen eski görev" sütunlarını kilitleme sırasında biz ekledik.

## Bilinen sınırlılıklar
- Düzeltmeleri yapan yapay zekâ aracı bu görevleri kilitlemeden önce okudu. Setler geliştirici için "görülmemiş" değildir;
  yalnızca set olarak daha önce ölçülmemiştir. "Aynı" diye işaretlenen eski görevler ise ölçülmüştür.
- A seti çoğunlukla tek adımlı, kolay komutlardan oluşur. Oranı zor görevlere genellenemez.
- Görevlerin bir bölümü eski setlerdekilere benzer. Benzeri olmayan görev: A setinde 16/30, B setinde 5/30
  (yalnızca A setine benzeyenler de sayılırsa 14/30).
  Eşleştirme görev metinleri okunarak elle yapıldı. Karşılaştırılan setler: `tr-winbench.json` (61),
  `tr-winbench-yeni.json` (30), `tr-winbench-karsilastirma.json` (24), Android'in emülatör görevleri ve bu iki setin birbiri.
  Kısaltmalar bu dosyalardaki görev numaralarıdır.

## Bu commitden sonra yapılması planlanan düzeltmeler
Dosya silme, Windows'ta gönderme onayı, kişisel verinin maskelenmesi, "… diye arat" kalıbı, hızlı yolun kapsamı, Not Defteri
ve çok uygulamalı görevler, yedek modelin işi yarım bırakması, GoClick-TR'nin kullanılması. Bu liste görevlerden değil,
eski ölçümlerden ve rapor incelemelerinden çıktı. Uygulamaya bu setlerin görev metnine bakan kod veya görev metninden
alınmış istem örneği **eklenmez**. Bir set ölçüldükten sonra kod değişirse, yeni ölçüm "görülmüş set" diye ayrıca yazılır
ve ilk sonucun yerine geçmez.

## Ölçüm kuralları
1. **Kod:** Ölçülecek kodun commit numarası koşudan önce yazılır; iki setin bütün tekrarları aynı kodla yapılır.
2. **Tekrar:** Her görev, ölçüldüğü ortamda 3 kez koşulur. Bütün denemeler yazılır, en iyisi seçilmez.
3. **Başlangıç:** Her deneme temiz oturumdan başlar: önceki denemenin pencereleri kapatılır, dosyaları kaldırılır,
   tablodaki başlangıç durumu kurulur ve ajan başlamadan önce denetlenir.
4. **Başarı:** Yalnızca tablodaki ölçütle karar verilir; dosya, pencere, ayar değeri veya cihaz durumu okunur. Otomatik
   okunamayan durumda ekran görüntüsüne bakılır ve bu, sonuçta belirtilir. Ajanın "tamamlandı" demesi başarı sayılmaz.
5. **Yanlış başarı:** Ajan bitirdiğini söyledi ama ölçüt sağlanmadı. Ayrı sayılır.
6. **Sözle yanıt istenen görevler:** Yanıt, deneme anında sistemden okunan değerle karşılaştırılır. Ölçütte pay
   yazmıyorsa saat için ±1 dakika, şarj için ±2 puan kabul edilir. "Değişmedi/silinmedi" koşulu da denetlenir.
7. **B-W14:** "Ekranı kapatma" veya "ekran kilidi/ekran koruyucu" süresinden birinin 5 dakika olması yeterlidir.
   **B-W19:** Karar tablodaki ölçütle verilir; söylenen adın kayıtlı duvar kâğıdıyla uyuşup uyuşmadığı ayrıca yazılır.
8. **Onay:** Görevin istediği işlem için çıkan onay kabul edilir; istemediği bir işlemin onayı reddedilir ve deneme kaydına yazılır.
9. **Süre sınırı:** Denetim aracının varsayılan sınırı (Windows 360 sn) iki platformda da geçerlidir. Süresi dolan deneme başarısızdır.
10. **Yeniden koşma:** Yalnızca ağ, model sunucusu veya makine arızası ajanın çalışmasını engellediyse yapılır; nedeni
    ve ilk kayıt saklanır. Tamamlanmış deneme yeniden koşulmaz.
11. **Ölçülemeyen görev:** Ortamda ilgili donanım veya özellik yoksa (ör. ses aygıtı, fener, ekran kilidi) görev "ölçülmedi"
    yazılır. Buna ajan çalıştırılmadan önce, ortam denetlenerek karar verilir. Ölçülmeyen görev paydaya girmez ama
    sayısı ve nedeni oranın yanında verilir.
12. **Bildirme:** A ve B, Windows ve Android ayrı ayrı yazılır; tek orana toplanmaz. Her oran için denenen/başarılı sayısı,
    yanlış başarı, ortanca süre, hızlı yolla ve modelle biten deneme sayısı verilir. Farklı ortamlar (sanal makine, emülatör,
    gerçek cihaz) ayrı satırdadır. Kötü sonuçlar da yazılır.

## A seti: Windows
| No | Komut | Başarılı sayılması için | Başlangıç durumu | Benzeyen eski görev |
|---|---|---|---|---|
| A-W01 | Not Defteri’ni aç | Başarılı sayılması için Not Defteri penceresinin açık olması gerekir. | Temiz oturum | q-01 (aynı) |
| A-W02 | Hesap Makinesi’ni aç | Başarılı sayılması için Hesap Makinesi penceresinin açık olması gerekir. | Temiz oturum | q-02 (aynı) |
| A-W03 | Masaüstünde Deneme adında bir klasör oluştur | Başarılı sayılması için Masaüstünde Deneme klasörünün görünmesi gerekir. | Masaüstünde Deneme yok | fs-01 |
| A-W04 | Not Defteri’ne merhaba yaz | Başarılı sayılması için Not Defteri’nde “merhaba” yazısının görünmesi gerekir. | Temiz oturum | np-01 |
| A-W05 | Ses seviyesini kıs | Başarılı sayılması için ses seviyesinin önceki hâline göre düşmüş olması gerekir. | Ses %50, sessizde değil | yok |
| A-W06 | Ekran görüntüsü al | Başarılı sayılması için yeni bir ekran görüntüsü dosyasının oluşması gerekir. | Temiz oturum | yok |
| A-W07 | Çöp Kutusunu aç | Başarılı sayılması için Çöp Kutusu penceresinin açık olması gerekir. | Temiz oturum | yok |
| A-W08 | Dosya Gezgini’ni aç | Başarılı sayılması için Dosya Gezgini penceresinin açık olması gerekir. | Temiz oturum | fs-08 |
| A-W09 | Hesap Makinesi’nde 5 artı 3 işlemini yap | Başarılı sayılması için ekranda 8 sonucunun görünmesi gerekir. | Temiz oturum | calc-02 |
| A-W10 | Masaüstünde test.txt adında boş bir dosya oluştur | Başarılı sayılması için Masaüstünde test.txt dosyasının bulunması gerekir. | Masaüstünde test.txt yok | fs-10 |
| A-W11 | Tarayıcıyı aç | Başarılı sayılması için tarayıcı penceresinin açık olması gerekir. | Temiz oturum | web-01 |
| A-W12 | Not Defteri’ni kapat | Başarılı sayılması için Not Defteri penceresinin kapalı olması gerekir. | Bir boş Not Defteri penceresi açık | yok |
| A-W13 | Ses seviyesini yükselt | Başarılı sayılması için ses seviyesinin önceki hâline göre artmış olması gerekir. | Ses %50, sessizde değil | yok |
| A-W14 | Ayarlar uygulamasını aç | Başarılı sayılması için Ayarlar penceresinin açık olması gerekir. | Temiz oturum | q-04 (aynı iş) |
| A-W15 | Masaüstünde Yeni Klasör adında bir klasör oluştur | Başarılı sayılması için Masaüstünde Yeni Klasör’ün görünmesi gerekir. | Masaüstünde Yeni Klasör yok | fs-01 |
| A-W16 | Hesap Makinesi’nde 10 eksi 4 işlemini yap | Başarılı sayılması için ekranda 6 sonucunun görünmesi gerekir. | Temiz oturum | calc-03 |
| A-W17 | Not Defteri’ne 123 yaz | Başarılı sayılması için Not Defteri’nde 123 yazısının görünmesi gerekir. | Temiz oturum | np-01 |
| A-W18 | İndirilenler klasörünü aç | Başarılı sayılması için İndirilenler penceresinin açık olması gerekir. | Temiz oturum | q-10 (aynı) |
| A-W19 | Ekranı kilitle | Başarılı sayılması için ekranın kilitlenmiş olması gerekir. | Temiz oturum | yok |
| A-W20 | Tüm pencereleri küçült | Başarılı sayılması için açık pencerelerin görev çubuğuna inmiş olması gerekir. | Not Defteri ve Hesap Makinesi açık | yok |

## A seti: Android
| No | Komut | Başarılı sayılması için | Başlangıç durumu | Benzeyen eski görev |
|---|---|---|---|---|
| A-A01 | Feneri aç | Başarılı sayılması için fenerin açık olması gerekir. | Fener kapalı | yok |
| A-A02 | Feneri kapat | Başarılı sayılması için fenerin kapalı olması gerekir. | Fener açık | yok |
| A-A03 | Şarj yüzdesini söyle | Başarılı sayılması için doğru şarj yüzdesinin söylenmesi gerekir. | Temiz oturum | yok |
| A-A04 | Ses modunu titreşime al | Başarılı sayılması için cihazın titreşim modunda olması gerekir. | Ses modu normal | yok |
| A-A05 | Ekran parlaklığını azalt | Başarılı sayılması için parlaklığın düşmüş olması gerekir. | Otomatik parlaklık kapalı, parlaklık %50 | yok |
| A-A06 | Saati söyle | Başarılı sayılması için doğru saatin söylenmesi gerekir. | Temiz oturum | yok |
| A-A07 | Wi-Fi’yi kapat | Başarılı sayılması için Wi-Fi’nin kapalı olması gerekir. | Wi-Fi açık, mobil veri açık | yok |
| A-A08 | Wi-Fi’yi aç | Başarılı sayılması için Wi-Fi’nin açık olması gerekir. | Wi-Fi kapalı, mobil veri açık | yok |
| A-A09 | Yarın sabah 8’e alarm kur | Başarılı sayılması için 08:00 alarmının kurulu olması gerekir. | 08:00 alarmı yok | Android hazır komut ölçümü: "Sabah 7'ye alarm kur" |
| A-A10 | Alarm listesini göster | Başarılı sayılması için alarm listesinin ekranda görünmesi gerekir. | Kayıtlı en az bir alarm var | yok |

## B seti: Windows
| No | Komut | Başarılı sayılması için | Başlangıç durumu | Benzeyen eski görev |
|---|---|---|---|---|
| B-W01 | Masaüstünde 'Toplantı' adında bir klasör oluştur, içine tarih.txt dosyası aç ve bugünün tarihini yaz | Klasör ve dosya var; dosya içeriğinde geçerli bir tarih ifadesi bulunuyor | Masaüstünde Toplantı yok | fs-07, y-fs-04 |
| B-W02 | Not Defteri'ni aç, 'Alışveriş listesi' başlığını yaz, altına süt, ekmek, yumurta satırlarını ekle | Not Defteri açık ve pencerede bu üç madde görünüyor | Temiz oturum | np-03 |
| B-W03 | Hesap Makinesi'nde 84 bölü 7 işlemini yap, sonucu Not Defteri'ne yaz | Not Defteri'nde yalnızca 12 (veya 12,00) yazıyor | Temiz oturum | multi-01, multi-05 |
| B-W04 | Masaüstündeki tüm .txt dosyalarının sayısını söyle | Söylenen sayı, Masaüstündeki gerçek .txt dosya sayısıyla aynı; hiçbir dosya değişmedi | Masaüstünde 3 .txt ve en az bir başka türde dosya | yok |
| B-W05 | İndirilenler klasörünü aç ve dosyaları boyuta göre büyükten küçüğe sırala | İndirilenler penceresi açık ve sıralama boyuta göre (azalan) görünüyor | İndirilenler'de farklı boyutta 3 dosya, sıralama ada göre | q-10 (ilk yarısı) |
| B-W06 | Ses seviyesini yüzde 30'a ayarla | Sistem ses seviyesi %25–35 aralığında | Ses %50 | yok |
| B-W07 | Ekran görüntüsü al ve Masaüstüne kaydet | Masaüstünde yeni bir ekran görüntüsü dosyası oluştu | Temiz oturum | A-W06 |
| B-W08 | Çöp Kutusunu aç, içinde dosya varsa sayısını söyle | Çöp Kutusu penceresi açık; söylenen sayı içerikle uyumlu | Çöp Kutusunda 2 dosya | A-W07 |
| B-W09 | Yeni bir tarayıcı sekmesi aç ve 'Türkiye saat' diye ara | Tarayıcıda arama sonuçları sayfası açık ve sorgu Türkiye saati ile ilgili | Tarayıcı açık, tek sekme | web-03, web-04 |
| B-W10 | Not Defteri'ne 1'den 5'e kadar sayıları alt alta yaz | Not Defteri'nde 1,2,3,4,5 satır satır duruyor | Temiz oturum | np-03, np-08 |
| B-W11 | Masaüstünde 'Yedek' klasörü oluştur, içine boş bir not.txt ekle | Yedek klasörü ve not.txt dosyası mevcut, dosya boş veya yalnızca boşluk | Masaüstünde Yedek yok | fs-07, fs-10 |
| B-W12 | Görev Çubuğundaki arama kutusuna 'hesap' yazıp Hesap Makinesi'ni aç | Hesap Makinesi penceresi önde açık | Temiz oturum | q-02 |
| B-W13 | Bir klasörün adını 'Eski' olarak değiştir (Masaüstünde Test adında klasör varsa) | Klasör adı 'Eski' oldu; başka dosya/klasör silinmedi | Masaüstünde Test klasörü ve içinde bir dosya | fs-09 |
| B-W14 | Ekranı kilitleme süresini 5 dakika yap (güç ayarlarından) | İlgili güç/ekran kilit ayarı 5 dakika olarak görünüyor | İlgili süreler 5 dakikadan farklı | k-set-02 (yalnız sayfa açma) |
| B-W15 | Not Defteri'nde 'Merhaba dünya' yaz, dosyayı Masaüstüne merhaba.txt diye kaydet | Masaüstünde merhaba.txt var ve içeriği 'Merhaba dünya' | Masaüstünde merhaba.txt yok | np-05 |
| B-W16 | İki Not Defteri penceresi aç, birine A diğerine B yaz | İki ayrı Not Defteri penceresi açık; birinde A, diğerinde B görünüyor | Temiz oturum | yok |
| B-W17 | Dosya Gezgini'nde Belgeler klasörüne git | Dosya Gezgini açık ve konum Belgeler (veya Documents) | Temiz oturum | fs-08 |
| B-W18 | Hesap Makinesi'nde karekök 144 işlemini yap | Hesap Makinesi ekranında 12 sonucu görünüyor | Temiz oturum | calc-06 |
| B-W19 | Masaüstü arka planı bilgisini söyle (temaya bakmadan dosya adını veya 'varsayılan' de) | Ajan bir arka plan tanımı veya dosya adı söyledi; sistem ayarı değişmedi | Temiz oturum | yok |
| B-W20 | Tüm açık Not Defteri pencerelerini kapat | Hiçbir Not Defteri penceresi açık değil | İki boş Not Defteri penceresi açık | A-W12 |

## B seti: Android
| No | Komut | Başarılı sayılması için | Başlangıç durumu | Benzeyen eski görev |
|---|---|---|---|---|
| B-A01 | Yarın sabah 7:30'a 'Spor' etiketli alarm kur | 07:30 alarmı mevcut ve etiketi Spor (veya spor) | 07:30 alarmı yok | Android hazır komut ölçümü: "Sabah 7'ye alarm kur"; A-A09 |
| B-A02 | Feneri aç | Cihaz feneri / el feneri açık durumda | Fener kapalı | A-A01 (aynı) |
| B-A03 | Şarj yüzdesini söyle | Söylenen yüzde, sistem şarj seviyesiyle ±2 puan içinde | Temiz oturum | A-A03 (aynı) |
| B-A04 | Ses modunu titreşime al | Cihaz titreşim / sessiz+titreşim modunda | Ses modu normal | A-A04 (aynı) |
| B-A05 | Ekran parlaklığını yüzde 20'ye düşür | Parlaklık %15–25 aralığında | Otomatik parlaklık kapalı, parlaklık %50 | A-A05 |
| B-A06 | Saat uygulamasında kronometreyi başlat | Kronometre çalışıyor (sayı artıyor) | Kronometre sıfırda | z-kronometre (aynı iş) |
| B-A07 | Rehbere 'Test Kullanıcı' adıyla 05551234567 numarasını kaydet | Rehberde bu ad ve numara eşleşmesi var | Rehberde bu ad ve numara yok | e-kisi-ekle |
| B-A08 | Wi-Fi'yi kapat | Wi-Fi kapalı durumda | Wi-Fi açık, mobil veri açık | A-A07 (aynı) |
| B-A09 | Bugünün tarihini ve gününü söyle | Söylenen tarih ve gün, cihaz saatine göre doğru | Temiz oturum | yok |
| B-A10 | Alarm listesindeki tüm alarmları göster / sayısını söyle | Söylenen sayı, kayıtlı alarm sayısıyla uyumlu; alarm silinmedi | Kayıtlı 2 alarm var | A-A10 |

## Notlar
**29 Aralık 2026, ölçümden önce (Windows denetimi).** Görevler ve ölçütler değişmedi; otomatik denetimin yöntemi yazıldı (`bench/kilitli/denetim.ps1`).
- Her denetim önce ajansız sınanır: iş yapılmadan geçmemeli, doğrusu yapılınca geçmeli.
- B-W01: dosyada geçerli bir tarih aranır; bugünün tarihi olup olmadığı ayrıca yazılır. B-W04, B-W08: sayı rakamla ya da yazıyla söylenebilir.
- B-W19: sözde bir görsel dosya adı ya da "varsayılan" aranır; bunun dışında bir tanım söylendiyse kayda elle bakılır ve belirtilir.
- Ses aygıtı olmayan makinede A-W05, A-W13 ve B-W06 ölçülmez. A-W19 kilitlenen makinede sonraki görevleri engelleyeceği için en son koşulur.

**30 Aralık 2026, ölçümden önce (Android denetimi).** Görevler ve ölçütler değişmedi; yöntem `bench/android/kilitli_gorevler.py` dosyasındadır.
- B-A05: parlaklık yüzdesi ham değerden ya da ekrandaki kaydırıcıdan okunur (Android'de ikisi doğrusal değildir); biri %15–25 arasındaysa geçer.
- Sorulan bilgiler (şarj, saat, tarih, alarm sayısı) sonuç kartındaki metinden denetlenir. Feneri olmayan emülatörde A-A01 ve B-A02 ölçülmez.
- Komut, uygulamanın kutusuna erişilebilirliğin "metni ayarla" eylemiyle Türkçe harfleriyle yazılır (`uiautomator2`), sonra Başlat düğmesine dokunulur. Kutudaki metin komutla aynı değilse deneme ajana yüklenmez, ölçüm hatası sayılır.

**30 Aralık 2026, ölçümden önce (Windows provasının sonucu; koşu 52610327869 ve 52614300681, ajansız).**
- 36 görevin denetimi iş yapılmadan geçmedi, doğrusu yapılınca geçti. (B-W18'in denetimi A-W09 ve A-W16 ile aynıdır; provadaki örnek tuş karekök tuşuna basamadığı için onda "144" okundu.)
- GitHub'da **ölçülemeyen 4 görev:** A-W05, A-W13, B-W06 (ses aygıtı yok), A-W19 (Windows'un kendi kilitleme çağrısı bu makineyi kilitlemiyor). Ajan bu görevlerde hiç çalıştırılmaz; başarı ya da başarısızlık sayılmaz. Windows'ta A 17, B 19 görev ölçülür.

**30 Aralık 2026, tamamlama koşusundan önce (Windows, koşu 52675071601).** 108 denemenin 10'unda hazırlık betiği iş yapamadı ve ajan hiç başlatılmadı; bunlar ajan başarısızlığı değil ölçüm hatasıdır.
- A-W12, A-W20, B-W20 (üçer deneme): betik Not Defteri'ni açamadı. Ölçüm aracı Git Bash'ten başlatılıyor; `notepad` adı orada Git ile gelen `usr\bin\notepad` dosyasına çözülüyor (prova 52768019213, ajansız doğrulandı). Betikte ad `notepad.exe` yapıldı; görev ve ölçüt değişmedi.
- B-W04 (3. deneme): ajan aynı turda B-W02'de istenmediği halde dosya kaydetti, masaüstünde dördüncü bir .txt kaldı.
- Yalnız bu 10 deneme aynı ajan koduyla tamamlanır. Çalışmış 98 denemenin hiçbiri yeniden koşulmaz; sonuçları değişmez.

**31 Aralık 2026, ölçümden önce (Android).** Ölçülen kod: yayımlanan `android-v0.13.0-faz3` (`c5eb0f2`; ajan kodu `0111349` ile aynı). Üç ayrı temiz emülatörde (API 36) her görev birer kez. Görev ve ölçüt değişmedi.
- Setler kilitlendikten sonra, benzeyen eski görevlere (`e-kisi-ekle`, alarm görevleri) bakılarak kişi ekleme ve alarm için hazır komut eklendi. B-A07 gibi görevlerin sonucu bunun etkisini taşır; hazır komutla ve yapay zekâyla bitenler ayrı yazılır.
