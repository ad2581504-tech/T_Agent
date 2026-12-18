## T-Agent Windows 0.10.0

### Kurulum
1. **Assets** bölümünden `.msi` dosyasını indirip çift tıklayın (eski sürümün üzerine kurulur, ayarlarınız korunur).
2. Windows uyarı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).

### Yerel konumlandırıcı (deneysel)
- Ayarlar > Gelişmiş'te yeni bölüm. "Modeli indir" ile GoClick-TR modeli bir kez indirilir (593 MB). Paket SHA-256 ile doğrulanır, tutmazsa açılmaz.
- Model hazır olunca "Tıklanacak yeri yerel modele sor" açılabilir. Açıkken tıklanacak yeri ekran görüntüsünden bilgisayarda çalışan bu küçük model bulur (tıklama başına yaklaşık 1 saniye). Sonuç veremezse ana modelin noktası kullanılır.
- Varsayılan olarak kapalıdır.
- Model T-Agent için Türkçe ekranlarla ince ayarlandı (GoClick-Base, MIT lisansı). Gerçek Türkçe masaüstü ekranlarında doğru tıklama oranı %23'ten %47'ye, Windows ekranlarında %75,5'ten %76,7'ye çıktı.
