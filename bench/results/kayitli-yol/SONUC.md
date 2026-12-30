# Sonuç: kayıtlı yol
Kural: `ON_KAYIT.md`. Sürüm: 0.13.0 adayı `e1d011d`. Ham kayıt: `../aday-0130c/gerileme/kayitli-1`, `kayitli-2` (1. tur) ve `../yan-yana-61-2/yan-yana/kayitli-1`, `kayitli-2` (2. tur). Kayıtlı yolun kullanıldığı denemeler `audit.jsonl` içindeki "kayıtlı yoldan sonra" kaydından sayıldı.

**Şart tuttu: kayıtlı yolun kullanıldığı 41 denemede 0 yanlış başarı** (en az 30 gerekiyordu; 1. tur 20, 2. tur 21). Gerçek oranın %95 güvenle üst sınırı %8,6.

| | Deneme | Başarı | Yanlış başarı | Ortanca süre |
|---|---|---|---|---|
| Kayıtlı yol kullanıldı | 41 | 41 | 0 | 10,0 sn |
| Kullanılmadı, aynı dört görev | 15 | 15 | 0 | 29,5 sn |
| Kullanılmadı, k-set-02 | 14 | 14 | 0 | 210,6 sn |

- **Tersi hata var:** kayıtlı yol 41 denemenin 4'ünde işi yaptı ama "Yapamadım" dedi (hepsi y-set-01, VPN sayfası).
- k-set-02 (güç sayfası) hiçbir zaman kayıtlı yola geçmedi ve 14 denemenin 12'sinde iş olduğu halde 30 tur sonunda "tamamlanamadı" denildi. Bu, uygulamanın açık bir kusurudur.
- Süre karşılaştırması rastgele atanmış iki grup değildir: kayıtlı yol ancak görev bir kez başarıyla bittikten sonra kullanılır.
- Yalnız Ayarlar sayfaları denendi; tekrarlar bağımsız değildir.
