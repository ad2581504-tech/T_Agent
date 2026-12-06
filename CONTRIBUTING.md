# Katkıda Bulunma Rehberi — TÜBİTAK Bilgisayar Kullanıcısı Ajanı

Bu proje, TÜBİTAK 2026-2027 kapsamında geliştirilen, Windows masaüstünde
çalışan Türkçe öncelikli bir bilgisayar-kullanımı (computer-use) ajanıdır.
Rust + Tauri 2 çalışma alanı ve NVIDIA NIM API kullanır.

## Temel İlkeler

- **Varsayılan: Tümü Kapalı (default-deny):** Ekran yakalama, API erişimi,
  fare/klavye kontrolü ve overlay varsayılan olarak kapalıdır; açıkça izin
  verilmelidir.
- **KVKK uyumlu:** PII (TCKN, IBAN, kredi kartı, e-posta, telefon, API anahtarı)
  API'ye gitmeden ve denetim kaydına yazılmadan önce maskelenir.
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

NIM API anahtarı `.env` ve Windows Credential Manager (keyring) ile
saklanır; asla repoya commitlenmez. Güvenlik açığı bildirimleri için
proje maintenerlerine direkt başvurun.

## Lisans

Apache-2.0. `LICENSE` dosyasına bakın.
