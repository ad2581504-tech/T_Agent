# Araştırma Özeti

## Proje Bağlamı
Türkiye'nin ilk yerli, açık kaynaklı, API tabanlı, ekranı anlayan ve kullanıcı izniyle bilgisayar kontrolü yapabilen genel amaçlı yapay zekâ asistanı/ajanı geliştirilmesi hedeflenmektedir. Proje Rust programlama diliyle, önce Windows masaüstü uygulaması sonra Android mobil uygulaması olarak gerçekleştirilecektir.

## Ana Araştırma Bulguları ve Boşluklar

### 1. Computer-Use Ajanları ve Ekran Anlama
- **Mevcut Durum**: Microsoft'un OmniParser V2 (2025), YOLOv8 tabanlı ikon dedektörü ve Florence-2 tabanlı caption modeli ile ekran görüntülerini yapılandırılmış elemanlara dönüştürmekte, ScreenSpot Pro benchmark'ta %39.6 doğruluk elde etmektedir (Lu et al., 2025). GUI ajanları literatürü hızla büyümüş; ACL 2025 Findings yayını (GUI Agents: A Survey) ve Awesome-GUI-Agents deposu kapsamlı taksonomi ve benchmark kaynakları sunmaktadır.
- **Boşluk**: Türkçe arayüzlerde (Windows Türkçe, yerel uygulamalar) ikon/buton tanıma ve semantik açıklama kalitesi test edilmemiştir. Yerel model/ayar entegrasyonu ve çevrimdışı/parça çevrimdışı çalışma modları eksiktir.

### 2. Windows Platformu: Ekran Yakalama, UI Automation, Girdi Enjeksiyonu, Overlay
- **Ekran Yakalama**: DXGI Desktop Duplication API (Windows 8+) yüksek performanslı, kare tabanlı yakalama sağlar; GDI BitBlt/PrintWindow yedek/uyumluluk yöntemidir. Rust crate'leri: `windows-capture`, `win-desktop-duplication`, `dxgi-capture-rs`, `win-screenshot` üretime hazır durumdadır.
- **UI Automation**: `uiautomation` crate (Rust wrapper) Windows UIA istemci API'lerine erişim sunar; Microsoft WinApp CLI da UIA kullanır.
- **Girdi Enjeksiyonu**: `Windows.UI.Input.Preview.Injection.InputInjector` (UWP) ve `SendInput` (Win32) fare/klavye simülasyonu için standart yollardır.
- **Sanal İmleç/Overlay**: `WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW` genişletilmiş stilleriyle, `UpdateLayeredWindow` per-piksel alfa ile tam sanal ekran kapsamında, tıklama geçiren, odaklanmayan overlay penceresi oluşturulabilir. `trycua/cua` ve `auv-driver-overlay-windows` referans uygulamaları vardır.
- **Boşluk**: DPI farklılıkları, çoklu monitör sanal ekran koordinatları, güvenli masaüstü (UAC, Ctrl+Alt+Del) erişim engellemeleri ve overlay Z-sıralama kalıcılığı pratikte zorluk yaratıyor.

### 3. Android Platformu: MediaProjection, AccessibilityService, Uygulama Mağzası Politikaları
- **Medya Projeksiyonu**: Android 5+ (API 21) `MediaProjection` API'siyle ekran yakalama; Android 14+ (API 34) `foregroundServiceType="mediaProjection"` manifest bildirimi ve ön plan servisi zorunluluğu getirmiştir.
- **Erişilebilirlik Servisi**: `AccessibilityService` global etkileşim (tıklama, metin girme, geri gitme) sağlar; Play Console'da API 31+ hedefleyen uygulamalar için politika beyanı zorunludur. Kötüye kullanım riski yüksek (tek izinle tam cihaz kontrolü).
- **Girdi Enjeksiyonu**: Erişilebilirlik servisi üzerinden `performGlobalAction`, `dispatchGesture` ile mümkündür; root/shell gerektirmeden kullanıcı izinli çalışır.
- **Overlay İzni**: `SYSTEM_ALERT_WINDOW` (Android 6+) özel izin gerektirir; kullanıcı ayarlardan manuel vermelidir.
- **Rust Android**: `cargo-apk` / `cargo-apk2`, `slint` (backend-android-activity-06), `egui` (eframe android-native-activity), `winit` ile tam Rust cdylib → APK derleme üretime hazır. JNI/`jni` crate ile Java/Kotlin yan tümcesi entegrasyonu mümkündür.
- **Boşluk**: Play Store politika uyumu (AccessibilityService beyanı, MediaProjection ön plan servisi), batarya/performans dengesi, üretkenlik/erişilebilirlik odaklı kullanım senaryolarında izin akışlarının UX tasarımı.

### 4. API Sağlayıcı Soyutlama, Güvenli Anahtar Saklama, Maliyet/Kontrol
- **Soyutlama Kalıpları**: OpenAI-uyumlu API standartlaştırması yaygın; ancak sağlayıcıya özel akışlar (Anthropic tool use, Google Vertex, Azure OpenAI) için sağlayıcı-agnostik katman (provider abstraction) gereklidir. Retry/timeout, token sayımı, streaming, maliyet bütçeleme, yapılandırılmış loglama en iyi uygulamalardır (2026 rehberleri).
- **Güvenli Saklama**: Windows: Credential Manager (DPAPI) / `keyring` / `armoire` / `windows-dpapi` crate'leri OS seviyesinde şifreli saklama sağlar. Android: Keystore / `android-keystore` / `cargo-apk` manifest entegrasyonu. Secrets asla loglanmamalı, bellekte `SecureZeroMemory`/zeroize ile temizlenmeli.
- **Veri Minimizasyonu**: Ekran bölgesi kırpma, maskeleme (redaction), yerel OCR ile hassas veri tespiti, sağlayıcı veri saklama ayarları (opt-out), telemetri opt-in.

### 5. Güvenlik, Gizlilik, KVKK Uyumu
- **KVKK (6698 Sayılı Kanun)**: Kişisel veri işleyen AI sistemleri için KVKK uyarınca açık rıza, veri minimize etme, amaç sınırlılığı, uluslararası veri aktarımı (SCC/uygunluk kararı) yükümlülükleri vardır. KVKK Kurulu'nun "Yapay Zeka ve Kişisel Veri Koruma" rehberi (2024) geliştiricilere yol haritası sunar.
- **Uluslararası Aktarım**: 7499 sayılı Kanun (2024) ile katmanlı sistem (uygunluk kararı, SCC, BCR) getirilmiştir; API sağlayıcısı ABD/Avrupa sunucularında veri işliyorsa aktarım mekanizması şart.
- **Prompt Injection**: Ekran içeriğinden gelen kötü amaçlı metinlerin ajanı manipüle etmesi riski (PISmith, PIMiner, OpenAI rehberleri 2025-2026). Çok modelli izin ayrımı, yapılandırılmış veri geçişi, girdi doğrulama, sistem prompt koruması önerilir.
- **İzin Modeli**: Ekran yakalama, fare/klavye kontrolü, API veri gönderimi varsayılan kapalı; kullanıcı onayı (consent), görsel kill switch / durdurma kısayolu, denetim/gizlilik logları (hassas veri maskeleyerek).

### 6. Türkçe NLP / Yerelleştirme
- **Açık Modeller**: Turkish-LLM (oğulcanaydogan), VBART (monolingual tokenizer 7x verimli), Trendyol bilingual modelleri (7B-70B), TÜBİTAK BİLGEM Bilge model ailesi (2024-2025).
- **Araç Zinciri**: `turkic-nlp` toolkit (24 Türki dili), Hugging Face Türkçe NLP Spaces, `turkish-nlp` GitHub topics.
- **Boşluk**: Alan-specific (Windows UI terminolojisi, Android sistem mesajları) çeviri/terim standardizasyonu, yerel model ile API modeli hibrit kullanımda Türkçe kalite karşılaştırması.

### 7. Rust Masaüstü Çerçevesi Seçimi
| Çerçeve | Mod | Android | Lisans | Not |
|---------|-----|---------|--------|-----|
| Tauri 2 | WebView | Evet (WebView) | MIT/Apache-2.0 | Web ekibi için en hızlı; paket boyutu küçük |
| Slint | Native (deklaratif) | Evet (native, cargo-apk) | GPLv3 / ticari | Tasarımcı-arkadaşlı .slint markup; 1.x stable |
| egui | Immediate mode | Evet (native, cargo-apk) | MIT/Apache-2.0 | Hızlı prototip, araç pencereleri; 0.x |
| Dioxus | React-like (WebView) | Evet (WebView) | MIT | React deneyimi olanlar için |
| Iced | Elm-style | Hayır (sadece masaüstü/web) | MIT | Tip-güvenli, temiz mimari |

**Öneri**: Windows MVP için **Tauri 2** (hızlı UI iterasyonu, web ekosistemi, sistem entegrasyonu plugin'leri) veya **Slint** (native performans, Android native, lisans dikkatli). Çekirdek Rust runtime (agent, planner, güvenlik, loglama) UI-agnostik kütüphane olarak ayrıştırılmalı.

## Metodoloji Yaklaşımı
1. **Literatür Taraması**: Yukarıdaki kaynaklar sistematik olarak incelendi.
2. **Karşılaştırmalı Analiz**: Mevcut açık kaynak (OmniParser, CUA, AUV) ve ticari (Windows Copilot, Anthropic Computer Use) sistemlerin yetenek/eksiklik matrisi.
3. **Gereksinim Analizi**: Kullanıcı senaryoları (erişilebilirlik, tekrar eden görevler, rehberli sorun giderme, form doldurma, eğitim) → işlevsel/işlevsel olmayan gereksinimler.
4. **Yinelemeli Prototipleme**: Rust çekirdek → API katmanı → Windows ekran anlama/eylem → izin/guvenlik → Android port.
5. **Güvenlik/Kırmızı Takım Testi**: Prompt injection, izin bypass, veri sızıntısı senaryoları.
6. **Kullanılabilirlik/Performans Testi**: Aksiyon doğruluğu, ekran anlama doğruluğu, görev başarı oranı, gecikme, CPU/GPU/bellek, API maliyeti, KVKK sızıntı testleri, Türkçe kalite, çökme oranı.

## İş-Zaman Çizelgesi (2026-2027, 18 ay)
Ay 1-3: Literatür Taraması, Gereksinim Analizi, Güvenlik/İzin Modeli Tasarımı
Ay 4-6: Mimari Tasarım, Rust Çekirdek Geliştirme (agent runtime, planner, plugin sistemi)
Ay 7-9: API Sağlayıcı Katmanı, Güvenli Anahtar Saklama, Denetim Loglama
Ay 10-12: Ekran Anlama (OmniParser entegrasyonu/yerel alternatif), Eylem Yürütücü (Windows UIA + Input Injection), Sanal İmleç Overlay
Ay 13-15: Windows Uygulaması (Tauri/Slint UI), Test ve Değerlendirme (KVKK, güvenlik, performans)
Ay 16-18: Android Uygulaması (MediaProjection, AccessibilityService, cargo-apk), Proje Raporu Yazımı

## Riskler ve Azaltım Stratejileri
- **API Bağımlılığı/Maliyet**: Çoklu sağlayıcı, yerel model fallback, maliyet bütçeleme, önbellekleme.
- **Veri Sızıntısı**: Bölge seçimi, maskeleme, yerel OCR, sağlayıcı veri tutma ayarları, KVKK SCC.
- **Ekran Gizliliği**: Varsayılan kapalı, açık rıza, kill switch, log maskeleme.
- **Kötüye Kullanım**: Riskli aksiyon onayı, beyaz liste, kimlik bilgisi toplayıcı engelleme, gizli aksiyon yok.
- **OS Güvenlik Kısıtlamaları**: UAC/guvenli masaüstü yakalama engeli → kullanıcı bilgilendirme; Android Play Store politika → erken beyan ve test.
- **Erişilebilirlik Uyumu**: UIA/AccessibilityService doğru kullanım, okuyucu uyumluluğu.
- **Gecikme**: OmniParser V2 ~0.6s/kare (A100), yerel CPU/GPU optimizasyonu, streaming API.
- **Model Güvenilirliği**: Doğrulama katmanı, insan onayı, hata geri bildirimi.
- **Türkçe Kalite**: Yerel model benchmark, terim sözlüğü, kullanıcı geri bildirimi.
- **Bakım/Lisans**: Apache-2.0/MIT çekirdek, GPLv3 Slint için ticari lisans planı veya Tauri/egui tercih.
- **App Store Politikaları**: AccessibilityService beyanı, MediaProjection ön plan servisi, kullanıcı izin akışı dokümantasyonu.

## Sonuç
Araştırma, Türkiye'nin ilk yerli, açık kaynaklı, API tabanlı computer-use ajanı için teknik altyapının (Rust, Windows UIA/DXGI, Android MediaProjection/AccessibilityService, OmniParser benzeri ekran anlama, güvenli anahtar saklama, KVKK uyumlu izin mimarisi) hazır olduğunu göstermektedir. Ana zorluklar: Türkçe arayüz performansı, güvenlik/izin UX tasarımı, çapraz platform mimari temizliği, Play Store/Windows mağazası uyumu. 18 aylık planla MVP (Windows) ve Android portu ulaşılabilir hedeflerdir.