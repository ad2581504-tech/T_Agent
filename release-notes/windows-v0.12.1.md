## T-Agent Windows 0.12.1

### Kurulum
1. **Assets** bölümünden `.msi` dosyasını indirip çift tıklayın (eski sürümün üzerine kurulur, ayarlarınız korunur).
2. Windows uyarı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).

### Yenilikler
- **0.12.1 düzeltmesi:** Hesap Makinesi ve Ayarlar gibi uygulamalarda açılır listeden seçim yapılamıyordu; düzeltildi.
- **Yazılar artık doğru gidiyor:** Windows 11 Not Defteri'nde metni bozan hata ("aaaa", "))))") giderildi; yazılan metin okunup denetleniyor.
- **Hesap Makinesi:** işlem tek seferde yazılıyor, "1.2" gibi ondalıklar Türkçe ayara çevriliyor.
- **Dosya işleri:** klasör açma, taşıma, kopyalama ve ad değiştirme doğrudan yapılıp denetleniyor; Gezgin'de tek tek tıklanmıyor.
- **Doğru pencere:** araya giren pencereye yazı ya da tuş gönderilmiyor; arkadaki pencereye tıklanacaksa önce öne alınıyor.
- **Yapılmamış işe "bitti" deme çok azaldı.** Ne yapılacağı belirsiz isteklerde ("şunu düzelt") ajan önce soruyor.
- Silme gibi riskli işlerde onay kuralları aynı; klavyeyle silme de onaya giriyor.

### Ölçüm
Gerçek Windows 11'de aynı 61 görev, üçer kez (GitHub Actions):

| | 0.11.0 | 0.12.0 |
|---|---|---|
| Başarı | 136/183 | 182/183 |
| Yapmadan "bitti" deme | 32 | 0 |
| Ortanca süre | 30 sn | 4 sn |

Düzeltmeler bu görevlerin hatalarına bakılarak yapıldı. Daha önce hiç görülmemiş 30 yeni görevde 0.11.0 16/30, bir önceki deneme kodu 27/30 yaptı (elle incelenmiş sonuç).

### Bilinen durum
- Yapay zekâ bazen ekrandaki metni yanlış okuyabiliyor ya da yanlış satırı silebiliyor; önemli belgelerde sonucu kontrol edin.
