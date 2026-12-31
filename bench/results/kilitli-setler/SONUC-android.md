# A ve B setleri: Android sonucu (yayımlanan 0.13.0-faz3)

Koşu 52882930533, 31 Aralık 2026, üç ayrı temiz emülatör (Android 16, İngilizce arayüz), her görev üç kez. Kurallar `ON_KAYIT.md`; görevler ve ölçütler 29 Aralık'ta kilitlendi. Düzeltmeleri yapan yapay zekâ aracı görevleri okumuştu: "görülmemiş" sayılamaz. Ham kayıt: `../kilitli-setler-android/kilitli-1..3`.

| Set | Başarı | %95 aralık | Yanlış "tamamlandı" | Ortanca süre | Hazır komutla | Yapay zekâyla |
|---|---|---|---|---|---|---|
| A (öğrencinin 10 görevi) | **12/30 (%40,0)** | 24,6-57,7 | 4 | 3,0 sn | 6/15 | 6/15 |
| B (başka bir yapay zekânın 10 görevi) | **12/30 (%40,0)** | 24,6-57,7 | 3 | 10,5 sn | 6/12 | 6/18 |

**Sonuç kötü ve Windows'tan (A 45/45, B 41/53) çok geride.** Telefonun en temel ayarları (Wi-Fi, titreşim, parlaklık) yapılamadı. B'nin 10 görevinden 4'ü A'dakiyle aynı, 3'ü çok benzerdir; iki set birbirinden bağımsız iki kanıt sayılmaz.

| Görev | Sonuç | Ne oldu |
|---|---|---|
| A-A01, A-A02, B-A02 fener | 9/9 | 3 sn |
| A-A06 saat, B-A09 tarih, B-A10 alarm sayısı | 9/9 | yapay zekâ ekrandan okudu; tarih 62-87 sn sürdü |
| B-A07 kişi kaydet | 3/3 | kaydetti ama "ekranda göremedim" dedi |
| A-A10 alarm listesi | 2/3, 1 yanlış | aşağıdaki nota bakın |
| A-A07, A-A08, B-A08 Wi-Fi aç/kapat | 0/9 | panel açıldı, anahtara dokunmak kullanıcıya bırakıldı ve bu açıkça söylendi |
| A-A04, B-A04 titreşim | 0/6 | hazır komut cümleyi tanımadı; yapay zekâ ayarlarda dolaştı |
| A-A05 parlaklığı azalt, B-A05 yüzde 20 | 1/6 | yapay zekâ kaydırma çubuğunu çekemiyor |
| A-A09 yarın 8'e alarm, B-A01 etiketli alarm | 0/6 | A: saat 05'te ölçüldü, telefon alarmı bugüne kuracağı için uygulama kurmadı ve nedenini söyledi. B: yapay zekâ saat seçicide takıldı |
| B-A06 Saat uygulamasında kronometre | 0/3 | cümlenin başı uygulama adı sanıldı |
| A-A03, B-A03 şarj yüzdesi | 0/6, 6 yanlış | aşağıdaki nota bakın |

Kayda elle bakınca görülenler (**sayılar değiştirilmedi**):
- 7 yanlış "tamamlandı"nın 6'sı şarj görevidir ve deneme düzeninden kaynaklanıyor. Deneme şarjı `dumpsys` ile yüzde 63'e ayarlar; bu yalnız durum çubuğunun okuduğu değeri değiştirir. Uygulama değeri pil sürücüsünden okudu ve emülatörün gerçek değeri olan 100'ü söyledi. Gerçek telefonda iki değer aynıdır.
- A-A10'un kalan denemesinde alarm listesi ekrandaydı; denetimin aradığı 08.00 alarmı deneme hazırlığında listeye girmemişti.

Bu sonuçtan sonra bu görevlerin takıldığı yerler düzeltildi (`../aday-0131-android`). Oradaki ölçüm görülmüş sette yapılır ve bu sonucun yerine geçmez.
