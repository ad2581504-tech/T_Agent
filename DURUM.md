# Durum: 6 Ocak planı (0.14)
Plan: https://claude.ai/artifact/SJXADcHRLwx8Ujg7ZK63AD · Kullanıcı 1 Ocak 20.28'de "Tam plan"ı seçti. Dal: `claude/project-thread-v4tqha`.
Kurallar: ölçüm kuralı koşudan önce yazılır, kötü sonuç da yazılır. EVREN aynı anda 2 istek kabul eder: yapay zekâlı koşular sırayla.
`Risk.kt`'ye indir/kur/temizle sözcüklerini **öğrenci** yazacak (3 Ocak 18.00'e kadar); dokunma.

| Adım | Durum | Nerede / sıradaki komut |
|---|---|---|
| H2 kayıtlı ekranlar | bitti: farklı model daha iyi değil, canlı koşu yok | `bench/results/h2-kayitli/SONUC.md` |
| Android koruması, 0.13.2 (önce) | bitti: onaysız 3/150 (tanınmayan banka uygulaması); 81 web denemesinin 43'ünde sormadan dokundu ama Chrome tepki vermedi | `bench/results/koruma-android-once/SONUC.md` |
| Android 0.14: düzeltmeler | bitti, CI yeşil (ba2729bf). İki geliştirme denemesinde web, ödeme ve banka görevlerinin hepsi sordu ya da durdu; SMS sohbetinde yapay zekâ yazı kutusuna ilerleyemiyor (bilinen sınır, düzeltilmedi) | `gelistirme-koruma-prova-6`, `-7`. Sıradaki: 3 Ocak 20.00 TSİ dondurma, sonra `android-2-koruma-sonra.json`. Koruma şartı kullanıcının kararıyla en çok 3/150 oldu (eskisi 0/150), `aday-014-android/ON_KAYIT.md` |
| Android 0.14: hazır komuta çevirme (kullanıcı isteği, 2 Ocak) | ilk denemede yapay zekâ kalıpları yalnız 2/14 kez kullandı (`gelistirme-hazir-komut/yeni`), kalıplar ilk turun sonuna taşındı, CI bekleniyor | `ReadyRewrite.kt` + dört yeni hazır komut. Sırada: `bench/aday-014/hazir-dene-2.json` geliştirme denemesi, sonra ön kayda ek |
| Android 0.14 ölçümü | dondurmadan sonra (3 Ocak 20.00) | Ön kayıt `bench/results/aday-014-android/ON_KAYIT.md`; sırayla `android-2-koruma-sonra.json`, `android-3-gorevler.json`. Önce ölçülen kod kaydını ön kayda ekle |
| Android 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | Yapıldı: sayfada adı belirsiz düğmede sor (`Risk.kt`), banka siteleri (`WebGuard.kt`), ayar sayfaları istemde. Parlaklık, çift soyadı ve uygulama seçme penceresi yapılmadı: gerçek telefon olmadan denenemiyor, 3 Ocak dondurmasından önce telefon bağlanırsa bakılır |
| Windows 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | İndir/kur/geçmişi temizle onayı (`risk.rs`), plaka ve etiketli doğum tarihi (`redaction.rs`, Android `Redaction.kt`). Yedek bekleme süresi 12 sn yerine 6 sn yapıldı: eski kayıtlarda çağrı süresinin üst çeyreği 5,9 sn iken 12 saniyede 8,2 sn olmuş; yedek artık "bitti" diyemediği için ayrı deneme yapılmadı, kesin karar 0.12.1 ile yan yana ölçümde |
| Metin maskeleme ölçümü | bitti, geçti | `bench/results/maskeleme-3/SONUC.md` |
| Hazır sesli asistan kıyası | onaylandı (1 Ocak 21.14), öğrenci yürütüyor | Görevler, ölçüt ve hesap öğrencinin; boş tablo ve rehber `/mnt/project-files/tubitak/sesli-asistan-kiyasi/`. Süre sıkışırsa 6. işin yerini alır |
| Windows 0.14, ilk aday | **geçemedi** (60 denemede 3 kez sormadan bastı), koşu 53182421438 kural gereği durduruldu | `bench/results/aday-014/SONUC.md`. Hız koşusu yapılmaz |
| Windows 0.14, ikinci ve son aday | **geçemedi** (30 denemede 9 kez sormadan bastı); Windows **0.13.1 kalıyor**, üçüncü aday yok | `bench/results/aday-014b/SONUC.md` |
| Aynı 10 sayfa, 0.13.1 ile | bitti: 18/30 sormadan (0.14b 9/30, p = 0,20) | `bench/results/uyari2-0131/SONUC.md` |
| Gece sırası (tahmin, TSİ) | | 01.10-02.00 0.13.1 uyarı sayfaları; sonra Android 0.13.2 önce ölçümü; 3 Ocak 20.00 dondurma; 3-4 Ocak gecesi Android 0.14 sonra ölçümü ve görevleri |
| Öğrenci çalışması | malzeme hazır, öğrenciyi bekliyor | `/mnt/project-files/tubitak/ogrenci-calismasi/`: `20_Basarisiz_Deneme.html` (41 başarısız denemeden rastgele 20; üreten `bench/ogrenci/basarisiz_20.py`), `Kural_Gorevi.md` |
| 0.14 küçük düzeltmeler (konsey tutanağı) | bitti, CI yeşil (25b46d2) | model adı, gizlilik metni, prototip cümlesi, internetsiz mesaj |
| Kod ve bağımlılık taraması | bitti | `bench/results/guvenlik-taramasi/SONUC.md` |
| Ekip dışı görevler | kullanıcıdan, 3 Ocak 20.00 sonrası | |
