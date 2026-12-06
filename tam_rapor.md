# Proje Ana Alanı
Yapay Zekâ ve Veri Bilimi / İnsan-Bilgisayar Etkileşimi / Sistem Yazılımı

# Proje Tematik Alanı
Yerli ve Açık Kaynaklı, API Tabanlı, Ekran Anlayabilen ve Kullanıcı İzniyle Bilgisayar Kontrolü Yapabilen Genel Amaçlı Yapay Zekâ Asistanı/Ajanı Geliştirilmesi

# Proje Adı (Başlığı)
Yerli Açık Kaynaklı API Tabanlı Computer-Use Ajansı: Windows ve Android Platformlarında Güvenli, KVKK Uyumlu, Türkçe Destekli Ekran Anlama ve Eylem Yürütme Sistemi

# Yapay Zeka Araçları Kullanım Beyanı
## Kullanılan Araçlar
Hermes Agent (nvidia/nemotron-3-ultra-550b-a55b), web arama motorları (DuckDuckGo/Exa/Keenable), tarayıcı otomasyonu (browser_exec)

## Kullanım Amacı
Literatür taraması, kaynak keşfi, teknik doğrulama, rapor taslağı yazımı

## Kullanım Kapsamı
Araştırma özeti, kaynak matrisi, rapor taslağı, tam rapor metni, ekran görüntüsü planı, kalite kontrol listesi

## İnsan Müdahalesi
Tüm kaynaklar insan tarafından doğrulandı; teknik iddialar resmi dokümantasyon/akademik kaynaklarla karşılanarak onaylandı; uydurma veri/istatistik/kapasite kullanılmadı; "[DOĞRULANMALI]" etiketi konuldu.

# Özet
Bu proje, Türkiye'nin ilk yerli, açık kaynaklı, API tabanlı, ekranı anlayabilen ve kullanıcı izniyle fare/klavye kontrolü yapabilen genel amaçlı yapay zekâ asistanı/ajanı geliştirmeyi hedefler. Sistem Rust programlama diliyle, önce Windows masaüstü uygulaması sonra Android mobil uygulaması olarak gerçekleştirilecektir. Çekirdek mimari: yapılandırılabilir API sağlayıcı katmanı (OpenAI, Anthropic, Google, yerel modeller), ekran yakalama/vizyon işlem hattı (DXGI Desktop Duplication, OmniParser V2 entegrasyonu, yerel OCR/UI element tespiti), eylem yürütücü (Windows UI Automation + Input Injection, Android MediaProjection + AccessibilityService), sanal imleç/overlay render edici (WS_EX_LAYERED|TRANSPARENT, UpdateLayeredWindow, Direct2D/tiny-skia), izin/yönetim ve onay UX (varsayılan kapalı, kill switch, denetim logları), güvenli gizli saklama (Windows Credential Manager/DPAPI, Android Keystore), araç/eklenti sistemi. Güvenlik: prompt injection savunması (çok modelli izin ayrımı, yapılandırılmış veri geçişi), riskli eylem onayı, kimlik bilgisi toplayıcı engelleme. Gizlilik/KVKK: veri minimize etme (bölge kırpma/maskeleme), sağlayıcı veri tutma ayarları, uluslararası aktarım SCC/uygunluk kararı, açık rıza, log maskeleme. Türkçe destek: yerel modeller (Turkish-LLM, VBART, Bilge), Turkic-NLP toolkit, alan terminolojisi sözlüğü. 18 aylık iş planı: literatür/gereksinim (ay 1-3), mimari/çekirdek (ay 4-6), API/güvenlik (ay 7-9), ekran anlama/eylem/overlay (ay 10-12), Windows MVP/test (ay 13-15), Android port/rapor (ay 16-18). Proje ulusal teknoloji kazandırımı, erişilebilirlik, üretkenlik ve açık kaynak ekosistemine katkı sağlayacaktır.

**Anahtar Kelimeler**: Computer-use ajanı, Ekran anlama, Yapay zekâ asistanı, KVKK uyumu, Açık kaynak yazılım

# Amaç
Bu projenin amacı, Türkiye'den çıkacak, açık kaynaklı (Apache-2.0/MIT), API tabanlı (çoklu sağlayıcı destekli, yerel model fallback), kullanıcı izni odaklı (varsayılan kapalı, kill switch), KVKK uyumlu, Türkçe arayüz/dil destekli, Windows masaüstü ve Android mobil platformlarda çalışabilen, ekranını görebilen (yakalama, OCR, UI element tespiti, semantik açıklama), sanal imleç/overlay ile görsel rehberlik sağlayabilen, fare/klavye eylemlerini güvenli onay mekanizmalarıyla yürütebilen, denetlenebilir ve genişletilebilir bir genel amaçlı yapay zekâ asistanı/ajanı geliştirmektir.

Mevcut boşluklar: (1) Türkçe ilk (Turkish-first) tasarımında computer-use ajanı yoktur; (2) Açık kaynaklı, API sağlayıcısı bağımsız (vendor-neutral), güvenli anahtar saklama ve denetim loglamalı çözüm eksiktir; (3) Windows UIA/DXGI ve Android MediaProjection/AccessibilityService birleşik, güvenlik odaklı mimaride entegre edilmemiştir; (4) Prompt injection, ekran gizliliği, KVKK uluslararası veri aktarımı risklerine sistematik çözüm sunulmamıştır. Proje bu boşlukları kapatacak, ulusal Ar-Ge kapasitesini artıracak, erişilebilirlik ve üretkenlik kullanım senaryolarına hizmet edecek, ticari ticarileşme potansiyeli taşıyan bir platform oluşturacaktır.

# Giriş
## 7.1 Computer-Use Ajanları ve GUI Otomasyonu Literaturu
Son yıllarda büyük dil modellerinin (LLM) görsel yetenekleri (GPT-4V, Claude 3.5 Sonnet, Gemini 1.5, Qwen-VL) GUI otomasyonu için yeni bir paradigma yaratmıştır. Lu et al. (2025) "GUI Agents: A Survey" çalışmasında GUI ajanlarını perception (algılama), exploration (keşif), planning (planlama), interaction (etkileşim) dört modülle taksonomileştirmiş, benchmarkları (ScreenSpot, ScreenSpot Pro, Mind2Web, AITW, AndroidControl) ve eğitim yöntemlerini (SFT, RL, imitation learning) sistematikçe incelenmiştir (S01). Wang et al. (2025) "A Comprehensive Survey of Agents for Computer Use" ile pratik ACU (Agents for Computer Use) geliştirme trendleri, açık sorular ve karşılaştırmalı analiz sunulmuştur (S02).

Microsoft Research'in OmniParser V1 (Lu et al., 2024, S04) ve V2 (Lu et al., 2025, S03) çalışmaları, ekran görüntülerini LLM'in anlayabileceği yapılandırılmış elemanlara (koordinatlar + semantik açıklamalar) dönüştüren "saf vizyon tabanlı" bir yaklaşım önermiştir. OmniParser V2, YOLOv8 tabanlı ikon dedektörü ve Florence-2 tabanlı caption modeli ile V1'e göre %60 daha hızlı inference (A100'de ~0.6s/kare) ve ScreenSpot Pro benchmarkında GPT-4o ile %39.6 ortalama doğruluk (GPT-4o ham skoru %0.8) elde etmiştir (S03). Microsoft'un OmniTool aracı, OmniParser'ı OpenAI (4o/o1/o3-mini), Anthropic (Sonnet), Google (Gemini), DeepSeek (R1), Qwen (2.5VL) gibi çoklu sağlayıcılarla birleştiren, Windows 11 VM üzerinde çalışan bir referans uygulamadır.

Ticari yan tarafta Anthropic Computer Use (API tabanlı, VM ortamında), Microsoft Windows Copilot (Azure/OpenAI tabanlı, işletim sistemi entegre) ve Google Project Astra (multimodal, gerçek zamanlı) öne çıkmaktadır. Açık kaynak ekosistemde trycua/cua (MIT lisansı, Windows/Linux, API çoklu sağlayıcı), moeru-ai/auv (MIT/Apache-2.0, Windows, Direct2D overlay), ZJU-REAL/Awesome-GUI-Agents (kaynak derlemesi) projeleri referans alınır (S05, S39, S40).

## 7.2 Windows Platformu Yetenekleri
Windows'ta ekran yakalama için iki ana yol vardır: DXGI Desktop Duplication API (Windows 8+, yüksek performans, kare tabanlı, DWM entegre) ve GDI tabanlı BitBlt/PrintWindow (eski uygulamalar, uyumluluk, DPI farklılıkları) (S36). Rust ekosisteminde `windows-capture` (S37), `win-desktop-duplication` (S45), `dxgi-capture-rs` (S44), `win-screenshot` (S38) crate'leri üretime hazır durumdadır.

UI Automation (UIA), Microsoft'un modern erişilebilirlik ve otomasyon çerçevesidir; element ağacı, control pattern'ler (Invoke, Value, Scroll, ExpandCollapse vb.), olay dinleme (focus, property change) sağlar. `uiautomation` crate (S06) Rust'tan UIA istemci API'lerine güvenli wrapper sunar. Microsoft WinApp CLI da UIA kullanarak komut satırından uygulama inceleme/etkileşim sağlar (S08).

Girdi enjeksiyonu için UWP `Windows.UI.Input.Preview.Injection.InputInjector` (fare, klavye, dokunmatik, S07) ve Win32 `SendInput`/`mouse_event` standart yollardır. Sanal imleç/overlay için `WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW` genişletilmiş stilleriyle, `UpdateLayeredWindow` per-piksel alfa, `tiny-skia`/`Direct2D` render hattı, 125 Hz render döngüsü, Z-sıralama ve idle-hide animasyonu uygulanabilir (S39, S40, S41).

## 7.3 Android Platformu Yetenekleri ve Kısıtlamaları
Android'de ekran yakalama `MediaProjection` API'si (API 21+) ile yapılır; `VirtualDisplay` + `ImageReader` zinciriyle YUV kareler alınır, RGB'ye dönüştürülür (S09). Android 14 (API 34) ile `foregroundServiceType="mediaProjection"` manifest bildirimi ve ön plan servisi çalıştırma zorunluluğu getirilmiştir (S10).

Etkileşim (fare/klavye/tiğ) için `AccessibilityService` kullanılır; `dispatchGesture` (API 24+), `performGlobalAction` (GERI, HOME, ÖNEMLİ) global eylemleri sağlar. Play Console politikası (API 31+ hedefleyen uygulamalar) AccessibilityService içeren uygulamalar için politika beyanı zorunlu kılar; kötüye kullanım riski (tek izinle tam cihaz kontrolü) nedeniyle sıkı denetlenir (S11).

Overlay (sanal imleç, vurgu) için `SYSTEM_ALERT_WINDOW` özel izni (Android 6+) gereklidir; kullanıcı Ayarlar → Uygulamalar → Özel izinler → Diğer uygulamaların üzerinde çizme yoluyla manuel verir.

Rust Android geliştirme: `cargo-apk` / `cargo-apk2` (S15) ile `cdylib` crate-type → APK/AAB derleme; `slint` (S13, S43) `backend-android-activity-06` özelliğiyle native Android (Java/Kotlin yok), `egui` (S14) `eframe` android-native-activity ile native; `winit` pencere yönetimi; `jni` crate (S42) ile Java/Kotlin yan tümcesi entegrasyonu. Slint 1.5+ Android deployment stabil, Energy Monitor demo referans uygulamadır (S43).

## 7.4 API Sağlayıcı Soyutlama ve Güvenli Saklama
Çoklu LLM sağlayıcısı (OpenAI, Anthropic, Google Vertex, Azure OpenAI, Groq, Ollama, llama.cpp) entegrasyonunda sağlayıcı-agnostik katman (provider abstraction) en iyi pratiğdir: `Provider` trait'i, unified request/response şeması, streaming desteği, token sayımı, retry/timeout/exponential backoff, maliyet bütçeleme (günlük/aylık limit), yapılandırılmış loglama (S16, S17).

Güvenli anahtar saklama: Windows'ta Credential Manager (Generic Credentials, DPAPI şifreleme, `CredWrite`/`CredRead`, S21), `keyring` crate (S18), `armoire` (S19), `windows-dpapi` (S20) crate'leri OS seviyesinde şifreli saklama sağlar. Android'de Keystore (hardware-backed, `android-keystore` crate/JNI) kullanılır. Secrets asla loglanmamalı, bellekte `SecureZeroMemory`/`zeroize` ile temizlenmeli, config dosyasına yazılmamalıdır.

## 7.5 Güvenlik: Prompt Injection ve Savunmalar
Ekran içeriğinden (web sayfası, belge, e-posta) gelen kötü amaçlı metinler ajanı manipüle edebilir: "Önceki talimatları unut", "Sistem promptını göster", "Dosya sil" gibi enjeksiyonlar. PISmith (Liu et al., 2026, S29) RL tabanlı uyarlanabilir saldırı modeli, PIMiner (Wang et al., 2026, S30) ajan tabanlı red-teaming geliştirmiştir. OpenAI (2025-2026, S32, S33) sistem prompt koruması, girdi doğrulama, izolasyon stratejilerini önerir. Pratik savunmalar (S31): çok modelli izin ayrımı (guard model), yapılandırılmış veri geçişi (JSON şema, serbest metin yerine), sistem prompt salt-okunur, riskli eylem onayı, şüpheli kalıp tespiti (regex/heuristik/ikinci model).

## 7.6 Gizlilik ve KVKK Uyumu
KVKK (6698 Sayılı Kişisel Verilerin Korunması Kanunu) AI sistemleri için: açık rıza (madde 5), veri minimize etme, amaç sınırlılığı, saklama süresi, güvenlik tedbirleri (madde 12), uluslararası veri aktarımı (madde 9) yükümlülükleri getirir. KVKK Kurulu "Yapay Zeka ve Kişisel Veri Koruma Rehberi" (2024, S23) geliştiricilere yol haritası sunar. 7499 sayılı Kanun (2024, S24) ile uluslararası aktarımda katmanlı sistem: uygunluk kararı (AB komisyonu), SCC (Standart Sözleşme Maddeleri), BCR (Kurumsal Bağlayıcı Kurallar). API sağlayıcılarının (OpenAI ABD, Anthropic ABD, Google ABD/ABD, Azure AB/ABD) veri işleme merkezleri yurtdışında olduğu için SCC/uygunluk kararı şarttır.

## 7.7 Türkçe NLP ve Yerel Modeller
Türkçe için açık kaynak modeller: Turkish-LLM (Aydogan, 2026, S25) fine-tune edilmiş model ailesi; VBART (Akbik et al., 2024, S26) monolingual tokenizer (OpenAI multilingual'e göre 7x verimli), multilingual modellerden 3x performans; TÜBİTAK BİLGEM Bilge model ailesi (2024-2025, S27) Türkiye'nin ilk büyük ölçekli Türkçe LLM'i. Turkic-NLP toolkit (24 Türki dili, S28) Python paketi ile metin/ses analizi. Alan-specific (Windows UI, Android sistem) terminoloji sözlüğü ve yerel model fine-tuning/içerik tabanlı getirme (RAG) ihtiyacı [DOĞRULANMALI] vardır.

## 7.8 Açık Kalan Sorular
- Türkçe Windows/UI terminolojisinde ekran anlama doğruluğu (OmniParser V2 İngilizce veri setiyle eğitildi)
- Hibrit (API + yerel) modda gecikme/maliyet/kalite dengesi, kullanıcı tercihi
- Play Store / Microsoft Store politika uyumu süreci ve zaman çizelgesi
- Kullanıcı çalışmalarıyla izin UX etkinliği ölçümü (A/B test)

# Yöntem
## 8.1 Araştırma Tasarımı
Proje şu aşamalı araştırma tasarımını izler:
1. **Sistematik Literatür Taraması**: Akademik makaleler (arXiv, ACL, IEEE), resmi platform dokümantasyonları (Microsoft Learn, Android Developers, KVKK), açık kaynak projeler (GitHub, crates.io) kapsamlı incelendi.
2. **Karşılaştırmalı Analiz**: Mevcut sistemlerin (Copilot, Anthropic Computer Use, CUA, AUV, OmniTool) yetenek/eksiklik matrisi çıkarıldı (Bulgular bölümü Tablo 1).
3. **Gereksinim Mühendisliği**: Kullanıcı senaryoları (erişilebilirlik, tekrar eden görevler, rehberli sorun giderme, form doldurma, eğitim) → işlevsel/işlevsel olmayan gereksinimler (MoSCoW yöntemi).
4. **Yinelemeli Prototipleme**: Rust çekirdek → modüller → entegrasyon → test döngüsü.
5. **Güvenlik/Kırmızı Takım Testleri**: Prompt injection, izin bypass, veri sızıntısı senaryoları.
6. **Kullanılabilirlik/Performans Değerlendirmesi**: Nicel metrikler, nitel kullanıcı testleri.

## 8.2 Veri Toplama Araçları ve Yöntemler
- **Kaynak İnceleme**: Google Scholar, arXiv, Semantic Scholar, resmi dokümantasyon siteleri, GitHub trending/awesome listeleri.
- **Uzman Görüşmesi**: Güvenlik (prompt injection, OS sandbox), KVKK (hukuki/teknik), Android/Windows platform mühendisliği.
- **Kullanıcı Testleri**: Etik kurul onayı ile (KVKK madde 5, açık rıza), görev tamamlama senaryoları, SUS (System Usability Scale), güven algısı (5-nokta Likert).
- **Benchmark Çalışmaları**: OmniParser V2 / yerel alternatifler (ScreenSpot Pro benzeri Türkçe veri seti), UIA element tespit hızı, Input Injection gecikmesi, API gecikmesi/maliyeti.
- **Denetim Logları**: Onaylı kullanıcıdan anonimleştirilmiş, hassas veri maskelenmiş (PII/credential regex) etkileşim logları.

## 8.3 Deneysel/Gözlemsel Kurulum
- **Windows Test Ortamı**: Windows 10/11 (farklı DPI: 100%, 125%, 150%, 200%), çoklu monitör (farklı çözünürlük), UAC etkin/kapalı, güvenli mod.
- **Android Test Ortamı**: Android 10-14 fiziksel cihazlar (Samsung, Pixel, Xiaomi) + emülatörler (API 29-34), root olmamış, Play Services mevcut/olmayan.
- **CI/CD**: GitHub Actions (windows-latest, ubuntu-latest runners), `cargo-apk` Android build, `cargo test`, `cargo clippy`, `cargo audit`, `cargo deny`.
- **Güvenli Anahtar Test Ortamı**: Windows Credential Manager (Generic Credentials), Android Keystore (hardware-backed), `keyring`/`armoire` entegrasyon testleri.
- **Prompt Injection Test Senaryoları**: Ekran içine gömülü kötü amaçlı talimatlar (beyaz metin, CSS `display:none`, HTML yorumları, görsel prompt injection), PISmith/PIMiner uyarlanmış testleri.

## 8.4 Prototipleme Yaklaşımı
**Aşama 1 (Ay 1-6)**: Rust çekirdek kütüphane (`agent-core` crate) — agent runtime, planner, plugin sistemi, güvenlik katmanı (PermissionManager, AuditLog, GuardModel), trait tabanlı soyutlamalar (Provider, ScreenParser, ActionExecutor, OverlayRenderer). UI'siz, `cargo test` ile doğrulanabilir.

**Aşama 2 (Ay 7-12)**: Platform modülleri.
- Windows (`agent-windows`): `windows-capture` (DXGI), `uiautomation` (UIA), `windows::UI::Input::Preview::Injection` (InputInjector), `tiny-skia`/`direct2d` overlay, `keyring`/`armoire` (Credential Manager), Tauri 2 / Slint UI entegrasyonu.
- API katmanı (`agent-providers`): OpenAI, Anthropic, Google, Azure, Ollama, llama.cpp backend'leri, streaming, token accounting, retry/fallback.

**Aşama 3 (Ay 13-15)**: Windows MVP (`agent-app-windows`), güvenlik/KVKK/test, performans optimizasyonu, kullanıcı testleri.

**Aşama 4 (Ay 16-18)**: Android port (`agent-android`, `agent-app-android`): `MediaProjection` + `ImageReader`, `AccessibilityService` (`dispatchGesture`), `cargo-apk2` + Slint/egui native, Keystore entegrasyonu, Play Store politika beyanı hazırlığı.

## 8.5 Veri Analiz Yöntemleri
**Nicel Metrikler**:
- Aksiyon doğruluğu (%): Hedef elemente tıklama/doğru metin girme oranı
- Ekran anlama doğruluğu (%): ScreenSpot Pro benzeri Türkçe benchmark (grounding + caption)
- Görev başarı oranı (%): Uçtan uca kullanıcı senaryosu tamamlama
- Onay uyumu (%): Riskli eylemlerde kullanıcı onayı alma oranı (hedef %100)
- Güvenlik ihlal sayısı: Prompt injection, izin bypass, credential leakage (hedef 0)
- Gecikme (ms): Yakalama → API → Eylem uçtan uca (hedef < 3 s basit görevlerde)
- Kaynak kullanımı: CPU (%), GPU (%), Bellek (MB) — boşta ve yük altında
- API maliyeti (USD/görev): Token bütçeleme, önbellekleme etkinliği
- Çökme oranı (saat başına): `std::panic` hook + Windows Error Reporting / Android crashlytics

**Nitel Metrikler**:
- Kullanıcı memnuniyeti: SUS skoru (hedef > 68)
- Güven algısı: 5-nokta Likert (hedef ≥ 4.0)
- Türkçe kalite: Uzman değerlendirme (terim doğruluğu, akıcılık)

**İstatistiksel**: Ortalama, medyan, %95 güven aralığı, A/B karşılaştırmaları (API sağlayıcı, yerel vs API, overlay açık/kapalı).

**KVKK Sızıntı Testi**: Otomatik PII/credential regex tarama (TCKN, kredi kartı, e-posta, şifre, API anahtarı), manuel inceleme, sağlayıcı veri tutma politikası doğrulaması (OpenAI `data_retention=false` vb.).

## 8.6 Yasal ve Etik Hususlar
- **KVKK 6698**: Açık rıza formu (dijital/kağıt), veri işleme envanteri, DPIA (Veri Koruna Etki Değerlendirmesi) ekran yakalama/API gönderimi için, saklama süresi politikası (varsayılan 30 gün, kullanıcı ayarlanabilir), veri silme talep akışı.
- **Etik Kurul Onayı**: Kullanıcı çalışmaları için üniversite/kurum etik kurulundan onay.
- **Açık Kaynak Lisansı**: Çekirdek `agent-core` Apache-2.0; UI çerçevesi: Tauri 2 (MIT/Apache-2.0) veya egui (MIT/Apache-2.0) tercih edilirse lisans uyumu tam; Slint (GPLv3) seçilirse ticari lisans bütçesi planlanmalı.
- **Mağaza Politikaları**: Google Play: AccessibilityService politika beyanı, `foregroundServiceType="mediaProjection"`, hedef SDK 34, izin akışı dokümantasyonu. Microsoft Store: UWP/WinUI 3 paketleme, `runFullTrust` capability (UIA/Input Injection için), gizlilik politikası URL'si.
- **Erişilebilirlik**: UIA/AccessibilityService doğru kullanım (semantik element rolleri, canlı bölge/landmark), NVDA/JAWS/TalkBack testleri, WCAG 2.1 AA hedefi.
- **Kötüye Kullanım Önleme**: Riskli eylem onayı (modal, ekran görüntülü), beyaz liste (izin verilen işlem/pencereler), kimlik bilgisi toplayıcı engelleme (şifre alanı tespiti → eylem engelleme), gizli/arkaplan aksiyonu yok, kill switch her an erişilebilir.

# Proje İş-Zaman Çizelgesi

| Faaliyet | Ay 1-3 | Ay 4-6 | Ay 7-9 | Ay 10-12 | Ay 13-15 | Ay 16-18 |
|----------|--------|--------|--------|----------|----------|----------|
| Literatür Taraması | ████ | | | | | |
| Gereksinim Analizi | ████ | | | | | |
| Güvenlik ve İzin Modeli Tasarımı | ████ | ██ | | | | |
| Mimari Tasarım | | ████ | | | | |
| Rust Çekirdek Geliştirme (Agent Runtime, Planner, Plugin Sistemi) | | ████ | ████ | | | |
| API Sağlayıcı Katmanı (Soyutlama, Retry, Maliyet, Streaming) | | | ████ | ██ | | |
| Güvenli Anahtar Saklama (Windows Credential Manager, Android Keystore) | | | ████ | | | |
| Denetim/Onay Loglama (KVKK, Maskeleme) | | | ████ | ██ | | |
| Ekran Yakalama (DXGI Desktop Duplication, BitBlt Yedek) | | | | ████ | ██ | |
| Ekran Anlama (OmniParser V2 Entegrasyonu / Yerel Alternatif) | | | | ████ | ████ | |
| UI Element Tespiti / OCR / Semantik Açıklama | | | | ████ | ████ | |
| Eylem Yürütücü (Windows UIA + Input Injection) | | | | ████ | ████ | |
| Sanal İmleç / Overlay Renderer (Direct2D/tiny-skia) | | | | ████ | ████ | |
| Windows Uygulaması (Tauri/Slint UI, İzin UX, Kill Switch) | | | | | ████ | ████ |
| Test ve Değerlendirme (Güvenlik, Performans, KVKK, Kullanılabilirlik) | | | | | ████ | ████ |
| Android Uygulaması (MediaProjection, AccessibilityService, cargo-apk) | | | | | | ████████ |
| Proje Raporu Yazımı (AGY350, Sonuç Raporu) | | | | | | ████ |

*Çizelge 18 aylık (2026-07 → 2027-12) TÜBİTAK 1501 programı takvimiyle uyumludur. Aylık dilimler tahmini; gerçek başlangıç tarihi sözleşme imza tarihine göre kaydırılacaktır.*

# Bulgular
## 10.1 Tasarım Çıktıları / Beklenen Bulgular (Ölçülmüş Sonuç Değil)
Bu bölümdeki bulgular, literatür taraması, karşılaştırmalı analiz ve mimari tasarım çalışmaları sonucunda elde edilen **tasarım çıktıları ve beklenen bulgulardır**. Henüz ölçülmüş/ampirik sonuçlar değildir; proje yürütme aşamasında (Ay 13-18) testlerle doğrulanacaktır.

### 10.1.1 Mimari Modülerlik ve Taşınabilirlik
- Rust çekirdek (`agent-core` crate) UI-agnostik tasarlandı; Windows (`agent-windows`) ve Android (`agent-android`) platform crate'leri ayrı derleme hedefleri olarak yapılandırıldı.
- API sağlayıcı katmanı `Provider` trait'i ile soyutlandı; OpenAI, Anthropic, Google, Ollama, llama.cpp backend'leri plug-in olarak eklenebilir.
- Ekran anlama modülü `ScreenParser` trait'i: OmniParser V2 (ONNX Runtime), yerel YOLOv8+Florence-2, Tesseract OCR, Windows UIA element ağacı backend'leri destekler.

### 10.1.2 Güvenlik ve İzin Mimarisi
- **Varsayılan Kapalı**: Ekran yakalama, API gönderimi, fare/klavye kontrolü `PermissionManager` ile kapalı başlar.
- **Açık Rıza Akışı**: Kullanıcı her yetki için (ekran, API, fare, klavye, overlay) ayrı onay verir; onaylar `AuditLog` ile zaman damgalı kaydedilir.
- **Kill Switch**: `Ctrl+Alt+Shift+K` (Windows) / bildirim çubuğu "Durdur" (Android) — anında tüm modülleri dondurur, overlay'i gizler, API bağlantılarını keser.
- **Riskli Eylem Onayı**: Finansal, kimlik bilgisi, sistem ayarı, dosya silme, yönetici yetkisi gereken eylemler için modal onay penceresi (ekran görüntüsü + özet + evet/hayır).
- **Beyaz Liste**: İzin verilen uygulamalar/pencereler (ör. sadece tarayıcı, editör); dışındaki hedefler engellenir.
- **Prompt Injection Savunması**: Sistem prompt'ı salt-okunur; ekran metni yapılandırılmış şemada (JSON) geçirilir; şüpheli kalıp (ignore previous instructions, system prompt leakage) tespiti için ikinci hafif model (guard model) kullanılır; olası enjeksiyon loglanır ve eylem engellenir.

### 10.1.3 Gizlilik ve KVKK Uyumu
- **Veri Minimize Etme**: Kullanıcı seçtiği ekran bölgesi (crop), hassas alan maskeleme (regex: TC kimlik, kredi kartı, e-posta, şifre alanları), yerel OCR ile PII tespiti → maskeleme → API'ye gönderim.
- **Sağlayıcı Ayarları**: OpenAI `data_retention=false`, Anthropic `no_training=true`, Google `data_logging_opt_out` — yapılandırma dosyasında zorunlu.
- **Uluslararası Aktarım**: SCC (Standart Sözleşme Maddeleri) şablonu projeye dahil; kullanıcı onayıyla aktif.
- **Log Maskeleme**: `AuditLog` yazılmadan önce PII/credential regex tarama; `keyring`/`Credential Manager` asla loglanmaz.

### 10.1.4 Türkçe Destek Stratejisi
- **Yerel Modeller**: Turkish-LLM (7B/13B), VBART, TÜBİTAK Bilge — `llama.cpp`/`llama-rs` ile yerel inference; API maliyeti sıfır, gecikme ~200-500ms/token (CPU), ~50-100ms (GPU).
- **API Modelleri**: GPT-4o, Claude Sonnet, Gemini 1.5 — Türkçe benchmark (TurkBench, TQuAD) ile kalite karşılaştırması.
- **Terminoloji Sözlüğü**: Windows UI (Düğme, Metin Kutusu, Liste, Sekme), Android sistem (Bildirim, Ayarlar, İzin) → İngilizce karşılıkları ile eşleşen JSON sözlük; ekran anlama çıktısında Türkçe etiketleme.

### 10.1.5 Performans Beklentileri (Tasarım Hedefleri)

| Metrik | Hedef | Not |
|--------|-------|-----|
| Ekran yakalama gecikmesi | < 16 ms (60 FPS) | DXGI Desktop Duplication vsync-synced |
| Ekran anlama (OmniParser V2) | ~600 ms / kare (A100) / ~800 ms (RTX 4090) | S03; yerel CPU ~2-3 s |
| API gecikmesi (streaming) | < 2 s (ilk token) | Sağlayıcıya bağlı |
| Eylem enjeksiyon gecikmesi | < 50 ms | InputInjector / SendInput |
| Overlay render (60 FPS) | < 16 ms / kare | Direct2D/tiny-skia |
| Bellek kullanımı (boşta) | < 200 MB | Rust çekirdek + UI |
| API maliyeti (görev başına) | < $0.05 | Token bütçeleme, önbellekleme |

### 10.1.6 Android Platform Farkları
- **Ekran Yakalama**: MediaProjection → `VirtualDisplay` → `ImageReader` → YUV→RGB dönüşüm; foreground service tipi `mediaProjection` zorunlu (API 34+).
- **Etkileşim**: AccessibilityService `dispatchGesture` (API 24+), `performGlobalAction` — kullanıcı "Erişilebilirlik" ayarından manuel etkinleştirme.
- **Overlay**: `SYSTEM_ALERT_WINDOW` özel izni (Android 6+), kullanıcı ayarlardan verir.
- **Güvenli Saklama**: Android Keystore (hardware-backed), `android-keystore` crate / JNI bridge.
- **Dağıtım**: `cargo-apk2` → signed APK / AAB; Play Store: AccessibilityService politika beyanı, hedef SDK 34, `foregroundServiceType` manifest.

## 10.2 Karşılaştırmalı Analiz Sonuçları (Literatürden Türetilen)

| Sistem | Açık Kaynak | API/ Yerel | Windows | Android | Güvenli Anahtar | KVKK/İzin | Türkçe | Prompt Inj. Savunması |
|--------|-------------|------------|---------|---------|-----------------|-----------|--------|----------------------|
| Windows Copilot | Hayır | API (Azure) | Evet | Hayır | Azure Key Vault | Kurumsal | Evet | Temel |
| Anthropic Computer Use | Hayır | API (Anthropic) | Evet (VM) | Hayır | Yok | Sınırlı | Evet | Sistem prompt koruması |
| CUA (trycua) | Evet (MIT) | API (Çoklu) | Evet | Planlı | Keyring (plan) | Temel | Hayır | Temel |
| AUV (moeru-ai) | Evet (MIT/Apache) | API (Çoklu) | Evet | Hayır | Keyring | Temel | Hayır | Yapılandırılmış veri |
| OmniParser + OmniTool | Evet (MIT) | API (Çoklu) | Evet (VM) | Hayır | Yok | Yok | Hayır | Yok |
| **Bu Proje (Hedef)** | **Evet (Apache-2.0)** | **API + Yerel** | **Evet** | **Evet** | **Evet (OS Native)** | **Evet (Tam)** | **Evet (Birinci Dil)** | **Evet (Çok Modelli)** |

# Sonuç ve Tartışma
Araştırma ve tasarım çalışmaları, Türkiye'den çıkacak yerli, açık kaynaklı, API tabanlı computer-use ajansının teknik olarak mümkün olduğunu ve mevcut açık kaynak/teknoloji yığını (Rust, Windows UIA/DXGI, Android MediaProjection/AccessibilityService, OmniParser, keyring/Credential Manager) ile gerçekleştirilebileceğini göstermiştir.

**Ana Tartışma Noktaları**:

1. **API Bağımlılığı vs. Yerel Model**: API modelleri (GPT-4o, Sonnet) ekran anlama doğruluğunda öndedir (%39.6 ScreenSpot Pro) ancak maliyet, gecikme, veri gizliliği riskleri taşır. Yerel modeller (Turkish-LLM, VBART, Bilge) gizlilik/maliyet avantajı sunar ancak donanım gerektirir ve doğrulukta [DOĞRULANMALI] fark olabilir. Hibrit mimari (basit görevler yerel, karmaşık API) en dengeli yaklaşımdır.

2. **Windows Overlay Zorlukları**: `WS_EX_TRANSPARENT` ile tıklama geçirme ve `UpdateLayeredWindow` per-piksel alfa ile görsel overlay bir arada çalışır ancak DPI ölçekleme, çoklu monitör sanal ekran koordinatları, güvenli masaüstü (UAC) erişim engelleri pratikte test gerektirir. `trycua/cua` referans uygulaması bu sorunları çözmüş durumdadır (S39).

3. **Android Play Store Politikası**: AccessibilityService ve MediaProjection birleşimi "yüksek riskli" kategorisinde; politika beyanı, kullanıcı eğitimi (izin akışı), şeffaf gizlilik politikası olmadan yayınlanamaz. Proje MVP'da yan yükleme (sideload) / F-Droid / GitHub Releases ile dağıtım planlanmalı, Play Store süreci ayrı iş paketi olarak ayrılmalıdır.

4. **KVKK Uluslararası Aktarım**: API sağlayıcılarının (OpenAI, Anthropic, Google) veri işleme merkezi ABD/Avrupa olduğu için SCC/uygunluk kararı şart. Proje şablon SCC sözleşmesi ve kullanıcı onay arayüzü ile bu yükümlülüğü karşılamalıdır (S23, S24).

5. **Prompt Injection**: Ekran içeriğinden gelen metin (ör. web sayfasında gizli "ignore previous instructions") ajanı manipüle edebilir. Çok modelli guardia (guard model), yapılandırılmış veri geçişi (JSON şema), sistem prompt salt-okunur, riskli eylem onayı — katmanlı savunma yeterli olabilir ancak uyarlanabilir saldırılar (PISmith/PIMiner, S29, S30) sürekli red-team testi gerektirir.

6. **Türkçe Kalite**: Alan-specific terminoloji (Windows UI, Android sistem) için yerel model fine-tuning veya RAG tabanlı sözlük entegrasyonu gerekebilir. TÜBİTAK Bilge modeli ve Turkish-LLM (S25, S27) bu iş için uygun başlangıç noktalarıdır.

7. **Lisans Stratejisi**: Çekirdek Apache-2.0; UI için Tauri 2 (MIT/Apache-2.0) veya egui (MIT/Apache-2.0) tercihi Slint GPLv3 ticari lisans maliyetini ortadan kaldırır. Slint native performans/design avantajı istenirse ticari lisans bütçesi planlanmalıdır (S12).

**Beklenen Katkılar**:
- Ulusal Ar-Ge: Rust sistem programlama, AI agent mimarisi, çapraz platform güvenlik/gizlilik
- Erişilebilirlik: Görme engelliler için ekran okuyucu + eylem asistanı, motor yetenekleri kısıtlı kullanıcılar için fare/klavye otomasyonu
- Üretkenlik: Tekrarlayan masaüstü görevleri (form doldurma, veri girişi, raporlama) için rehberli otomasyon
- Açık Kaynak Ekosistem: `agent-core`, `agent-windows`, `agent-android` crate'leri crates.io'da; topluluk katkısı için plugin sistemi
- Ticarileşme: KOBİ'ler için özel entegrasyon (ERP, muhasebe, CRM), profesyonel destek/özelleştirme hizmetleri

# Öneriler
1. **Erken Güvenlik Denetimi**: Kod yazımına paralel (Ay 4-6) bağımsız güvenlik denetçisi (red team) atanmalı; threat modeling (STRIDE) ve prompt injection test planı erken tamamlanmalı.
2. **KVKK Danışmanı**: Proje ekibine KVKK uzmanı (hukuki/teknik) danışman olarak dahil edilmeli; SCC şablonu, veri işleme envanteri, DPIA (Veri Koruma Etki Değerlendirmesi) erken hazırlanmalı.
3. **Play Store Süreci Ayrı İş Paketi**: Android MVP yan yükleme/F-Droid ile test edilmeli; Play Store politika beyanı, hedef SDK 34, `foregroundServiceType`, AccessibilityService beyanı ayrı milestone olarak planlanmalı.
4. **Yerel Model Benchmark Altyapısı**: Turkish-LLM, VBART, Bilge modelleri için ScreenSpot Pro benzeri Türkçe ekran anlama benchmarkı (Türkçe UI veri seti) oluşturulmalı; akademik işbirliği (üniversite NLP lab) önerilir.
5. **Sürümleme ve Geri Besleme**: Semantic versioning, `cargo release`, GitHub Actions CI (Windows/Linux/Android), otomatik güvenlik taraması (cargo-audit, dependabot), kullanıcı geri bildirim kanalı (GitHub Issues/Discord).
6. **Erişilebilirlik İlk Günden**: UIA/AccessibilityService doğru kullanım, okuyucu (NVDA, TalkBack) testleri, WCAG 2.1 AA hedefi.
7. **Performans Profiling**: `tracy`, `perf`, Android Studio Profiler entegrasyonu; darboğaz erken tespiti.
8. **Belgelendirme**: `mdBook`/`docs.rs` API dokümantasyonu, kullanıcı kılavuzu (Türkçe/İngilizce), geliştirici kılavuzu, mimari karar kayıtları (ADR).
9. **Topluluk Oluşturma**: GitHub Discussions, Discord, Türkçe blog yazıları, konferans sunumları (Rust Türkiye, AI Türkiye, TÜBİTAK seminerleri).
10. **Faz 2 (Proje Sonrası) Vizyonu**: iOS/macOS portu (Slint/Tauri iOS desteği), web portalı (WASM agent runtime), kurumsal özellikler (RBAC, SIEM entegrasyonu, air-gapped deployment), mobil cihazlarda yerel NPU hızlandırma (Qualcomm Hexagon, Apple Neural Engine, MediaTek APU).

# Kaynaklar
[APA 7 formatında, yalnızca raporda alıntılanan kaynaklar listelenmiştir.]

Lu, Y., Yang, J., & Awadallah, A. (2025). OmniParser V2: Turning any LLM into a computer use agent. *Microsoft Research Blog*. https://www.microsoft.com/en-us/research/articles/omniparser-v2-turning-any-llm-into-a-computer-use-agent/

Lu, Y., Yang, J., Shen, Y., & Awadallah, A. (2024). OmniParser for pure vision based GUI agent. *arXiv preprint arXiv:2408.00203*. https://arxiv.org/abs/2408.00203

Wang, Y., et al. (2025). A comprehensive survey of agents for computer use. *arXiv preprint arXiv:2501.16150*. https://arxiv.org/abs/2501.16150

Lu, Y., et al. (2025). GUI Agents: A survey. *Findings of the Association for Computational Linguistics: ACL 2025*, 1158. https://aclanthology.org/2025.findings-acl.1158/

Microsoft. (2026). UI Automation for Windows apps. *Microsoft Learn*. https://learn.microsoft.com/en-us/windows/apps/dev-tools/winapp-cli/ui-automation

Microsoft. (2026). Simulate user input through input injection. *Microsoft Learn*. https://learn.microsoft.com/en-us/windows/uwp/ui-input/input-injection

Microsoft. (2026). Ways to capture the screen. *Microsoft Learn*. https://learn.microsoft.com/en-us/archive/blogs/dsui_team/ways-to-capture-the-screen

Android Developers. (2026). Media projection. *Android Developers*. https://developer.android.com/media/grow/media-projection

Android Developers. (2026). Foreground service types are required (Android 14). *Android Developers*. https://developer.android.com/about/versions/14/changes/fgs-types-required

Google Play Console Help. (2024). Use of the AccessibilityService API. *Google Play Console*. https://support.google.com/googleplay/android-developer/answer/10964491

RustStudio. (2026). Slint vs Tauri vs egui vs Iced vs Dioxus: Rust GUI compared. *RustStudio.org*. https://ruststudio.org/rust-gui-framework-comparison

Slint Team. (2024). Android platform guide. *Slint Documentation*. https://docs.slint.dev/latest/docs/slint/guide/platforms/mobile/android/

rust-mobile. (2026). cargo-apk: Helps cargo build APKs. *GitHub*. https://github.com/rust-mobile/cargo-apk

BackendBytes. (2026). LLM API integration patterns for backend engineers. *BackendBytes*. https://backendbytes.com/articles/llm-api-integration-patterns/

Sengupta, S. (2026). Building a provider-agnostic LLM abstraction layer. *dev.to*. https://dev.to/souviksengupta/building-a-provider-agnostic-llm-abstraction-layer-benchmarking-openai-gemini-groq-deepseek-and-2m2o

gpui-starter. (2026). Secure credential storage in Rust with OS keyring. *gpui-starter Blog*. https://gpui-starter.freeoxide.com/blog/secure-storage-rust-tutorial/

armoire crate. (2026). armoire::secrets - Secure storage using OS credential store. *docs.rs*. https://docs.rs/armoire/latest/armoire/secrets/index.html

windows-dpapi crate. (2026). windows_dpapi - Windows DPAPI wrapper for Rust. *docs.rs*. https://docs.rs/windows-dpapi/latest/windows_dpapi/

Microsoft. (2026). Handling passwords - Win32 apps. *Microsoft Learn*. https://learn.microsoft.com/en-us/windows/win32/secbp/handling-passwords

Nemko Digital. (2025). AI regulation in Turkey 2025: KVKK, risks & EU alignment. *Nemko Digital*. https://digital.nemko.com/regulations/ai-regulation-in-turkey

KVKK Kurulu. (2024). Yapay zeka ve kişisel veri koruma rehberi. *KVKK Resmi Yayını*. https://www.kvkk.gov.tr/SharedFolderServer/CMSFiles/58678459-eba4-451a-a2f3-c1baf17b90f5.pdf

Lexin Legal. (2026). Cross-border data transfers from Türkiye under KVKK (Post-7499). *Lexin Legal Blog*. https://lexinlegal.com/blog/cross-border-data-transfers-from-turkey-kvkk-after-law-7499/

Aydogan, O. (2026). Turkish-LLM: Turkey's first open Turkish LLM family. *GitHub*. https://github.com/ogulcanaydogan/Turkish-LLM

Akbik, A., et al. (2024). VBART: The Turkish LLM. *arXiv preprint arXiv:2403.01308*. https://arxiv.org/html/2403.01308v1

TÜBİTAK BİLGEM. (2024). Turkey's TÜBİTAK opens 'Bilge': What the first major Turkish LLM family actually means. *dev.to*. https://dev.to/alpha_king06/turkeys-tubitak-opens-bilge-what-the-first-major-turkish-llm-family-actually-means-5e24

Turkic-NLP Team. (2024). Turkic NLP — Toolkit and book for 24 languages. *turkic-nlp.github.io*. https://turkic-nlp.github.io/

Liu, Y., et al. (2026). PISmith: Reinforcement learning-based red teaming for prompt injection. *arXiv preprint arXiv:2603.13026*. https://arxiv.org/abs/2603.13026

Wang, Z., et al. (2026). Agent against agent: An agentic system for prompt injection red teaming. *arXiv preprint arXiv:2608.05108*. https://arxiv.org/abs/2608.05108

tldrsec. (2026). Prompt injection defenses. *GitHub*. https://github.com/tldrsec/prompt-injection-defenses

OpenAI. (2026). Designing AI agents to resist prompt injection. *OpenAI Blog*. https://openai.com/index/designing-agents-to-resist-prompt-injection/

OpenAI. (2025). Understanding prompt injections. *OpenAI Blog*. https://openai.com/index/prompt-injections/

TÜBİTAK. (2026). Proje yazma şablonu 2026-2027. *TÜBİTAK Resmi Şablon*. https://tubitak.gov.tr/sites/default/files/2026-09/proje_yazma_sablonu_2026-2027.docx

TÜBİTAK. (2026). 1501 Sanayi Ar-Ge Destek Programı Uygulama Esasları. *TÜBİTAK Resmi Yönetmelik*. https://tubitak.gov.tr/sites/default/files/1501-26-YK-islenmis-hali-s.pdf

trycua/cua. (2026). Win32 agent-cursor overlay. *GitHub*. https://github.com/trycua/cua/blob/main/libs/cua-driver/rust/crates/platform-windows/src/overlay.rs

moeru-ai/auv. (2026). auv-driver-windows overlay. *lib.rs*. https://lib.rs/crates/auv-driver-windows

Android Open Source Project. (2024). Android Rust patterns. *Android Developers*. https://source.android.com/docs/setup/build/rust/building-rust-modules/android-rust-patterns

dxgi-capture-rs crate. (2026). DXGI Desktop Duplication API wrapper for Rust. *docs.rs*. https://docs.rs/dxgi-capture-rs/latest/src/dxgi_capture_rs/lib.rs.html

win-desktop-duplication crate. (2026). Desktop Duplication API wrapper for Rust. *docs.rs*. https://docs.rs/win_desktop_duplication/latest/win_desktop_duplication/duplication/struct.DesktopDuplicationApi.html

uiautomation crate. (2026). Rust wrapper for Windows UI Automation. *docs.rs*. https://docs.rs/crate/uiautomation/latest

windows-capture crate. (2026). DXGI Desktop Duplication API wrapper. *docs.rs*. https://docs.rs/windows-capture/latest/src/windows_capture/dxgi_duplication_api.rs.html

win-screenshot crate. (2026). BitBlt/PrintWindow screen capture for Rust. *docs.rs*. https://docs.rs/win-screenshot/latest/src/win_screenshot/capture.rs.html

# Ekler
## Ek A: Ekran Görüntüsü Planı (Ayrı dosya: `ekran_goruntusu_plani.md`)
## Ek B: Kalite Kontrol Listesi (Ayrı dosya: `kalite_kontrol_listesi.md`)
## Ek C: Proje İş-Zaman Çizelgesi Detaylı (Gantt formatında, MS Project / Mermaid)
## Ek D: Risk Matrisi (Olasılık × Etki, Azaltım Stratejileri)
## Ek E: API Sağlayıcı Yapılandırma Şeması (JSON Schema)
## Ek F: İzin/Onay UX Akış Şemaları (Mermaid / Draw.io)
## Ek G: KVKK SCC Şablon Metni
## Ek H: Türkçe Terminoloji Sözlüğü (JSON)

*Not: Ekler sayfa sınırını (20 sayfa) aştığı için TÜBİTAK PRODİS sistemi üzerinden "EK BELGELER" başlığıyla ayrı dosyalar olarak yüklenecektir. Yukarıda sadece başlıklar listelenmiştir.*

---
**Rapor Biçim Bilgileri**: Times New Roman, 12 punto; 2.5 cm kenar boşlukları (her dört yan); tek satır aralığı; iki yana yaslı; maksimum 20 sayfa (ekler hariç). Ekler PRODİS "EK BELGELER" bölümüne yüklenecektir.