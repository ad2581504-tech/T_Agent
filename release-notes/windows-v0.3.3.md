## T-Agent Windows 0.3.3

### Kurulum
1. **Assets** bölümünden `.msi` dosyasını indirip çift tıklayın (eski sürümün üzerine kurulur, ayarlarınız korunur).
2. Windows uyarı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).

### Yeni hızlı komutlar
- **"Saat kaç?", "Bugün günlerden ne?"**: bilgisayarın saatinden hemen yanıtlanır, ekranda hiçbir şey yapılmaz.
- **"Ekranı büyüt" / "ekranı küçült" / "büyüteci kapat"**: Windows Büyüteç ile yazıları büyütür.
- **"Emoji panelini aç"**.
- Hızlı komutlar günlük harcama sınırı dolsa da çalışır (jeton harcamazlar).

### NVIDIA'ya ulaşılamadığında daha hızlı geçiş
- NVIDIA'ya hiç bağlanılamıyorsa (internet, güvenlik duvarı, DNS) her model için ayrı ayrı beklenmez: doğrudan yedek servise (ör. Gemini) geçilir.
- Bu durum 3 dakika hatırlanır; görevin sonraki adımları da beklemeden yedek servisle devam eder. Adım listesinde "NVIDIA'ya az önce ulaşılamadı; yedek servis kullanılıyor" notu görünür.
- Bağlantı hatasında aynı sunucu yalnızca bir kez yeniden denenir (önceden ~48 sn bekleniyordu).

### Arayüz ve erişilebilirlik
- Küçük açıklama yazıları büyütüldü (13 → 14 px).
- Koyu temada uyarıdaki "Anahtar ekle" bağlantısı artık okunaklı.
- Ekran okuyucular örnek görevleri düğme olarak okuyor.
- Pencere küçükken boş ekran başlığı görünür kalıyor.
- Boş ekrandaki hızlı komut örneklerine "Ekranı büyüt" ve "Saat kaç?" eklendi.

### TR-WinBench
- `quick` kategorisine 3 görev eklendi (Not Defteri'ne yazma, Hesap Makinesi'nde hesaplama, İndirilenler klasörü); toplam 61 görev.
