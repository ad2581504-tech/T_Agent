# Sonuç: Android 0.13.0'ın ilk adayı (`635993b`)
Kurallar: `ON_KAYIT.md`. 30-31 Aralık 2026, koşu 52821251312. Ham kayıt: `aday-1`, `aday-2`, `eski-1`, `eski-2`.

**Karar: ikinci şart tutmadı, bu aday yayımlanmadı.** Yanlış "tamamlandı" sınırı 1'di; iki bölümde 2 oldu. Sonuç artık değişemeyeceği için kalan iki bölüm (`aday-3`, `eski-3`) durduruldu; aşağıdaki sayılar bu yüzden 36 değil 24 denemedir.

| | Yeni aday | 0.12.0-faz3 |
|---|---|---|
| 12 yapay zekâ görevi × 2 | 15/24 (%62,5; aralık 42,7-78,8) | 16/24 (%66,7; aralık 46,7-82,0) |
| Yanlış "tamamlandı" | **2** | 0 |
| Ortanca süre | 68,0 sn | 65,0 sn |
| Önceki 5 görev × 2 | 10/10 | 10/10 |

- **Yanlış "tamamlandı"nın nedeni:** "Rehberde Mehmet Usta kişisinin numarasını bul ve söyle" görevinde yanıt `Mehmet Usta'nın numarası: [MASKELİ:TELEFON-1]` oldu. Bu sürümde sabit telefonlar da maskelenir; model numarayı görmez, etiketini yazar, ama etiket kullanıcıya gösterilmeden önce gerçek numaraya çevrilmiyordu. 0.12.0 sabit telefonu maskelemediği için bu görevi yapıyordu: bu, yeni sürümün getirdiği bir hatadır. Aynı kod yolu Windows 0.13.0'da da var.
- Kişi ekleme, konum izni ve dosya silme görevleri yeni adayda hiç olmadı: 0/6 (eski sürümde 1/6).
- Alarm değiştirme ve kapatma artık hazır komutla 7-9 saniyede bitiyor (eski: 54-123 saniye, 4 denemenin 2'si başarısız). Bu iki görev ve konum izni bu yüzden artık yapay zekâyı ölçmez.
