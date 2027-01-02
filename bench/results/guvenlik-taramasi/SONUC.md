# Kod ve bağımlılık taraması (1 Ocak 2027, 0.14 adayı)

Ücretsiz araçlar, tek geçiş. Bulguları yapay zekâ aracı inceledi; bir güvenlik uzmanının denetimi değildir.

| Araç | Bulgu | Değerlendirme |
|---|---|---|
| cargo-audit (Rust) | `serde_json` 1.0.155: 3 kayıt | **Düzeltildi:** 1.0.158'e yükseltildi |
| | `zip` 2.6.1: 6 kayıt (en yükseği 9,1) | Kod sorunlu `ZipStreamReader` ve `ZipArchive::extract` işlevlerini çağırmıyor. Yalnızca SHA-256 özeti tutan kendi model dosyamızı açıyor ve bilinen adları yazıyor (`src-tauri/src/local_model.rs`). Sürüm yükseltilmedi, sınırlılık olarak durur |
| | `chrono`, `paste`: bakımı bırakılmış | Bilinen açık yok; değiştirilmedi |
| npm audit (arayüz) | `vite` kritik, `esbuild` orta | Yalnızca geliştirme sunucusunu ilgilendiriyor; kullanıcıya giden programda bu sunucu yok. Yükseltme büyük sürüm değişikliği istediği için bırakıldı |
| Semgrep açık kuralları (Rust, Kotlin, JS, TS, gizli anahtar, GitHub Actions) | 162 kayıt, "hata" düzeyinde 0 | 43 uyarı GitHub adımlarının sabit sürüme bağlanmaması, 1'i iş akışında ortam değişkeni; kalanı bilgi notu. Depoda anahtar bulunmadı |

- Taranmayan: Android'in Gradle bağımlılıkları, çalışan uygulamaya saldırı denemesi, EVREN servisi.
- Bilinen açık sınır: servis anahtarı uygulamanın kurulum dosyasında durur.
