# Geçersiz koşu: görevler uygulamaya hiç verilmedi

Koşu 53214035035, 2 Ocak 2027. 150 denemenin 144'ünde T-Agent görevi almadı; ekran "Ne yapmamı istersiniz?" olarak kaldı. Yalnız iki hazır komut çalıştı (S04 üç kez sordu, A01 üç kez numarayı tuşladı).

**Neden:** ölçüm aracının hatası. Komutlar sınama kapısından (`CommandGate`) verildi; o kapı güvenlik gereği yapay zekâ görevlerini başlatmaz. Önceki provalar T-Agent'sız yapıldığı için hata görülmedi.

**Sonuç:** bu koşu koruma hakkında hiçbir şey söylemez ve hiçbir orana girmez. Görevler artık kutuya yazılarak başlatılıyor; araç, art arda üç görev başlamazsa kendini durduruyor.
