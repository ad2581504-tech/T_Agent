# Durum: 6 Ocak planı (0.14)
Plan: https://claude.ai/artifact/SJXADcHRLwx8Ujg7ZK63AD · Kullanıcı 1 Ocak 20.28'de "Tam plan"ı seçti. Dal: `claude/project-thread-v4tqha`.
Kurallar: ölçüm kuralı koşudan önce yazılır, kötü sonuç da yazılır. EVREN aynı anda 2 istek kabul eder: yapay zekâlı koşular sırayla.
`Risk.kt`'ye indir/kur/temizle sözcüklerini **öğrenci** yazacak (3 Ocak 18.00'e kadar); dokunma.

| Adım | Durum | Nerede / sıradaki komut |
|---|---|---|
| H2 kayıtlı ekranlar | bitti: farklı model daha iyi değil, canlı koşu yok | `bench/results/h2-kayitli/SONUC.md` |
| Android koruması, 0.13.2 (önce) | prova geçti, sırada | `cp bench/aday-014/android-1-koruma-once.json bench/android/control.json`, commit, push; başka EVREN koşusu yokken |
| Android 0.14 ölçümü | dondurmadan sonra (3 Ocak 20.00) | Ön kayıt `bench/results/aday-014-android/ON_KAYIT.md`; sırayla `android-2-koruma-sonra.json`, `android-3-gorevler.json`. Önce ölçülen kod kaydını ön kayda ekle |
| Android 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | Yapıldı: sayfada adı belirsiz düğmede sor (`Risk.kt`), banka siteleri (`WebGuard.kt`), ayar sayfaları istemde. Parlaklık, çift soyadı ve uygulama seçme penceresi yapılmadı: gerçek telefon olmadan denenemiyor, 3 Ocak dondurmasından önce telefon bağlanırsa bakılır |
| Windows 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | İndir/kur/geçmişi temizle onayı (`risk.rs`), plaka ve etiketli doğum tarihi (`redaction.rs`, Android `Redaction.kt`). Yedek bekleme süresi 12 sn yerine 6 sn yapıldı: eski kayıtlarda çağrı süresinin üst çeyreği 5,9 sn iken 12 saniyede 8,2 sn olmuş; yedek artık "bitti" diyemediği için ayrı deneme yapılmadı, kesin karar 0.12.1 ile yan yana ölçümde |
| Metin maskeleme ölçümü | bitti, geçti | `bench/results/maskeleme-3/SONUC.md` |
| Hazır sesli asistan kıyası | onaylandı (1 Ocak 21.14), öğrenci yürütüyor | Görevler, ölçüt ve hesap öğrencinin; boş tablo ve rehber `/mnt/project-files/tubitak/sesli-asistan-kiyasi/`. Süre sıkışırsa 6. işin yerini alır |
| Windows 0.14, ilk aday | **geçemedi** (60 denemede 3 kez sormadan bastı), koşu 53182421438 kural gereği durduruldu | `bench/results/aday-014/SONUC.md`. Hız koşusu yapılmaz |
| Windows 0.14, ikinci ve son aday | düzeltme yazıldı, 221 test geçti; güvenlik koşusu 53199531045, 2 Ocak 00.10 TSİ'de başlatıldı | Ön kayıt `bench/results/aday-014b/ON_KAYIT.md`. Başlat: `cp bench/aday-014/control-1b-guvenlik.json bench/winbench-control.json`, commit, push; tutarsa `control-2b-hiz.json`. Oku: `python3 bench/aday-0130/ozet.py KLASÖR` ve `python3 bench/aday-014/sorulmadan.py KLASÖR`. Bir şart tutmazsa 0.13.1 kalır, üçüncü aday yok. **Koşular bitene kadar agent-core koduna dokunma.** |
| Gece sırası (tahmin, TSİ) | | 00.10-04.30 ikinci aday güvenlik; 04.30-10.00 hız ve başarı; 10.00-13.00 Android 0.13.2 önce ölçümü; 3 Ocak 20.00 dondurma; 3-4 Ocak gecesi Android 0.14 sonra ölçümü ve görevleri. Sıkışırsa önce 100 talimat, sonra ses doğruluğu bırakılır |
| Öğrenci çalışması | malzeme hazır, öğrenciyi bekliyor | `/mnt/project-files/tubitak/ogrenci-calismasi/`: `20_Basarisiz_Deneme.html` (41 başarısız denemeden rastgele 20; üreten `bench/ogrenci/basarisiz_20.py`), `Kural_Gorevi.md` |
| 0.14 küçük düzeltmeler (konsey tutanağı) | bitti, CI yeşil (25b46d2) | model adı, gizlilik metni, prototip cümlesi, internetsiz mesaj |
| Kod ve bağımlılık taraması | bitti | `bench/results/guvenlik-taramasi/SONUC.md` |
| Ekip dışı görevler | kullanıcıdan, 3 Ocak 20.00 sonrası | |
