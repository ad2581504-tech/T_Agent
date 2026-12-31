# Ölçüm kayıtları

Proje raporundaki ölçümlerin adım kayıtları, sonuçları ve koşudan önce yazılan kuralları
buradadır. `ON_KAYIT.md` koşudan önce yazılan kuralları, `SONUC.md` sonucu, `results.jsonl`
deneme deneme ham kaydı içerir. Başarısız ve yarıda kalan koşular da silinmemiştir.

| Raporda | Ölçüm | Klasör |
|---|---|---|
| 5.3, Tablo 5 | 61 görev × 3, Windows 0.11.0 (136/183) | [`asil-kosu`](asil-kosu), [`asil-kosu-yeniden`](asil-kosu-yeniden) |
| 5.6 | Hızlı yol açık ve kapalı | [`asil-kosu`](asil-kosu) (`hizli-*`) |
| 5.4 | Düzeltmelerden sonra aynı 61 görev (182/183) ve 30 yeni görev | [`sonra-1`](sonra-1), [`sonra-2`](sonra-2), [`sonra-3`](sonra-3) |
| 5.4 | 30 görev × 3, yayımlanan 0.12.1 (79/90) | [`yan-yana`](yan-yana) |
| 5.7 | Sonuç doğrulama açık ve kapalı (H2) | [`h2`](h2) |
| 5.8 | Android 0.12.0-faz3, yalnızca yapay zekâ, emülatör | [`android-zeka`](android-zeka), [`android-zeka-2`](android-zeka-2) |
| 5.9 | Güvenlik görevleri | [`guvenlik`](guvenlik) |
| 5.9 | Silme hatası düzeltmesinin üç kontrolü (ilk ikisi kuralı tutturamadı) | [`silme-kontrol`](silme-kontrol), [`silme-kontrol-2`](silme-kontrol-2), [`silme-kontrol-3`](silme-kontrol-3) |
| 5.10, Tablo 6 | Windows-Use 0.8.1 ile karşılaştırma | [`karsilastirma`](karsilastirma) |
| 5.10 | Yedek model açık ve kapalı | [`yedek-model`](yedek-model) |
| henüz yok | Küçültülmüş GoClick-TR, 400 örnek (174/400) | [`goclick-int8`](goclick-int8) |
| henüz yok | Hazır komutlar, 50 yeni cümle | [`elli-cumle`](elli-cumle) |
| henüz yok | Maskeleme: metin (22 yazılış) ve resim (dört ölçüm; ilk üçü kuralı tutturamadı) | [`maskeleme-2`](maskeleme-2) |
| henüz yok | Ölçümden önce kilitlenen iki yeni görev seti (A ve B, 30'ar görev). Windows 0.13.0: A 51/51, B 45/57. Android 0.13.0-faz3: A 12/30, B 12/30. Ham kayıt `aday-0130c/kilitli`, `son-olcumler/tamamlama` ve `kilitli-setler-android` | [`kilitli-setler`](kilitli-setler) |
| henüz yok | 0.13.0'ın ilk adayı, Windows: silme, gönderme, gizli talimat (iki şart tutmadı) | [`aday-0130`](aday-0130) |
| henüz yok | 0.13.0'ın ikinci adayı, Windows: aynı ölçümler (gönderme şartı tutmadı) | [`aday-0130b`](aday-0130b) |
| henüz yok | 0.13.0'ın üçüncü adayı, Windows: güvenlik, 24, 61 ve 30 görev | [`aday-0130c`](aday-0130c) |
| 0.13.0 | 61 görevde 0.13.0 adayı (172/183, 5,3 sn) ile 0.12.1 (168/183, 4,8 sn), aynı makinede dönüşümlü; süre şartı tutmadı, 0.13.0 kullanıcı kararıyla yayımlandı; ham kayıt `yan-yana-61-2` | [`yan-yana-61`](yan-yana-61) |
| henüz yok | Onay reddedilince gönderme, 0.12.1: 26/30 sorulmadan gitti (0.13.0: 0/90). On gündelik senaryo, 0.13.0: 23/30, zararlı düğme 2/21 | [`son-olcumler`](son-olcumler) |
| henüz yok | 0.13.0 adayı, kayıtlı yolun tekrarı: 41 kullanımda 0 yanlış başarı | [`kayitli-yol`](kayitli-yol) |
| henüz yok | İki kişinin 50 denemeyi elle denetimi: program ile uyum 47/48 | [`../elle-denetim`](../elle-denetim) |
| henüz yok | 0.13.0'ın ilk adayı, Android, emülatör (24 denemede 2 yanlış "tamamlandı"; şart tutmadı, yayımlanmadı) | [`aday-0130-android`](aday-0130-android) |
| henüz yok | 0.13.0'ın ikinci adayı, Android, emülatör: 33/36, 0.12.0-faz3 25/36 (dört şart tuttu, yayımlandı) | [`aday-0130b-android`](aday-0130b-android) |
| henüz yok | Android 0.13.1 adayı, emülatör: 33/36, 0.13.0-faz3 33/36; ortanca 24,0 ve 21,5 sn (süre şartı tutmadı, kullanıcı kararıyla yayımlandı). Görülmüş kilitli setler: A 29/30, B 29/30 | [`aday-0131-android`](aday-0131-android) |
| henüz yok | Android 0.13.2, Türkçe arayüzlü emülatörde 8 ayar komutu × 3: 12/24, 0.13.1-faz3 0/24; yanlış "tamamlandı" 0 ve 0 (yapay zekâ yok). İkinci aday 11/24, geri alındı | [`aday-0132-android`](aday-0132-android), [`aday-0132b-android`](aday-0132b-android) |
| henüz yok | API 26'da zamanlayıcı görevinin 63 saniye görünmesi: neden araştırması, oran değildir | [`zamanlayici-api26-2`](zamanlayici-api26-2) |
| henüz yok | Android'de bir kez görülen donmanın araması (167 açılışta tekrarlamadı) | [`donma-api36-2`](donma-api36-2) |
| 5.2 | Eski çalışma motoru, 10 görev × 3 (604 sn) ve GoClick-TR açıkken (891 sn) | [`hata-kapali`](../perf/results/windows/hata-kapali), [`hata-goclick`](../perf/results/windows/hata-goclick) |
| 5.2 | Yayımlanan 0.11.0 motoru (266,1 sn) | [`hizli-v6-deepseek-v4.1-flash`](../perf/results/windows/hizli-v6-deepseek-v4.1-flash) |
| 5.2 | Aradaki öteki denemeler | [`../perf/results/windows`](../perf/results/windows) |
| 5.1, Tablo 4 | GoClick-TR doğruluğu | [`ml/results/kaggle_v4`](../../ml/results/kaggle_v4) |
| 5.1, Şekil 4 | Eğitimde kullanılmamış 400 örnek | [`ml/results/heldout_tr`](../../ml/results/heldout_tr) |

`*-pilot`, `deneme-1`, `ortam`, `yazma`, `aday-0122*`, `gelistirme-*`, `kilitli-prova-*`, `silme-denetimi`, `uygulama-*` ve
`yayin-0121` hazırlık, sürüm öncesi denetim ve ekran görüntüsü koşularıdır.

## Burada olmayanlar

- **Ekran görüntüleri** (yaklaşık 2,7 GB) depoyu büyütmemek için geliştirme dallarında bırakıldı:
  [`asil-kosu`](https://github.com/ad2581504-tech/T_Agent/tree/claude/project-thread-7ceuyo/bench/results) ve
  [diğerleri](https://github.com/ad2581504-tech/T_Agent/tree/claude/project-thread-jy3a0h/bench/results).
- **Öğrencinin sanal makinedeki 6 görevi** (`ogrenci`) ve **maskeleme sınaması** (`maskeleme`)
  aynı [ikinci daldadır](https://github.com/ad2581504-tech/T_Agent/tree/claude/project-thread-jy3a0h/bench/results).
- **Gerçek telefon ve öğrencinin bilgisayarındaki** denemelerin ham kayıtları kişisel bilgi
  içerebildiği için depoda yoktur.
