# TR-WinBench asıl koşu: ön kayıt

Bu dosya asıl koşu **başlamadan önce** yazıldı ve gönderildi (commit zamanı kanıttır).
Görevler, doğrulayıcılar ve başarı kuralı bundan sonra değiştirilmeyecek.

## Ne koşuluyor
- Kod: main `f44de4e` (Windows 0.11.0) ajan kodu. Bu dalda yalnızca ölçüm aracı değişti (aşağıda).
- Görev seti: `bench/tr-winbench.json`, 61 görev, değişmedi.
- Model: varsayılan `deepseek-v4.1-flash`; yedekler `gemma-4-31b`, `qwen3.8-flash-next` (uygulamadaki gibi, 6 sn içinde yanıt gelmezse gemma-4-31b'ye de sorulur).
- `tam-1..3`: 61 görev, her tekrar ayrı ve taze sanal makinede (toplam 183 koşu).
- `hizli-acik-1..3` ve `hizli-kapali-1..3`: `quick` kategorisindeki 10 görev, hızlı komutlar açık ve kapalı.
- `--no-verify` karşılaştırması koşulmuyor: bu seçenek yalnızca eski motorda (`classic_engine`) okunuyor
  (`agent-core/src/runtime.rs`, `run_goal_inner`). Varsayılan motorda hiçbir şeyi değiştirmiyor.

## Ortam
- GitHub Actions `windows-11-arm`: Windows 11 Enterprise 26200, ARM64, 1920x1080. GitHub'ın Windows Server 2025
  makinesi elendi: Hesap Makinesi eski `win32calc`, Not Defteri sekmesiz, Türkçe arayüz oturum içinde açılmadı.
- Türkçe dil paketi kurulu; Ayarlar, Dosya Gezgini, Görev Yöneticisi ve Edge Türkçe. Hesap Makinesi ve
  Not Defteri'nin menüleri İngilizce kalıyor (mağaza uygulamaları).
- Ses aygıtı ve Bluetooth donanımı yok; Ayarlar sayfaları yine de açılıyor. İnternet çıkışı Türkiye dışından.

## Ölçüm aracında koşudan önce yapılan değişiklikler
1. Düzeltme: araç, Hesap Makinesi ve Ayarlar pencerelerini hiç bulamıyordu (üst pencere `ApplicationFrameHost`
   sürecine ait). Bu yüzden bu pencereleri denetleyen görevler ajan doğru yapsa da her Windows 11'de başarısız
   sayılırdı. 20 Aralık hız ölçümündeki `set-02` 0/3 sonucunun nedeni de budur.
2. Ek kayıt: `pre_passed` (denetim ajan başlamadan da geçiyor muydu), adım kaydı `olaylar.log`, başarısız görevin
   son ekranı. Başarı kararını etkilemezler.

## Ortam yüzünden geçemeyecek görev
Deneme koşusunda ve ortam ekranlarında böyle bir görev bulunmadı. Riskli olanlar: `web-01` (tubitak.gov.tr
yurt dışına kapalıysa sayfa açılmayabilir), `web-04` (Bing robot denetimi).

## Zayıf denetimi olan görevler (iş yapılmadan da geçebilir)
Ana sonuca dahildir; ayrıca bunlar çıkarılarak ikinci bir oran verilecektir.
- `calc-04`: "12" aranıyor, "144 ÷ 12" yazmak yeterli.
- `set-01`, `set-04`, `q-06`: "Bluetooth" ve "Windows Update" Ayarlar'ın sol menüsünde her zaman var.
- `fs-08`: önceki görevden açık kalan klasör penceresi yeterli.
- `q-10`: Dosya Gezgini'nin sol menüsünde "İndirilenler" her zaman var.

## Çözümleme
- Başarı = `results.jsonl` içindeki `success`. Bütün koşular sayılır; hiçbiri seçilmez ya da atılmaz.
- %95 güven aralığı: göreve göre kümelenmiş bootstrap (aynı görevin 3 tekrarı bağımsız değil); Wilson aralığı da verilir.
- Hızlı komut karşılaştırması: aynı 10 görevde eşleştirilmiş süre, token ve başarı farkı.
- Altyapı hatasıyla (makine çökmesi, iş iptali) yinelenen iş olursa açıkça yazılır.

## Deneme koşusu (sonuca dahil değil)
`bench/results/deneme-1`, 13 görev, 11 başarı, run 51130259666. Yalnızca ortamı doğrulamak içindi.
Sonrasında yapılan tek değişiklik: masaüstünde açık duran `wsl.exe` penceresi hazırlıkta kapatılıyor.
