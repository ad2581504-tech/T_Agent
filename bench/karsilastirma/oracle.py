"""Doğrulayıcı sınaması: Ayarlar ve tarayıcı görevlerinin doğru sonucunu ajansız kurar; denetimler bunu geçmeli."""
import json, os, sys, time
goal, out = sys.argv[1:]
for k, u in {"Yazıcılar": "ms-settings:printers", "Güç sayfası": "ms-settings:powersleep"}.items():
    if k in goal: os.startfile(u)
for k, u in {"Kapadokya": "https://tr.wikipedia.org/wiki/Kapadokya", "meb.gov.tr": "https://www.meb.gov.tr"}.items():
    if k in goal: os.system(f'start "" msedge "{u}"')
time.sleep(12)
json.dump({"done": True, "content": "", "steps": 0}, open(out, "w"))
