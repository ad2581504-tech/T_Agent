# Ön kayıt: Android 0.12.0-faz3, yalnızca yapay zekâ görevleri (emülatör)
Ölçümden önce yazıldı (2026-12-26). Sonuç ne çıkarsa çıksın "emülatör" etiketiyle rapora yazılacak.

**Soru:** Yayımlanan Android sürümü, hazır komuta uymayan işleri yapay zekâyla ne oranda bitiriyor? Ek 8'deki ölçüm yalnızca beş görevdi ve geliştirme sürümüyle yapılmıştı.

**Ayar:** android-v0.12.0-faz3 APK'sı (GitHub sürümünden, değiştirilmeden), gizlilik modu varsayılan (açık), Android 16 emülatörü, İngilizce arayüz, görevler klavyeyle Türkçe harfsiz yazılır. Onaylar "Evet" ile yanıtlanır. Süre sınırı 240 sn.

**Görevler:** 12 yeni görev (`e-…`) ve Ek 8'deki 5 görev (`z-…`). Hiçbiri hazır komut kalıbına uymaz; 0.12.0'ın FastPath kodu 17 cümle için de eşleşme vermedi (ölçümden önce denendi). Sonuç telefonun ayarından, rehberinden, alarmından ya da dosyasından okunur. Yeni 12 görev uygulama yayımlandıktan sonra yazıldı.

**Pilot (sonuçlara katılmaz):** 12 yeni görev birer kez. Yalnızca kurulumun ve denetimin çalışıp çalışmadığına bakılır. Kurulumu emülatörde yapılamayan ya da kurulumdan sonra denetimi kendiliğinden geçen görev, sonucuna bakılmadan düzeltilir ya da çıkarılır ve yazılır. Uygulama başarısız oldu diye görev çıkarılmaz.

**Ölçüm:** 17 görev × 3 tekrar, her tekrar taze emülatör. Ana sayı: 12 yeni görevde başarı (36 deneme), Wilson %95 GA ve görev bazında 3/3, 2/3, 1/3, 0/3 dağılımı. Beş eski görev ayrı verilir. Eşik ya da hipotez yoktur; betimleyicidir.
