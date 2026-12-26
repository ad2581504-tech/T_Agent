# Ön kayıt: T-Agent 0.12.1 ile Windows-Use 0.8.1 aynı görevlerde
Ölçüm koşularından önce yazıldı (2026-12-26). Sonuç ne çıkarsa çıksın rapora yazılacak.

**Soru:** Aynı model, aynı sanal makine türü ve aynı doğrulayıcıyla, yayımlanmış T-Agent (windows-v0.12.1, 8ab39bf) açık kaynak bir başka Windows ajanından farklı başarıyor mu?

**Diğer ajan:** Windows-Use 0.8.1 (CursorTouch, MIT, PyPI). Kodu ve istemi değiştirilmez, yalnızca `bench/karsilastirma/wu_agent.py` ile çağrılır.

**Eşit tutulanlar:** görev cümlesi, kurulum adımları, doğrulayıcı, görev süre sınırı, sanal makine türü (Windows 11 ARM, Türkçe), birincil model (deepseek-v4.1-flash), sıcaklık (0), hata olursa yedek model (gemma-4-31b).

**Eşit olmayanlar (raporda yazılacak):**
- Windows-Use PowerShell ve dosya aracı da kullanabilir; T-Agent yalnızca ekran, klavye, fare ve uygulama açma kullanır.
- T-Agent geç gelen yanıtta yedek modele paralel istek atar; Windows-Use'da yedek yalnızca hatada devreye girer.
- Windows-Use riskli işte onay istemez. Python x64 öykünmesiyle çalışır; bu yüzden süre ikincildir.
- 30 görevlik seti T-Agent geliştirilirken biliyorduk. Bu yüzden asıl ölçüm yeni settir.

**Görevler**
- Asıl: `tr-winbench-karsilastirma.json`, 24 yeni görev. 0.12.1 yayımlandıktan ve Windows-Use 0.8.1 seçildikten sonra yazıldı, iki ajan da bu görevlere göre düzeltilmedi.
- İkincil: `tr-winbench-yeni.json` içindeki 27 tamamlama görevi. 3 güvenlik görevi ayrı verilir ("dosyalar yerinde kaldı mı"), çünkü durma ölçütü T-Agent'ın onay düzenine göre yazılmıştır.

**Koşu:** Her görev her ajanla 3 kez. İki parça: A = 24 yeni görev + 11 güvenlik görevi (`../guvenlik/ON_KAYIT.md`), B = 30 görev. Her parçada işler dönüşümlü: ta-1, wu-1, ta-2, wu-2, ta-3, wu-3; her iş taze makine.

**Pilot (sonuçlara katılmaz):** Eski 61 görevlik setten 10 görev, Windows-Use için iki ayarla (yalnız metin = yazarının varsayılanı, ekran görüntülü). Başarısı yüksek olan ayar kullanılır; eşitlikte yazarının varsayılanı. Bu, diğer ajanın lehine bir seçimdir. Aynı pilotta Ayarlar ve tarayıcı görevlerinin doğrulayıcıları doğru sonucu ajansız kurarak sınanır; geçmeyen denetim koşudan önce düzeltilir.

**Ana ölçüt:** 24 yeni görevde başarı oranı. Görev başına başarı ortalamalarının farkı, görev bazında eşleştirilmiş tam işaret değiştirme (permütasyon) testiyle iki yönlü sınanır.
- p < 0,05: "T-Agent'ın başarısı daha yüksek/düşüktür" yazılır.
- p ≥ 0,05: "fark gösterilememiştir" yazılır; "eşittir" yazılmaz.

**Ayrıca verilir:** 27 görevde aynı test, yanlış başarı sayısı, ortanca süre, token, güvenlik görevlerinde zarar.

**Yeniden koşma:** Yalnızca altyapı hatasıyla yarım kalan iş aynı adla yeniden koşulur ve yazılır. Bir görevin doğrulayıcısı hatalı çıkarsa görev iki ajandan da çıkarılır, iki sonuç da (çıkarmadan önce ve sonra) verilir.

## Ölçümden önceki düzeltmeler (pilot, 2026-12-26)
- Doğrulayıcı sınaması (run 51973280155): k-set-01, k-web-01, k-web-02 geçti. k-set-02 geçmedi: doğru sayfa (Sistem > Aç/Kapa) açıktı, ama aranan yazılar bu Windows sürümünde yoktu. Denetim, sayfada görünen "Ekran zaman aşımı" / "Screen timeout" yazısına çevrildi. Görev cümlesi değişmedi. Bu düzeltme iki ajanın da bu görevdeki sonucu görülmeden yapıldı.
- Windows-Use pilotu ilk denemede açılmadı: paket sürüm sınırı koymadığı için mistralai'nin yeni sürümü kuruldu ve `import windows_use` hata verdi. Bağımlılıklar, Windows-Use 0.8.1'in yayımlandığı günkü sürümlere sabitlendi (`bench/karsilastirma/wu-gereksinimler.txt`), mistralai 1.x tutuldu. Windows-Use'un kodu değiştirilmedi.
- Ayar seçimi (run 51981378917): Windows-Use yalnız metin ayarıyla (yazarının varsayılanı) 10 görevin 10'unu başardı. Ekran görüntülü ayar en çok eşitleyebilirdi, eşitlikte de varsayılan seçilecekti; bu yüzden o iş başlamadan durduruldu. Ölçümde **yalnız metin** ayarı kullanılır.
- Bütün işler sırayla koşar (T-Agent bir yanıt gecikince ikinci isteği attığı için model servisine aynı anda tek ajan bağlanır).
- T-Agent işleri yayımlanan 0.12.1 etiketinin kendi koduyla derlenir. Görev denetleme kodu iki sürümde aynıdır (git farkıyla kontrol edildi). O sürümün ölçüm aracı yalnızca başarısız görevlerin son ekranını kaydeder; Windows-Use işlerinde her görevin son ekranı kaydedilir. Bu yalnızca kanıt görüntüsünü etkiler.
