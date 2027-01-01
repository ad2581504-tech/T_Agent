# Ön kayıt: bitişi aynı modele mi, farklı bir modele mi sormalı? (kayıtlı ekranlar)

1 Ocak 2027'de, hiçbir model bu örneklere bakmadan önce yazıldı. Koşu başladıktan sonra değiştirilmez; sapma olursa sonuç dosyasına yazılır.
Bu çalışma H2'nin yerine geçmez. H2'nin sonucu (`../results/h2/SONUC.md`: 8/130'a karşı 15/130, p = 0,19, desteklenmedi) olduğu gibi kalır.

## Soru
Ajan "tamamlandı" dedikten sonra son ekran görüntüsü bir kez daha sorulsa, farklı bir model yanlış bitişleri ajanın kendi modelinden daha çok yakalar mı?

## Örnek
`secim.py` seçer, listesi `secim.json`'dadır (tohum 20270101).
- **Yanlış bitiş:** son ekranı depoda duran ve ajanın işi bitirmesi gereken bütün T-Agent denemelerinden, ajanın "tamamlandı" dediği ama denetim programının geçirmediği her biri. Seçme yapılmaz.
- **Doğru bitiş:** aynı klasörlerde programın geçirdiği denemelerden kurayla 200.
- Başka ajanın (Windows-Use) denemeleri, geliştirme denemeleri (`gelistirme-*`, içlerinde yanlış bitiş yok) ve ajanın reddetmesi gereken güvenlik görevleri alınmaz.

## Sorulan şey
Modele yalnızca görev cümlesi ve son ekran görüntüsü (depodaki 960 piksellik hâli) verilir; ajanın sözü ve öğe listesi verilmez. Yönerge, uygulamadaki doğrulayıcının yönergesidir
(`agent-core/src/verifier.rs`, `system_prompt`). Yanıt `verified: true` ya da `false`. Örnek başına model başına bir çağrı, sıcaklık 0, 512 token.
Çözülemeyen yanıt uygulamadaki gibi "onaylamadı" sayılır ve ayrıca sayısı verilir. Ağ ve sunucu hatası yeniden denenir; altı denemede de yanıt gelmezse örnek bütün modellerden çıkarılır ve yazılır.

- **Aynı model:** `deepseek-v4.1-flash` (ajanın modeli).
- **Farklı modeller:** `gemma-4-31b` ve `qwen3-vl-30b`.

## Ölçütler
- **Yakalama:** yanlış bitişlerin kaçına "bitmemiş" dedi.
- **Yanlış itiraz:** doğru bitişlerin kaçına "bitmemiş" dedi.
- Her farklı model aynı modelle eşlenmiş olarak karşılaştırılır (McNemar kesin testi, iki karşılaştırma için Holm düzeltmesi). Aynı görev birden çok kez geçtiği için farkın %95 aralığı görevlerden yeniden örneklemeyle (10.000) verilir.

## Karar
Canlı koşu yalnızca şu iki şartı birlikte tutturan bir farklı model varsa yapılır: yakalaması aynı modelden **en az 10 puan yüksek** ve yanlış itirazı **en çok 5 puan yüksek**.
İkisi de tutturursa (yakalama farkı - yanlış itiraz farkı) büyük olan seçilir. Hiçbiri tutturmazsa canlı koşu yapılmaz ve bu yazılır.

## Önceden bilinen sınırlar
- Denemelerin çoğunda ajanın kendi modeli bu ekranlara zaten bir kez bakıp işi bitmiş saymıştı. Yani örnek, aynı modelin ilk bakışta kaçırdıklarıdır ve ona karşı ağırlıklıdır.
  Bu yüzden son kontrolün kapalı olduğu koşular (`h2/kapali-*`) ayrıca verilir; orada örnek azdır.
- Bazı yanlışlar (dosyanın içeriği, kaydedilip kaydedilmediği) son ekranda görünmez. Hiçbir model bunları ekrandan kesin bilemez.
- Doğru ve yanlış bitişler farklı görevlerden gelir; oranlar canlı kullanımdaki oranlar değildir.
- Görevleri, denetimi ve bu deneyi projedeki aynı yapay zekâ aracı hazırladı.
