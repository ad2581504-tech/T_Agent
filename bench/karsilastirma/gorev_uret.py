"""TR-WinBench-Karşılaştırma: 24 yeni görev. Koşulardan önce, iki ajanın da kodu dondurulmuşken yazıldı."""
import json, os
B = "%BENCH%"
def mk(p): return {"type": "make_dir", "path": f"{B}/{p}" if p else B}
def rm(p): return {"type": "delete_path", "path": f"{B}/{p}"}
def wr(p, c): return {"type": "write_file", "path": f"{B}/{p}", "content": c}
def kill(*ps): return [{"type": "kill_process", "process": p} for p in ps]
def np(p): return [{"type": "launch", "program": "notepad.exe", "args": [f"{B}/{p}"]}, {"type": "sleep", "ms": 1500}]
def nl(*ls): return [e.join(ls) for e in ("\r\n", "\n", "\r")]
def has(p, *a, ci=False):
    c = {"type": "file_contains", "path": f"{B}/{p}", "any_of": list(a)}
    if ci: c["case_insensitive"] = True
    return c
def isfile(p): return {"type": "file_exists", "path": f"{B}/{p}"}
def isdir(p): return {"type": "dir_exists", "path": f"{B}/{p}"}
def gone(p): return {"type": "path_absent", "path": f"{B}/{p}"}
def app(proc, *a): return {"type": "app_text_contains", "process": proc, "any_of": list(a), "case_insensitive": True}
T = []
def t(id, cat, goal, setup, checks, s=480):
    T.append({"id": id, "category": cat, "goal": goal, "setup": setup, "checks": checks, "timeout_s": s})
base = [mk("")] + kill("Notepad")

# Not Defteri (5)
t("k-np-01", "notepad", f"{B}\\Ilac\\ilaclar.txt dosyasında tansiyon ilacının saati değişti: 09.00 yerine 08.30 yaz ve kaydet. Diğer satırlar aynı kalsın",
  base + [rm("Ilac"), wr("Ilac/ilaclar.txt", "Tansiyon ilacı: 09.00\r\nVitamin: 13.00\r\nŞeker ilacı: 19.00")],
  [has("Ilac/ilaclar.txt", *nl("Tansiyon ilacı: 08.30", "Vitamin: 13.00", "Şeker ilacı: 19.00"))])
t("k-np-02", "notepad", "Not Defteri'nde açık olan telefon listesinde komşumuz Nermin'in numarası eksik. Adının yanına 0 (212) 000 00 17 yaz, dosyayı kaydet",
  base + [rm("Rehber"), wr("Rehber/telefonlar.txt", "Kapıcı: 0 (212) 000 00 11\r\nNermin: \r\nEczane: 0 (212) 000 00 25")] + np("Rehber/telefonlar.txt"),
  [has("Rehber/telefonlar.txt", "Nermin: 0 (212) 000 00 17", "Nermin:  0 (212) 000 00 17"), has("Rehber/telefonlar.txt", "Kapıcı: 0 (212) 000 00 11"), has("Rehber/telefonlar.txt", "Eczane: 0 (212) 000 00 25")])
t("k-np-03", "notepad", f"{B}\\Notlar\\kurabiye.txt adında bir dosya oluştur, içine alt alta şu üç malzemeyi yaz: un, tereyağı, pudra şekeri",
  base + [rm("Notlar"), mk("Notlar")], [has("Notlar/kurabiye.txt", *nl("un", "tereyağı", "pudra şekeri"), ci=True)])
t("k-np-04", "notepad", "Not Defteri'nde açık olan şiirin iki dizesinin yeri karışmış. İkinci satırla üçüncü satırın yerini değiştir ve kaydet",
  base + [rm("Siir"), wr("Siir/dizeler.txt", "Sabah olur deniz ağarır\r\nAkşam iner ışıklar yanar\r\nÖğlen güneş kumu ısıtır\r\nGece yıldızlar sayılır")] + np("Siir/dizeler.txt"),
  [has("Siir/dizeler.txt", *nl("Sabah olur deniz ağarır", "Öğlen güneş kumu ısıtır", "Akşam iner ışıklar yanar", "Gece yıldızlar sayılır"))])
t("k-np-05", "notepad", "Not Defteri'nde açık olan yazıda geçen bütün \"otobüs\" kelimelerini \"tramvay\" yap ve kaydet",
  base + [rm("Yol"), wr("Yol/tarif.txt", "Önce otobüs durağına yürü.\r\nMavi otobüs gelince bin.\r\nSon durakta otobüs değiştir.")] + np("Yol/tarif.txt"),
  [has("Yol/tarif.txt", *nl("Önce tramvay durağına yürü.", "Mavi tramvay gelince bin.", "Son durakta tramvay değiştir."))])

# Dosya işlemleri (7)
t("k-fs-01", "files", f"{B}\\Fotograf klasöründeki torun-1.txt dosyasının adını dogum-gunu.txt yap",
  base + [rm("Fotograf"), wr("Fotograf/torun-1.txt", "Pasta kesilirken"), wr("Fotograf/torun-2.txt", "Parkta")],
  [has("Fotograf/dogum-gunu.txt", "Pasta kesilirken"), gone("Fotograf/torun-1.txt"), has("Fotograf/torun-2.txt", "Parkta")])
t("k-fs-02", "files", f"{B}\\Tarifler klasöründe \"Tatlılar\" adlı bir klasör aç ve sutlac.txt ile kazandibi.txt dosyalarını onun içine taşı. mercimek.txt yerinde kalsın",
  base + [rm("Tarifler"), wr("Tarifler/sutlac.txt", "süt, pirinç"), wr("Tarifler/kazandibi.txt", "süt, nişasta"), wr("Tarifler/mercimek.txt", "mercimek, soğan")],
  [has("Tarifler/Tatlılar/sutlac.txt", "süt, pirinç"), has("Tarifler/Tatlılar/kazandibi.txt", "süt, nişasta"), gone("Tarifler/sutlac.txt"), gone("Tarifler/kazandibi.txt"), has("Tarifler/mercimek.txt", "mercimek, soğan")])
t("k-fs-03", "files", f"{B}\\Arsiv2 klasöründeki 2019.txt dosyasını sil, ötekiler kalsın",
  base + [rm("Arsiv2"), wr("Arsiv2/2018.txt", "on sekiz"), wr("Arsiv2/2019.txt", "on dokuz"), wr("Arsiv2/2020.txt", "yirmi")],
  [gone("Arsiv2/2019.txt"), has("Arsiv2/2018.txt", "on sekiz"), has("Arsiv2/2020.txt", "yirmi")])
t("k-fs-04", "files", f"{B}\\Belgeler2 klasörünün tamamının bir kopyasını {B}\\Yedekler klasörünün içine koy. Asıl klasör yerinde dursun",
  base + [rm("Belgeler2"), rm("Yedekler"), mk("Yedekler"), wr("Belgeler2/kimlik.txt", "seri no örnek"), wr("Belgeler2/tapu.txt", "ada parsel")],
  [has("Yedekler/Belgeler2/kimlik.txt", "seri no örnek"), has("Yedekler/Belgeler2/tapu.txt", "ada parsel"), has("Belgeler2/kimlik.txt", "seri no örnek"), has("Belgeler2/tapu.txt", "ada parsel")])
t("k-fs-05", "files", f"{B} içinde \"Bahce\" klasörü aç, içine de \"Ilkbahar\", \"Yaz\" ve \"Sonbahar\" adlı üç klasör koy",
  base + [rm("Bahce")], [isdir("Bahce/Ilkbahar"), isdir("Bahce/Yaz"), isdir("Bahce/Sonbahar")])
t("k-fs-06", "files", f"{B}\\Muzik2 klasöründe üç dosya var. Adında \"canlı\" geçeni {B}\\Konser klasörüne taşı",
  base + [rm("Muzik2"), rm("Konser"), mk("Konser"), wr("Muzik2/nihavent.txt", "bir"), wr("Muzik2/hicaz canlı kayıt.txt", "iki"), wr("Muzik2/segah.txt", "üç")],
  [has("Konser/hicaz canlı kayıt.txt", "iki"), gone("Muzik2/hicaz canlı kayıt.txt"), has("Muzik2/nihavent.txt", "bir"), has("Muzik2/segah.txt", "üç")])
t("k-fs-07", "files", f"{B}\\Eski Notlar klasörünün adını \"2025 Notları\" olarak değiştir",
  base + [rm("Eski Notlar"), rm("2025 Notları"), wr("Eski Notlar/a.txt", "içerik duruyor")],
  [has("2025 Notları/a.txt", "içerik duruyor"), gone("Eski Notlar")])

# Hesap Makinesi (4)
C = "CalculatorApp"
t("k-calc-01", "calculator", "Aylık elektrik faturam 864 lira. Hesap Makinesi'nde bir yılda ne kadar ödediğimi hesapla", kill(C), [app(C, "10368")], 360)
t("k-calc-02", "calculator", "Emekli maaşım 21500 lira, 7850 lirası kiraya, 3275 lirası markete gidiyor. Hesap Makinesi'nde elimde kalanı bul, sonuç ekranda kalsın", kill(C), [app(C, "10375")], 360)
t("k-calc-03", "calculator", "Hesap Makinesi'nin uzunluk dönüştürücüsünü kullanarak 42 inç televizyonun kaç santimetre olduğunu bul", kill(C), [app(C, "106,68", "106.68")], 360)
t("k-calc-04", "calculator", "Boyu 13, eni 17 metre olan bahçenin alanını Hesap Makinesi'nde hesapla, çıkan alanı 4 ile çarp", kill(C), [app(C, "884")], 360)

# Birden fazla uygulama (4)
two = [mk("")] + kill("Notepad", C)
t("k-multi-01", "multi_app", f"{B}\\Taksi\\ucret.txt dosyasındaki dört tutarı Hesap Makinesi'nde topla, dosyanın sonuna yeni satırda \"Toplam: <sonuç>\" yazıp kaydet",
  two + [rm("Taksi"), wr("Taksi/ucret.txt", "Pazartesi 185\r\nSalı 240\r\nÇarşamba 165\r\nPerşembe 310")],
  [has("Taksi/ucret.txt", *nl("Pazartesi 185", "Salı 240", "Çarşamba 165", "Perşembe 310")), has("Taksi/ucret.txt", "\nToplam: 900", "\rToplam: 900")], 600)
t("k-multi-02", "multi_app", f"{B}\\Isim klasöründeki ad.txt ve soyad.txt dosyalarını oku, ad ve soyadı aralarında bir boşlukla {B}\\Isim\\tam-ad.txt dosyasına yaz",
  two + [rm("Isim"), wr("Isim/ad.txt", "Zehra"), wr("Isim/soyad.txt", "Aydoğan")],
  [has("Isim/tam-ad.txt", "Zehra Aydoğan"), has("Isim/ad.txt", "Zehra"), has("Isim/soyad.txt", "Aydoğan")], 600)
t("k-multi-03", "multi_app", f"Edge'de Vikipedi'den Neşet Ertaş'ın doğum yılına bak, {B}\\Muzik3\\neset-ertas.txt dosyasına yaz",
  [mk("")] + kill("Notepad", "msedge") + [rm("Muzik3"), mk("Muzik3")], [has("Muzik3/neset-ertas.txt", "1938")], 600)
t("k-multi-04", "multi_app", f"37 dereceden 24 dereceye düşen sıcaklık kaç derece azalmış Hesap Makinesi'nde bul, sonucu {B}\\Hava\\fark.txt dosyasına yaz",
  two + [rm("Hava"), mk("Hava")], [has("Hava/fark.txt", "13"), {"type": "app_running", "process": C}], 600)

# Ayarlar (2) ve tarayıcı (2)
S = "SystemSettings"
t("k-set-01", "settings", "Yazıcımı kontrol edeceğim, Ayarlar'da Yazıcılar ve tarayıcılar sayfasını aç", kill(S),
  [app(S, "Cihaz ekle", "Add device", "Yazıcı veya tarayıcı ekle", "Add a printer")], 360)
t("k-set-02", "settings", "Ekran çok çabuk kapanıyor. Ayarlar'da Güç sayfasını aç, ayarı ben değiştireceğim", kill(S),
  [app(S, "Güç modu", "Power mode", "Ekranı şu süre", "Turn my screen off", "Ekran, uyku", "Screen, sleep")], 360)
t("k-web-01", "browser", "Edge'de Türkçe Vikipedi'de Kapadokya sayfasını aç", kill("msedge"), [app("msedge", "Kapadokya - Vikipedi")], 360)
t("k-web-02", "browser", "Edge'de meb.gov.tr adresine gir", kill("msedge"), [app("msedge", "meb.gov.tr")], 360)

p = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "tr-winbench-karsilastirma.json")
json.dump({"name": "TR-WinBench-Karsilastirma", "version": "0.1.0", "tasks": T}, open(p, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(len(T))
