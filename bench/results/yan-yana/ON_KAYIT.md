# Ön kayıt: 0.12.1 ile dal yan yana (30 görev, üçer kez)
Koşudan önce yazıldı. Rapor ölçümü değildir; "dal 0.12.1'den kötü mü" sorusuna bakar.

**Neden:** `aday-0122b` kontrolünde dal 30 görevde 25 aldı ve 26 sınırı tutmadı. O sonuç geçerli kalır ve bu koşunun yanında bildirilir; bu koşu onun yerine geçmez.

**Kurulum:** Aynı 30 görev, aynı denetim aracı sınıfı, sırayla ve dönüşümlü: `eski-1, dal-1, eski-2, dal-2, eski-3, dal-3`. `eski` = windows-v0.12.1 (8ab39bf) ajan kodu, `dal` = c4ea6cc ile aynı ajan kodu. Koşular arasında kod değişmez. Kayıtlı yol iki tarafta da kapalıdır (ölçüm aracı açmaz).

**Karar kuralı (hepsi tutmalı):**
1. Dalın toplam başarısı (90 üzerinden) 0.12.1'inkinden en çok 3 eksik.
2. Dalın yanlış başarı sayısı 0.12.1'inkinden en çok 2 fazla.
3. 0.12.1'de 3/3 olup dalda 1/3 ya da altına düşen ve kaydında dalda değişen kod yolu görülen görev yok.
4. Yedek modelin yanıt payı iki tarafta birbirinin iki katını aşmıyor. Aşarsa sonuç "belirsiz" yazılır.

Kural tutarsa yazılacak cümle: "Bu ölçümde dal 0.12.1'den kötü çıkmadı." Eşit ya da daha iyi olduğu kanıtlanmış sayılmaz; 90'ar deneme küçük farkları göstermez.

**Her iki tarafta da kaydedilecek:** başarı, yanlış başarı, ortanca süre, tur sayısı, asıl ve yedek modelin yanıt sayısı. Altyapı hatasıyla yarım kalan iş aynı adla yeniden koşulur ve yazılır; tamamlanmış iş yeniden koşulmaz.
