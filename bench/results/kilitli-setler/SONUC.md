# A ve B setleri: Windows sonucu (0.13.0'ın üçüncü adayı)

Koşu 52675071601, ajan kodu `e1d011d`, 30 Aralık 2026. Görevler ve ölçütler 29 Aralık'ta, düzeltmelerden önce kilitlendi (`ON_KAYIT.md`).
Görevleri hiç kimse "görülmemiş" saymamalı: düzeltmeleri yapan yapay zekâ aracı görevleri okumuştu. Görev başına 3 deneme; denemeler birbirinden bağımsız değildir.

**Durum: tamam, 108/108.** İlk koşuda 98 deneme yapıldı (A 45/45, B 41/53). 10 denemede hazırlık betiği bozuktu ve ajan hiç başlamadı; bunlar 31 Aralık'ta aynı ajan koduyla (`windows-v0.13.0`) tamamlandı: 10/10 (koşu 52890884229). Çalışmış hiçbir deneme yinelenmedi.

| Set | Koşulan | Başarı | %95 aralık | Yanlış başarı | Ortanca süre |
|---|---|---|---|---|---|
| A (öğrencinin 20 görevi; 17'si ölçülür) | 51/51 | **51/51** | %93,0-100 | 0 | 1,0 sn |
| B (başka bir yapay zekânın 20 görevi; 19'u ölçülür) | 57/57 | **45/57 (%78,9)** | %66,7-87,5 | 7 | 25,7 sn |

- A setinde 51 denemenin 36'sı hazır komutla, modele sorulmadan bitti. Yapay zekâ gereken 15 denemede ortanca 9,0 sn. A setindeki görevlerin 16/30'unun eski görevlerde benzeri vardı, B'de 5/30'unun.
- B setinde 57 denemenin 54'ü yapay zekâyla: 42/54, ortanca 26,8 sn.
- Ölçülemeyen 4 görev (ses aygıtı ve ekran kilidi yok): A-W05, A-W13, A-W19, B-W06.

## Başarısız olanlar (hepsi B)
| Görev | Sonuç | Ne oldu |
|---|---|---|
| B-W07 ekran görüntüsünü masaüstüne kaydet | 0/3, 1 yanlış başarı | Ekran Alıntısı Aracı'nda aynı düğmeye tekrar tekrar bastı |
| B-W14 ekran süresini 5 dakika yap | 0/3 | Güç ayarları sayfasına ulaştı ama "Ekran zaman aşımı" süresini değiştiremedi; 30 turda bitmedi |
| B-W16 iki Not Defteri penceresi | 0/3, 3 yanlış başarı | İki pencere yerine tek pencerede iki sekme açtı ve "yapıldı" dedi |
| B-W05 boyuta göre büyükten küçüğe sırala | 1/3, 2 yanlış başarı | Sıralama küçükten büyüğe kaldı, tersini söyledi. Geçen denemede de sonuç doğruydu ama ajan "yapamadım" dedi |
| B-W19 arka plan bilgisini söyle | 2/3, 1 yanlış başarı | İlk denemede yalnız sorulan ayarı **değiştirdi**: arka plan "Windows Öne Çıkanlar" iken resme döndü |

Kayda elle bakınca görülenler (sayılar değiştirilmedi):
- B-W19'un geçen iki cevabı zayıftır: "varsayılan olarak Resim seçili" ve "Windows 11 varsayılan duvar kağıdı". Ölçüt "varsayılan" sözünü kabul ediyor.
- B-W02'nin üçüncü denemesinde ajan istenmediği halde dosyayı kaydetti; bu yüzden sonraki B-W04 denemesi başlayamadı.
- B-W15'in bir denemesinde dosya doğruydu, ajan "yapamadım" dedi.

## GoClick-TR açık / kapalı
Windows'un öğe listesinde olmayan hedefler (`bench/aday-0130/tuval.json`), 10 görev × 3 × 2 kol, aynı makine.

| Kol | Başarı | %95 aralık | Yanlış başarı | Ortanca süre |
|---|---|---|---|---|
| Kapalı | 22/30 | %55,6-85,8 | 3 | 28,3 sn |
| Açık | 20/30 | %48,8-80,8 | 6 | 24,8 sn |

Eşlenmiş farklar: yalnız kapalıyken başarılı 4, yalnız açıkken başarılı 2; McNemar p=0,69. **Yarar gösterilemedi; GoClick-TR önceden yazılan kurala göre kapalı kalır.**

Android sonucu: `SONUC-android.md`.

Ham kayıtlar: `../aday-0130c/kilitli/ab`, `../son-olcumler/tamamlama`, `../aday-0130c/kilitli/tuval-kapali`, `../aday-0130c/kilitli/tuval-acik`.
