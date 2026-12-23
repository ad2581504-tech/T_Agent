**T-Agent Android 0.12.0 (Faz 3): başladığı işi bitiren hazır komutlar ve takılma düzeltmesi**

**Yenilikler**
- Alarm, takvim, not ve hesap makinesi komutları işi sonuna kadar götürür ve sonucu ekrandan kontrol eder. Göremediği sonuca "kaydedildi" demez.
- Takvimde kaydetmeden önce formdaki başlık, gün ve saat onayladığınızla karşılaştırılır. Farklıysa ya da okunamıyorsa kaydedilmez.
- İstediğiniz alarm doğrudan kurulur; kurulmuş alarm için yeniden "kaydedeyim mi?" diye sorulmaz.
- "Chrome'da TÜBİTAK sitesini aç", "cuma günü saat 15'e randevu ekle" ve "hava durumu diye ara" gibi cümleler doğru anlaşılır.
- Yapay zekâ 7 saniyede yanıt vermezse yedek model de sorulur.

**Düzeltmeler**
- Gizlilik modu açıkken (varsayılan ayar) yapay zekâ görevleri "Düşünüyorum"da takılı kalıyordu.
- Onay verdikten sonra ekran değiştiyse eylem yapılmaz.

**Ölçümler**
- Telefonda (Redmi Note 13 Pro, HyperOS 3) 10 görev 3'er kez denendi: 30 denemenin 29'u doğru sonuç verdi. Bu sonuç bir önceki geliştirme sürümüne (dev.275) aittir. Tek hata, takvim kaydının yanlış güne yapılmasıydı.
- Hata düzeltildikten sonra (dev.280) telefonda yalnızca üç kontrol yapıldı: takvim, alarm ve not, birer deneme. Üçü de doğru çalıştı. 30 deneme bu sürümle yinelenmedi.
- 0.11.0 ile aynı telefonda ilk denemede 10 görevden 4'ü olmuştu.

**Bilinen eksikler**
- SMS: Google Mesajlar (Android 16) yazı alanını gizlediği için T-Agent Gönder düğmesine basamaz; mesajı hazırlar, siz gönderirsiniz.
- Not kontrolünden sonra Notlar uygulaması "Tümü" görünümünde kalabilir.

Kurulum adımları 0.1.1 sürüm notlarındakiyle aynıdır.
