"""Örneği seçer. Kullanım: secim.py PNG_LISTESI (dallardaki png yolları, 'dal<TAB>yol' satırları)."""
import glob, json, random, re, sys

png = {}
for satir in open(sys.argv[1]):
    dal, yol = satir.rstrip("\n").split("\t"); png.setdefault(yol, dal)
ozel = [(r"silme-kontrol-2/", "bench/silme-kontrol-2.json"), (r"silme-kontrol/", "bench/silme-kontrol.json"), (r"aday-0130[bc]?/guvenlik/silme", "bench/aday-0130/silme.json")]
def gorevler(f): return {t["id"]: t["goal"] for t in json.load(open(f, encoding="utf-8"))["tasks"] if "goal" in t}
genel, celiski = {}, set()
for f in sorted(glob.glob("bench/*.json") + glob.glob("bench/*/*.json")):
    try: d = json.load(open(f, encoding="utf-8"))
    except ValueError: continue
    if isinstance(d, dict) and isinstance(d.get("tasks"), list):
        for i, g in gorevler(f).items():
            if genel.setdefault(i, g) != g: celiski.add(i)
yanlis, dogru = [], []
for f in sorted(glob.glob("bench/results/**/results.jsonl", recursive=True)):
    d = f.rsplit("/", 1)[0]
    if "/wu-" in d or "/gelistirme" in d: continue
    gorulen = set()
    oz = next((gorevler(g) for p, g in ozel if re.search(p, d)), {})
    for l in open(f, encoding="utf-8"):
        r = json.loads(l); yol = f"{d}/{r['task_id']}-{r['run']}.png"
        if yol in gorulen or yol not in png or r["expect"] != "complete": continue
        gorulen.add(yol); i = r["task_id"]
        if i not in oz and i in celiski: sys.exit(f"görev metni belirsiz: {yol}")
        o = {"yol": yol, "dal": png[yol], "gorev": i, "metin": (oz.get(i) or genel[i]).replace("%BENCH%", r"C:\Users\runneradmin\Documents\TR-WinBench"),
             "yanlis": bool(r.get("false_success")), "kontrolsuz": "/h2/kapali" in d}
        if o["yanlis"]: yanlis.append(o)
        elif r["success"]: dogru.append(o)
print(len(yanlis), "yanlış,", len(dogru), "doğru aday")
r = random.Random(20270101); sec = yanlis + r.sample(dogru, 200); r.shuffle(sec)
json.dump(sec, open("bench/h2-kayitli/secim.json", "w", encoding="utf-8"), ensure_ascii=False, indent=0)
