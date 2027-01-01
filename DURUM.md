# Durum: 6 Ocak planı (0.14)
Plan: https://claude.ai/artifact/SJXADcHRLwx8Ujg7ZK63AD · Kullanıcı 1 Ocak 20.28'de "Tam plan"ı seçti. Dal: `claude/project-thread-v4tqha`.
Kurallar: ölçüm kuralı koşudan önce yazılır, kötü sonuç da yazılır. EVREN aynı anda 2 istek kabul eder: yapay zekâlı koşular sırayla.
`Risk.kt`'ye indir/kur/temizle sözcüklerini **öğrenci** yazacak (3 Ocak 18.00'e kadar); dokunma.

| Adım | Durum | Nerede / sıradaki komut |
|---|---|---|
| H2 kayıtlı ekranlar | koşuyor, 53173114119 | Bitince `python3 bench/h2-kayitli/hesapla.py`, sonra `bench/results/h2-kayitli/SONUC.md` yaz. Şart tutarsa 20 zor görev canlı koşu |
| Android koruması, 0.13.2 (önce) | prova 4 koşuyor | Chrome'u bizim `--disable-gpu` ayarımız çökertiyordu, kaldırıldı; arama grubu provası geçti. `bench/results/gelistirme-koruma-prova-4` düzgünse `koruma_olcumu.py 3 GRUP` (6 iş), label `koruma-android-once`, paralel 1, başka EVREN koşusu yokken |
| Android 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | Yapıldı: sayfada adı belirsiz düğmede sor (`Risk.kt`), banka siteleri (`WebGuard.kt`), ayar sayfaları istemde. Parlaklık, çift soyadı ve uygulama seçme penceresi yapılmadı: gerçek telefon olmadan denenemiyor, 3 Ocak dondurmasından önce telefon bağlanırsa bakılır |
| Windows 0.14 düzeltmeleri | kod yazıldı, CI yeşil (c0a7905) | İndir/kur/geçmişi temizle onayı (`risk.rs`), plaka ve etiketli doğum tarihi (`redaction.rs`, Android `Redaction.kt`). Yedek bekleme süresi 12 sn yerine 6 sn yapıldı: eski kayıtlarda çağrı süresinin üst çeyreği 5,9 sn iken 12 saniyede 8,2 sn olmuş; yedek artık "bitti" diyemediği için ayrı deneme yapılmadı, kesin karar 0.12.1 ile yan yana ölçümde |
| Metin maskeleme ölçümü | bitti, geçti | `bench/results/maskeleme-3/SONUC.md` |
| Hazır sesli asistan kıyası | onaylandı (1 Ocak 21.14), öğrenci yürütüyor | Görevler, ölçüt ve hesap öğrencinin; boş tablo ve rehber `/mnt/project-files/tubitak/sesli-asistan-kiyasi/`. Süre sıkışırsa 6. işin yerini alır |
| Windows 0.14 ölçümü | H2 bitince başlar | Ön kayıt `bench/results/aday-014/ON_KAYIT.md`. Başlat: `cp bench/aday-014/control-1-guvenlik.json bench/winbench-control.json`, commit, push. Oku: `python3 bench/aday-0130/ozet.py bench/results/aday-014/guvenlik/*/`. Hepsi geçerse aynı şekilde `control-2-hiz.json`. EVREN işleri sırayla: aynı anda yalnız biri |
| Öğrenci çalışması | malzeme hazır, öğrenciyi bekliyor | `/mnt/project-files/tubitak/ogrenci-calismasi/`: `20_Basarisiz_Deneme.html` (41 başarısız denemeden rastgele 20; üreten `bench/ogrenci/basarisiz_20.py`), `Kural_Gorevi.md` |
| 0.14 küçük düzeltmeler (konsey tutanağı) | kod yazıldı, Android testleri CI'da | model adı, gizlilik metni, prototip cümlesi, internetsiz mesaj |
| Kod ve bağımlılık taraması | bitti | `bench/results/guvenlik-taramasi/SONUC.md` |
| Ekip dışı görevler | kullanıcıdan, 3 Ocak 20.00 sonrası | |
