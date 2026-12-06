# Değişiklik Günlüğü

TÜBİTAK Bilgisayar Kullanıcısı Ajanı için belirgin değişiklikler bu dosyada
dokümante edilir.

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
