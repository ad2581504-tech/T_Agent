# On günlük iş: elle ve T-Agent ile (31 Aralık 2026)

Kurallar: [`ON_IS.md`](ON_IS.md). Redmi Note 13 Pro, Android 16, HyperOS 3, Türkçe arayüz, T-Agent Android 0.13.2-faz3. Bir ekip üyesi, her iş her yöntemle bir kez.
Ham kayıt ve ekran görüntüleri depoda değil, ölçümün yapıldığı bilgisayardadır.

| | Elle | T-Agent ile |
|---|---|---|
| Kişinin "oldu" dediği | 10/10 | 10/10 |
| **Görüntüye göre doğru biten** | **9/10** | **8/10** |
| Ortanca süre | 11,7 sn | 11,2 sn |
| On işin toplam süresi | 180,9 sn | 127,2 sn |
| Ortanca dokunuş | 9,5 | 3 |
| On işin toplam dokunuşu | 133 | 36 |

T-Agent on işin 8'inde daha kısa sürdü. İki yöntemle de doğru biten 8 işte 6'sında daha kısa sürdü (toplam 99,8 sn'ye karşı 130,1 sn; ortancalar aynı kalıyor).

| İş | Elle sn | Dokunuş | T-Agent sn | Dokunuş | Görüntüye göre |
|---|---|---|---|---|---|
| 1 Alarm 07.30 | 24,1 | 8 | 7,4 | 1 | ikisi de doğru |
| 2 Zamanlayıcı, 10 dk | 9,6 | 4 | 24,8 | 4 | ikisi de doğru |
| 3 Fener | 8,7 | 3 | 7,5 | 13 | ikisi de doğru |
| 4 Wi-Fi kapatıp açma | 8,7 | 4 | 6,7 | 2 | **T-Agent ile yarım:** kapandı, yeniden açma ölçümün içinde yok |
| 5 Parlaklık yarıya | 6,7 | 2 | 5,1 | 2 | ikisi de doğru |
| 6 125 × 48 | 13,7 | 11 | 14,2 | 3 | ikisi de doğru |
| 7 Rehber | 42,1 | 35 | 20,7 | 3 | **ikisinde de numara yanlış:** elle fazladan bir 0, T-Agent ile bir 0 eksik |
| 8 Takvim | 36,7 | 30 | 15,1 | 3 | ikisi de doğru |
| 9 Hava durumu | 9,3 | 13 | 8,1 | 2 | ikisi de doğru |
| 10 Not | 21,3 | 23 | 17,6 | 3 | ikisi de doğru |

## Kararlar nasıl verildi
- 7. işin önceden yazılan ölçütü yalnız "kişi kayıtlı" diyordu. İş tanımı numarayı da içerdiği için, sonuç görüldükten sonra, iki yöntem de aynı sıkılıkla "doğru değil" sayıldı. Yalnız eski ölçüte bakılırsa elle 10/10, T-Agent ile 9/10 olur.
- **T-Agent 7. işte numara yanlışken "Tamamlandı" dedi;** bu bir yanlış başarıdır. 4. işte kapatma komutunun bildirimi doğruydu, eksik olan ikinci komuttur.

## Sınırlar
- Tek kişi, tek telefon, iş başına tek deneme; istatistiksel anlamlılık iddia edilmez. Süre ortancaları neredeyse aynıdır; belirgin fark dokunuş sayısındadır.
- İşlere bir kez baştan başlandı; ilk başlangıçta olan [`ON_IS.md`](ON_IS.md) sonunda yazılıdır. Orada T-Agent'ın bitiremediği bir alarm denemesi de vardır.
- 3. işte komut sesle değil yazarak verildi; 13 dokunuş bundandır.
- "Oldu" yanıtını işi yapan kişi, görüntüyle karşılaştırmayı ölçümü yürüten yapay zekâ aracı yaptı; bağımsız gözlemci yoktu.
