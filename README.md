# T-Agent: Türkçe Komutla Çalışan Bilgisayar ve Telefon Asistanının Geliştirilmesi

Kullanıcı ne istediğini Türkçe yazar, asistan ekrandaki adımları kendisi atar. Örnekler:

- "Hesap makinesinde 125 çarpı 48 hesapla"
- "Yarın sabah 7'ye alarm kur"
- "e-Devlet'e gir" (giriş ekranında durur, şifreyi kullanıcı yazar)

Windows ve Android için iki ayrı uygulama vardır. T-Agent bir lise araştırma projesinin
prototipidir; hiçbir kurumun resmî ürünü değildir.

## Nasıl çalışır?

1. **Hızlı yol:** Sık kullanılan komutlar Türkçe kalıplarla tanınır ve yapay zekâ modeline
   sorulmadan uygulanır.
2. **Yapay zekâ:** Diğer isteklerde ajan ekranı okur, sıradaki adımı modele sorar, uygular ve
   ekrana yeniden bakar. Model, EVREN servisindeki DeepSeek-V4.1-Flash'tır; yanıt gecikirse
   yedek olarak Gemma-4-31B kullanılır.
3. **Onay:** Silme ve ödeme gibi riskli adımlardan önce kullanıcıya sorulur. "Durdur" düğmesi
   görevi her an keser.

Android'de ayrıca büyük yazılı bir yaşlı modu ve sesli komut vardır.

## Kurulum

| | İndirme | Gereken |
|---|---|---|
| Windows | [Windows 0.13.1](https://github.com/ad2581504-tech/T_Agent/releases/tag/windows-v0.13.1), `.msi` dosyası | Windows 11 (denenen sürüm) |
| Android | [Android 0.13.2-faz3](https://github.com/ad2581504-tech/T_Agent/releases/tag/android-v0.13.2-faz3), `.apk` dosyası | Android 8.0 ve üstü |

Anahtar ya da hesap gerekmez, internet bağlantısı gerekir. Windows dosyası dijital olarak imzalı
olmadığı için uyarı çıkar: **Ek bilgi → Yine de çalıştır**. Android'de Play Protect uyarısı için
[android/README.md](android/README.md) dosyasına bakın.

## Ölçülen sonuçlar

Ajanın "tamamlandı" demesi başarı sayılmaz; bilgisayardaki sonuç kontrol edilir.

| Ölçüm | Sonuç |
|---|---|
| 61 Windows görevi × 3, düzeltmelerden önce (0.11.0) | 136/183 (%74,3) |
| Aynı görevler, hatalar düzeltildikten sonra (0.12.0) | 182/183; görevler bilindiği için genel başarı değildir |
| 24 yeni Windows görevi × 3 (0.12.1) | 54/72 (%75,0) |
| Aynı 24 görevde Windows-Use 0.8.1 | 69/72 (%95,8); daha başarılı, ancak üç kat yavaş |
| Aynı 24 görev × 3, aynı gece: 0.12.1 ve 0.13.0 | 60/72 (%83,3) ve 68/72 (%94,4); görevler artık biliniyordu |
| 61 görev × 3, aynı makinede dönüşümlü: 0.12.1 ve 0.13.0 | 168/183 ve 172/183; yanlış "tamamlandı" 7 ve 0; ortanca süre 4,8 ve 5,3 sn (önceden yazılan hız şartı tutmadı) |
| Ölçümden önce kilitlenen yeni görevler, Windows (0.13.0) | A seti 51/51, B seti 45/57 (%78,9) |
| On gündelik senaryo × 3, Windows (0.13.0); yaşlı katılımcı yok | 23/30 (%76,7); sahte sayfalarda 21 denemenin 2'sinde zararlı düğmeye sorulmadan basıldı |
| Aynı setlerin Android görevleri, emülatör (0.13.0-faz3) | A seti 12/30, B seti 12/30 (%40,0); Wi-Fi, titreşim ve parlaklık yapılamadı |
| Aynı 60 Android denemesi düzeltmelerden sonra (0.13.1-faz3) | 24/60 yerine 58/60 (%96,7); düzeltmeler bu görevlere bakılarak yapıldı, yeni görevlerdeki başarı değildir |
| Öğrencinin bilgisayarında 5 görev × 3 (0.12.1) | 7/15 (%46,7) |
| Android emülatöründe, yalnızca yapay zekâyla 12 yeni görev × 3 (0.12.0-faz3) | 22/36 (%61,1) |
| Aynı 12 görev × 3, aynı gece: 0.12.0-faz3 ve 0.13.0-faz3 | 25/36 (%69,4) ve 33/36 (%91,7); görevler biliniyordu, artış yeni hazır komutlardan |
| Aynı 12 görev × 3, aynı koşuda: 0.13.0-faz3 ve 0.13.1-faz3 | 33/36 ve 33/36; ortanca süre 21,5 ve 24,0 sn (önceden yazılan hız şartı tutmadı) |
| On hazır komutta ortanca süre, hızlı yol açık ve kapalı | 0,9 sn ve 30,0 sn |
| GoClick-TR modelinin Türkçe talimatla doğru öğeyi bulması, 400 yeni örnek | eğitimden önce %20,25, sonra %42,0 |

Ham kayıtlar ve koşudan önce yazılan kurallar: [bench/results](bench/results/README.md).
GoClick-TR eğitimi ve sonuçları: [ml](ml/README.md).

## Bilinen sınırlar

- Yaşlı kullanıcılarla deneme yapılmamıştır.
- Asistan bazen yanlış sonuca "tamamlandı" diyebilir; önemli işlerde sonucu kontrol edin.
- Onaylanan bir silme işleminde yanlış dosya da silinebilir; Windows 0.13.0 dosyayı Geri Dönüşüm Kutusu'na gönderir.
- **Kişisel verilerin maskelenmesi kısmidir.** Görev cümlesi ve ekrandaki bazı kişisel veriler
  modele açık gidebilir. Bankacılık, sağlık ve benzeri hassas işlerde kullanmayın.
- Windows'ta gönderme onayı yalnızca deneme sayfalarında ölçüldü, gerçek e-posta ve mesaj sitelerinde denenmedi. Bankacılıkta yalnızca yazılan metne bakan bir onay kuralı vardır.

## Kaynaktan derleme

Windows uygulaması için Rust, Node.js ve bir EVREN anahtarı gerekir (PowerShell):

```powershell
git clone https://github.com/ad2581504-tech/T_Agent.git
cd T_Agent
$env:EVREN_API_KEY = "anahtarınız"
cd frontend; npm ci; npm run build; cd ..
cargo build --release
```

Android için: [android/README.md](android/README.md). Testler: `cargo test --workspace`.

## Klasörler

| Klasör | İçerik |
|---|---|
| `agent-core` | Ajan çekirdeği: görev döngüsü, hızlı yol, izinler, risk kuralları, maskeleme |
| `agent-windows` | Windows'ta ekranı okuma, fare ve klavye |
| `agent-providers-nim` | Model servisi istemcisi (EVREN) |
| `agent-goclick` | Yerel GoClick-TR modelinin çalıştırılması |
| `src-tauri`, `frontend` | Windows uygulaması (Tauri 2, React) |
| `android` | Android uygulaması (Kotlin, Jetpack Compose) |
| `agent-bench`, `bench` | TR-WinBench görevleri, ölçüm aracı ve sonuçlar |
| `ml` | GoClick-TR veri hazırlama, eğitim ve değerlendirme |
| `eski-taslaklar` | Geçersiz ilk rapor taslakları |

## Yapay zekâ kullanımı

Kodun ve ölçümlerin büyük bölümü yapay zekâ aracıyla (Claude Code) hazırlanmıştır. Neyin
geliştirileceğine, güvenlik kurallarına ve tasarıma proje ekibi karar vermiştir.

## Lisans

Kod [Apache-2.0](LICENSE) lisanslıdır. Kullanılan DeskDive kodu ve lisansı: [NOTICE](NOTICE).
