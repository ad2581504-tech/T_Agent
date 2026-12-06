# Değişiklik Günlüğü

TÜBİTAK Bilgisayar Kullanıcısı Ajanı için belirgin değişiklikler bu dosyada
dokümante edilir.

## [Yayımlanmadı]

### Değişenler
- Varsayılan model `moonshotai/kimi-k3.1-pro` (bilgisayar kullanımında daha güçlü); Ayarlar'da model önerileri
- Yapay zekâ imleci yenilendi: yumuşak gölgeli daha büyük ok, hafif kavisli ve yumuşak hızlanıp yavaşlayan hareket, basma efekti + iki halkalı tıklama dalgası, gölgeli etiket hapı, yazarken "Yazıyor •••" göstergesi, yuvarlak köşeli hedef vurgusu ve ekran kenarında yumuşak parıltı
- `cargo run -p agent-windows --example overlay_preview` imleç animasyonunu Windows olmadan PNG kareleri olarak üretir

## [0.2.0] — 2026-12 — Çalışan ajan döngüsü, yapay zekâ imleci, sade arayüz

### Değişenler
- Ajan döngüsü: tek seferlik plan yerine her turda ekran görüntüsü + öğe listesi modele gider, model sıradaki 1-3 eylemi seçer, ekran yeniden gözlemlenir (en fazla 30 tur)
- Ekran görüntüsü artık görsel dil modeline gerçekten gönderiliyor (önceden yalnızca öğe listesi gidiyordu); koordinatlar görüntü ↔ ekran arasında ölçekleniyor, `element_id` verilirse öğenin gerçek merkezi kullanılıyor
- Yapay zekâ imleci: mavi ok, eylem etiketi, tıklama dalgası, ekran kenarı çerçevesi; ekran görüntülerine girmez (`WDA_EXCLUDEFROMCAPTURE`)
- Arayüz baştan sadeleştirildi (tek görev kutusu, adım akışı, ayarlar paneli); logo ve vurgular mavi
- Model ayarları: Nemotron 3.5 Super VL için temperature 0.6 / top_p 0.95, isteğe bağlı düşünme modu

### Düzeltilenler
- Arayüz hiçbir ajan olayını işlemiyordu (olay JSON dizgesi olarak gönderiliyordu)
- Onay/izin kararları arka uca ulaşmıyordu (`request_id` → `requestId`)
- Durum, risk ve adım adları Rust'taki snake_case ile eşleşmiyordu
- `planner.rs`, `main.rs`, `App.tsx` içindeki bozuk Türkçe karakterler (modele bozuk sistem istemi gidiyordu)
- API anahtarı yokken uygulama açılışta çöküyordu; kaydedilen anahtar yeniden başlatmadan kullanılmıyordu
- "Hatırla" ile verilen izinler diske yazılmıyordu
- SSE akışında paket sınırına düşen Türkçe karakterler bozuluyordu
- Unicode yazımda tuş bırakma olayı gönderilmiyordu; hata/kill anında Ctrl/Alt/fare düğmesi takılı kalabiliyordu
- Kaydırma yönü ters, DXGI ekran sabitken her seferinde 450 ms bekleyip GDI'ye düşüyordu
- Ekran izni hiç istenmiyordu (ajan ekranı görmeden çalışıyordu); koordinatla tıklamalarda risk denetimi yapılmıyordu
- UIA ağacı ajanın kendi penceresini de gönderiyordu; artık ön plandaki pencere önce geziliyor
- Global `Ctrl+Alt+Shift+K` kısayolu README'de vardı ama uygulanmamıştı
- CI: Tauri kabuğu Linux'ta GTK olmadan derlenemiyordu; Windows işi eklendi, `npm ci` için kilit dosyası eklendi
- Repoya girmiş derleme çıktıları (.exe, günlükler) kaldırıldı

## [0.1.0] — 2026-12 — İlk MVP

### Eklenenler
- Çalışma alanı crate'leri: `agent-core`, `agent-providers-nim`, `agent-windows`, `src-tauri` (+ React/TS frontend)
- `agent-core`: `AgentRuntime` (plan → uygula → gözlemle → yeniden planla), `TaskPlanner`, `Provider` soyutlaması, `PermissionManager` (default-deny), `AuditLog` (PII maskeli JSONL), `GuardModel` (prompt injection), `RiskClassifier`, `Budget`, `SecureStore`, tüm paylaşılan tipler (`types.rs`)
- `agent-providers-nim`: NVIDIA NIM SSE streaming `chat/completions` istemcisi (`https://integrate.api.nvidia.com/v1`), varsayılan model `nvidia/nemotron-3.5-super-vl-120b-a12b`
- `agent-windows`: DXGI Desktop Duplication (birincil) + GDI BitBlt (yedek) ekran yakalama; uiautomation 0.25 eleman ağacı ayrıştırıcısı; UWP `InputInjector` + `SendInput` girdi enjeksiyonu; `WS_EX_LAYERED` katmanlı pencere + tiny-skia 125 Hz overlay render döngüsü; keyring → Windows Credential Manager güvenli saklayıcı; mock uygulamalar (Linux test/development)
- `src-tauri`: Tauri 2 kabuğu, 16 invoke komutu, `agent-event` IPC akışı, sistem tepsi kill-switch entegrasyonu, `tauri.conf.json` + MSI bundle yapılandırması + `build.rs`
- `frontend/`: React + TypeScript + Vite arayüzü (sohbet, hedef başlatma, izin panosu, kill switch, denetim kaydı, consent modalı, API anahtarı yönetimi), Türkçe öncelikli
- KVKK/PII maskeleme (TCKN, IBAN, kart, e-posta, telefon, API anahtarı), Türk terminoloji sözlüğü (`assets/terminology_tr.json`)
- Dağıtım dosyaları: `README.md`, `CHANGELOG.md`, `LICENSE` (Apache-2.0), `CONTRIBUTING.md`, `.gitignore`, `.env` (örnek, commitlenmez), GitHub CI iş akışı

### Kalite
- `cargo clippy -D warnings` temiz (Linux + `x86_64-pc-windows-msvc`)
- `cargo fmt --check` temiz
- Tüm birim testleri geçiyor (Linux)
- Üretim yollarında `unwrap()` yok
