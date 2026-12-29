# Ölçümden önce yazıldı: sıkıştırılmış GoClick-TR (29 Aralık 2026)

**Soru:** Uygulamaya konan sıkıştırılmış (INT8) model, raporda ölçülen sıkıştırılmamış modele göre ne kadar kaybediyor?

- **Set:** Sıkıştırılmamış modelin sınandığı aynı 400 örnek (`ml/results/heldout_tr/test_tr.jsonl`, eğitimde hiç seçilmemiş 200 ekran). Örnek çıkarılmaz; indirilemeyen ekran olursa sayısı yazılır ve iki model yalnızca ortak örneklerde karşılaştırılır.
- **Model:** `model-goclick-tr-r2` sürümündeki paket; kod uygulamanın kullandığı `agent-goclick`.
- **İki koşul:** (1) tam çözünürlüklü ekran, (2) uygulamanın gönderdiği boyut: 960 piksel genişliğe küçültülmüş JPEG.
- **Karşılaştırma:** `ml/results/heldout_tr/r2_tr_tr.json` (aynı istem kalıbı, %42,0). Koşul 1 asıl ölçüttür. Fark, eşleştirilmiş McNemar testiyle verilir.
- **Geçme:** Koşul 1'de doğruluk sıkıştırılmamış modelin en çok 3 puan altında olmalı. Olmazsa rapora "sıkıştırma doğruluğu düşürüyor" yazılır.
- Tek koşu yapılır (model rastgele değildir). Sonuç ne çıkarsa çıksın yazılır.
