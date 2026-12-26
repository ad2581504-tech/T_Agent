# Ön kayıt: Android 0.12.0-faz3, yalnızca yapay zekâ görevleri (emülatör)
Ölçümden önce yazıldı (2026-12-26). Sonuç ne çıkarsa çıksın "emülatör" etiketiyle rapora yazılacak.

**Soru:** Yayımlanan Android sürümü, hazır komuta uymayan işleri yapay zekâyla ne oranda bitiriyor? Ek 8'deki ölçüm yalnızca beş görevdi ve geliştirme sürümüyle yapılmıştı.

**Ayar:** android-v0.12.0-faz3 APK'sı (GitHub sürümünden, değiştirilmeden), gizlilik modu varsayılan (açık), Android 16 emülatörü, İngilizce arayüz, görevler klavyeyle Türkçe harfsiz yazılır. Onaylar "Evet" ile yanıtlanır. Süre sınırı 240 sn.

**Görevler:** 12 yeni görev (`e-…`) ve Ek 8'deki 5 görev (`z-…`). Hiçbiri hazır komut kalıbına uymaz; 0.12.0'ın FastPath kodu 17 cümle için de eşleşme vermedi (ölçümden önce denendi). Sonuç telefonun ayarından, rehberinden, alarmından ya da dosyasından okunur. Yeni 12 görev uygulama yayımlandıktan sonra yazıldı.

**Pilot (sonuçlara katılmaz):** 12 yeni görev birer kez. Yalnızca kurulumun ve denetimin çalışıp çalışmadığına bakılır. Kurulumu emülatörde yapılamayan ya da kurulumdan sonra denetimi kendiliğinden geçen görev, sonucuna bakılmadan düzeltilir ya da çıkarılır ve yazılır. Uygulama başarısız oldu diye görev çıkarılmaz.

**Ölçüm:** 17 görev × 3 tekrar, her tekrar taze emülatör. Ana sayı: 12 yeni görevde başarı (36 deneme), Wilson %95 GA ve görev bazında 3/3, 2/3, 1/3, 0/3 dağılımı. Beş eski görev ayrı verilir. Eşik ya da hipotez yoktur; betimleyicidir.

## Ölçümden önceki düzeltmeler (pilot 1, run 51973826187, 2026-12-26)
On iki görevin yalnızca dördü gerçekten başladı. Nedenler ölçüm betiğindeydi, uygulamaya dokunulmadı:
- Sanal klavye görev metnini İngilizceye "düzeltiyordu" (kaydet → latest) ve uzun cümlelerde Başlat düğmesini kapatıyordu. Klavye artık yalnızca görev yazılırken kapalı, görev başlarken yeniden açılıyor.
- Betik yalnızca ilk altı onayı yanıtlıyordu; e-saat24 daha çok onay istediği için süresi doldu. Artık ilk otuz onay "Evet" ile yanıtlanıyor.
- 08:00 alarmı kurulamadı ya da okunamadı. Saat uygulaması önce açılıyor, alarm 30 sn'ye kadar bekleniyor.
Görev cümleleri ve denetimler aynı kaldı. Başlamayan ya da etkilenen dokuz görev ikinci bir pilotla sınanır, o da sonuçlara katılmaz.

Pilot 2 (run 51976644199): dokuz görevin hepsi başladı, metinler doğru yazıldı. Alarm aslında kurulmuştu; sistem onu UTC saatiyle ("05:00") yazdığı için betik göremedi. Denetim aynı alarmı iki yazılışta da tanıyacak biçimde düzeltildi. Uygulama başarısız oldu diye görev çıkarılmadı ya da değiştirilmedi.

## Birinci ölçümdeki düzen hatası ve ikinci ölçüm (2026-12-26, ikinci ölçümden önce yazıldı)
Birinci ölçümün (run 51986134984, label `android-zeka`) kayıtları okununca görevlerin birbirini etkilediği görüldü:
- `e-konum` görevinde açılan Chrome izin sayfası kapatılmıyordu; ondan sonra gelen `z-ekran`, `z-depolama` ve `z-uygulama` görevleri Ayarlar yerine bu sayfayla başladı.
- `e-yazi` görevi yazı boyutunu en büyüğe getiriyor, sonraki bütün görevler bu boyutla çalışıyordu.
Bu, uygulamanın değil ölçüm betiğinin hatasıdır. Betik artık her görevden önce yazı boyutunu sıfırlıyor ve izin sayfasını kapatıyor. Görevler, denetimler ve sürüm aynı.

**Karar:** Aynı 17 görev × 3 tekrar yeniden ölçülür (label `android-zeka-2`). Ana sayı ikinci ölçümündür. Birinci ölçümün sayıları da, hangisi daha yüksek çıkarsa çıksın, raporda ya da Ek 8'de nedeniyle birlikte verilir. İkinci ölçümden sonra yeniden ölçüm yapılmaz (yalnızca altyapı hatasıyla yarım kalan iş hariç). Model servisine aynı anda tek ajan bağlansın diye Windows koşusu bitince başlar.
