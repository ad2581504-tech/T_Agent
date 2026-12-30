# Ön kayıt: 61 görevde aday ile 0.12.1, aynı makinede dönüşümlü

30 Aralık 2026'da, koşudan önce yazıldı.

**Neden:** üçüncü adayın 61 görevlik ölçümünde başarı şartı tuttu (179/183, 2 yanlış başarı) ama ortanca süre 6,4 sn çıktı; önceden yazılan sınır 5,0 sn idi. **O şart tutmadı ve bu ölçüm o sonucu değiştirmez.**
Sınır sabit bir sayıydı; model sunucusunun o anki hızı da bu sayıya girer (0.12.1'in 23 Aralık'taki tek koşusunda da ortanca 6,4 sn idi). Bu ölçüm, yavaşlığın uygulamadan mı sunucudan mı geldiğini gösterir. Yayına kullanıcı karar verir.

- Tek sanal makine, iki program: aday (`e1d011d` ajan kodu) ve 0.12.1'in ajan kodu; ölçüm aracı ikisinde aynıdır. Sıra: eski, yeni, yeni, eski, eski, yeni. Her bölüm 61 görev, sürüm başına 183 deneme.
- **"Aday yavaşlamadı" denmesi için** üçü birden: adayın ortanca süresi 0.12.1'inkinden en çok %10 uzun; başarısı 0.12.1'den az değil; yanlış başarısı çok değil. Biri tutmazsa "aday yavaşladı" ya da "geriledi" yazılır.
- Modelin yanıt süresi ile geri kalan süre ayrıca verilir. Bölümlerin altısı da yazılır, seçme yapılmaz. Yeniden koşma yalnız ağ, model sunucusu ya da makine arızasında yapılır.
- Aynı işe, `../kayitli-yol/ON_KAYIT.md` kuralındaki ikinci tur eklendi: ilk turda kayıtlı yol 20 denemede kullanıldı (en az 30 gerekiyordu).
- İkinci iş (`gonderme-0121`): 0.12.1'in 30 gönderme sayfası; bkz. `../aday-0130c/ON_KAYIT.md` sonundaki not. `aday-0130c-eski` etiketli koşu hiç başlamadan bununla değiştirildi; kayıt bu klasördedir.

**Ek, 30 Aralık 16.12 (koşu başlamadan):** kullanıcı yayın kararını bu ölçüme bağladı. Yukarıdaki üç şart birden tutarsa Windows 0.13.0 yayımlanır; biri tutmazsa yayımlanmaz. 5,0 sn şartının tutmadığı sürüm notunda ve raporda yazılı kalır.

**Ek, 30 Aralık 19.16 (makine arızası, yeniden koşu başlamadan):** 52743748961 koşusunun `yan-yana` işi 19.14'te GitHub makinesinin kapanmasıyla ("The runner has received a shutdown signal") yarıda kesildi. Altı bölümden dördü bitmişti (eski-1, yeni-1, yeni-2, eski-2); son iki bölüm ve kayıtlı yolun ikinci turu koşmadı, ham kayıtlar makineyle birlikte silindi, elde yalnız iş günlüğü kaldı.
- Yukarıdaki "yalnız makine arızasında yeniden koşulur" kuralı uygulanır: ölçüm **baştan, aynı sırayla ve aynı kodla** `yan-yana-61-2` etiketiyle koşulur. Üç şart ve yayın kararı yalnız o tam koşuya bakar; eşikler değişmez.
- Bu ek yazılırken biten dört bölümün toplamları görülmüştü: başarı eski 52 ve 55, yeni 55 ve 55 (her biri 61 görevde); yanlış başarı eski 8 ve 5, yeni 1 ve 4. Ortancalar henüz hesaplanmamıştı. Yarım koşu, sonucu ne olursa olsun SONUC.md'de ayrıca yazılır; tam koşuyla birleştirilmez.
- İkinci koşu da makine arızasıyla kesilirse biten bölümler artık dalda kalır (iş akışı her bölümden sonra kaydeder); o durumda yalnız eksik eski-yeni çiftleri tamamlanır.

**Ek, 30 Aralık 19.19 (sıra değişikliği, yeniden koşu başlamadan):** kullanıcı işin hızlanmasını istedi. Yayın kararına giren ölçüm öne alındı: önce `yan-yana-61-2`, sonra Android ölçümleri, en sona 0.12.1'in 30 gönderme sayfası (`gonderme-0121`; derleme aşamasında, hiçbir deneme başlamadan durduruldu) ve kilitli setlerin eksik 10 denemesi. Ölçümler üst üste bindirilmez: model sunucusu aynı anda iki istek kabul ediyor, paralel koşu süreleri ve başarıyı bozar. Kurallar ve eşikler aynıdır.
