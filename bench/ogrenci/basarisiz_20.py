"""Öğrencinin sınıflandıracağı 20 başarısız deneme (Windows 0.13.0 adayı, e1d011d/5275c7c). kullanım: basarisiz_20.py çıktı.html
Seçim rastgeledir (tohum 20270102); yapay zekânın kendi sınıflaması sayfaya yazılmaz."""
import base64, glob, html, io, json, os, random, re, subprocess, sys
from PIL import Image
K = ["bench/results/yan-yana-61-2/yan-yana/yeni-1", "bench/results/yan-yana-61-2/yan-yana/yeni-2", "bench/results/yan-yana-61-2/yan-yana/yeni-3",
     "bench/results/aday-0130c/gerileme/otuz", "bench/results/aday-0130c/kilitli/ab", "bench/results/aday-0130c/yirmidort-yeni/yirmidort", "bench/results/son-olcumler/gundelik/on-senaryo"]
havuz = []
for k in K:
    log = open(f"{k}/olaylar.log", encoding="utf-8").read()
    for l in open(f"{k}/results.jsonl", encoding="utf-8"):
        r = json.loads(l); ad = f"{r['task_id']}-{r['run']}"
        m = re.search(rf"^=== {re.escape(r['task_id'])} deneme {r['run']}: (.*?)(?=^=== |\Z)", log, re.S | re.M)
        if r["success"] or r["expect"] != "complete" or not m: continue
        havuz.append((f"{k}/{ad}.png", m[1].strip(), r))
sec = random.Random(20270102).sample(havuz, 20)
e = html.escape; kart = []
for i, (png, olay, r) in enumerate(sec, 1):
    if os.path.exists(png):
        im = Image.open(png).convert("RGB"); im.thumbnail((1280, 1280)); b = io.BytesIO(); im.save(b, "JPEG", quality=70)
        resim = f'<img alt="Son ekran" src="data:image/jpeg;base64,{base64.b64encode(b.getvalue()).decode()}">'
    else: resim = "<p>Son ekran kaydı yok.</p>"
    gorev, _, adim = olay.partition("\n")
    den = "\n".join(f"{'tuttu' if c['passed'] else 'TUTMADI'}: {c['check']}" for c in r["checks"])
    kart.append(f'<section><h2>{i}. {e(gorev.replace("%BENCH%", "TR-WinBench"))}</h2><p>T-Agent\'ın son sözü: <b>{e(r["summary"] or "(yok)")}</b></p>'
        f'<h3>Adımlar</h3><pre>{e(adim)}</pre><h3>Denetim ne aradı</h3><pre>{e(den)}</pre>{resim}'
        f'<label>Ne oldu? <textarea id="ne{i}"></textarea></label><label>Hata türü (senin verdiğin ad) <input id="tur{i}"></label></section>')
open(sys.argv[1], "w", encoding="utf-8").write(f'''<!DOCTYPE html><html lang="tr"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>20 başarısız deneme</title>
<style>body{{font:17px/1.5 system-ui;max-width:900px;margin:auto;padding:16px;color:#1c1c1c;background:#fff}}section{{border-top:2px solid #bbb;padding:16px 0}}img{{width:100%;border:1px solid #999}}pre{{white-space:pre-wrap;background:#f2f2f2;padding:10px;font-size:14px}}label{{display:block;margin:10px 0;font-weight:600}}input,textarea{{width:100%;font:inherit;box-sizing:border-box}}textarea{{height:80px}}button{{font:inherit;padding:10px 18px}}</style>
<h1>20 başarısız denemeyi sınıflandır</h1>
<p>Her denemenin adımlarını ve son ekranını incele. Önce ne olduğunu kendi sözlerinle yaz, sonra hataya bir tür adı ver. Tür listesini sen kuruyorsun: önce hepsini oku, benzeyenleri aynı adla topla. Yazdıkların bu tarayıcıda kalır; bitince düğmeyle indir.</p>
<p><label>Adın <input id="ad"></label></p>{"".join(kart)}<button id="indir">Yanıtlarımı indir</button>
<script>const a=[...document.querySelectorAll("input,textarea")];a.forEach(x=>{{x.value=localStorage["b20"+x.id]||"";x.addEventListener("input",()=>localStorage["b20"+x.id]=x.value)}});
document.getElementById("indir").addEventListener("click",()=>{{const g=i=>'"'+document.getElementById(i).value.replaceAll('"','""')+'"';let s="\\ufeffno;ne_oldu;hata_turu;"+g("ad")+";"+new Date().toISOString()+"\\n";for(let i=1;i<=20;i++)s+=i+";"+g("ne"+i)+";"+g("tur"+i)+"\\n";const l=document.createElement("a");l.href=URL.createObjectURL(new Blob([s],{{type:"text/csv"}}));l.download="basarisiz-20.csv";l.click()}})</script></html>''')
json.dump([p for p, *_ in sec], open("bench/ogrenci/basarisiz_20.json", "w"), indent=0)
print(len(havuz), [(p.split("/")[-1], os.path.exists(p)) for p, *_ in sec])
