# GoClick-TR açık/kapalı ölçümü neden koşulmadı (2026-12-26)
Koşudan önce kodun GoClick-TR'yi ne zaman çağırdığına bakıldı.

- 0.12.1'in motorunda GoClick-TR yalnızca model hedefi **adıyla** verirse ve o ad ekrandaki öğe listesinde bulunmazsa çağrılır (`resolve_dive_target`). İstem (`dive_v2.txt`) modele hedefi adıyla verme seçeneğini anlatmaz.
- 0.12.1 ile depodaki koşularda (h2, yan-yana/eski-1..3, yayin-0121, ogrenci) 719 tıklama vardır: 705'i öğe numarasıyla, 14'ü ekran konumuyla, **0'ı adla**. Depodaki bütün koşularda (geliştirme kodu dâhil) 2.327 tıklamada da adla verilen hedef yoktur.

**Sonuç:** Bu görevlerde GoClick-TR açık olsa da hiç çağrılmayacağından açık/kapalı koşu iki kolda aynı programı ölçerdi. Yapılmadı. GoClick-TR'nin yeni motorda asistana ölçülmüş bir katkısı yoktur; tıklamaların %1,9'unda (14/719) kullanılan "konumla tıklama" adımına bağlanırsa katkısı olabilir, bu sınanmamıştır.
