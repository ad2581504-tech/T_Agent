# Ön kayıt: H2, sonuç doğrulama açık / kapalı

Koşudan önce yazıldı (23 Aralık 2026). Koşu başladıktan sonra bu dosya değiştirilmez; sapma olursa SONUC.md'de yazılır.

**H2:** Sonuç doğrulama açıkken yanlış başarı oranı, kapalı olduğu duruma göre daha düşüktür.

## Karşılaştırılan iki kol
İki kol da aynı kod: Windows 0.12.1 (`8ab39bf`) + yalnızca kapatma anahtarı ve denetim kaydı (`c96f6d2`).
- **açık**: yayınlanan davranış.
- **kapalı**: `--no-verify`. Modelin "bitti" sözü hemen kabul edilir.

Kapalı kolda kalkanlar yalnızca şunlardır:
1. modele son ekran görüntüsüyle yaptırılan son kontrol,
2. eylemden sonra ekranın değiştiğinin aranması,
3. açılan uygulamanın öne geldiğinin aranması.

İki kolda da **açık kalanlar**: onay soruları, risk sınıflaması, şifre ve talimat denetimi, yazılan metnin alanda okunması, dosya
işlemlerinin kendi denetimi, başarısız adımdan sonra durma, hızlı komutlar. Yani ölçülen şey "bütün denetimlerin" değil, *bitiş kararının*
doğrulanmasının etkisidir.

## Görevler
`bench/tr-winbench-h2.json`: 61 + 30 görevlik iki setten, 0.12 sürümünün önceki beş koşusunun en az birinde modele başvurulan 65 görev.
Kalan 26 görev hızlı komutla biter, modele sorulmaz ve anahtardan etkilenmez; EVREN kredisi harcamasınlar diye alınmadı.
Görev metinleri ve denetimler değiştirilmedi. Seçim yapılırken kapalı kolda hiçbir koşu yapılmamıştı.

## Koşu düzeni
Türkçe arayüzlü Windows 11 (GitHub, ARM64), her iş taze sanal makine, aynı model, işler sırayla.
Kol başına 2 tur (130 deneme), sıra: açık-1, kapalı-1, kapalı-2, açık-2 (günün saatinin etkisi iki kola dağılsın).

## Ölçütler
- **Birincil:** yanlış başarı oranı = ajan "tamamlandı" dedi ama denetim geçmedi / bütün denemeler. Aracın otomatik yargısı kullanılır.
- **İkincil:** başarı oranı, ortanca süre, deneme başına token, doğrulamanın kaç denemede araya girdiği ve kaçında işi geri çevirdiği
  (`audit.jsonl`, `verify.dive`).

## Karar kuralı
İki yönlü Fisher kesin testi, α = 0,05, kol başına 130 deneme.
- Kapalı kolda oran daha yüksek ve p < 0,05 → **H2 desteklendi**.
- p ≥ 0,05 → **H2 desteklenmedi** (fark gösterilemedi; "etkisi yok" diye yazılmaz).
- Açık kolda oran daha yüksek ve p < 0,05 → **sonuç H2'nin tersi**.

Bilinen sınır: açık kolda yanlış başarı 0.12 sürümünde zaten çok az. Açık kolda 0, 2 ya da 4 yanlış başarı çıkarsa kapalı kolda sırasıyla en
az 6, 10 ya da 13 gerekir; daha küçük bir gerçek fark bu ölçüyle görülemez. Aynı görevin iki tekrarı tam bağımsız değildir; bu yüzden görev
bazında da sayılır (kaç görev yalnızca bir kolda yanlış başarı verdi).

## Diğer kurallar
- Hiçbir deneme atılmaz. Sonuca bakıp tur eklenmez ya da çıkarılmaz.
- Bir iş altyapı yüzünden yarım kalırsa (makine, ağ, EVREN kesintisi) yalnızca o iş baştan koşulur; yarım kayıt da saklanır ve yazılır.
- Otomatik yargının yanıldığı deneme bulunursa iki kolda da aynı biçimde elle incelenir ve **ayrı** sütunda verilir; birincil sayı değişmez.
