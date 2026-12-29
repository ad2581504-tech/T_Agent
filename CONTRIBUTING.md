# Katkıda Bulunma Rehberi: T-Agent

T-Agent, yaşlı kullanıcılar için Türkçe komutla çalışan bir bilgisayar ve telefon
asistanıdır (araştırma prototipi). Windows uygulaması Rust, Tauri 2 ve React ile,
Android uygulaması Kotlin ve Jetpack Compose ile yazılmıştır; iki uygulama da EVREN
model servisini kullanır.

Aşağıdaki derleme adımları Windows uygulaması içindir. Android için
[android/README.md](android/README.md) dosyasına bakın.

## Temel İlkeler

- **Varsayılan: Tümü Kapalı (default-deny):** Ekran yakalama, API erişimi,
  fare/klavye kontrolü ve overlay varsayılan olarak kapalıdır; açıkça izin
  verilmelidir.
- **Maskeleme kısmidir:** Ekrandan okunan metinde e-posta adresleri, bitişik yazılmış
  IBAN, dörderli yazılmış kart numaraları ve servis anahtarları maskelenir. Diğer
  kişisel veriler, görev cümlesi ve ekran görüntüsündeki yazılar modele açık gidebilir.
- **Prompt injection savunması:** GuardModel ile yerel desen taraması; ekran
  verisi JSON şemasıyla modele iletilir (serbest metin yığma yok).
- **Üretim yollarında `unwrap()` yok:** Tüm hatalar `Result` + `thiserror` ile
  yönetilir.

## Çalışma Ortamı (Geliştirme — Linux)

Rust (rustup) + `x86_64-pc-windows-msvc` hedefi yüklü olmalıdır:

```sh
rustup target add x86_64-pc-windows-msvc
export PATH="$HOME/.cargo/bin:$PATH"
```

Derleme ve denetim:

```sh
# Linux ana makine
cargo check --workspace
cargo test --workspace
cargo fmt --check
cargo clippy --workspace --all-targets -- -D warnings

# Windows çapraz derleme denetimi
cargo check -p agent-windows --target x86_64-pc-windows-msvc
cargo clippy -p agent-windows --target x86_64-pc-windows-msvc --all-targets -- -D warnings
```

## Kod Stili

- `cargo fmt` ile biçimlendirin (`cargo fmt --check` sıfır çıkış vermeli).
- `cargo clippy -D warnings` temiz olmalı (hem Linux hem Windows hedefi).
- `Result` döndüren işlevlerde `unwrap()`/`expect()` kullanmayın.
- Hata tipleri `thiserror` ile `agent_core::error::AgentError` üzerinden.
- Türkçe kullanıcı yüzü metinleri `label_tr` / `risk_description_tr` gibi
  yöntemlerle ve `assets/terminology_tr.json` sözlüğüyle tutarlı tutun.

## Pull Request İş Akışı

1. `main` dalından yeni bir özellik dalı açın.
2. Değişikliklerinizi yapın ve yukarıdaki denetimleri geçirin.
3. Birim testi ekleyin (yeni özellik/düzeltme için).
4. `CHANGELOG.md`'ye bir giriş ekleyin.
5. Pull Request açın ve inceleme talep edin.

## Güvenlik

EVREN servis anahtarı derlemede `EVREN_API_KEY` ortam değişkeninden okunur ve
asla depoya eklenmez. Derlenen kurulum dosyasının içinde bulunur, bu yüzden gizli
sayılmamalıdır. Güvenlik açığı bildirimleri için
proje maintenerlerine direkt başvurun.

## Lisans

Apache-2.0. `LICENSE` dosyasına bakın.
