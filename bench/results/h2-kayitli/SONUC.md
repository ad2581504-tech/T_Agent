# Sonuç: bitişi farklı bir modele sormak daha çok yanlış yakalamadı

Koşu 53173114119, 1 Ocak 2027. Kurallar `bench/h2-kayitli/ON_KAYIT.md` dosyasında, koşudan önce yazıldı. Hesap `hesap.txt`, yanıtlar `yanitlar.jsonl`.
Örnek: kayıtlı 164 yanlış ve 200 doğru bitişin son ekranı; 364 örneğin hepsi üç modele de soruldu.

| Model | Yakaladığı yanlış bitiş | Yanlış itiraz (doğru bitişe "bitmemiş") | Ortanca süre |
|---|---|---|---|
| Ajanın kendi modeli, `deepseek-v4.1-flash` | 135/164 (%82,3; %95 GA 75,8-87,4) | 104/200 (%52,0; 45,1-58,8) | 11,9 sn |
| `gemma-4-31b` | 121/164 (%73,8; 66,6-79,9) | 88/200 (%44,0; 37,3-50,9) | 3,1 sn |
| `qwen3-vl-30b` | 123/164 (%75,0; 67,9-81,0) | 107/200 (%53,5; 46,6-60,3) | 3,3 sn |

- Yakalama farkı, ajanın modeline göre: gemma -8,5 puan (%95 aralık -23,8 ile +5,5; Holm p = 0,067), qwen -7,3 puan (-18,1 ile +3,8; Holm p = 0,096). İkisi de anlamlı değil.
- **Karar:** canlı koşu için en az 10 puan daha çok yakalama gerekiyordu. İki model de tutturmadı, **canlı koşu yapılmaz.** H2'nin "desteklenmedi" sonucu değişmez.
- Son kontrolün kapalı olduğu koşularda (13 yanlış, 26 doğru) da yön aynı: 11/13'e karşı 10/13 ve 10/13. Örnek çok küçük.
- Bütün modeller doğru bitişlerin yaklaşık yarısına da itiraz etti. Yalnız tek ekran görüntüsüne bakan bir kontrol, hangi model olursa olsun, tek başına güvenilir değil. Uygulama görevde ekran öğelerinin listesini de verir; bu deney onu ölçmedi.

## Sapmalar ve sınırlar
- Servis, `gemma-4-31b` adıyla istenen 364 çağrının hepsini `gemma-4-26b-moe` modeliyle yanıtladı. Gemma satırı bu modelin sonucudur.
- Çözülemeyen yanıt: deepseek 0, gemma 2, qwen 4; kurala göre "onaylamadı" sayıldı.
- İlk koşu eksik klasör yüzünden hiçbir soru sormadan durdu; bu ikinci başlatmadır.
- Ön kayıttaki öteki sınırlar geçerlidir: ekranlar ajanın kendi modelinin ilk bakışta kaçırdıkları, oranlar canlı kullanımdaki oranlar değil.
