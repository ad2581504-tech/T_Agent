# Ön kayıt: kayıtlı yol "Bitti" derken haklı mı?
29 Aralık 2026, koşudan önce yazıldı. Kayıtlı yol: model ile bir kez başarıyla yapılan görevin adımları saklanır, aynı görev yeniden istenince önce o adımlar uygulanır, sonuç ekranda bir kez denetlenir. Uygulamada açıktır; önceki GitHub ölçümlerinin hiçbirinde açılmamıştı.

- Ortam: `tr-winbench.yml`, `--macros`. Görevler (daha önce görülmüş): `y-set-01, y-set-02, y-set-03` (`tr-winbench-yeni.json`), `k-set-01, k-set-02` (`tr-winbench-karsilastirma-a.json`).
- Her görev 7 kez istenir: ilki yolu kaydeder, sonraki 6'sı tekrardır (5 × 6 = 30).
- Kayıtlı yolun kullanıldığı denemeler olay günlüğündeki "kayıtlı yoldan sonra" kaydından sayılır. 30'un altında kalırsa beş görevin hepsi birer tur daha istenir; bütün denemeler sayılır.
- **Geçme kuralı:** kayıtlı yolun kullanıldığı en az 30 denemede **0 yanlış başarı**. Tutmazsa kayıtlı yol yayında kapatılır ve böyle yazılır. Başarı ve süre de verilir (kayıt denemesiyle karşılaştırmalı).
- Sınır: 0/30, gerçek oranın %95 güvenle yaklaşık %10'un altında olduğunu gösterir, sıfır olduğunu değil. Yalnızca Ayarlar sayfaları denenir.
