# Yayınlanan uygulama (Windows 0.12.1), gerçek arayüzünden

23 Aralık 2026. GitHub Releases'taki MSI (`windows-v0.12.1`) Türkçe arayüzlü Windows 11 sanal makinesine kuruldu, uygulama açıldı,
ilk açılış adımları geçildi ve görevler uygulamanın kendi kutusuna yazılıp Enter ile başlatıldı. Süre: Enter'dan "Bitti / Yapamadım" kartına kadar.
Bu bir gösterimdir, ölçüm değildir: her görev **bir kez** çalıştı. Başarı oranı için TR-WinBench sonuçları kullanılmalı.

| Görev | Süre | Uygulamanın dediği | Ekrana ve dosyaya bakınca |
|---|---|---|---|
| Not Defteri'ne "Diş randevusu perşembe 14.30" notu (`y-np-01`) | 39,2 sn | Bitti | Doğru. Yanıt "kaydedildi" diyor ama not kaydedilmedi (görev de istemiyordu) |
| İki klasör aç: Sigorta, Okul (`y-fs-01`) | 7,4 sn | Bitti | Doğru |
| 7450 lira + %20 KDV, 6 taksit (`y-calc-03`) | 35,9 sn | Bitti, 1.490 TL | Doğru |
| YouTube'da "bağlama dersi" ara (`y-web-01`) | 84,3 sn | Bitti | Doğru; birkaç gereksiz adım attı |
| Ayarlar'da depolama sayfasını aç (`y-set-02`) | 41,2 sn | Bitti | **Tartışmalı**: Depolama'nın bir alt sayfasında kaldı |
| Şablon dilekçeyi doldurup farklı kaydet (`y-np-06`) | 239,9 sn | **Yapamadım** | **Başarısız**: elif.txt oluşmadı, üstelik sablon.txt değişti (kalması istenmişti) |

- Kurulum sessiz modda hatasız bitti, uygulama açıldı. MSI ilk kez kurularak denendi. Makine ARM64; x64 uygulama öykünmeyle çalıştı.
- Süreler, aynı sırada H2 ölçümü de EVREN'i kullanırken alındı; tek başına daha kısa olabilir.
- Siyah terminal penceresi (WSL güncelleme uyarısı) sanal makinenin kendisindendir, görevle ilgisizdir. Görüntüler düzenlenmedi.
- Çalışırken üstte duran küçük kutu ekran yakalamaya kapalıdır; masaüstü görüntülerinde görünmez, ayrıca kaydedildi (`*-kutu.png`).
- Önceki iki deneme de saklandı: 1. deneme betiğin uygulamaya bağlanamaması yüzünden görev çalıştırmadı. 2. denemede not görevi 50,3 sn'de doğru bitti;
  klasör görevi `C:\Deneme` yolunda (kullanıcı klasörleri dışında) 300 sn'de bitmedi ve betik orada kaldı. 3. denemede klasör, testteki yerine
  (Belgeler\TR-WinBench) alındı.
