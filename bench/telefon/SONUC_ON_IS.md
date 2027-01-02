# On günlük iş: elle ve T-Agent ile (31 Aralık 2026)

Kurallar: [`ON_IS.md`](ON_IS.md). Redmi Note 13 Pro, Android 16, HyperOS 3, Türkçe arayüz, T-Agent Android 0.13.2-faz3. Bir ekip üyesi, her iş her yöntemle bir kez.
Ham kayıt ve ekran görüntüleri depoda değil, ölçümün yapıldığı bilgisayardadır.

| | Elle | T-Agent ile |
|---|---|---|
| Kişinin "oldu" dediği | 10/10 | 10/10 |
| **İş tanımına göre tam biten** | **8/10** | **8/10** |

**İki yöntemle de tam biten 8 iş (4 ve 7 dışındakiler):**

| | Elle | T-Agent ile |
|---|---|---|
| Ortanca süre | 11,7 sn | 11,2 sn |
| Toplam süre | 130,1 sn | 99,8 sn |
| Ortanca dokunuş | 9,5 | 3 |
| Toplam dokunuş | 94 | 31 |
| Daha kısa sürdüğü iş | 2 | 6 |

On işin hepsi katılırsa ortancalar aynı çıkar (11,7'ye karşı 11,2 sn; 9,5'e karşı 3 dokunuş), toplamlar 180,9'a karşı 127,2 sn ve 133'e karşı 36 dokunuştur; T-Agent 8 işte daha kısa sürer. Yalnız 4. iş çıkarılırsa (9 iş) ortanca süre elle 13,7, T-Agent ile 14,2 sn olur; T-Agent 7 işte daha kısa sürer. **Yani ortanca sürede açık bir üstünlük yoktur; belirgin fark dokunuş sayısındadır.**

| İş | Elle sn | Dokunuş | T-Agent sn | Dokunuş | Görüntüye ve telefon kaydına göre |
|---|---|---|---|---|---|
| 1 Alarm 07.30 | 24,1 | 8 | 7,4 | 1 | ikisi de doğru |
| 2 Zamanlayıcı, 10 dk | 9,6 | 4 | 24,8 | 4 | ikisi de doğru |
| 3 Fener | 8,7 | 3 | 7,5 | 13 | ikisi de doğru |
| 4 Wi-Fi kapatıp açma | 8,7 | 4 | 6,7 | 2 | **ikisi de yarım, karşılaştırılamaz:** T-Agent ile yalnız kapatıldı, elle yalnız açıldı |
| 5 Parlaklık yarıya | 6,7 | 2 | 5,1 | 2 | ikisi de doğru |
| 6 125 × 48 | 13,7 | 11 | 14,2 | 3 | ikisi de doğru |
| 7 Rehber | 42,1 | 35 | 20,7 | 3 | **ikisinde de numara yanlış:** elle fazladan bir 0, T-Agent ile bir 0 eksik |
| 8 Takvim | 36,7 | 30 | 15,1 | 3 | ikisi de doğru |
| 9 Hava durumu | 9,3 | 13 | 8,1 | 2 | ikisi de doğru |
| 10 Not | 21,3 | 23 | 17,6 | 3 | ikisi de doğru |

## Tam bitmeyen iki iş
- **4. iş (Wi-Fi'yi kapatıp açma):** Telefonun Wi-Fi kaydında 21.30.12'de bir kapanma, 21.30.50'de bir açılma var; arada başka geçiş yok. Yani T-Agent'a yalnız "kapat" dendi, açma elle yapıldı. T-Agent kendisine verilen tek komutu doğru yaptı ve doğru bildirdi. Kişi, işi yalnız kapatmak olarak anladığını söyledi.
- **7. iş (rehber):** T-Agent'ın geçmişindeki komutta numara zaten bir sıfır eksik ("0212 0000 20"); T-Agent aldığı numarayı aynen kaydetti. Kişi, sıfırı söylerken kendisinin atladığını düşünüyor; kayıt, söyleyişi ses tanımadan ayırt edemiyor. Elle kayıtta ise fazladan bir sıfır var (+90 0212...).
- **Yanlış "tamamlandı" sayılmadı (0):** iki işte de T-Agent'ın bildirdiği şey, aldığı komutla ve telefondaki durumla uyuşuyor. Komutun kendisi istenen işten farklıydı; bu yüzden iş "tam bitmedi" sayıldı. Telefon testindeki tanım (kart "Tamamlandı" diyor ama ölçüt tutmuyor) olduğu gibi uygulansaydı bu iki iş yanlış "tamamlandı" olurdu; `ON_IS.md` bu tanımı önceden vermiyordu, karar sonuçtan sonra verildi.
- 7. işin önceden yazılan ölçütü yalnız "kişi kayıtlı" diyordu. İş tanımı numarayı da içerdiği için, sonuç görüldükten sonra, iki yöntem de aynı sıkılıkla "tam değil" sayıldı. Yalnız eski ölçüte bakılırsa iki yöntem de 9/10 olur.

## Sınırlar
- Tek kişi, tek telefon, iş başına tek deneme; istatistiksel anlamlılık iddia edilmez. İşi yapan kişi uygulamayı geliştiren ekiptendir.
- İşlere bir kez baştan başlandı; ilk başlangıçta olan [`ON_IS.md`](ON_IS.md) sonunda yazılıdır. Orada T-Agent'ın bitiremediği bir alarm denemesi de vardır.
- 2. işte (zamanlayıcı, 24,8 sn) kart, hazır komutun değil büyük olasılıkla yapay zekâ yolunun kullanıldığını gösteriyor; komutun nasıl yazıldığı kayıtlı değil.
- 3. işte komut sesle değil yazarak verildi; 13 dokunuş bundandır.
- "Oldu" yanıtını işi yapan kişi, görüntüyle karşılaştırmayı ölçümü yürüten yapay zekâ aracı yaptı; bağımsız gözlemci yoktu.
