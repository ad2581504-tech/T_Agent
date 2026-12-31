# Android 0.13.2, birinci aday: sonuç
31 Aralık 2026, 13.38-13.49 (TSİ). Koşu [52948930420](https://github.com/ad2581504-tech/T_Agent/actions/runs/52948930420). Kurallar: `ON_KAYIT.md`. Yapay zekâ kullanılmadı.

| 8 ayar komutu × 3 | Başarı | Yanlış "tamamlandı" |
|---|---|---|
| Aday, Türkçe arayüz | **12/24** (%50,0; %31,4-68,6) | 0 |
| Yayımlanan 0.13.1-faz3, Türkçe arayüz | **0/24** (%0-13,8) | 0 |
| Aday, İngilizce arayüz | 11/24 (%45,8; %27,9-64,9) | 0 |

- Aday Wi-Fi kapat, Wi-Fi aç, konum kapat ve karanlık mod aç komutlarının hepsini Türkçe arayüzde yaptı (12/12, kartta 0-1 sn). 0.13.1 hiçbirini yapamadı; sayfayı açıp son dokunuşu kullanıcıya bıraktı, "tamamlandı" demedi.
- Şartların dördü de tuttu (üçüncüsü boş kaldı: iki sürümün birlikte başardığı komut yok). **Bu kod 0.13.2-faz3 olarak yayımlandı.** Yayından önce ikinci bir aday denendi, çünkü ölçüm bir hatayı daha gösterdi: "Uçak modunu aç" iki arayüzde de olmuyor. 0.13.1 sürüm notu bunun yapıldığını söylüyordu; **o cümle yanlıştı**. Nedeni bulunamadı.
- Bluetooth, pil tasarrufu ve otomatik döndürme sayfalarında bu emülatörde dokunulacak anahtar görünmüyor (Bluetooth sayfasında anahtar yok, pil tasarrufu sayfası açılmıyor, döndürme sayfasında yalnız açıklama var). Bu üç komut hiçbir kolda olmadı; paydadan çıkarılmadı.
- İkinci aday uçak modunu düzeltemedi ve geri alındı: `../aday-0132b-android`.
