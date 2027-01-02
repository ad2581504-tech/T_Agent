# Ön kayıt: maskelemenin üçüncü ölçümü (yalnızca metin)

1 Ocak 2027'de, bu veriyle hiçbir ölçüm yapılmadan yazıldı. Ölçülen kod: bu dosyanın eklendiği commit (0.14 adayı).

- **Yeni:** plaka (4 yazılış) ve etiketli doğum tarihi (3 yazılış). Etiketsiz bir tarih kişisel sayılmaz, gizlenmez.
- **Veri:** `bench/maskeleme/uret_3.py`, tohum 20270102, tür başına 500 uydurma cümle. Önceki ölçümün kapsanan türleri de yeni tohumla yeniden sınanır.
- **Kural:** Windows ve Android'de kapsanan her tür için tam gizlenen oran en az %99; kişisel olmayan sayılarda yanlış alarm toplamda %5'in altında.
  Tür tek tek yazılır, tutmayan tür adıyla yazılır. Tek koşu yapılır. Kod sonra değişirse yeni tohumla yeni ölçüm yapılır, bu sonuç silinmez.
- **Beklenen kaçak:** harfleri bir ay kısaltması ya da para birimi olan plakalar ("34 MAR 12", "06 TL 123") bilerek gizlenmez; çünkü "31 MAR 2027" ile karışır.
  Üretici bu harfleri dışarıda bırakmaz.
- **Sınır:** Kuralları ve üreticiyi aynı yapay zekâ aracı yazdı; oran yalnız bu yazılışlar için geçerlidir. Resimdeki plaka ve tarih ölçülmedi.
