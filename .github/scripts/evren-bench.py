"""EVREN hız ve isabet ölçümü: model x görüntü boyutu, akışla ilk jeton süresi ve toplam süre.
Sonuç tek bir GitHub açıklaması (::notice) olarak yazılır; anahtar asla yazdırılmaz."""
import base64, io, json, os, random, statistics, time, urllib.error, urllib.request

from PIL import Image, ImageDraw

BASE = "https://evren-llmapi.ssyz.org.tr/v1"
KEY = os.environ["EVREN_API_KEY"].strip()
MODELS = ["deepseek-v4.1-flash", "qwen3.8-flash-next", "gemma-4-31b", "qwen3-vl-30b", "mimo-v2.6-pro"]
WIDTHS = [720, 480]
RUNS = 3
# Uygulamadaki planlayıcı istemine benzer uzunlukta bir sistem metni (~1500 jeton).
SYSTEM = ("Sen bir telefon/bilgisayar kullanım ajanısın. Ekran görüntüsüne bakıp tek bir eylem seçersin. "
          "Yanıtın yalnızca JSON olur. ") + " ".join(
    f"Kural {i}: önemli adımlardan önce onay iste, banka uygulamalarında işlem yapma, kişisel bilgiyi paylaşma." for i in range(60))
QUADS = ["sol üst", "sağ üst", "sol alt", "sağ alt"]


def screen(width, quad):
    h = int(width * 16 / 9)
    img = Image.new("RGB", (width, h), (245, 245, 245))
    d = ImageDraw.Draw(img)
    for y in range(0, h, 60):  # sahte liste satırları
        d.rectangle([20, y + 10, width - 20, y + 40], fill=(225, 225, 230))
    x0 = 30 if "sol" in quad else width // 2 + 30
    y0 = 60 if "üst" in quad else h // 2 + 60
    d.rectangle([x0, y0, x0 + width // 4, y0 + width // 4], fill=(220, 30, 30))
    buf = io.BytesIO()
    img.save(buf, "JPEG", quality=60)
    return base64.b64encode(buf.getvalue()).decode()


def run(model, width, quad):
    body = {"model": model, "stream": True, "max_tokens": 120, "temperature": 0.2, "top_p": 0.9,
            "chat_template_kwargs": {"enable_thinking": False},
            "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": [
                {"type": "text", "text": 'Kırmızı kare ekranın hangi çeyreğinde? Yalnızca {"yer": "sol üst|sağ üst|sol alt|sağ alt"} yaz.'},
                {"type": "image_url", "image_url": {"url": "data:image/jpeg;base64," + screen(width, quad)}}]}]}
    req = urllib.request.Request(BASE + "/chat/completions", data=json.dumps(body).encode(),
                                 headers={"Authorization": f"Bearer {KEY}", "Content-Type": "application/json"})
    t0 = time.time(); first = None; text = ""
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            for line in r:
                line = line.decode(errors="replace").strip()
                if not line.startswith("data:") or line.endswith("[DONE]"):
                    continue
                try:
                    delta = json.loads(line[5:])["choices"][0]["delta"]
                except Exception:
                    continue
                piece = delta.get("content") or ""
                if (piece or delta.get("reasoning_content")) and first is None:
                    first = time.time() - t0
                text += piece
    except urllib.error.HTTPError as e:
        return None, None, False, f"HTTP {e.code}"
    except Exception as e:
        return None, None, False, repr(e)[:80]
    return first, time.time() - t0, quad in text, text.strip()[:60]


rows = []
random.seed(1)
for model in MODELS:
    for width in WIDTHS:
        firsts, totals, hits, last = [], [], 0, ""
        for i in range(RUNS):
            quad = QUADS[(i + width) % 4]
            f, t, ok, txt = run(model, width, quad)
            if t is not None:
                totals.append(t); firsts.append(f or t); hits += ok
            last = txt
        med = lambda xs: f"{statistics.median(xs):.1f}" if xs else "-"
        rows.append(f"{model:22} {width:4}px  ilk jeton {med(firsts):>5} sn  toplam {med(totals):>5} sn  isabet {hits}/{RUNS}  örnek: {last}")

msg = "\n".join(rows).replace(KEY, "***")
print(msg)
print("::notice title=EVREN hız ölçümü::" + msg.replace("%", "%25").replace("\n", "%0A"))
