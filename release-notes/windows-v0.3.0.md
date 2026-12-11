## T-Agent Windows 0.3.0

Türkçe komutlarla bilgisayarı kullanan yapay zekâ ajanının Windows sürümü.

### Kurulum
1. Aşağıdaki **Assets** bölümünden `.msi` dosyasını indirin.
2. Çift tıklayın. Windows "bilgisayarınız korundu" uyarısı verirse **Ek bilgi → Yine de çalıştır** deyin (yükleyici henüz imzalı değil).
3. Uygulamayı açın, **Ayarlar**'dan NVIDIA NIM anahtarınızı (build.nvidia.com) girin. İsterseniz Google Gemini'yi de ekleyin (aşağıda).

### Bu sürümde
- **Hızlı komutlar:** "Not Defteri'ni aç", "ekran ayarlarını aç", "sesi kıs", "ekran görüntüsü al" gibi basit istekler modele sorulmadan anında yapılır; NVIDIA kapalıyken de çalışır.
- **NVIDIA yanıt vermezse görev durmaz:** sırayla diğer modellere (Nemotron, Kimi, Qwen), ardından ayarlıysa yedek servise geçilir.
- **Yedek servis:** Google Gemini, OpenRouter, Groq veya bilgisayarda çalışan Ollama / LM Studio. Yedek servis istenirse ana servis yapılabilir.
- Ayarlar kalıcı; bağlantı hatalarında asıl neden gösterilir; arayüz iyileştirmeleri.

### Google Gemini'yi eklemek
1. aistudio.google.com/apikey adresinden ücretsiz anahtar alın.
2. Ayarlar → "NVIDIA yanıt vermezse" → **Yedek servisi kullan** → Servis: **Google Gemini**.
3. Anahtarı "Anahtar" kutusuna yapıştırıp **Kaydet**. İsterseniz "Bu servisi ana servis yap"ı açın.

`TR-WinBench.zip`: değerlendirme seti çalıştırıcısı (araştırma için; normal kullanımda gerekmez).
