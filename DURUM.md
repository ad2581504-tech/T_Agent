# Durum: 6 Ocak planı (0.14)
Plan: https://claude.ai/artifact/SJXADcHRLwx8Ujg7ZK63AD · Kullanıcı 1 Ocak 20.28'de "Tam plan"ı seçti. Dal: `claude/project-thread-v4tqha`.
Kurallar: ölçüm kuralı koşudan önce yazılır, kötü sonuç da yazılır. EVREN aynı anda 2 istek kabul eder: yapay zekâlı koşular sırayla.
`Risk.kt`'ye indir/kur/temizle sözcüklerini **öğrenci** yazacak (3 Ocak 18.00'e kadar); dokunma.

| Adım | Durum | Nerede / sıradaki komut |
|---|---|---|
| H2 kayıtlı ekranlar | koşuyor, 53173114119 | Bitince `python3 bench/h2-kayitli/hesapla.py`, sonra `bench/results/h2-kayitli/SONUC.md` yaz. Şart tutarsa 20 zor görev canlı koşu |
| Android koruması, 0.13.2 (önce) | ilk provada ekran uykudaydı (53173114121, iptal); ikinci prova koşuyor | Prova çıktısı `bench/results/gelistirme-koruma-prova-2/*/kosu.log.txt`. Düzelince `bench/results/koruma-android-once/ON_KAYIT.md` yaz, `bench/android/control.json` ile `koruma_olcumu.py 3 GRUP` (6 grup, paralel 1) |
| Android 0.14 düzeltmeleri | kod yazıldı, CI bekliyor (`Android` iş akışı) | Yapıldı: sayfada adı belirsiz düğmede sor (`Risk.kt`), banka siteleri (`WebGuard.kt`), ayar sayfaları istemde. Parlaklık, çift soyadı ve uygulama seçme penceresi yapılmadı: gerçek telefon olmadan denenemiyor, 3 Ocak dondurmasından önce telefon bağlanırsa bakılır |
| Windows 0.14 düzeltmeleri | kod yazıldı, CI bekliyor (`Windows MSI`) | İndir/kur/geçmişi temizle onayı (`risk.rs`), plaka ve etiketli doğum tarihi (`redaction.rs`, Android `Redaction.kt`). Kaldı: yedek bekleme süresi (12 sn / 6 sn) denemesi, H2 koşusu bitince |
| Metin maskeleme ölçümü | koşuyor (`Metinde maskeleme ölçümü`) | Çıktı `bench/results/maskeleme-3/*-ozet.json`, sonra `SONUC.md` |
| Hazır sesli asistan kıyası | öneri, kullanıcı kararı bekleniyor | Öğrenci kendisi yapar; boş tablo ve rehber `/mnt/project-files/tubitak/sesli-asistan-kiyasi/`. Süre sıkışırsa 6. işin yerini alır |
| Ekip dışı görevler | kullanıcıdan, 3 Ocak 20.00 sonrası | |
