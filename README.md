# TÜBİTAK Bilgisayar Kullanıcısı Ajanı

Windows masaüstünde çalışan, Türkçe öncelikli, API tabanlı bir
bilgisayar-kullanımı (computer-use) ajanı MVP'si. Rust + Tauri 2 çalışma alanı,
NVIDIA NIM API (`nvidia/nemotron-3.5-super-vl-120b-a12b`) üzerinden. TÜBİTAK
2026-2027 projesi. Apache-2.0 lisanslı, açık kaynak.

## Mimari

| Crate | Sorumluluk |
|-------|------------|
| `agent-core` | Arayüzden bağımsız çalışma zamanı: planlayıcı, izinler, denetim kaydı, guard modeli, risk/bütçe, tipler |
| `agent-providers-nim` | NVIDIA NIM SSE streaming istemcisi |
| `agent-windows` | DXGI/GDI ekran yakalama, UIA ayrıştırma, girdi enjeksiyonu, overlay, Credential Manager saklayıcı |
| `src-tauri` | Tauri 2 masaüstü kabuğu, IPC komutları, durum yönetimi |
| `frontend/` | React + TypeScript + Vite arayüzü (sohbet, izin panosu, kill switch, denetim kaydı) |

## Güvenlik & Gizlilik (KVKK)

- **Default-deny:** Tüm yetenekler (ekran, API, fare, klavye, overlay) varsayılan olarak kapalıdır.
- **PII maskeleme:** TCKN, IBAN, kredi kartı, e-posta, telefon ve API anahtarları API'ye gitmeden ve denetim kaydına yazılmadan önce maskelenir.
- **Prompt injection:** `GuardModel` yerel desen taramasıyla ekran metnini tarar; engellenen içerik API'ye çıkmaz.
- **API anahtarı:** Windows Credential Manager (keyring) ile saklanır; asla repoya commitlenmez (`.env` git'ten hariç tutulur).
- **Kill switch:** `Ctrl+Alt+Shift+K` (Windows) ve sistem tepsi "Durdur" ile anlık durdurma.

## Gereksinimler

- Rust (rustup) + hedef `x86_64-pc-windows-msvc` (Windows derleme/dağıtım için)
- Node.js + npm (frontend)
- NVIDIA NIM API anahtarı

## Kurulum (Geliştirme — Linux ana makine)

```sh
# 1. Depoyu klonlayın / açın
cd /home/gh0st/Desktop/Tübitak

# 2. Windows hedefini ekleyin (çapraz derleme denetimi için)
rustup target add x86_64-pc-windows-msvc

# 3. Ortam değişkenleri (.env — asla commitlemeyin)
cp .env.example .env   # veya NIM_API_KEY'i doğrudan .env'e yazın
# .env içeriği:
#   NIM_API_KEY=nvapi-...
#   NIM_BASE_URL=https://integrate.api.nvidia.com/v1
#   NIM_MODEL=nvidia/nemotron-3.5-super-vl-120b-a12b

# 4. Backend derleme denetimi (Linux ana makine)
export PATH="$HOME/.cargo/bin:$PATH"
cargo check --workspace
cargo test --workspace
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings

# 5. Windows hedefi denetimi (çalıştırılamaz, sadece derlenir)
cargo check -p agent-windows --target x86_64-pc-windows-msvc
cargo clippy -p agent-windows --target x86_64-pc-windows-msvc --all-targets -- -D warnings

# 6. Frontend
cd frontend
npm install
npx tsc --noEmit
npm run build
cd ..
```

## Windows'ta Derleme ve Dağıtım (.msi)

Windows makinesinde:

```sh
cargo build --release --workspace
cargo tauri build   # src-tauri/tauri.conf.json bundle → .msi (MSI hedefi)
```

`cargo-tauri` eklentisi gerekir: `cargo install cargo-tauri`.

## İstemci Uygulaması

1. Uygulamayı açın. Tüm izinler varsayılan olarak **kapalıdır**.
2. Ayarlardan NIM API anahtarını girin (Credential Manager'da saklanır).
3. Bir hedef girin ve "Başlat"a basın (ör. "Notion'da yeni bir sayfa aç").
4. Ajan plan üretir, riskli eylemlerde onay modalı gösterir, izin gerektiren
   eylemlerde izin panosundan onay ister.
5. Ekrandaki sanal imleç ve vurgular overlay ile gösterilir.
6. Her şey denetim kaydına (PII maskeli) yazılır.
7. Acil durdurma: `Ctrl+Alt+Shift+K` veya tepsiden "Durdur".

## Dosya Düzeni

```
.
├── agent-core/           # UI-agnostic runtime
├── agent-providers-nim/  # NVIDIA NIM sağlayıcısı
├── agent-windows/        # Windows platform katmanı
├── src-tauri/            # Tauri 2 kabuğu (main.rs, commands.rs, state.rs, ipc.rs, tauri.conf.json, build.rs)
├── frontend/             # React + TypeScript + Vite
├── assets/terminology_tr.json  # Türk terminoloji sözlüğü
├── .env                  # NIM API anahtarı (commitlenmez)
├── .gitignore
├── LICENSE               # Apache-2.0
├── README.md
├── CHANGELOG.md
├── CONTRIBUTING.md
└── Cargo.toml            # Çalışma alanı kökü
```

## İletişişim / Lisans

Apache-2.0. Daha fazla bilgi için `CONTRIBUTING.md` ve `LICENSE` dosyalarına
bakın.
