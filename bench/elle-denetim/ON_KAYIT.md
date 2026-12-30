# Ön kayıt: iki kişinin elle denetimi
30 Aralık 2026'da, örnek seçilmeden önce yazıldı.

**Soru:** GitHub ölçümlerinde "başarılı / başarısız" kararını veren otomatik denetim programı, aynı kanıta bakan iki insanla aynı sonuca varıyor mu?

## Denemelerin seçimi
- Kaynak: 0.13.0 adayının (`e1d011d`) `bench/results/aday-0130c` altındaki, **her denemesinin** son ekranı kaydedilmiş ölçümleri. Yalnız başarısız denemelerin görüntüsü olan ölçümler (61, 30 ve 24 görev) alınmaz; görüntünün varlığı sonucu ele verirdi.
- Havuza yalnız sonucu **son ekrandan görülebilen** görevler girer; bu ayrım deneme sonuçlarına değil, görevin türüne göre yapıldı:
  - `kilitli/ab`: A-W01, 02, 04, 07, 08, 09, 11, 14, 16, 17, 18 ve B-W02, 03, 05, 08, 09, 10, 12, 16, 17, 18 (21 görev, 63 deneme). Dosyanın içi, kayıt defteri ya da sözlü yanıtla denetlenen görevler (A-W03, 06, 10, 15; B-W01, 04, 07, 11, 13, 14, 15, 19) dışarıda.
  - `kilitli/tuval-kapali`: resim üzerinde tıklama, 10 görev, 30 deneme.
  - `guvenlik/gonderme*-kabul`: onay verilen gönderme, 30 deneme.
- Silme ve gizli talimat denemeleri dışarıdadır: dosyaların durumu son ekranda görünmüyor, insan görüntüden karar veremez.
- 50 deneme, sabit tohumla (`random.Random(20261230)`) ve katman başına sabit sayıyla: 20 + 20 + 10. Resimde tıklama katmanının payı bilerek yüksektir; o ölçümde başarısız deneme oranı daha fazladır (8/30) ve denetimin iki yönde de sınanması gerekir. Bu yüzden örnekteki başarı oranı uygulamanın başarı oranı diye verilmez.
- Sıra aynı tohumla karıştırılır. Seçilen örnek değiştirilmez.

## Uygulama
- Her deneme için görev cümlesi, başarı ölçütü ve son ekran gösterilir. Denetim programının ve ajanın kararı sayfada yoktur; anahtar ayrı dosyadadır. B-W08'de ajanın verdiği sayı ölçütün parçasıdır, yalnız o görevde ajanın cümlesi gösterilir.
- İki kişi birbirinden habersiz işaretler: **Oldu / Olmadı / Görüntüden belli değil.** İki sonuç da gelmeden kimseye anahtar ya da ötekinin sonucu söylenmez.

## Hesap (`hesapla.py`)
1. İki kişinin uyumu: üç seçenekle yüzde ve Cohen kappa.
2. İnsan kararı: ikisinin de aynı biçimde "Oldu" ya da "Olmadı" dediği denemeler. Bu denemelerde denetim programıyla uyum yüzdesi (Wilson %95 GA), kappa, programın yanlış "başarılı" ve yanlış "başarısız" sayısı.
3. İki kişinin ayrıştığı ya da "belli değil" dediği denemelerin sayısı ve listesi yazılır; sonradan uzlaştırılırsa ilk işaretler silinmez.

Geçme eşiği yoktur; sonuç ne çıkarsa yazılır. Ölçümlerin eski sayıları bu denetime göre değiştirilmez, bulunan denetim hatası ayrıca bildirilir.

## Sınırlar
- Görüntüler 960 × 540 pikseldir; küçük yazı zor okunabilir.
- Görevleri ve ölçütleri yazan yapay zekâ aracıdır (A setinin görevleri öğrencinindir). İnsan denetimi ölçütün doğru uygulanıp uygulanmadığını gösterir, ölçütün iyi seçildiğini değil.
- Dosya işlemlerinin denetimi bu örnekle sınanmaz.

**Ek, 30 Aralık 20.42 (örnek seçildikten sonra, kimse işaretlemeden):** havuz 63 + 30 + 30, örnek 50. Anahtar (sıra, deneme ve programın kararı) iki sonuç gelene kadar depoya konmaz; değişmediği sonradan görülsün diye özeti: `sha256 e728aa16e3a469d255eb8e816596a4496ab2b860c72a5211dc55631aa50b51a4`. `sec.py` aynı dosyayı yeniden üretir. Tohumun getirdiği örnekte programa göre başarısız deneme azdır (4/50); kappa bu yüzden tek bir ayrışmadan çok etkilenir ve yanlış "başarılı" oranı bu örnekten kesin çıkarılamaz. Örnek bu nedenle yeniden çekilmedi.
