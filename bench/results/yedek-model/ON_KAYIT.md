# Ön kayıt: yavaş yanıtta yedek modele paralel istek açık ve kapalı
Ölçümden önce yazıldı (2026-12-27). Sonuç ne çıkarsa çıksın yazılacak.

**Neden:** Karşılaştırma koşusunda (`../karsilastirma`) yayımlanan T-Agent 0.12.1, 24 yeni görevde Windows-Use'dan daha az başarılı oldu. Kayıtlar sonradan ayrılınca, yalnızca birincil modelin (deepseek-v4.1-flash) yanıtladığı 30 denemenin 30'u, yedek modelin (gemma-4-31b) en az bir turu yanıtladığı 42 denemenin 24'ü başarılıydı. Bu ayrım sonradan yapıldı ve neden göstermez: uzun ve zor görevler daha çok tur içerdiği için yedek modele de daha sık düşer. Bu ölçüm varsayımı ayrı bir deneyle sınar.

**Tek fark:** 0.12.1'de birincil model 6 saniyede yanıtı bitirmezse aynı istek yedek modele de gider ve önce biten kullanılır (`HEDGE_AFTER`). "Kapalı" kolda bu süre 3600 saniyedir, yani paralel istek hiç gönderilmez. Kodun kalanı 0.12.1 ile aynıdır; takılınca bir tur güçlü modele geçme iki kolda da açıktır. "Kapalı" kol yayımlanmış bir sürüm değildir.

**Görevler:** Karşılaştırmadaki 24 yeni görev (`k-…`), kol başına 3 tekrar (72 deneme). Sıra: açık-1, kapalı-1, kapalı-2, açık-2, açık-3, kapalı-3; her iş taze makine, işler sırayla. "Açık" kol yeniden ölçülür; önceki koşunun sayıları bu karşılaştırmaya katılmaz.

**Ana ölçüt:** Başarı oranı. Görev başına ortalamaların farkı, görev bazında eşleştirilmiş iki yönlü permütasyon testi. p < 0,05 ise fark vardır, değilse "gösterilememiştir" yazılır.
**Ayrıca verilir:** yanlış başarı, ortanca süre, token.

**Yeniden koşma:** Yalnızca altyapı hatasıyla yarım kalan iş.
