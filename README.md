# T-Agent: TÜBİTAK Bilgisayar Kullanıcısı Ajanı

Windows masaüstünde çalışan, Türkçe öncelikli, API tabanlı bir
bilgisayar-kullanımı (computer-use) ajanı MVP'si. Rust + Tauri 2 çalışma alanı,
NVIDIA NIM API (varsayılan model `nvidia/nemotron-3.5-super-vl-120b-a12b`) ya da
Google Gemini üzerinden. TÜBİTAK
2026-2027 projesi. Apache-2.0 lisanslı, açık kaynak.

## Mimari

| Crate | Sorumluluk |
|-------|------------|
| `agent-core` | Arayüzden bağımsız çalışma zamanı: planlayıcı, izinler, denetim kaydı, guard modeli, risk/bütçe, tipler |
| `agent-bench` | TR-WinBench: 58 Türkçe Windows görevi, otomatik doğrulayıcılar ve `tr-winbench` çalıştırıcısı (bkz. [bench/README.md](bench/README.md)) |
| `agent-providers-nim` | NVIDIA NIM SSE streaming istemcisi |
| `agent-windows` | DXGI/GDI ekran yakalama, UIA ayrıştırma, girdi enjeksiyonu, overlay, Credential Manager saklayıcı |
| `src-tauri` | Tauri 2 masaüstü kabuğu, IPC komutları, durum yönetimi |
| `frontend/` | React + TypeScript + Vite arayüzü (sohbet, izin panosu, kill switch, denetim kaydı) |

## Güvenlik & Gizlilik (KVKK)

- **Default-deny:** Tüm yetenekler (ekran, API, fare, klavye, overlay) varsayılan olarak kapalıdır.
- **PII maskeleme:** TCKN, IBAN, kredi kartı, e-posta, telefon ve API anahtarları, modele giden **öğe listesinde** (ad, değer, metin dökümü) ve denetim kaydında maskelenir. Ekran görüntüsünde parola alanları karartılır; görüntüdeki diğer metinler maskelenmez (görüntü yine de API'ye gider).
- **Prompt injection:** `GuardModel` yerel desen taramasıyla ekran metnini tarar. Eşleşme olursa içerik API'ye gitmeden önce kullanıcıya sorulur; reddedilirse görev durur. Düğme/menü adlarındaki eşleşmeler yalnızca uyarıdır. Yalnızca görüntüde olan metin (UIA'da olmayan) taranmaz.
- **Sonuç doğrulama:** Model `done` dediğinde ekran yeniden yakalanır ve ayrı bir model çağrısı sonucun gerçekten ekranda olup olmadığını kontrol eder; kanıt yoksa görev sürer, tekrar tekrar doğrulanamazsa "başarısız" biter.
- **Tıklama ince ayarı (deneysel, varsayılan kapalı):** Öğe kimliği olmayan tıklamalarda hedef, küçük bir görsel modelle (Nemotron 3 Nano Omni) ekran görüntüsü üzerinde yeniden bulunur. Model hedefi bulamazsa planlayıcının noktası kullanılır.
- **Set-of-Marks (deneysel, varsayılan kapalı):** Ekran görüntüsünde tıklanabilir öğeler numaralı kutularla işaretlenir; model hedefi koordinat tahmin etmek yerine numarasıyla seçer.
- **Doğrudan uygulama açma:** Sık kullanılan uygulamalar ve Ayarlar sayfaları, Başlat menüsünde arama yerine sabit bir izin listesi üzerinden doğrudan açılır.
- **Hızlı komutlar:** "Not Defteri'ni aç", "sesi kıs", "ekran görüntüsü al" gibi tek adımlık istekler modele sorulmadan, ekran görüntüsü alınmadan uygulanır (NVIDIA kapalıyken de çalışır). Eylemler yine izin ve risk denetiminden geçer; liste `agent-core/src/fastpath.rs`'tedir.
- **API anahtarı:** Windows Credential Manager (keyring) ile saklanır; asla repoya commitlenmez (`.env` git'ten hariç tutulur).
- **Kill switch:** `Ctrl+Alt+Shift+K` (uygulama odakta olmasa da çalışır) veya arayüzdeki "Durdur" düğmesi.

## Nasıl çalışır

Her turda: ekran yakalanır → ekran görüntüsü (en fazla 1280 px genişlik) ve
UI Automation öğe listesi görsel dil modeline gönderilir → model sıradaki
1-3 eylemi JSON olarak döndürür → eylemler risk/izin katmanlarından geçip
uygulanır → ekran yeniden yakalanır. Model `done` diyene kadar (en fazla 30
tur) sürer.

**Yapay zekâ imleci:** Ajan çalışırken ekranda mavi bir ok imleci, yanında ne
yaptığını yazan bir etiket, tıklamalarda bir dalga ve ekran kenarında ince
mavi bir çerçeve görünür. İmleç tüm sistem üzerinde (her uygulamada)
çalışır, fare tıklamalarını engellemez ve ekran görüntülerine girmez.

**Model:** Varsayılan `nvidia/nemotron-3.5-super-vl-120b-a12b` (NVIDIA NIM, görsel girdi). Alternatifler: `moonshotai/kimi-k3.1-pro`, `qwen/qwen3.5-397b-a17b`.
Ekran görüntüsünü okuyabilen bir model gerekir; `NIM_MODEL` veya Ayarlar'dan
değiştirilebilir. Ayarlar `settings.json`'da kalıcı tutulur.

**NVIDIA yanıt vermezse:** Seçili model meşgulse (429/503, zaman aşımı)
görev, Ayarlar'da işaretli yedek NIM modelleriyle sırayla sürer. İsteğe bağlı
olarak OpenAI uyumlu bir yedek servis tanımlanabilir: Google Gemini, OpenRouter, Groq ya da
bu bilgisayarda çalışan Ollama (`http://localhost:11434/v1`) / LM Studio
(`http://localhost:1234/v1`). Yedek servis istenirse ana servis yapılabilir
(NVIDIA yedeğe geçer).

## Gereksinimler

- Rust (rustup) + hedef `x86_64-pc-windows-msvc` (Windows derleme/dağıtım için)
- Node.js + npm (frontend)
- NVIDIA NIM API anahtarı

## Kurulum (Geliştirme — Linux ana makine)

```sh
# 1. Depoyu klonlayın / açın
git clone <depo-adresi> T_Agent && cd T_Agent

# 2. Windows hedefini ekleyin (çapraz derleme denetimi için)
rustup target add x86_64-pc-windows-msvc

# 3. Ortam değişkenleri (.env — asla commitlemeyin)
cp .env.example .env   # veya NIM_API_KEY'i doğrudan .env'e yazın
# .env içeriği:
#   NIM_API_KEY=nvapi-...
#   NIM_BASE_URL=https://integrate.api.nvidia.com/v1
#   NIM_MODEL=moonshotai/kimi-k3.1-pro

# 4. Backend derleme denetimi (Linux ana makine; Tauri kabuğu hariç,
#    platform katmanı mock'larla çalışır)
cargo test --workspace --exclude tubitak-bilgisayar-kullanicisi
cargo fmt --all --check
cargo clippy --workspace --exclude tubitak-bilgisayar-kullanicisi --all-targets -- -D warnings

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
cd frontend && npm ci && cd ..
cargo tauri build   # arayüzü derler, exe + .msi üretir (src-tauri/tauri.conf.json)
```

`cargo-tauri` eklentisi gerekir: `cargo install cargo-tauri`.

## İstemci Uygulaması

1. Uygulamayı açın. Tüm izinler varsayılan olarak **kapalıdır**.
2. Ayarlar'dan NIM API anahtarını girin (Credential Manager'da saklanır).
3. Görevi yazın ve "Başlat"a basın (ör. "Not Defteri'ni aç ve Merhaba yaz").
4. İlk görevde API, ekran, imleç, fare ve klavye izinleri sorulur
   ("Her zaman izin ver" seçilirse bir daha sorulmaz). Riskli eylemlerde
   (ödeme, silme, yönetici ayarları) ayrıca onay istenir.
5. Ajanın ne yaptığını mavi yapay zekâ imlecinden izleyin.
6. Her şey denetim kaydına (PII maskeli) yazılır (Ayarlar → Kayıtlar).
7. Acil durdurma: `Ctrl+Alt+Shift+K` veya "Durdur".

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
