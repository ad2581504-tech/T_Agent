**T-Agent Android 0.2.1 (Faz 2): hizmet tanılaması, Google Gemini, yeni hazır komutlar**

### Düzeltmeler
- **"Bu hizmet düzgün çalışmıyor" sorunu:** Hizmetin kendisi çökmüyor (Android 16 emülatöründe hizmet
  açılıp bağlandığı her sürümde otomatik test ediliyor). Xiaomi/Redmi/POCO (HyperOS) telefonlar,
  otomatik başlatma izni olmayan uygulamaların erişilebilirlik hizmetini arka planda durduruyor.
  Uygulama artık "kapalı" ile "açık ama çalışmıyor" durumunu ayırıyor ve ana ekranda adım adım çözüm
  gösteriyor: **Otomatik başlatma**, **Pil ayarı → Kısıtlama yok**, son uygulamalarda **kilitleme**,
  sonra hizmeti kapatıp açma. Düğmeler doğrudan ilgili ekranları açar.
- Uygulama çökerse hata bilgisi Ayarlar → Tanılama'da görünür ve kopyalanabilir.

### Yenilikler
- **Google Gemini** desteği: Ayarlar'da ana servis olarak NVIDIA veya Google Gemini seçilebilir;
  "Yedek servisi kullan" açıkken biri yanıt vermezse diğerine geçer. Ücretsiz Gemini anahtarı için
  adım adım anlatım ve "Google AI Studio'yu aç" + "Panodan yapıştır" kısayolları. Varsayılan model: gemini-3.8-flash.
- **Yeni hazır komutlar:** "Şarjım kaç?", "Saat kaç?", "Bugün ayın kaçı?", "Titreşime al",
  "Zil sesini aç", "Bluetooth'u aç/kapat", "Konumu aç", "Uçak modunu aç", "Mobil veriyi aç".
