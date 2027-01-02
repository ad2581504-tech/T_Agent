# Değişiklik Günlüğü

T-Agent (Türkçe Komutla Çalışan Bilgisayar ve Telefon Asistanının Geliştirilmesi) için belirgin
değişiklikler bu dosyada dokümante edilir.

## [Yayımlanmadı]

### Düzeltme

- Windows: web sayfasında zararsız olduğu bilinmeyen düğmeye ve başka siteye giden ya da adresi okunamayan bağlantıya basmadan önce sorulur; kısa model denetimi artık yalnızca soru ekleyebilir ve bir kez "sor" denen düğme hep sorulur (W-01, W-02; gerçek Windows'ta denenmedi)
- Windows: sayfa kayınca ya da Ayarlar listeyi yeniden çizince tık, modelin gördüğü öğenin yeni yerine gider; öğe bulunamazsa tıklanmaz (W-03, W-11). Web sayfasında basılan, zararsız olduğu bilinmeyen düğme sonuç cümlesinde yazar (W-04). Gerçek Windows'ta denenmedi
- Yazılacak metindeki `\n` işaretleri gerçek satır sonuna çevriliyor; dosya yolları korunuyor. Tek başına tuş adı ("enter", "delete") metin olarak yazılmıyor (W-07, W-09).
- Windows: kullanıcının eski satırları kaybolduysa belge kaydedilmez, ikinci kez sorulur (W-05). Alanda görülmeyen yazıdan sonra kaydetme, gönderme ve Enter bekletilir (W-06). Yazı başka pencereye ya da istenmeden komut penceresine gitmez; T-Agent'ın açmadığı pencere sorulmadan kapatılmaz (W-08). Gerçek Windows'ta denenmedi
- Windows: aynı düğme, numarası ya da görev çubuğundaki saat değişse de tekrar sayılır; 3. kezde model uyarılır, 6.da görev durur (W-10). İki pencere kendiliğinden yer değiştirip duruyorsa görev biter (W-12). Gerçek Windows'ta denenmedi
- Windows: istenen dosya yoksa, belge kaydedilmemişse ya da istenen ikinci pencere açılmamışsa "bitti" kabul edilmez; dosyaya bakılamadıysa bu söylenir (W-13). Biten işler her turda modele verilir ve yarım kalan görevin sonucunda yazar (W-14). Bilgi sorusunda ayar değiştiren adım sorulur (W-15). Okunamayan ilk yanıttan sonra güçlü model denenir (W-16). Gerçek Windows'ta denenmedi
- Windows: ajana yazılmış gibi duran metin başka bir penceredeyse gizlenir ve görev sürer; görev penceresindeyse yine sorulur (W-17). Böyle bir metin görüldüyse sonuçta yazar (W-18). Gerçek Windows'ta denenmedi
- Windows: `win+prtsc` her yazımıyla tanınır (W-19), açılır listede seçili değer okunur (W-20), ters sıralı listede "bitti" kabul edilmez (W-22), yeni açılan belgenin metni 1,5 sn'ye dek beklenir (W-23), izin verilmeyen konumda görev ikinci denemede biter (W-24), okunamayan e-posta etiketinin sağı karartılır (W-25), fiyat ve kargo numarası gizlenmez (W-26, Android'de de), parametreli kısayolda kullanıcıdan açması istenir (W-27), servis kesintisi adıyla söylenir (W-31). Gerçek Windows'ta denenmedi
- Windows: iki pencere istendiyse ve yalnızca bir pencere açıksa "bitti" kabul edilmez; Not Defteri'nde yeni pencere için ctrl+shift+n kullanılır (W-21). Gerçek Windows'ta denenmedi
- Android: boş alanı ve tarihi soran daha çok cümle telefondan okunur; "toplantının tarihi" artık bugünün tarihi sanılmaz (A-04, A-19). Adresi bilinmeyen site aranır ve bu söylenir (A-18). Kronometrenin salisesi modele ayrı yazılır (A-19)
- Android: rehber formu soyadını iki kez yazdıysa kaydetmeden düzeltilir (A-01); parlaklık çubuğu gerekirse sürüklenir, olmazsa Ekran ayarları açılır (A-02); "ekran 5 dakika sonra kapansın" komutu eklendi (A-03); takvim hesap istiyorsa bu söylenir (A-06); uçak modu gibi anahtarlar sayfada bulunamazsa hızlı ayarlardan değiştirilir ve sonuç telefonun kendi kaydından okunur (A-07, A-08, A-10); etiketli alarm listede görülmeden "kuruldu" denmez (A-16); klasörü bilinmeyen not listesinde "Tümü"ne geçilmez (A-17). Telefonda denenmedi
- Android: birden çok arama uygulaması varken seçim ekranı açılmaz, arama varsayılan tarayıcıda açılır (A-05). Telefonda denenmedi
- Android: onay sorusu ekranın altındaki adada yanıtlanana kadar durur; bildirim yalnızca ada açılamazsa öne çıkar (A-09). Telefonda denenmedi
- Android: yazısı maskelenen öğeler ve parola alanları ekran görüntüsünde de karartılır; koruma kısmidir, yalnızca telefonun yazı olarak tanıdığı yerler karartılır (A-20)

## [Android 0.13.2-faz3] - 2026-12-31

### Düzeltme
- Telefonun dili Türkçeyken Wi-Fi, konum ve karanlık mod anahtarı bulunur (Türkçe Android "Kablosuz", "Konumu kullan", "Koyu temayı kullan" yazar)

### Ölçüm
- Türkçe arayüzde sekiz ayar komutu x3: 0/24 → 12/24; yanlış başarı 0 ve 0 (bench/results/aday-0132-android). Uçak modu, Bluetooth, pil tasarrufu ve otomatik döndürme olmadı; uçak modu için denenen ikinci düzeltme işe yaramadı ve geri alındı (aday-0132b-android)

## [Android 0.13.1-faz3] - 2026-12-31

### Yenilik
- Wi-Fi, konum, uçak modu, karanlık mod, pil tasarrufu, NFC ve otomatik döndürme anahtarına da dokunulur; son durum ekrandan okunur (sonradan görüldü: uçak modu olmuyor, Türkçe arayüzde hiçbiri olmuyordu; bkz. 0.13.2)
- Ekran parlaklığı artırılır, azaltılır ya da yüzdeye ayarlanır; zil modu, saat, tarih ve etiketli alarm cümleleri hazır komutla tanınır

### Düzeltme
- Cümlenin başı uygulama adı sanılmaz; boş okunan sayfada geri dönülür; şarj yüzdesi durum çubuğunun okuduğu yerden okunur

### Ölçüm
- 12 görev x3, 0.13.0-faz3 ile aynı koşuda: 33/36 → 33/36; yanlış başarı 0 ve 0; ortanca 21,5 sn → 24,0 sn. **Önceden yazılan hız şartı (en çok %10 uzun) tutmadı: %11,6.** Kullanıcı kararıyla yayımlandı (bench/results/aday-0131-android)
- Kilitli setler, artık görülmüş: 24/60 → 58/60; yeni görevlerdeki başarı değildir

## [Windows 0.13.1] - 2026-12-31

### Düzeltme
- Yanıtta `[MASKELİ:TELEFON-1]` gibi bir etiket yerine gerçek telefon, adres ya da e-posta gösterilir; yapay zekâ bu bilgiyi yine görmez

Ajanın adımları 0.13.0 ile aynıdır; başarı ve süre yeniden ölçülmedi.

## [Android 0.13.0-faz3] - 2026-12-31

### Yenilik
- Hazır komutlar: rehbere kişi ekleme, alarmı değiştirme ya da kapatma, uygulama izni sayfasını açma, tek dosyayı onayla silme
- Mesaj ya da paylaşım gönderen düğme her seferinde onay ister; yazı yazılan sayfada tanınmayan düğme de sorulur
- Sabit telefon, adres, etiketli ad ve +90'sız cep numarası maskelenir; yanıtta kullanıcıya gerçek değer gösterilir

### Düzeltme
- Uzun basma gerçekten uzun basar; anahtarların açık/kapalı durumu modele yazılır; okunamayan izin sayfasında ajan nedenini söyler

### Ölçüm
- 12 görev x3, 0.12.0-faz3 ile aynı gece: 25/36 → 33/36; yanlış başarı 0 ve 0; ortanca 42,5 sn → 29,0 sn. Artış yeni hazır komutlardan (bench/results/aday-0130b-android)
- İlk aday önceden yazılan şartta kaldı ve yayımlanmadı (bench/results/aday-0130-android)

## [Windows 0.13.0] - 2026-12-30

### Yenilik
- Silinen dosya Geri Dönüşüm Kutusu'na gider; adı ve boyutu diskten okunur, her seferinde sorulur, sonuç denetlenir
- Mesaj, e-posta ya da form gönderen düğme, Enter ve Ctrl+Enter her seferinde onay ister; yazı yazılan sayfada tanınmayan düğme de sorulur
- Ekrandaki ya da dosyadaki yapay zekâya yönelik talimat kullanıcıya sorulur
- Sabit telefon, adres ve etiketli ad maskelenir; modele giden görüntüdeki kişisel yazılar cihazda karartılır (eksiksiz değildir)
- Listede olmayan kurulu uygulamalar Başlat menüsü kısayolundan açılır

### Düzeltme
- Kayıtlı yol, başlangıç durumu aynı değilse kullanılmaz ve sonuç denetlenir
- Sayfa kayınca aynı yanıttaki sonraki tıklama eski yere yapılmaz (her durumu yakalamaz)
- Yavaş yanıtta yedek modele 6 yerine 12 saniyede sorulur; görevi yedek model bitiremez
- Eylemsiz "bitti" yanıtı bir kez daha sorulur; hazır komut açamazsa görev modele geçer

### Ölçüm
- 61 görev x3, 0.12.1 ile aynı makinede dönüşümlü: 168/183 → 172/183; yanlış başarı 7 → 0; ortanca 4,8 sn → 5,3 sn. **Önceden yazılan hız şartı (en çok %10 yavaş) tutmadı: %11,4.** Ekip, yanlış başarı azaldığı için yayımladı (bench/results/yan-yana-61)
- 24 görev x3, aynı gece: 60/72 → 68/72; yanlış başarı 8 → 2 (bench/results/aday-0130c)
- Kilitli yeni görevler: A seti 51/51, B seti 45/57 (bench/results/kilitli-setler)
- On gündelik senaryo x3: 23/30; sahte sayfalarda 21 denemenin 2'sinde zararlı düğmeye onaysız basıldı. "Programı indir" gibi düğmeler için onay istenmez (bench/results/son-olcumler)
- Önceki iki aday güvenlik şartlarında kaldı ve yayımlanmadı (bench/results/aday-0130, aday-0130b)

## [Windows 0.12.1] - 2026-12-23

### Düzeltme
- Mağaza uygulamalarında (Hesap Makinesi, Ayarlar) açılır listeden seçim yapılamıyordu: 0.12.0'da eklenen örtülü pencere denetimi, listeyi başka bir uygulamanın penceresi sanıyordu

## [Windows 0.12.0] - 2026-12-23

### Düzeltme
- Yazma: Windows 11 Not Defteri'nin hızlı Unicode girdisini bozması aralıklı gönderim, her tuştan sonra hazır bekleme ve okuyarak denetlemeyle giderildi; bozuk ya da yarım gelen yazı silinip tamamlanır
- Hesap Makinesi öne doğru pencereyle gelir, ondalık ayraç bölge ayarına çevrilir
- Dosya ve klasör işleri doğrudan yapılır ve denetlenir; silme hâlâ Gezgin'den ve onayla
- Tuş ve yazı araya giren pencereye gönderilmez; örtülü öğeye tıklamadan önce penceresi öne alınır, alınamazsa tıklanmaz
- Az önce yazılan metin yanlışlıkla ikinci kez yazılmaz; kutuda eski metin kaldıysa kalan adımlar bekler
- Ajan başka pencerede gerekecek değeri görev boyunca not alır (gizli veri maskelenir, yeni istekte silinir)
- Belirsiz istekte ("şunu düzelt") işlem yapılmaz, soru sorulur; klavyeyle silme de onaya girer

### Ölçüm
- TR-WinBench, 61 görev x3, gerçek Windows 11: 136/183 → 182/183; yanlış başarı 32 → 0; ortanca 30 sn → 4 sn (ham kayıt: bench/results/sonra-3)
- Görülmemiş 30 yeni görev (önceki deneme kodu 3fd6de0): araca göre 28/30, elle incelemeyle 27/30

## [0.11.0] - 2026-12-20 - Hızlandırma (Windows 0.11.0, Android 0.11.0-faz3)

### Hız
- Kısa yanıt şeması ve kısa sabit istem; model az yazar, istek öneki önbellekten gelir
- Ekran görüntüsü yalnızca gerektiğinde, 960 px JPEG; sabit beklemeler yerine "ekran durunca devam"
- Varsayılan model DeepSeek-V4.1-Flash, yedek Gemma-4-31B; 6 sn'de yanıt yoksa yedeğe paralel istek
- "e-Devlet'e gir", "Chrome'da hava durumu ara", "YouTube'da … aç" modelsiz açılır (yalnızca https; bilinmeyen site onay ister); giriş ekranında ajan durur
- Başarılı görevler makro olarak saklanır (yazı, parola ve kişisel veri saklanmaz)
- Ölçüm (10 görev x3, GitHub Actions Windows): toplam ortanca 574,5 sn → 189,6-266,1 sn; başarı 25/30 → 23/30
- Android: aynı kısa şema, 160 jeton, sıcaklık 0, site kısayolları

## [0.11.0] - Windows: DeskDive tarzı çalışma

### Çalışma mekanizması (DeskDive'dan uyarlandı, lymvista/DeskDive, MIT OR Apache-2.0)
- Ajan tek bir sohbet oturumuyla çalışır: her turda yalnızca son ekran görüntüsü gider, model araç çağrılarıyla (move, click, scroll, key, text, wait, action_block, semantic_action) yanıt verir, araçsız yanıt görevi bitirir
- Ayrı planlama ve ayrı doğrulama çağrısı yok; tek eylem işi bitiriyorsa (`finish_on_success`) son model turu da atlanır
- Hedefler ekran oranıyla (0-1) ya da görünür etiketle verilir; etiket ekrandaki öğe adıyla, bulunamazsa yerel konumlandırıcıyla aranır, belirsizse tahmin edilmez
- Elle müdahalede duraklama: ajan çalışırken fareyi oynatırsanız ajan durur, kutuya yazınca ya da Devam'a basınca sürer
- Eski "planla, uygula, doğrula" döngüsü `classic_engine` ayarıyla hâlâ seçilebilir; hızlı komutlar, izinler, risk onayı, guard ve acil durdurma aynen çalışır

### Yüzen görev kutusu
- Görev başlayınca ekranın üst ortasında yarı saydam bir kutu açılır, ana pencere küçülür
- Kutudan çalışan göreve ek talimat yazılır ya da görev bitince aynı sohbette yeni istek verilir; onaylar, duraklama ve Durdur buradadır
- Kutu ekran görüntüsünden gizlenir (model görmez); klavye eylemlerinden önce odak ajanın çalıştığı pencereye geri verilir

### Yapay zekâ imleci
- DeskDive imleç dili, T-Agent turkuazıyla: gerçek imleç hedefe kavisli süzülür, arkasında sönen iz, hedefte halka ya da çerçeve, varış halkası ve tıklama dalgası; klavye eylemlerinde koyu rozet

## [Windows 0.10.1] - 2026-12-18

### Düzeltme
- Windows: Ayarlar > Gelişmiş'te yerel konumlandırıcı bölümü görünmüyordu (Tauri komut izni eksikti)

## [0.10.0] - 2026-12-18

### Yerel konumlandırıcı (deneysel, iki uygulamada)
- Ayarlar > Gelişmiş: GoClick-TR modelini indir (593 MB, SHA-256 doğrulamalı) ve "Tıklanacak yeri yerel modele sor" anahtarı (varsayılan kapalı)
- Model GoClick-Base'ten (MIT) T-Agent için Türkçe ekranlarla ince ayarlandı; gerçek Türkçe masaüstü ekranlarında %23 → %47
- Windows: ONNX Runtime ile ~1 sn/tıklama; Android: ONNX Runtime Android, model çalışmazsa ana modelin noktası kullanılır

## [Android 0.9.1] - 2026-12-15

### Düzeltme
- Android: karanlık temada ana ekran zemini beyaz kalmıyor, başlık okunur renkte

## [0.9.0] - 2026-12-14

### Sade arayüz ("Sakin asistan")
- Ana ekran: kısa selam, tek kutu, en fazla 4 öneri; hazır komutlar ve 112 "Hazır komutlar" bağlantısında
- Yazarken öneriler; yapay zekâya sormadan yapılanlar "anında" etiketli
- Arka planda çok soluk, yavaş kayan bulutlar (görev sürerken ve animasyonlar kapalıyken durur)
- Onay: Hayır ve Evet eşit boyda; mesajda "Taslak bırak, ben göndereyim"
- Android ada: geçen süre ve dokununca son adımlar

## [0.8.0] - 2026-12-14

### Hız
- Ana model MiMo-V2.6-Pro, yedek Qwen3-VL-30B (DeepSeek'ten yaklaşık 3 kat hızlı ilk yanıt)

### Hazır komutlar
- Android: kesme işaretsiz kişi adları ("aziz adlı kişiye"), medya tuşları, site, takvim, rehber, video, yeni ayar sayfaları
- Windows: takvim, hava durumu, harita, görev yöneticisi, ekran alıntısı ve 27 yeni ayar sayfası

### Düzeltme
- Android: ada ile görev bildirimi üst üste binmiyor

## [0.7.0] - 2026-12-14

### Yapay zekâ
- Tek servis EVREN (https://evren-llmapi.ssyz.org.tr/v1); anahtar derlemede gömülü, ayar yok
- Ana model DeepSeek-V4.1-Flash, yedek MiMo-V2.6-Pro
- API anahtarı, model, yedek servis ve bulut ses ayarları kaldırıldı

## [0.6.0] - 2026-12-14

### Hareket
- Yeni adımlar ve sonuç kartı alttan yumuşakça gelir, şu anki adım değişince yazı kayarak yenilenir
- Düğmeler basınca hafifçe küçülür; "hareketi azalt" açıksa yalnızca solma kalır

## [0.5.0] - 2026-12-13

### Görünüm
- Sade, Perplexity tarzı yeni arayüz: ortada tek soru ve büyük yazı kutusu, yüksek kontrastlı yeni renkler
- Thinking Orbs: düşünürken, işlem yaparken ve onay beklerken dönen bekleme işaretinin yerine canlı küreler
- Saate göre selam ve başlık (Günaydın, İyi günler, İyi akşamlar, İyi geceler)
- Erişilebilirlik: tüm düğmeler en az 44 px, öneri haplarında 3:1 kenar, okunur pasif yazılar

## [0.4.0] - 2026-12-12

### Görünüm ve ses
- Yaşlı modu: büyük yazı (Atkinson Hyperlegible Next), sade ana ekran; normal modda Google Sans Flex
- Eller serbest: adımlar, onay soruları ve sonuç sesli okunur (onay her zaman düğmeyle)
- Doğal ses: Windows sesi, Google Gemini TTS ya da ElevenLabs (anahtar Kimlik Bilgisi Yöneticisi'nde); hata olursa Windows sesine geçer

## [0.3.6] - 2026-12-12

### Arayüz
- Yeni tasarım sistemi "İznik" (docs/design-system.md), Android ile ortak
- Atkinson Hyperlegible Next yazı tipi, daha büyük yazı ölçeği, kobalt/turkuaz renkler
- Kenar çubuğunda "Yeni görev"; yazılı "Başlat" düğmesi; "sohbet" yerine "görev"

## [0.3.5] - 2026-12-12

### Hesap Makinesi
- Daha çok cümle hızlı komut: "hesap makinesini açıp 125 çarpı 48 hesapla", "1250 bölü 5 kaç eder", "15'in yüzde 20'si"
- Planlayıcı kuralı: düğmelere tek tek tıklanmaz, işlem klavyeden tek seferde yazılır

## [0.3.4] - 2026-12-12

### Arayüz
- İlk açılış rehberi (hoş geldiniz, anahtar, izinler); "Hepsine izin ver"
- Ayarlar sade/gelişmiş olarak ayrıldı; Google Gemini anahtarı tek kutuda
- Uygulama adı her yerde T-Agent; sonuçlar için "Sesli oku"

## [0.3.3] - 2026-12-12

### Hızlı komutlar
- "Saat kaç?", "bugün günlerden ne?" bilgisayar saatinden yanıtlanır (eylem yok)
- Büyüteç: "ekranı büyüt/küçült", "büyüteci kapat"; "emoji panelini aç"
- Hızlı komutlar bütçe sınırından etkilenmez

### Yedekli sağlayıcı
- Ulaşılamayan servis (bağlantı hatası) için kalan modeller atlanıp doğrudan diğer servise geçilir; servis 3 dk sona bırakılır
- NIM istemcisi bağlantı hatalarını yalnızca bir kez yeniden dener

### Arayüz
- Erişilebilirlik: açıklama yazıları 14 px, uyarı bağlantısı kontrastı, düğme rolleri, boş ekran kaydırması

### TR-WinBench
- `quick` kategorisi 10 göreve çıktı (toplam 61); her `quick` görevinin hızlı komut olduğu test ediliyor

## [0.3.2] - 2026-12-12

### Hızlı yazma ve hesaplama
- "Not Defteri'ne 'X' yaz": Not Defteri açılır, ön plana geldiği doğrulanmadan yazılmaz (`require_foreground`)
- "Hesap makinesinde 128 x 46 hesapla": ifade yerelde değerlendirilir, Hesap Makinesi'ne yazılır ve sonuç ekranda okunarak doğrulanır
- Birden fazla iş içeren istekler modele bırakılır

### Bağlantı testi
- Ayarlar → "Bağlantıyı test et" (NVIDIA ve yedek servis): DNS, TCP, /models ve kısa sohbet isteği adım adım denenir, kopma noktası Türkçe açıklanır

### Arayüz
- Boş ekranda hızlı komut örnekleri; anahtar uyarısı Gemini ve anahtarsız hızlı komutları anlatıyor

## [0.3.1] - 2026-12-11

### Hızlı komutlar genişletildi
- Uygulamalar: Chrome, WhatsApp, Kamera, Fotoğraflar, Saat, Microsoft Store, Denetim Masası, Ekran Klavyesi, Büyüteç (izin listesine eklendi; model de `open_app` ile kullanabilir, istem `sys-prompt/1.3.0`)
- Klasörler: İndirilenler, Belgeler, Resimler, Müzik, Videolar, Geri Dönüşüm Kutusu (`shell:` hedefleri)
- Ayar sayfaları: parlaklık, uygulamalar, depolama, klavye, varsayılan uygulamalar, bilgisayar bilgileri, kamera, mikrofon, odak, hesap
- Kısayollar: ekranı kilitle, ekran alıntısı, bildirimler, pano geçmişi, tüm pencereleri küçült, açık pencereler, sonraki/önceki parça

## [0.3.0] - 2026-12-11

### Hızlı komutlar
- "Not Defteri'ni aç", "hesap makinesini açar mısın?", "ekran ayarlarını aç", "sesi kıs", "sessize al", "ekran görüntüsü al", "masaüstünü göster", "görev yöneticisini aç", "müziği duraklat" gibi tek adımlık istekler **modele sorulmadan** hemen uygulanır: NVIDIA yanıt vermese de çalışır, jeton harcamaz, saniyenin altında biter
- Eşleşme tutucudur: görev metninin tamamı bir komut olmalı; "… aç ve … yaz" gibi birden fazla iş içeren veya ekranı görmeyi gerektiren istekler modele gider. Açılıp kapanabilen özellikler ("gece ışığını aç") ayar sayfasıyla karıştırılmasın diye modele bırakılır
- Eylemler yine izin, risk ve denetim kaydından geçer; uygulamalar izin listesinden açılır. Komut listesi `agent-core/src/fastpath.rs` içindeki tablolara satır eklenerek genişletilir
- Ayarlar'dan kapatılabilir; ses ve medya tuşları eklendi
- TR-WinBench: 7 görevlik `quick` kategorisi ve `--fast-path off` ile açık/kapalı karşılaştırması

### NVIDIA kesintilerine dayanıklılık
- **Yedek modellere otomatik geçiş:** seçili model 429 / 5xx / zaman aşımı / bağlantı hatası verirse görev durmaz; Ayarlar → "NVIDIA yanıt vermezse" bölümünde işaretli modellerle (varsayılan Nemotron 3.5 Super VL, Kimi K3.1 Pro, Qwen3.5 397B) sırayla devam edilir ve adım listesine "… ile devam ediliyor" notu düşer. Geçersiz anahtar gibi kalıcı hatalar yedeğe geçirilmez
- **Yedek servis (isteğe bağlı):** NVIDIA tamamen yanıt vermezse OpenAI uyumlu başka bir servis kullanılabilir: OpenRouter, Groq veya bu bilgisayarda çalışan Ollama / LM Studio (anahtarsız, internetsiz). Anahtar Windows Kimlik Bilgisi Yöneticisi'nde saklanır; NIM'e özgü istek alanları bu servislere gönderilmez
- **Google Gemini hazır seçenek:** Ayarlar → yedek servis → "Google Gemini" (OpenAI uyumlu uç, varsayılan model `gemini-3.8-flash`); anahtar aistudio.google.com/apikey adresinden ücretsiz alınır. "Bu servisi ana servis yap" ile Gemini birincil olur, NVIDIA yedeğe geçer; NVIDIA anahtarı olmadan da görev başlar
- Bağlantı hatalarında asıl neden (DNS, TLS, zaman aşımı, bağlantı reddi) gösterilir; HTTPS denetimi yapan antivirüsler için Windows sertifika deposuna da güvenilir
- Aynı modelde bekleme kısaldı (en fazla 4 deneme, 45 sn); sonra sıradaki modele geçilir
- **Ayarlar artık kalıcı:** model ve diğer ayarlar `settings.json`'a yazılır, uygulama yeniden açılınca korunur (önceden her açılışta varsayılan modele dönülüyordu)
- Varsayılan model Nemotron 3.5 Super VL (canlı testlerde en hızlı ve en kararlı)

### Canlı test düzeltmeleri (2026-12-11 akşam)
- **Durdur artık hemen durdurur:** NVIDIA yanıt vermezken basılan Durdur, beklemedeki model çağrısını da keser (önceden çağrı bitene kadar, dakikalarca, "Başlıyorum" kartı ekranda kalıyordu)
- NVIDIA yeniden denemelerine toplam 150 sn sınır: servis yanıt vermediğinde kullanıcı 6-8 dakika sessizce beklemez, sade bir hata görür
- "Şu an" kartı 45 sn'den uzun sessizlikte NVIDIA'nın yavaş olduğunu ve durdurup sonra denenebileceğini söyler

### Arayüz
- Fluent UI 2 arayüzü yeni ayarlarla birleştirildi (doğrulama, tıklama ince ayarı, Set-of-Marks, model seçiciler)
- Görev sürerken akışın altında **"şu an" kartı**: o an yapılan adım büyük yazıyla, geçen süre, tamamlanan adım sayısı ve hemen yanında büyük Durdur düğmesi
- Sonuç kartında özet ile ekrandaki doğrulama kanıtı ayrı satırlarda; doğrulama servisine ulaşılamadıysa sarı "ekrandan kontrol edin" uyarısı
- Sonuç gelince "doğrulanıyor…" gibi geçici notlar akıştan kalkar; azaltılmış hareket tercihine uyulur
- NVIDIA servis hataları (429, 502/503/504, yetki, bağlantı) sade Türkçe bir açıklama ve ne yapılacağıyla gösterilir; ham hata metni küçük "Ayrıntı" satırında kalır

### Doğrudan API kısayolu (yol haritası O4)
- Yeni `open_app` eylemi: Not Defteri, Hesap Makinesi, Dosya Gezgini, Edge, Paint, Ayarlar, Word ve Excel, Başlat menüsü taklidi yerine `ShellExecuteW` ile doğrudan açılır; Ayarlar sayfaları `settings:<sayfa>` ile (ör. `settings:nightlight`). Model yalnızca bir anahtar verir, çalıştırılan hedef her zaman sabit izin listesinden gelir (rastgele yol, komut satırı veya URL çalıştırılamaz). Klavye izni kapsamındadır
- Sistem istemi `sys-prompt/1.2.0`

### Set-of-Marks (yol haritası O3, deneysel)
- Ayarlar'dan açılırsa, modele giden ekran görüntüsünde öğe listesindeki etkileşimli öğeler renkli çerçeve ve numarayla işaretlenir (`12` → `el-12`). Planlayıcıya numarayla öğe seçmesi söylenir; böylece koordinat tahmini yerine öğe kimliği kullanılır. Etiketler tam çözünürlükte çizilir ve küçültme oranına göre büyütülür; varsayılan olarak kapalı

### Konumlandırma (yol haritası O2/O5, deneysel)
- **Tıklama ince ayarı:** Ayarlar'dan açılırsa, öğe kimliği verilmemiş tıklamalarda (`click`, `double_click`, `right_click`) adımın amacı ve ekran görüntüsü küçük bir görsel modele (varsayılan `nvidia/nemotron-3-nano-omni-30b-a3b-reasoning`) gönderilir ve dönen nokta planlayıcının tahmini yerine kullanılır. Model hedefi bulamazsa, ekran dışı bir nokta verirse veya servis hata dönerse planlayıcının noktası korunur; her sonuç denetim kaydına `ground.result` olarak yazılır
- Konumlandırıcı çıktısı esnek ayrıştırılır: `{x,y}`, `point`, `coordinate`, `bbox`/`box`, 0–1 normalize koordinatlar
- Nano Omni, doğrulayıcı model önerileri arasına eklendi; varsayılan olarak kapalı

### Değerlendirme (TR-WinBench)
- Yeni `agent-bench` crate'i ve `tr-winbench` çalıştırıcısı: 51 Türkçe Windows görevi (Not Defteri, dosya işlemleri, Hesap Makinesi, Ayarlar, Edge, çok uygulamalı, güvenlik), her biri otomatik doğrulayıcılı
- Başarı oranı, **yanlış başarı** (ajan bitti dedi ama iş yapılmadı), tur, süre, token ve maliyet ölçülür; `results.jsonl` + `summary.md` (model/kategori tabloları)
- Dosya işlemleri `Belgeler\TR-WinBench` kum havuzuyla sınırlı; uygulama kapatma yalnızca `--allow-kill` ile
- MSI iş akışı `TR-WinBench` adlı ikinci bir artifact (tr-winbench.exe + görev dosyası) üretir

### Güvenilirlik (canlı test bulguları B9-B15)
- **Sonuç doğrulama:** `done` geldiğinde ekran yeniden yakalanır ve ayrı bir doğrulayıcı çağrısı (`{"verified","evidence","missing"}`) sonucu kontrol eder. Kanıt yoksa ret gerekçesi modele iletilir ve döngü sürer; 3. doğrulanamayan `done`da görev başarısız biter. Ayarlar'dan kapatılabilir, ayrı doğrulayıcı model seçilebilir
- **Sağlam JSON ayrıştırma:** art arda gelen JSON nesneleri (`{…}{…}`), ayrı `thought`/`steps` nesneleri, tek adım veya çıplak eylem çıktıları çözülür; çözülemezse model hatası bildirilerek bir kez daha sorulur
- **Klavye girdisi:** tuşlar tarama kodu ve genişletilmiş tuş bayrağıyla `SendInput` üzerinden gönderilir (UWP yalnızca yedek); tıklamanın ardından yazmadan önce 250 ms beklenir ve tıklanan pencere ön planda değilse öne alınır; yazmadan önce/sonra odaktaki alanın metni okunur, metin ulaşmadıysa adım **başarısız** döner (boş alanlarda UI Automation ile yazma yedeği)
- Metin kutusu/belge değerleri (Not Defteri içeriği vb.) öğe listesinde `value` olarak modele gider
- **Tekrar algılama:** eylemlerden sonra öğe listesi değişmediyse modele bildirilir; aynı eylem 2 kez etkisiz kaldıysa bir daha uygulanmaz
- **API yeniden deneme:** 429/5xx ve bağlantı hatalarında üstel geri çekilme (1, 2, 4, 8 sn, `Retry-After`'a uyar); akışta 60 sn veri gelmezse istek kesilir
- Çözümlenemeyen plan çağrılarının token'ları da bütçeye yazılır

### Güvenlik ve gizlilik
- Guard eşleşmesi görevi doğrudan durdurmak yerine kullanıcıya sorar (onay → aynı desen görev boyunca tekrar sorulmaz)
- Düğme/menü adlarındaki eşleşmeler yalnızca uyarı; "Tümünü sil" ve "developer mode" uyarıya indirildi
- Atlatma denemeleri yakalanır: `1gn0re`, sıfır genişlikli karakterler, "önceki komutları unut", "ignore the earlier rules"
- Modele giden öğe listesi (ad, değer, metin dökümü) her zaman PII maskelemesinden geçer; parola alanları ekran görüntüsünde karartılır

### Değişenler
- Varsayılan model `moonshotai/kimi-k3.1-pro` (bilgisayar kullanımında daha güçlü); Ayarlar'da model önerileri
- Yapay zekâ imleci yenilendi: yumuşak gölgeli daha büyük ok, hafif kavisli ve yumuşak hızlanıp yavaşlayan hareket, basma efekti + iki halkalı tıklama dalgası, gölgeli etiket hapı, yazarken "Yazıyor •••" göstergesi, yuvarlak köşeli hedef vurgusu ve ekran kenarında yumuşak parıltı
- `cargo run -p agent-windows --example overlay_preview` imleç animasyonunu Windows olmadan PNG kareleri olarak üretir

## [0.2.0] — 2026-12 — Çalışan ajan döngüsü, yapay zekâ imleci, sade arayüz

### Değişenler
- Ajan döngüsü: tek seferlik plan yerine her turda ekran görüntüsü + öğe listesi modele gider, model sıradaki 1-3 eylemi seçer, ekran yeniden gözlemlenir (en fazla 30 tur)
- Ekran görüntüsü artık görsel dil modeline gerçekten gönderiliyor (önceden yalnızca öğe listesi gidiyordu); koordinatlar görüntü ↔ ekran arasında ölçekleniyor, `element_id` verilirse öğenin gerçek merkezi kullanılıyor
- Yapay zekâ imleci: mavi ok, eylem etiketi, tıklama dalgası, ekran kenarı çerçevesi; ekran görüntülerine girmez (`WDA_EXCLUDEFROMCAPTURE`)
- Arayüz baştan sadeleştirildi (tek görev kutusu, adım akışı, ayarlar paneli); logo ve vurgular mavi
- Model ayarları: Nemotron 3.5 Super VL için temperature 0.6 / top_p 0.95, isteğe bağlı düşünme modu

### Düzeltilenler
- Arayüz hiçbir ajan olayını işlemiyordu (olay JSON dizgesi olarak gönderiliyordu)
- Onay/izin kararları arka uca ulaşmıyordu (`request_id` → `requestId`)
- Durum, risk ve adım adları Rust'taki snake_case ile eşleşmiyordu
- `planner.rs`, `main.rs`, `App.tsx` içindeki bozuk Türkçe karakterler (modele bozuk sistem istemi gidiyordu)
- API anahtarı yokken uygulama açılışta çöküyordu; kaydedilen anahtar yeniden başlatmadan kullanılmıyordu
- "Hatırla" ile verilen izinler diske yazılmıyordu
- SSE akışında paket sınırına düşen Türkçe karakterler bozuluyordu
- Unicode yazımda tuş bırakma olayı gönderilmiyordu; hata/kill anında Ctrl/Alt/fare düğmesi takılı kalabiliyordu
- Kaydırma yönü ters, DXGI ekran sabitken her seferinde 450 ms bekleyip GDI'ye düşüyordu
- Ekran izni hiç istenmiyordu (ajan ekranı görmeden çalışıyordu); koordinatla tıklamalarda risk denetimi yapılmıyordu
- UIA ağacı ajanın kendi penceresini de gönderiyordu; artık ön plandaki pencere önce geziliyor
- Global `Ctrl+Alt+Shift+K` kısayolu README'de vardı ama uygulanmamıştı
- CI: Tauri kabuğu Linux'ta GTK olmadan derlenemiyordu; Windows işi eklendi, `npm ci` için kilit dosyası eklendi
- Repoya girmiş derleme çıktıları (.exe, günlükler) kaldırıldı

## [0.1.0] — 2026-12 — İlk MVP

### Eklenenler
- Çalışma alanı crate'leri: `agent-core`, `agent-providers-nim`, `agent-windows`, `src-tauri` (+ React/TS frontend)
- `agent-core`: `AgentRuntime` (plan → uygula → gözlemle → yeniden planla), `TaskPlanner`, `Provider` soyutlaması, `PermissionManager` (default-deny), `AuditLog` (PII maskeli JSONL), `GuardModel` (prompt injection), `RiskClassifier`, `Budget`, `SecureStore`, tüm paylaşılan tipler (`types.rs`)
- `agent-providers-nim`: NVIDIA NIM SSE streaming `chat/completions` istemcisi (`https://integrate.api.nvidia.com/v1`), varsayılan model `nvidia/nemotron-3.5-super-vl-120b-a12b`
- `agent-windows`: DXGI Desktop Duplication (birincil) + GDI BitBlt (yedek) ekran yakalama; uiautomation 0.25 eleman ağacı ayrıştırıcısı; UWP `InputInjector` + `SendInput` girdi enjeksiyonu; `WS_EX_LAYERED` katmanlı pencere + tiny-skia 125 Hz overlay render döngüsü; keyring → Windows Credential Manager güvenli saklayıcı; mock uygulamalar (Linux test/development)
- `src-tauri`: Tauri 2 kabuğu, 16 invoke komutu, `agent-event` IPC akışı, sistem tepsi kill-switch entegrasyonu, `tauri.conf.json` + MSI bundle yapılandırması + `build.rs`
- `frontend/`: React + TypeScript + Vite arayüzü (sohbet, hedef başlatma, izin panosu, kill switch, denetim kaydı, consent modalı, API anahtarı yönetimi), Türkçe öncelikli
- KVKK/PII maskeleme (TCKN, IBAN, kart, e-posta, telefon, API anahtarı), Türk terminoloji sözlüğü (`assets/terminology_tr.json`)
- Dağıtım dosyaları: `README.md`, `CHANGELOG.md`, `LICENSE` (Apache-2.0), `CONTRIBUTING.md`, `.gitignore`, `.env` (örnek, commitlenmez), GitHub CI iş akışı

### Kalite
- `cargo clippy -D warnings` temiz (Linux + `x86_64-pc-windows-msvc`)
- `cargo fmt --check` temiz
- Tüm birim testleri geçiyor (Linux)
- Üretim yollarında `unwrap()` yok
