"""Türkçe sentetik ekran üretici (Windows 11 ve Android tarzı).

Playwright ile rastgele HTML ekranlar çizer, hedef olabilecek her öğenin
kutusunu DOM'dan okur ve konumlandırma örnekleri yazar. Gerçek ekran değil;
gerçek Windows/Android ekranlarıyla (GroundCUA, kullanıcı ekranları) karışık
kullanılır. Etiketler kesindir: kutu tarayıcının çizdiği yerdir.

  python ml/data/synth/generate.py --out data/synth_tr --n 2000 --seed 1
  python ml/data/synth/generate.py --out data/synth_tr_eval --n 150 --seed 999 --eval

Çıktı: <out>/images/*.jpg ve <out>/data.jsonl. Satır:
  {"image": "images/x.jpg", "bbox": [x1,y1,x2,y2], "instruction": "...",
   "style": "tr"|"desc"|"intent", "group": "win/icon"}
"""
from __future__ import annotations

import argparse
import base64
import html
import json
import os
import random
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import vocab as V  # noqa: E402

ASSETS = Path(__file__).parent / "assets"
FONTS = ["Roboto", "Inter", "Noto Sans", "Open Sans", "Source Sans 3"]
FONT_FILES = {"Roboto": "roboto", "Inter": "inter", "Noto Sans": "noto-sans", "Open Sans": "open-sans",
              "Source Sans 3": "source-sans-3"}
_svg_cache: dict[str, str] = {}


def font_css() -> str:
    out = []
    for fam, stem in FONT_FILES.items():
        for w in (400, 600):
            p = ASSETS / "fonts" / f"{stem}-latin-ext-{w}-normal.woff2"
            if p.exists():
                b = base64.b64encode(p.read_bytes()).decode()
                out.append(f"@font-face{{font-family:'{fam}';font-weight:{w};src:url(data:font/woff2;base64,{b})}}")
    return "\n".join(out)


def svg(set_: str, name: str, size: int, color: str) -> str:
    key = f"{set_}/{name}"
    if key not in _svg_cache:
        s = (ASSETS / "icons" / set_ / f"{name}.svg").read_text()
        _svg_cache[key] = s
    s = _svg_cache[key]
    return s.replace("<svg ", f'<svg width="{size}" height="{size}" fill="{color}" style="display:block" ', 1) \
            .replace('width="24" height="24" ', "", 1).replace('width="48" height="48" ', "", 1)


class Page:
    """HTML parçalarını ve hedef niteliklerini toplar."""

    def __init__(self, rng: random.Random, platform: str, dark: bool):
        self.r = rng
        self.platform = platform  # win | android
        self.dark = dark
        self.iconset = "fluent" if platform == "win" else "material"
        self.fg = "#f3f3f3" if dark else "#1b1b1b"
        self.fg2 = "#c5c5c5" if dark else "#5d5d5d"
        self.bg = rng.choice(["#202020", "#1c1c1c", "#2b2b2b"]) if dark else rng.choice(["#f3f3f3", "#fafafa", "#ffffff", "#f7f7f9"])
        self.card = "#2d2d2d" if dark else "#ffffff"
        self.line = "#3a3a3a" if dark else "#e3e3e3"
        self.accent = rng.choice(["#0067c0", "#005fb8", "#0078d4", "#c42b1c", "#107c10", "#8764b8", "#ca5010", "#1a73e8", "#00897b", "#6750a4"])

    def attrs(self, kind: str, label: str = "", tr: list[str] | None = None, en: list[str] | None = None) -> str:
        a = f' data-t="1" data-kind="{kind}"'
        if label:
            a += f' data-label="{html.escape(label)}"'
        if tr:
            a += f' data-tr="{html.escape("|".join(tr))}"'
        if en:
            a += f' data-en="{html.escape("|".join(en))}"'
        return a

    def icon(self, concept: str, size: int = 20, pad: int = 8, color: str | None = None, extra_style: str = "",
             label: str = "") -> str:
        f, m, tr, en = V.ICONS[concept]
        name = f if self.iconset == "fluent" else m
        iset = self.iconset
        if name is None:
            iset, name = ("material", m) if m else ("fluent", f)
        c = color or self.fg
        return (f'<div{self.attrs("icon", label, tr, en)} style="padding:{pad}px;border-radius:4px;display:inline-flex;'
                f'{extra_style}">{svg(iset, name, size, c)}</div>')

    def button(self, label: str, primary: bool = False, kind: str = "button", tr: list[str] | None = None) -> str:
        bg = self.accent if primary else self.card
        fg = "#fff" if primary else self.fg
        rad = 4 if self.platform == "win" else 20
        return (f'<div{self.attrs(kind, label, tr)} style="background:{bg};color:{fg};border:1px solid {self.line};'
                f'border-radius:{rad}px;padding:6px 18px;display:inline-block;min-width:60px;text-align:center">{html.escape(label)}</div>')


def ri(r, a, b):
    return r.randint(a, b)


def name(r):
    return f"{r.choice(V.FIRST)} {r.choice(V.LAST)}"


def fname(r):
    return r.choice(V.FILES) + r.choice(V.EXTS)


# ---------------------------------------------------------------- Windows sahneleri

def win_titlebar(p: Page, title: str) -> str:
    r = p.r
    ctrl = "".join(p.icon(c, 16, 12) for c in ("minimize", "maximize", "close"))
    left = p.icon("back", 16, 8) if r.random() < 0.3 else ""
    return (f'<div style="display:flex;align-items:center;height:40px;padding-left:12px;gap:8px">{left}'
            f'<span style="font-size:12px;color:{p.fg2}">{html.escape(title)}</span><div style="flex:1"></div>{ctrl}</div>')


def win_menubar(p: Page) -> tuple[str, str]:
    r = p.r
    menus = r.sample(list(V.MENUS), k=ri(r, 3, 5))
    bar = "".join(f'<span{p.attrs("menu", m)} style="padding:4px 10px">{m}</span>' for m in menus)
    drop = ""
    if r.random() < 0.45:
        m = menus[0]
        items = V.MENUS[m]
        drop = (f'<div style="position:absolute;left:{ri(r, 8, 40)}px;top:{ri(r, 70, 80)}px;background:{p.card};'
                f'border:1px solid {p.line};border-radius:8px;box-shadow:0 8px 24px #0004;padding:4px;z-index:5;min-width:220px">'
                + "".join(f'<div{p.attrs("menuitem", it)} style="padding:6px 28px 6px 12px">{html.escape(it)}</div>' for it in items)
                + "</div>")
    return f'<div style="display:flex;gap:2px;padding:0 6px;font-size:13px">{bar}</div>', drop


def scene_notepad(p: Page) -> str:
    r = p.r
    f = fname(r)
    menubar, drop = win_menubar(p)
    tabs = "".join(f'<div{p.attrs("tab", t)} style="padding:6px 14px;font-size:12px;border-radius:6px 6px 0 0;'
                   f'background:{p.card if i == 0 else "transparent"}">{html.escape(t)}</div>'
                   for i, t in enumerate([f, fname(r), "Adsız"][: ri(r, 1, 3)]))
    tools = "".join(p.icon(c, 16, 6) for c in r.sample(["bold", "italic", "underline", "undo", "redo", "search", "zoom_in", "settings"], ri(r, 0, 4)))
    text = "<br>".join(r.choice(V.MESSAGES + V.DIALOG_TEXTS) for _ in range(ri(r, 3, 14)))
    dlg = win_dialog(p) if (not drop and r.random() < 0.35) else ""
    pos = f"Sat {ri(r, 1, 40)}, Süt {ri(r, 1, 80)}"
    status = (f'<div style="display:flex;gap:24px;font-size:12px;color:{p.fg2};padding:4px 12px;border-top:1px solid {p.line}">'
              f'<span{p.attrs("item", pos, ["imleç konumu"])}>{pos}</span><span>%100</span>'
              f'<span>Windows (CRLF)</span><span>UTF-8</span></div>')
    return (f'<div style="display:flex;flex-direction:column;height:100%">'
            f'<div style="display:flex;align-items:end;gap:4px;padding:6px 6px 0">{tabs}'
            f'{p.icon("add", 14, 8)}<div style="flex:1"></div>{"".join(p.icon(c, 16, 12) for c in ("minimize", "maximize", "close"))}</div>'
            f'<div style="display:flex;align-items:center;background:{p.card}">{menubar}<div style="flex:1"></div>{tools}</div>'
            f'<div style="flex:1;background:{p.card};padding:12px;font-size:{ri(r,13,16)}px;line-height:1.5">{text}</div>'
            f'{status}{drop}{dlg}</div>')


def win_dialog(p: Page) -> str:
    r = p.r
    btns = r.choice(V.DIALOG_BUTTONS)
    title = r.choice(["Not Defteri", "Dosya Gezgini", "Windows Güvenliği", "Kullanıcı Hesabı Denetimi", "Microsoft Word", "Ayarlar", "Kurulum"])
    body = r.choice(V.DIALOG_TEXTS)
    b = "".join(p.button(x, primary=(i == 0)) for i, x in enumerate(btns))
    chk = (f'<label{p.attrs("checkbox", "Bir daha gösterme")} style="display:flex;gap:8px;align-items:center;font-size:13px">'
           f'<span style="width:16px;height:16px;border:1px solid {p.fg2};border-radius:3px"></span>Bir daha gösterme</label>') if r.random() < 0.3 else ""
    return (f'<div style="position:absolute;left:50%;top:{ri(r,30,55)}%;transform:translate(-50%,-50%);width:{ri(r,380,520)}px;'
            f'background:{p.card};border:1px solid {p.line};border-radius:8px;box-shadow:0 16px 48px #0006;z-index:9">'
            f'<div style="display:flex;align-items:center;padding:8px 0 0 16px;font-size:12px">{title}<div style="flex:1"></div>{p.icon("close", 14, 10)}</div>'
            f'<div style="padding:12px 24px 20px;font-size:{ri(r,14,18)}px">{html.escape(body)}</div>{chk}'
            f'<div style="display:flex;gap:8px;justify-content:flex-end;padding:16px 24px;background:{p.bg};border-radius:0 0 8px 8px">{b}</div></div>')


def scene_explorer(p: Page) -> str:
    r = p.r
    nav = ["Ana Sayfa", "Galeri", "OneDrive", "Masaüstü", "İndirilenler", "Belgeler", "Resimler", "Müzik", "Videolar", "Bu bilgisayar", "Yerel Disk (C:)", "Ağ"]
    navh = "".join(f'<div{p.attrs("folder", n)} style="padding:6px 16px;font-size:13px;display:flex;gap:8px;align-items:center">'
                   f'{svg("fluent", "folder", 16, "#e8a33c")}{n}</div>' for n in nav)
    tb_items = [("add", "Yeni"), ("cut", ""), ("copy", ""), ("paste", ""), ("edit", ""), ("share", ""), ("delete", ""), ("sort", "Sırala"), ("grid", "Görüntüle"), ("filter", "Filtre"), ("more_h", "")]
    tb = "".join((p.icon(c, 18, 7) if not lbl else
                  f'<div{p.attrs("button", lbl, V.ICONS[c][2])} style="display:flex;gap:6px;align-items:center;padding:6px 8px;font-size:13px">{svg("fluent", V.ICONS[c][0], 18, p.fg)}{lbl}</div>')
                 for c, lbl in tb_items)
    folder = r.choice(nav[3:9])
    rows = "".join(f'<div{p.attrs("file", f)} style="display:grid;grid-template-columns:2fr 1fr 1fr 80px;padding:5px 12px;font-size:13px">'
                   f'<span>{html.escape(f)}</span><span style="color:{p.fg2}">{ri(r,1,28)}.{ri(r,1,12)}.2026 {ri(r,8,23)}:{ri(r,10,59)}</span>'
                   f'<span style="color:{p.fg2}">{r.choice(["Microsoft Word Belgesi", "PDF Belgesi", "Dosya klasörü", "JPG Dosyası", "Metin Belgesi"])}</span>'
                   f'<span style="color:{p.fg2}">{ri(r,1,900)} KB</span></div>' for f in {fname(r) for _ in range(ri(r, 4, 18))})
    addr = (f'<div style="display:flex;align-items:center;gap:4px;padding:6px 8px">{p.icon("back", 16, 6)}{p.icon("forward", 16, 6)}{p.icon("refresh", 16, 6)}'
            f'<div{p.attrs("input", "Adres çubuğu", ["adres çubuğu", "konum çubuğu"])} style="flex:1;border:1px solid {p.line};border-radius:4px;padding:5px 10px;font-size:13px">Bu bilgisayar › {folder}</div>'
            f'<div{p.attrs("input", f"Ara: {folder}", ["arama kutusu", "dosyalarda ara"])} style="width:240px;border:1px solid {p.line};border-radius:4px;padding:5px 10px;font-size:13px;color:{p.fg2}">Ara: {folder}</div></div>')
    return (win_titlebar(p, folder) + addr +
            f'<div style="display:flex;gap:2px;padding:4px 8px;border-bottom:1px solid {p.line}">{tb}</div>'
            f'<div style="display:flex;height:calc(100% - 130px)"><div style="width:220px;border-right:1px solid {p.line}">{navh}</div>'
            f'<div style="flex:1;background:{p.card}"><div style="display:grid;grid-template-columns:2fr 1fr 1fr 80px;padding:6px 12px;font-size:12px;color:{p.fg2}">'
            f'<span{p.attrs("button", "Ad")}>Ad</span><span{p.attrs("button", "Değiştirme tarihi")}>Değiştirme tarihi</span><span{p.attrs("button", "Tür")}>Tür</span><span{p.attrs("button", "Boyut")}>Boyut</span></div>{rows}</div></div>'
            + (win_dialog(p) if r.random() < 0.2 else ""))


def toggle(p: Page, label: str, on: bool) -> str:
    c = p.accent if on else "transparent"
    knob = "#fff" if on else p.fg2
    return (f'<div{p.attrs("toggle", label, [f"{label} ayarını aç/kapat"])} style="display:flex;gap:10px;align-items:center;font-size:13px">'
            f'<span>{"Açık" if on else "Kapalı"}</span><span style="width:40px;height:20px;border-radius:10px;background:{c};border:1px solid {p.fg2};position:relative">'
            f'<span style="position:absolute;top:4px;left:{24 if on else 4}px;width:12px;height:12px;border-radius:6px;background:{knob}"></span></span></div>')


def scene_settings(p: Page) -> str:
    r = p.r
    sel = r.choice(V.WIN_SETTINGS)
    nav = "".join(f'<div{p.attrs("item", s)} style="padding:8px 14px;border-radius:4px;font-size:14px;{"background:" + p.card if s == sel else ""}">{s}</div>' for s in V.WIN_SETTINGS)
    rows = "".join(
        f'<div style="display:flex;align-items:center;background:{p.card};border-radius:6px;padding:14px 18px;margin-bottom:4px">'
        f'<div{p.attrs("item", t)} style="flex:1"><div style="font-size:14px">{t}</div><div style="font-size:12px;color:{p.fg2}">{r.choice(V.DIALOG_TEXTS)[:48]}</div></div>'
        + (toggle(p, t, r.random() < 0.5) if r.random() < 0.4 else p.icon("forward", 14, 6, p.fg2)) + "</div>"
        for t in r.sample(V.WIN_SETTING_ROWS, ri(r, 4, 9)))
    search = f'<div{p.attrs("input", "Bir ayar bulun", ["ayarlarda ara", "ayar arama kutusu"])} style="margin:8px 14px 12px;border:1px solid {p.line};border-radius:4px;padding:6px 10px;font-size:13px;color:{p.fg2};background:{p.card}">Bir ayar bulun</div>'
    user = f'<div{p.attrs("item", name(r), ["hesap bilgileri", "kullanıcı hesabı"])} style="display:flex;gap:10px;align-items:center;padding:12px 14px"><div style="width:56px;height:56px;border-radius:28px;background:{p.accent}"></div><div style="font-size:14px">{name(r)}<br><span style="font-size:12px;color:{p.fg2}">Yerel Hesap</span></div></div>'
    return (win_titlebar(p, "Ayarlar") + f'<div style="display:flex;height:calc(100% - 40px)"><div style="width:280px">{user}{search}{nav}</div>'
            f'<div style="flex:1;padding:8px 32px"><div style="font-size:26px;font-weight:600;margin:4px 0 18px">{sel}</div>{rows}</div></div>')


def scene_start(p: Page) -> str:
    r = p.r
    apps = r.sample(V.WIN_APPS, 18)
    grid = "".join(f'<div{p.attrs("app", a)} style="display:flex;flex-direction:column;align-items:center;gap:6px;font-size:12px;padding:8px;width:84px;text-align:center">'
                   f'<div style="width:32px;height:32px;border-radius:8px;background:hsl({ri(r,0,360)},60%,50%)"></div>{a}</div>' for a in apps)
    menu = (f'<div style="position:absolute;left:50%;bottom:60px;transform:translateX(-50%);width:640px;background:{p.card};border-radius:8px;border:1px solid {p.line};box-shadow:0 16px 48px #0006">'
            f'<div{p.attrs("input", "Uygulamaları, ayarları ve belgeleri arayın", ["başlat menüsünde ara", "arama kutusu"])} style="margin:24px 32px 12px;border-radius:16px;padding:8px 16px;background:{p.bg};font-size:13px;color:{p.fg2}">Uygulamaları, ayarları ve belgeleri arayın</div>'
            f'<div style="display:flex;padding:8px 40px;font-size:14px;font-weight:600"><span>Sabitlenmiş</span><div style="flex:1"></div><span{p.attrs("button", "Tümü")} style="font-weight:400;font-size:12px;padding:3px 10px;border:1px solid {p.line};border-radius:4px">Tümü ›</span></div>'
            f'<div style="display:flex;flex-wrap:wrap;padding:0 32px">{grid}</div>'
            f'<div style="display:flex;align-items:center;padding:12px 40px;border-top:1px solid {p.line};margin-top:12px"><div{p.attrs("item", name(r), ["hesap", "kullanıcı"])} style="font-size:13px">{name(r)}</div><div style="flex:1"></div>{p.icon("power", 18, 8)}</div></div>') if r.random() < 0.7 else ""
    return wallpaper(p) + menu + taskbar(p)


def taskbar(p: Page) -> str:
    r = p.r
    apps = r.sample(V.WIN_APPS[:20], ri(r, 4, 9))
    icons = "".join(f'<div{p.attrs("app", a, [f"görev çubuğundaki {a}"])} style="width:40px;height:40px;border-radius:4px;display:flex;align-items:center;justify-content:center">'
                    f'<div style="width:24px;height:24px;border-radius:6px;background:hsl({ri(r,0,360)},55%,50%)"></div></div>' for a in apps)
    start = f'<div{p.attrs("button", "Başlat", ["başlat menüsü", "windows simgesi", "başlat düğmesi"])} style="width:40px;height:40px;display:flex;align-items:center;justify-content:center"><div style="width:22px;height:22px;background:linear-gradient(#0078d4,#0078d4) 0 0/10px 10px no-repeat,linear-gradient(#0078d4,#0078d4) 12px 0/10px 10px no-repeat,linear-gradient(#0078d4,#0078d4) 0 12px/10px 10px no-repeat,linear-gradient(#0078d4,#0078d4) 12px 12px/10px 10px no-repeat"></div></div>'
    search = f'<div{p.attrs("input", "Ara", ["görev çubuğunda ara", "arama kutusu"])} style="width:200px;border-radius:16px;padding:6px 14px;background:{p.card};font-size:13px;color:{p.fg2}">Ara</div>'
    tray = "".join(p.icon(c, 16, 6) for c in ("wifi", "volume", "battery")) + f'<div{p.attrs("item", "Saat", ["saat ve tarih", "takvimi aç"])} style="font-size:12px;text-align:right;padding:0 8px">{ri(r,0,23):02d}:{ri(r,0,59):02d}<br>{ri(r,1,28)}.12.2026</div>' + p.icon("bell", 16, 6)
    return (f'<div style="position:absolute;left:0;right:0;bottom:0;height:48px;background:{p.card}ee;border-top:1px solid {p.line};display:flex;align-items:center;padding:0 12px">'
            f'<div style="flex:1"></div>{start}{search}{icons}<div style="flex:1"></div>{p.icon("chevron_down", 14, 6)}{tray}</div>')


def wallpaper(p: Page) -> str:
    r = p.r
    return f'<div style="position:absolute;inset:0;background:linear-gradient({ri(r,0,360)}deg,hsl({ri(r,180,260)},60%,{ri(r,20,60)}%),hsl({ri(r,0,360)},50%,{ri(r,30,70)}%))"></div>'


def scene_browser(p: Page) -> str:
    r = p.r
    site = r.choice(["e-Devlet Kapısı", "Trendyol", "Hepsiburada", "MEB E-Okul", "Hava Durumu", "Haberler", "Ziraat Bankası", "Google"])
    tabs = "".join(f'<div{p.attrs("tab", t)} style="padding:6px 14px;font-size:12px;border-radius:8px 8px 0 0;width:180px;{"background:" + p.card if i == 0 else ""}">{t}</div>'
                   for i, t in enumerate([site] + r.sample(["Yeni sekme", "YouTube", "Gmail", "Wikipedia", "Haritalar"], ri(r, 0, 3))))
    url = f"https://www.{site.lower().replace(' ', '').replace('ı', 'i').replace('ş', 's').replace('ü', 'u').replace('ğ', 'g').replace('ç', 'c').replace('ö', 'o').replace('-', '')}.com.tr"
    nav = "".join(f'<span{p.attrs("link", l)} style="padding:6px 12px;font-size:14px;color:{p.accent}">{l}</span>' for l in r.sample(V.WEB_LINKS, ri(r, 4, 8)))
    fields = "".join(f'<div style="margin:10px 0"><div style="font-size:13px;margin-bottom:4px">{f}</div><div{p.attrs("input", f, [f"{f} alanı"])} style="border:1px solid {p.line};border-radius:6px;padding:9px;width:340px;background:{p.card}"></div></div>'
                     for f in r.sample(V.FORM_FIELDS, ri(r, 2, 5)))
    cta = p.button(r.choice(["Giriş yap", "Gönder", "Devam et", "Kaydol", "Sorgula", "Ödeme yap"]), primary=True)
    cookie = (f'<div style="position:absolute;left:0;right:0;bottom:0;background:{p.card};border-top:1px solid {p.line};padding:16px 32px;display:flex;gap:12px;align-items:center">'
              f'<span style="flex:1;font-size:13px">Size daha iyi hizmet sunmak için çerezler kullanıyoruz.</span>{p.button("Tümünü reddet")}{p.button("Çerezleri kabul et", True)}</div>') if r.random() < 0.3 else ""
    return (f'<div style="display:flex;align-items:end;gap:2px;padding:6px 8px 0;background:{p.bg}">{tabs}{p.icon("add", 14, 8)}<div style="flex:1"></div>{"".join(p.icon(c, 16, 12) for c in ("minimize", "maximize", "close"))}</div>'
            f'<div style="display:flex;align-items:center;gap:4px;padding:6px 8px;background:{p.card}">{p.icon("back", 16, 6)}{p.icon("forward", 16, 6)}{p.icon("refresh", 16, 6)}'
            f'<div{p.attrs("input", "Adres çubuğu", ["adres çubuğu", "web adresi yazılan yer"])} style="flex:1;border-radius:16px;padding:6px 14px;background:{p.bg};font-size:13px">{url}</div>{p.icon("star", 16, 6)}{p.icon("download", 16, 6)}{p.icon("more_h", 16, 6)}</div>'
            f'<div style="background:#fff;color:#222;height:100%;position:relative"><div style="display:flex;gap:4px;padding:12px 32px;border-bottom:1px solid #ddd;align-items:center">'
            f'<b style="font-size:20px;margin-right:24px">{site}</b>{nav}</div><div style="padding:24px 64px">{fields}{cta}</div>{cookie}</div>')


def scene_calc(p: Page) -> str:
    r = p.r
    keys = ["%", "CE", "C", "⌫", "¹/x", "x²", "²√x", "÷", "7", "8", "9", "×", "4", "5", "6", "−", "1", "2", "3", "+", "+/−", "0", ",", "="]
    names = {"÷": "bölme", "×": "çarpma", "−": "çıkarma", "+": "toplama", "=": "eşittir", "⌫": "geri silme", ",": "ondalık virgül",
             "C": "temizle", "CE": "girdiyi temizle", "%": "yüzde", "²√x": "karekök", "x²": "kare", "¹/x": "bir bölü x", "+/−": "işaret değiştir"}
    grid = "".join(f'<div{p.attrs("key", k, [names[k]] if k in names else [f"{k} rakamı"])} style="background:{p.accent if k == "=" else p.card};color:{"#fff" if k == "=" else p.fg};'
                   f'border-radius:4px;display:flex;align-items:center;justify-content:center;font-size:18px">{k}</div>' for k in keys)
    return (win_titlebar(p, "Hesap Makinesi") + f'<div style="display:flex;align-items:center;padding:0 8px">{p.icon("menu", 18, 8)}<b style="font-size:20px">Standart</b><div style="flex:1"></div></div>'
            f'<div style="text-align:right;padding:8px 16px;font-size:48px;font-weight:600">{ri(r,0,99999)}</div>'
            f'<div style="display:grid;grid-template-columns:repeat(4,1fr);grid-auto-rows:1fr;gap:2px;padding:4px;height:calc(100% - 190px)">{grid}</div>')


def scene_whatsapp(p: Page) -> str:
    r = p.r
    chats = [name(r) for _ in range(ri(r, 5, 11))]
    lst = "".join(f'<div{p.attrs("contact", c)} style="display:flex;gap:10px;padding:10px 14px;border-bottom:1px solid {p.line}"><div style="width:44px;height:44px;border-radius:22px;background:hsl({ri(r,0,360)},40%,60%)"></div>'
                  f'<div style="flex:1"><div style="font-size:14px">{c}</div><div style="font-size:12px;color:{p.fg2}">{r.choice(V.MESSAGES)}</div></div><span style="font-size:11px;color:{p.fg2}">{ri(r,8,23)}:{ri(r,10,59)}</span></div>' for c in chats)
    msgs = "".join(f'<div style="display:flex;justify-content:{"flex-end" if r.random() < .5 else "flex-start"};padding:3px 48px"><div style="background:{p.card};border-radius:8px;padding:6px 10px;font-size:14px;max-width:60%">{r.choice(V.MESSAGES)}</div></div>' for _ in range(ri(r, 3, 12)))
    compose = (f'<div style="display:flex;align-items:center;gap:6px;padding:8px 12px;background:{p.bg}">{p.icon("emoji", 20, 6)}{p.icon("attach", 20, 6)}'
               f'<div{p.attrs("input", "Bir mesaj yazın", ["mesaj yazma kutusu", "mesaj kutusu"])} style="flex:1;background:{p.card};border-radius:8px;padding:9px 12px;font-size:14px;color:{p.fg2}">Bir mesaj yazın</div>{p.icon("mic", 20, 6)}{p.icon("send", 20, 6, p.accent)}</div>')
    return (win_titlebar(p, "WhatsApp") + f'<div style="display:flex;height:calc(100% - 40px)"><div style="width:340px;border-right:1px solid {p.line};overflow:hidden">'
            f'<div style="display:flex;align-items:center;padding:10px 14px"><b style="font-size:20px">Sohbetler</b><div style="flex:1"></div>{p.icon("add", 18, 6)}{p.icon("filter", 18, 6)}</div>'
            f'<div{p.attrs("input", "Ara veya yeni sohbet başlat", ["sohbetlerde ara"])} style="margin:0 14px 8px;background:{p.card};border-radius:8px;padding:7px 12px;font-size:13px;color:{p.fg2}">Ara veya yeni sohbet başlat</div>{lst}</div>'
            f'<div style="flex:1;display:flex;flex-direction:column"><div style="display:flex;align-items:center;gap:8px;padding:10px 16px;border-bottom:1px solid {p.line}"><b>{chats[0]}</b><div style="flex:1"></div>{p.icon("video", 20, 6)}{p.icon("call", 20, 6)}{p.icon("search", 20, 6)}</div>'
            f'<div style="flex:1">{msgs}</div>{compose}</div></div>')


# ---------------------------------------------------------------- Android sahneleri

def statusbar(p: Page) -> str:
    r = p.r
    return (f'<div style="display:flex;align-items:center;height:28px;padding:0 18px;font-size:13px;gap:4px"><span>{ri(r,0,23):02d}:{ri(r,0,59):02d}</span><div style="flex:1"></div>'
            f'{svg("material", "wifi", 14, p.fg)}{svg("material", "battery_full", 14, p.fg)}<span>%{ri(r,5,100)}</span></div>')


def android_navbar(p: Page) -> str:
    return f'<div style="position:absolute;bottom:6px;left:50%;transform:translateX(-50%);width:120px;height:4px;border-radius:2px;background:{p.fg2}"></div>'


def scene_a_home(p: Page) -> str:
    r = p.r
    apps = r.sample(V.ANDROID_APPS, 20)
    grid = "".join(f'<div{p.attrs("app", a)} style="display:flex;flex-direction:column;align-items:center;gap:4px;font-size:12px;color:#fff;text-shadow:0 1px 2px #000a;text-align:center">'
                   f'<div style="width:54px;height:54px;border-radius:{r.choice([14, 27, 18])}px;background:hsl({ri(r,0,360)},65%,{ri(r,40,60)}%)"></div>{a}</div>' for a in apps)
    search = f'<div{p.attrs("input", "Ara", ["arama çubuğu", "google arama"])} style="margin:16px 20px;background:#fffd;border-radius:24px;padding:12px 20px;color:#555;font-size:14px;display:flex;gap:10px">{svg("material", "search", 18, "#555")}Ara</div>'
    return (wallpaper(p) + f'<div style="position:absolute;inset:0;color:#fff">{statusbar(Page(r, "android", True))}'
            f'<div style="text-align:center;font-size:56px;margin-top:40px">{ri(r,0,23):02d}:{ri(r,0,59):02d}</div><div style="text-align:center;font-size:14px">{r.choice(["Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma"])}, {ri(r,1,28)} Aralık</div>'
            f'<div style="position:absolute;bottom:40px;left:0;right:0"><div style="display:grid;grid-template-columns:repeat(4,1fr);row-gap:20px;padding:0 12px">{grid}</div>{search}</div></div>' + android_navbar(p))


def scene_a_settings(p: Page) -> str:
    r = p.r
    rows = "".join(f'<div{p.attrs("item", s)} style="display:flex;gap:18px;align-items:center;padding:14px 22px"><div style="width:36px;height:36px;border-radius:18px;background:hsl({ri(r,0,360)},55%,55%)"></div>'
                   f'<div style="flex:1"><div style="font-size:17px">{s}</div><div style="font-size:13px;color:{p.fg2}">{r.choice(V.ANDROID_SETTINGS)}, {r.choice(V.ANDROID_SETTINGS).lower()}</div></div>'
                   + (toggle(p, s, r.random() < .5) if r.random() < .25 else "") + "</div>" for s in r.sample(V.ANDROID_SETTINGS, ri(r, 7, 12)))
    return (statusbar(p) + f'<div style="font-size:34px;padding:36px 22px 16px">Ayarlar</div>'
            f'<div{p.attrs("input", "Ayarlarda ara", ["ayarlarda ara", "arama kutusu"])} style="margin:0 18px 10px;background:{p.card};border-radius:28px;padding:14px 20px;font-size:15px;color:{p.fg2}">Ayarlarda ara</div>{rows}' + android_navbar(p))


def scene_a_messages(p: Page) -> str:
    r = p.r
    who = name(r)
    msgs = "".join(f'<div style="display:flex;justify-content:{"flex-end" if r.random() < .5 else "flex-start"};padding:4px 14px"><div style="background:{p.card if r.random() < .5 else p.accent + "33"};border-radius:18px;padding:10px 14px;font-size:15px;max-width:70%">{r.choice(V.MESSAGES)}</div></div>' for _ in range(ri(r, 3, 10)))
    compose = (f'<div style="position:absolute;bottom:20px;left:0;right:0;display:flex;align-items:center;gap:6px;padding:8px 10px">{p.icon("add", 22, 8)}'
               f'<div{p.attrs("input", r.choice(["Mesaj yazın", "Kısa mesaj", "Mesaj"]), ["mesaj yazma kutusu", "metin kutusu"])} style="flex:1;background:{p.card};border-radius:24px;padding:12px 16px;font-size:15px;color:{p.fg2}">Mesaj yazın</div>'
               f'{p.icon("emoji", 22, 8)}{p.icon("send", 22, 10, "#fff", "background:" + p.accent + ";border-radius:22px")}</div>')
    return (statusbar(p) + f'<div style="display:flex;align-items:center;gap:6px;padding:8px 6px">{p.icon("back", 22, 10)}<div style="width:36px;height:36px;border-radius:18px;background:hsl({ri(r,0,360)},45%,60%)"></div>'
            f'<div{p.attrs("contact", who)} style="flex:1;font-size:18px;padding-left:6px">{who}</div>{p.icon("call", 22, 10)}{p.icon("video", 22, 10)}{p.icon("more_v", 22, 10)}</div>'
            f'<div>{msgs}</div>{compose}' + android_navbar(p))


def scene_a_dialer(p: Page) -> str:
    r = p.r
    keys = [("1", ""), ("2", "ABC"), ("3", "DEF"), ("4", "GHI"), ("5", "JKL"), ("6", "MNO"), ("7", "PQRS"), ("8", "TUV"), ("9", "WXYZ"), ("*", ""), ("0", "+"), ("#", "")]
    pad = "".join(f'<div{p.attrs("key", k, [f"{k} tuşu"])} style="text-align:center;padding:10px;font-size:30px">{k}<div style="font-size:11px;color:{p.fg2}">{s}</div></div>' for k, s in keys)
    call = f'<div style="display:flex;justify-content:center;margin-top:16px">{p.icon("call", 30, 20, "#fff", "background:#1e8e3e;border-radius:40px")}</div>'
    tabs = "".join(f'<div{p.attrs("tab", t)} style="flex:1;text-align:center;padding:14px;font-size:13px">{t}</div>' for t in ["Favoriler", "Son aramalar", "Kişiler", "Tuş takımı"])
    return (statusbar(p) + f'<div style="font-size:32px;text-align:center;padding:60px 0 20px;letter-spacing:2px">05{ri(r,30,59)} {ri(r,100,999)} {ri(r,10,99)} {ri(r,10,99)}</div>'
            f'<div style="display:grid;grid-template-columns:repeat(3,1fr);padding:0 40px">{pad}</div>{call}'
            f'<div style="position:absolute;bottom:20px;left:0;right:0;display:flex;border-top:1px solid {p.line}">{tabs}</div>' + android_navbar(p))


def scene_a_permission(p: Page) -> str:
    r = p.r
    base = r.choice([scene_a_settings, scene_a_home])(p)
    app = r.choice(V.ANDROID_APPS)
    what = r.choice(["konumunuza", "kameranıza", "mikrofonunuza", "kişilerinize", "fotoğraflarınıza ve videolarınıza", "bildirim göndermesine"])
    opts = r.choice([["Uygulamayı kullanırken", "Yalnızca bu sefer", "İzin verme"], ["İzin ver", "İzin verme"], ["İzin ver", "Reddet"]])
    btns = "".join(f'<div{p.attrs("button", o)} style="background:{p.accent}22;border-radius:22px;padding:14px;margin:6px 0;text-align:center;font-size:15px">{o}</div>' for o in opts)
    return base + (f'<div style="position:absolute;inset:0;background:#0007"></div><div style="position:absolute;left:24px;right:24px;top:30%;background:{p.card};border-radius:26px;padding:24px">'
                   f'<div style="font-size:18px;text-align:center;margin-bottom:18px"><b>{app}</b> uygulamasının {what} erişmesine izin verilsin mi?</div>{btns}</div>')


WIN_SCENES = [scene_notepad, scene_explorer, scene_settings, scene_start, scene_browser, scene_calc, scene_whatsapp]
AND_SCENES = [scene_a_home, scene_a_settings, scene_a_messages, scene_a_dialer, scene_a_permission]
WIN_SIZES = [(1920, 1080, 1), (1366, 768, 1), (1536, 864, 1.25), (1280, 720, 1.5), (1440, 900, 1), (2560, 1440, 1.25), (1600, 900, 1)]
AND_SIZES = [(393, 873, 2.75), (412, 915, 2.625), (360, 800, 3), (384, 854, 2.8125)]

COLLECT_JS = """(dpr) => {
  const out = [];
  for (const el of document.querySelectorAll('[data-t]')) {
    const b = el.getBoundingClientRect();
    if (b.width < 4 || b.height < 4 || b.right <= 0 || b.bottom <= 0 || b.left >= innerWidth || b.top >= innerHeight) continue;
    const cx = Math.min(Math.max(b.left + b.width / 2, 0), innerWidth - 1), cy = Math.min(Math.max(b.top + b.height / 2, 0), innerHeight - 1);
    const hit = document.elementFromPoint(cx, cy);
    if (!hit || !(hit === el || el.contains(hit))) continue;  // örtülü öğe
    out.push({kind: el.dataset.kind, label: el.dataset.label || '', tr: el.dataset.tr || '', en: el.dataset.en || '',
      box: [Math.max(0, b.left) * dpr, Math.max(0, b.top) * dpr, Math.min(innerWidth, b.right) * dpr, Math.min(innerHeight, b.bottom) * dpr]});
  }
  return out;
}"""


def instructions(r: random.Random, t: dict, all_labels: list[str]) -> list[tuple[str, str]]:
    """Bir hedef için (talimat, istem stili) seçenekleri."""
    lab, kind = t["label"], t["kind"]
    nom, dat = V.KINDS.get(kind, ("öğesi", "öğesine"))
    unique = lab and all_labels.count(lab) == 1
    tr_func = [x for x in t["tr"].split("|") if x]
    en_func = [x for x in t["en"].split("|") if x]
    opts: list[tuple[str, str]] = []
    if unique:
        opts += [(f'"{lab}" {nom}', "tr"), (f'"{lab}" {dat} tıkla', "tr"), (lab, "tr"), (f'"{lab}" yazan yer', "tr"),
                 (f'"{lab}" {KIND_EN_SAFE(kind)}', "desc"), (lab, "desc")]
    if tr_func:
        f = r.choice(tr_func)
        opts += [(f, "tr"), (f"{f} {nom if kind == 'icon' else ''}".strip(), "tr")]
    if en_func:
        opts += [(r.choice(en_func), "intent")]
    return opts


def KIND_EN_SAFE(kind):
    return V.KIND_EN.get(kind, "element")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--n", type=int, default=100, help="ekran sayısı")
    ap.add_argument("--seed", type=int, default=0)
    ap.add_argument("--per-screen", type=int, default=8, help="ekran başına en fazla örnek")
    ap.add_argument("--eval", action="store_true", help="değerlendirme için: ekran başına az örnek, yalnız Türkçe")
    ap.add_argument("--android-ratio", type=float, default=0.4)
    ap.add_argument("--quality", type=int, default=88)
    a = ap.parse_args()

    from playwright.sync_api import sync_playwright

    out = Path(a.out)
    (out / "images").mkdir(parents=True, exist_ok=True)
    r = random.Random(a.seed)
    fcss = font_css()
    n_rows = 0
    exe = os.environ.get("CHROME_PATH")
    with sync_playwright() as pw, open(out / "data.jsonl", "a", encoding="utf-8") as fo:
        browser = pw.chromium.launch(executable_path=exe) if exe else pw.chromium.launch()
        ctxs = {}
        for i in range(a.n):
            plat = "android" if r.random() < a.android_ratio else "win"
            w, h, dpr = r.choice(AND_SIZES if plat == "android" else WIN_SIZES)
            key = (w, h, dpr)
            if key not in ctxs:
                ctxs[key] = browser.new_context(viewport={"width": w, "height": h}, device_scale_factor=dpr).new_page()
            page = ctxs[key]
            p = Page(r, plat, dark=r.random() < 0.35)
            scene = r.choice(AND_SCENES if plat == "android" else WIN_SCENES)
            font = r.choice(FONTS)
            body = scene(p)
            doc = (f"<!doctype html><html lang=tr><head><meta charset=utf-8><style>{fcss}*{{box-sizing:border-box;margin:0}}"
                   f"body{{font-family:'{font}',sans-serif;background:{p.bg};color:{p.fg};width:100vw;height:100vh;overflow:hidden;position:relative}}</style></head>"
                   f"<body>{body}</body></html>")
            page.set_content(doc, wait_until="load")
            targets = page.evaluate(COLLECT_JS, dpr)
            if not targets:
                continue
            img_name = f"images/{a.seed}_{i:06d}.jpg"
            page.screenshot(path=str(out / img_name), type="jpeg", quality=a.quality)
            labels = [t["label"] for t in targets]
            r.shuffle(targets)
            k = 2 if a.eval else a.per_screen
            for t in targets[:k]:
                opts = instructions(r, t, labels)
                if a.eval:
                    opts = [o for o in opts if o[1] == "tr"]
                if not opts:
                    continue
                q, style = r.choice(opts)
                grp = f"{plat}/{'icon' if t['kind'] in ('icon', 'key') and not t['label'] else 'text'}"
                fo.write(json.dumps({"image": img_name, "bbox": [round(v, 1) for v in t["box"]], "instruction": q,
                                     "style": style, "group": grp, "scene": scene.__name__}, ensure_ascii=False) + "\n")
                n_rows += 1
            if (i + 1) % 200 == 0:
                print(f"{i + 1}/{a.n} ekran, {n_rows} örnek", flush=True)
        browser.close()
    print(f"bitti: {n_rows} örnek -> {out / 'data.jsonl'}")


if __name__ == "__main__":
    main()
