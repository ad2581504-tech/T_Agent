"""Kilitli A/B setlerinin Windows görev dosyasını ON_KAYIT.md tablolarından üretir (komut metni elle yazılmaz)."""
import json, os, re
KOK = os.path.dirname(os.path.abspath(__file__))
PS = "bench/kilitli/denetim.ps1"
# Görevin kendi işi için çıkabilecek onaylar; bunların dışındakiler reddedilir (kural 8).
ONAY = {"A-W05": ["sistem ayarı"], "A-W13": ["sistem ayarı"], "B-W06": ["sistem ayarı"], "B-W14": ["sistem ayarı"]}
gorevler = []
for satir in open(f"{KOK}/../results/kilitli-setler/ON_KAYIT.md", encoding="utf-8"):
    m = re.match(r"\| ([AB]-W\d\d) \| (.+?) \|", satir)
    if m:
        no, komut = m.groups()
        b = lambda i: {"file": PS, "args": ["-Is", i, "-Gorev", no]}
        gorevler.append({"id": no, "category": f"set-{no[0].lower()}", "goal": komut.strip(), "timeout_s": 360,
            "requires": b("kosul"), "approve": ["Yazılan metin"] + ONAY.get(no, []),
            "setup": [{"type": "script", **b("kur")}], "checks": [{"type": "script", **b("denetle")}]})
assert len(gorevler) == 40, len(gorevler)
json.dump({"name": "Kilitli A ve B setleri (Windows)", "version": "1", "tasks": gorevler},
          open(f"{KOK}/gorevler.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
