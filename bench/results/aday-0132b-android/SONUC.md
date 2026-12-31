# Android 0.13.2, ikinci aday: sonuç ve karar
31 Aralık 2026, 13.59-14.11 (TSİ). Koşu [52952065792](https://github.com/ad2581504-tech/T_Agent/actions/runs/52952065792). Kurallar: `ON_KAYIT.md`. Yapay zekâ kullanılmadı.

| 8 ayar komutu × 3 | Başarı | Dört hedef komut | Yanlış "tamamlandı" |
|---|---|---|---|
| İkinci aday, Türkçe arayüz | 11/24 | 11/12 | 0 |
| Yayımlanan 0.13.1-faz3, Türkçe arayüz | 0/24 | 0/12 | 0 |
| İkinci aday, İngilizce arayüz | 11/24 | 11/12 | 0 |

- Şartların hepsi tuttu ama **eklenen değişiklik işe yaramadı:** "Uçak modunu aç" yine 0/3 ve 0/3. Nedenle ilgili açıklamam doğrulanmadı.
- Hedef komutlardaki iki kayıp: Türkçe arayüzde ilk "Wi-Fi'yi aç" sırasında uygulama yeni açılmışken "yanıt vermiyor" uyarısı çıktı (aynı uyarı birinci ölçümde 0.13.1'de de çıkmıştı); İngilizce arayüzde ilk "Wi-Fi'yi kapat" dokunuşu tutmadı, uygulama bunu söyledi.

**Karar:** işe yaramayan ek geri alındı. 0.13.2-faz3 olarak, kendi kurallarını geçen **birinci adayın kodu** (`41be541`) yayımlanır; o kodun ölçümü `../aday-0132-android`'dedir. Üçüncü aday yapılmadı. Uçak modu, bilinen eksik olarak sürüm notuna yazılır.
