"""EVREN canlı deneme: sonuçları GitHub açıklaması (::notice/::error) olarak yazar, anahtarı asla."""
import base64, json, os, struct, sys, time, urllib.error, urllib.request, zlib

BASE = "https://evren-llmapi.ssyz.org.tr/v1"
KEY = os.environ.get("EVREN_API_KEY", "").strip()
# 32x32 kırmızı PNG: görsel girdinin kabul edildiğini denemek için.
def _png():
    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d))
    raw = b"".join(b"\x00" + b"\xff\x00\x00" * 32 for _ in range(32))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 32, 32, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b""))


PNG = base64.b64encode(_png()).decode()


def note(level, title, msg):
    msg = str(msg).replace(KEY, "***") if KEY else str(msg)
    print(f"::{level} title={title}::" + msg.replace("%", "%25").replace("\n", "%0A")[:3000])


def call(method, path, body=None):
    req = urllib.request.Request(BASE + path, method=method,
                                 data=json.dumps(body).encode() if body is not None else None,
                                 headers={"Authorization": f"Bearer {KEY}", "Content-Type": "application/json"})
    t = time.time()
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            return r.status, r.read().decode(errors="replace"), time.time() - t
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode(errors="replace"), time.time() - t
    except Exception as e:  # bağlantı hatası
        return 0, repr(e), time.time() - t


def chat(model, thinking_field):
    body = {"model": model, "max_tokens": 200, "temperature": 0.2, "messages": [{"role": "user", "content": [
        {"type": "text", "text": "Bu görüntü hangi renk? Tek kelimeyle Türkçe yanıt ver."},
        {"type": "image_url", "image_url": {"url": f"data:image/png;base64,{PNG}"}}]}]}
    if thinking_field:
        body["chat_template_kwargs"] = {"enable_thinking": False}
    # Hesap başına eşzamanlı istek sınırı var (başka bir ölçüm sürerken dolar): biraz bekleyip yeniden dene.
    for wait in (10, 20, 30, 0):
        code, text, dt = call("POST", "/chat/completions", body)
        if code != 429 or not wait:
            return code, text, dt
        time.sleep(wait)


if not KEY:
    note("error", "EVREN", "EVREN_API_KEY gizli değeri yok")
    sys.exit(1)

# Kullanım şartları hesap başına bir kez kabul edilir (kullanıcının onayladığı plan adımı).
code, text, _ = call("GET", "/models")
if code == 403 and "terms_not_accepted" in text:
    version = json.loads(text)["error"].get("evren", {}).get("required_terms_version", 1)
    c1, terms, _ = call("GET", "/terms/text")
    note("notice", "EVREN şartlar metni", f"HTTP {c1}: {terms[:2800]}")
    c2, t2, _ = call("POST", "/terms/accept", {"version": version})
    note("notice", "EVREN şartlar", f"kabul (v{version}): HTTP {c2} {t2[:300]}")
    code, text, _ = call("GET", "/models")
ids = []
try:
    ids = [m.get("id") for m in json.loads(text).get("data", [])]
except Exception:
    pass
note("notice", "EVREN modeller", f"HTTP {code}: {ids or text[:500]}")

ok = True
for model, field in [("mimo-v2.6-pro", True), ("mimo-v2.6-pro", False), ("deepseek-v4.1-flash", True)]:
    code, text, dt = chat(model, field)
    try:
        data = json.loads(text)
        msg = data["choices"][0]["message"]
        answer = f"yanıt modeli={data.get('model')}, içerik={msg.get('content')!r}, düşünme={len(str(msg.get('reasoning_content') or msg.get('reasoning') or ''))} karakter, usage={data.get('usage')}"
    except Exception:
        answer = text[:500]
    note("notice" if code == 200 else "error", f"EVREN {model} kwargs={field}", f"HTTP {code}, {dt:.1f} sn: {answer}")
    ok = ok and (code == 200 or model != "mimo-v2.6-pro")
sys.exit(0 if ok else 1)
