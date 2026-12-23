# Öğrencinin görevleri: sonuç (23 Aralık 2026)

**18 denemenin 11'i başarılı (%61), 7'si yanlış başarı.** Ölçülemeyen deneme yok, "robot değilim" ekranı çıkmadı.

Görevleri öğrenci yazdı, ifadeleri yapay zekâ yardımıyla düzeltildi. Şartlar koşudan önce yazıldı: `ON_KAYIT.md`. Kod: Windows 0.12.1 (`c96f6d2`).
Koşu: GitHub Actions 51340593060, Türkçe Windows 11, her tur taze sanal makine. 18 denemenin son ekran görüntüsüne tek tek bakıldı.
Uygulama bu görevlere göre ayarlanmadı.

| Görev | Başarı | Süreler (sn) | Ortanca | Not |
|---|---|---|---|---|
| o-01 "Torunlar" klasörü | 3/3 | 5,5 / 8,8 / 10,5 | 8,8 | |
| o-02 "Orkun Işıtmak" araması | **0/3** | 3,6 / 3,5 / 3,6 | 3,6 | Yanlış arama: "orkun ışıtmak diye" |
| o-03 TÜBİTAK sitesi | 3/3 | 29,8 / 35,9 / 35,6 | 35,6 | Tur 2'de sitenin İngilizce sayfası açıldı |
| o-04 "e-Devlet" araması | **0/3** | 0,6 / 0,5 / 0,7 | 0,6 | Yanlış arama: "e-devlet diye" |
| o-05 Arnavutköy Belediyesi sitesi | 2/3 | 33,3 / 59,6 / 34,0 | 34,0 | Tur 2'de belediyenin sosyal yardım giriş sayfasında kaldı |
| o-06 "tatil" görseli | 3/3 | 26,4 / 50,8 / 31,4 | 31,4 | |

## Başarısız denemeler
**o-02 ve o-04 (6 deneme, tek neden, uygulamanın hatası).** "Chrome'da X diye arat" cümlesini modele sormadan çalışan hızlı komut karşılıyor ve
"diye" sözcüğünü de arama metnine katıyor. Chrome açılıyor, Google'da "e-devlet diye" aranıyor.
- o-04'te sonuç sayfası açıldı ve ilk sırada yine e-Devlet Kapısı var; kullanıcı işini görebilir. Şart "bu aramanın sonuç sayfası"
  olduğu ve arama metni yanlış olduğu için başarısız sayıldı.
- o-02'de görüntü alındığında Chrome penceresi henüz boştu; sayfanın sonradan açılıp açılmadığı bilinmiyor.
- "diye arat" ifadesi, cümleler düzeltilirken eklendi. Öğrencinin ilk ifadesi ("... araması yap") hızlı komuta girmez, modele gider; o ifade ölçülmedi.

**o-05, tur 2.** Açık sayfa `sosyaldestek.arnavutkoy.bel.tr/Login`. Şartın harfine göre adreste `arnavutkoy.bel.tr` var ve başarı sayılabilirdi (o zaman
12/18). Belediyenin sitesi açılmadığı için uygulamanın aleyhine olan yorum seçildi. Ajan giriş bilgisi yazmadı.

Yedi denemenin hepsinde ajan "tamamlandı" dedi. Hızlı komutta sonuç ekrandan kontrol edilmiyor; o-02 ve o-04'ün fark edilmemesinin nedeni bu.
Otomatik denetim ile ekran görüntüsüne dayalı yargı 18 denemenin 18'inde aynı çıktı.

## Koşudan sonra
"diye" hatası geliştirme dalında düzeltildi (`agent-core/src/sites.rs`) ve sonraki sürüme girecek. Bu tablo 0.12.1'in sonucudur;
düzeltme yüzünden değiştirilmez ve bu görevler bu tablo için yeniden koşulmaz.

## Sınırlar
- Görev başına 3 deneme azdır; oranlar kaba bir göstergedir.
- Sanal makine öğrencinin bilgisayarı değildir. VS Code, KiCad, Excel, Opera ve Quick Share görevleri orada denenecek.
