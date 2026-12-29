# Ön kayıt: hazır komut 50 yeni cümleyi doğru anlıyor mu? (29 Aralık 2026)

`cumleler.jsonl`, hazır komut koduna sorulmadan önce yazıldı ve bu commit ile kilitlendi. Cümleler bilerek zorlaştırıldı: olumsuzluk ("kapatma"),
soru, iki iş bir arada, "diye" kalıbı, benzer sözcük.

- **Ölçüm:** Windows ve Android'in hazır komut eşleştiricisi her cümle için bir kez çalıştırılır (yapay zekâ ve ekran yok). Sonuç üçten biridir:
  **modele bırakıldı** (hazır komut karışmadı), **doğru komut**, **yanlış komut** (istenenden başka ya da yarım iş; uygulama bunu bitmiş sayacağı için yanlış başarıdır).
- **Geçme:** her platformda yanlış komut en çok 2/50 (%4; rapordaki ölçüt en çok %5).
- Bir ayar sayfasını ya da uygulamayı açıp kullanıcıya kalan adımı söyleyen yanıt, "tamamlandı" demiyorsa yanlış sayılmaz; ayrıca yazılır.
- Karar elle, `istenen` alanına göre verilir; 50 satırın hepsi sonuçta gösterilir. Düzeltme yapılırsa aynı cümlelerdeki yeni oran "görülmüş" diye ayrı yazılır.
- **Sınır:** Cümleleri uygulamayı düzelten yapay zekâ aracı yazdı. Bu ölçüm, komutun ekranda gerçekten çalıştığını göstermez.
