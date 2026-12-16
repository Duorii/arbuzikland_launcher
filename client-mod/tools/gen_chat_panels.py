"""Плашки-панели чата (шрифт arbuzik-client:chat): приветствие при входе и карточки PvP.

Вызывается из gen_chat_glyphs.py (build() возвращает провайдеры шрифта). Отдельно:
  python3 tools/gen_chat_panels.py  → только картинки-превью в /tmp/panel_*.png

Устройство такое же, как у баннера: панель шириной 300 GUI-пикселей режется на полосы высотой в строку
чата (9), каждая полоса — 5 глифов по 60 пикселей. Полосы панели n (коды U+E200 + 64·n + 8·j + k):
  j = 0..h−1   шапка с рисунком (логотип / значок и крупная надпись)
  j = h        строка под текст (плагин кладёт поверх неё текст, как у баннера)
  j = h+1      та же строка без украшений — для второй и третьей строки текста (ставится перед j = h)
  j = h+2      низ панели
Коды и число полос шапки должны совпадать с плагинами (Glyphs.java в ArbuzikLand_Chat, Cards.java в ArbuzikLand_PvP).
"""
import json
import os
import random

from PIL import Image, ImageDraw, ImageFilter

import gen_chat_glyphs as g

FONT_DIR = os.path.dirname(g.ASCII)
DEFAULT_JSON = os.path.join(FONT_DIR, "..", "..", "font", "include", "default.json")
BRAND = "src/main/resources/assets/arbuzik-client/textures/gui/brand.png"

BW = 300
ROW = 9
TEXT_X = 12

# ------------------------------------------------------------------ пиксельный шрифт Minecraft (латиница + кириллица)

_glyphs = {}


def _load_font():
    if _glyphs:
        return
    with open(DEFAULT_JSON, encoding="utf-8") as f:
        providers = json.load(f)["providers"]
    for p in providers:
        if p.get("type") != "bitmap" or p.get("height", 8) != 8:
            continue
        name = p["file"].split("/")[-1]
        img = Image.open(os.path.join(FONT_DIR, name)).convert("RGBA")
        rows = p["chars"]
        cw = img.width // len(rows[0])
        ch = img.height // len(rows)
        for ry, row in enumerate(rows):
            for rx, c in enumerate(row):
                if c in _glyphs or c == "\0":
                    continue
                cell = [[img.getpixel((rx * cw + x, ry * ch + y))[3] > 0 for x in range(cw)] for y in range(ch)]
                w = max((x for y in range(ch) for x in range(cw) if cell[y][x]), default=-1) + 1
                _glyphs[c] = (cell, w)


def text_mask(s, px, bold=True):
    """Маска текста шрифтом Minecraft: px — пикселей текстуры на пиксель шрифта; bold — как §l."""
    _load_font()
    adv = []
    for c in s:
        if c == " " or c not in _glyphs:
            adv.append((None, 4))
        else:
            cell, w = _glyphs[c]
            adv.append((cell, w + 1 + (1 if bold else 0)))
    total = sum(a for _, a in adv)
    img = Image.new("L", (total * px, 8 * px), 0)
    d = ImageDraw.Draw(img)
    x = 0
    for cell, a in adv:
        if cell:
            for yy in range(8):
                for xx in range(len(cell[0])):
                    if cell[yy][xx]:
                        d.rectangle([(x + xx) * px, yy * px, (x + xx + 1 + (1 if bold else 0)) * px - 1, (yy + 1) * px - 1], fill=255)
        x += a
    return img


def paste_mask(dst, mask, x, y, col):
    layer = Image.new("RGBA", mask.size, col)
    dst.alpha_composite(Image.composite(layer, Image.new("RGBA", mask.size, (0, 0, 0, 0)), mask), (int(x), int(y)))


def pixel_title(img, s, x, y, px, top, bottom, glow=None, S=4):
    """Надпись как «Arbuzik Land» на баннере: свечение, тёмная обводка с тенью, верх светлее низа."""
    m = text_mask(s, px)
    if glow:
        gl = Image.new("RGBA", (m.width + 8 * px, m.height + 8 * px), (0, 0, 0, 0))
        paste_mask(gl, m, 4 * px, 4 * px, g.hexc(glow, 150))
        gl = gl.filter(ImageFilter.GaussianBlur(3 * S))
        img.alpha_composite(gl, (int(x - 4 * px), int(y - 4 * px)))
    out = g.hexc("#1a0f1e")
    for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, 1), (1, 1), (0, 2), (-1, 2), (1, 2)):
        paste_mask(img, m, x + dx * px // 2, y + dy * px // 2, out)
    t = Image.new("RGBA", m.size, (0, 0, 0, 0))
    tp, mp = t.load(), m.load()
    ct, cb = g.hexc(top), g.hexc(bottom)
    for yy in range(m.height):
        col = ct if yy < 4 * px else cb
        for xx in range(m.width):
            if mp[xx, yy]:
                tp[xx, yy] = col
    img.alpha_composite(t, (int(x), int(y)))
    return m.width


# ------------------------------------------------------------------ значки 16×16 для карточек PvP (стиль иконок Esc)

N = 16
STEEL = (205, 215, 235, 255)
GOLD = (255, 190, 50, 255)
BROWN = (150, 95, 50, 255)
GREEN = (80, 205, 110, 255)
MINT = (120, 230, 200, 255)
SKY = (120, 190, 255, 255)
WHITE = (250, 246, 240, 255)
FLAT = g.FLAT


def icon_swords(d):
    # два клинка крест-накрест, гарды и рукояти внизу
    d.line([(1, 1), (10, 10)], fill=STEEL, width=2)
    d.line([(14, 1), (5, 10)], fill=STEEL, width=2)
    d.line([(9, 12), (12, 9)], fill=FLAT(GOLD), width=2)
    d.line([(3, 9), (6, 12)], fill=FLAT(GOLD), width=2)
    d.line([(12, 11), (14, 13)], fill=FLAT(BROWN), width=2)
    d.line([(3, 11), (1, 13)], fill=FLAT(BROWN), width=2)
    d.point([(15, 14), (0, 14)], fill=FLAT(GOLD))


def icon_shield(d):
    # мирный щит с белой галочкой
    d.polygon([(1, 1), (14, 1), (14, 8), (8, 15), (7, 15), (1, 8)], fill=GREEN)
    d.line([(4, 8), (6, 10), (11, 5)], fill=FLAT(WHITE), width=2)


def icon_sprout(d):
    # росток в защитном пузыре
    d.ellipse([0, 0, 15, 15], fill=SKY)
    d.ellipse([2, 2, 13, 13], fill=FLAT((70, 130, 210, 255)))
    d.line([(7, 13), (7, 7)], fill=FLAT((90, 200, 110, 255)), width=2)
    d.ellipse([2, 4, 7, 8], fill=FLAT((110, 225, 120, 255)))
    d.ellipse([8, 3, 13, 7], fill=FLAT((110, 225, 120, 255)))
    d.point([(3, 2), (4, 2), (2, 3)], fill=FLAT((220, 240, 255, 255)))


def icon_heart(d):
    d.polygon([(1, 5), (4, 2), (7, 4), (8, 4), (11, 2), (14, 5), (14, 7), (8, 13), (7, 13), (1, 7)], fill=(255, 80, 150, 255))
    d.point([(4, 4), (3, 5)], fill=FLAT((255, 200, 225, 255)))


def make_icon(fn, scale):
    img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    fn(ImageDraw.Draw(img))
    return g.finish(img).resize((N * scale, N * scale), Image.NEAREST)


# ------------------------------------------------------------------ панели

THEMES = {
    "welcome": dict(bg0="#1c0f29", bg1="#3b1452", edge0="#ff5fae", edge1="#9b5cff", accent="#5fe08a",
                    sparks=["#ff7cc0", "#7dff9a", "#ffd36b", "#c9a6ff"]),
    "pvp_on": dict(bg0="#250b16", bg1="#4d1420", edge0="#ff5a6e", edge1="#ffb14d", accent="#ff5a6e",
                   sparks=["#ff7c8c", "#ffd36b", "#ff9a5c"]),
    "pvp_off": dict(bg0="#0d1f1c", bg1="#123a2c", edge0="#5fe08a", edge1="#6fd6ff", accent="#5fe08a",
                    sparks=["#7dff9a", "#bfffd9", "#8fe6ff"]),
    "newbie": dict(bg0="#0e1730", bg1="#1b2f57", edge0="#6fb8ff", edge1="#7dffc4", accent="#7dd3ff",
                   sparks=["#9fd4ff", "#c9fff0", "#ffd36b"]),
}

# имя, тема, полос в шапке
PANELS = [("welcome", 5), ("pvp_on", 2), ("pvp_off", 2), ("newbie", 2)]


def background(theme, W, H, S):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    bg = Image.new("RGBA", (W, H))
    bgp = bg.load()
    c0, c1 = g.hexc(theme["bg0"], 240), g.hexc(theme["bg1"], 240)
    for x in range(W):
        col = g.lerp(c0, c1, (x / W) ** 1.3)
        for y in range(H):
            v = 1 - y / H
            bgp[x, y] = (min(255, int(col[0] + 18 * v)), min(255, int(col[1] + 6 * v)), min(255, int(col[2] + 22 * v)), col[3])
    r = 4 * S
    img.alpha_composite(Image.composite(bg, Image.new("RGBA", (W, H), (0, 0, 0, 0)), g.rounded_mask(W, H, r)))
    return img, r


def sparkle(img, theme, rnd, W, top, bottom, x0, count, S):
    d = ImageDraw.Draw(img)
    for _ in range(count):
        sx = rnd.uniform(x0, 0.97) * W
        sy = rnd.uniform(top, bottom)
        rr = rnd.uniform(1.1, 2.3) * S
        col = g.hexc(rnd.choice(theme["sparks"]), 235)
        sg = Image.new("RGBA", img.size, (0, 0, 0, 0))
        g.star(ImageDraw.Draw(sg), sx, sy, rr * 2.2, col[:3] + (90,))
        img.alpha_composite(sg.filter(ImageFilter.GaussianBlur(S)))
        g.star(d, sx, sy, rr, col)
    for _ in range(count * 3):
        sx = rnd.uniform(x0 - 0.1, 0.99) * W
        sy = rnd.uniform(top, bottom)
        d.rectangle([sx, sy, sx + S // 2, sy + S // 2], fill=(240, 236, 255, rnd.randint(70, 160)))


def frame(img, theme, W, H, r, S, header_h):
    """Акцентная полоска слева, разделитель под шапкой, неоновая рамка."""
    acc = g.hexc(theme["accent"])
    ag = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    agd = ImageDraw.Draw(ag)
    agd.rounded_rectangle([4 * S, 3 * S, 5 * S + S // 2, H - 3 * S], S, fill=acc[:3] + (200,))
    img.alpha_composite(ag.filter(ImageFilter.GaussianBlur(1.6 * S)))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([4 * S, 3 * S, 5 * S + S // 2, H - 3 * S], S // 2, fill=acc)
    if header_h:
        y = header_h - S
        d.rectangle([(TEXT_X + 20) * S, y, 120 * S, y + S // 2], fill=acc[:3] + (170,))
        d.rectangle([120 * S, y, 200 * S, y + S // 2], fill=acc[:3] + (50,))
    e0, e1 = g.hexc(theme["edge0"]), g.hexc(theme["edge1"])
    ring = Image.new("L", (W, H), 0)
    ImageDraw.Draw(ring).rounded_rectangle([0, 0, W - 1, H - 1], r, outline=255, width=S)
    grad = Image.new("RGBA", (W, H))
    gp = grad.load()
    for x in range(W):
        for y in range(H):
            gp[x, y] = g.lerp(e0, e1, min(1.0, (x / W) * 0.8 + (y / H) * 0.2))
    inner = ring.filter(ImageFilter.GaussianBlur(2.2 * S))
    inner = Image.composite(inner, Image.new("L", (W, H), 0), g.rounded_mask(W, H, r))
    soft = grad.copy()
    soft.putalpha(inner.point(lambda v: int(v * 0.55)))
    img.alpha_composite(soft)
    hard = grad.copy()
    hard.putalpha(ring)
    img.alpha_composite(hard)


def header_welcome(img, theme, S, rnd, W, HH):
    brand = Image.open(BRAND).convert("RGBA")
    lh = 39 * S
    lw = round(brand.width * lh / brand.height)
    logo = brand.resize((lw, lh), Image.LANCZOS)
    mask_shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    mask_shadow.alpha_composite(logo, (9 * S, 4 * S))
    shadow = Image.new("RGBA", img.size, (10, 4, 16, 0))
    shadow.putalpha(mask_shadow.getchannel("A").point(lambda v: int(v * 0.6)).filter(ImageFilter.GaussianBlur(2 * S)))
    img.alpha_composite(shadow, (0, S))
    img.alpha_composite(logo, (9 * S, 3 * S))

    tx = 9 * S + lw + 9 * S
    sparkle(img, theme, rnd, W, 3 * S, HH - 4 * S, (tx + 120 * S) / W, 5, S)
    px = 6  # 1.5 GUI-пикселя на пиксель шрифта
    pixel_title(img, "Спасибо, что", tx, 8 * S, px, "#fff6ec", "#ffd9ec", glow="#ff9ad0", S=S)
    w2 = pixel_title(img, "выбрал нас!", tx, 22 * S, px, "#ff8ac4", "#ff3d8b", glow="#ff4fa3", S=S)
    heart = make_icon(icon_heart, S * 3 // 4)  # 12 GUI-пикселей
    img.alpha_composite(heart, (int(tx + w2 + 4 * S), int(22 * S - S)))


def header_card(title, icon_fn, title_top, title_bottom, glow):
    def draw(img, theme, S, rnd, W, HH):
        sparkle(img, theme, rnd, W, 2 * S, HH - 3 * S, 0.62, 4, S)
        ic = make_icon(icon_fn, S)  # 16 GUI-пикселей
        halo = Image.new("RGBA", img.size, (0, 0, 0, 0))
        halo.alpha_composite(ic, (TEXT_X * S - 2 * S, 1 * S))
        hl = Image.new("RGBA", img.size, g.hexc(glow, 0))
        hl.putalpha(halo.getchannel("A").point(lambda v: int(v * 0.5)).filter(ImageFilter.GaussianBlur(2.5 * S)))
        img.alpha_composite(hl)
        img.alpha_composite(ic, (TEXT_X * S - 2 * S, 1 * S))
        pixel_title(img, title, (TEXT_X + 20) * S, 4 * S, 6, title_top, title_bottom, glow=glow, S=S)
    return draw


HEADERS = {
    "welcome": header_welcome,
    "pvp_on": header_card("PvP ON", icon_swords, "#ffd0d6", "#ff5a6e", "#ff4f6a"),
    "pvp_off": header_card("PvP OFF", icon_shield, "#d6ffe4", "#5fe08a", "#3ed46a"),
    "newbie": header_card("Защита новичка", icon_sprout, "#e2f3ff", "#7dc4ff", "#5fa8ff"),
}


def panel(name, header_rows, S, plain=False):
    """Вся панель: шапка + одна строка текста + низ. plain — без рисунка шапки (для пустой полосы)."""
    theme = THEMES[name]
    W, H = BW * S, (header_rows + 2) * ROW * S
    img, r = background(theme, W, H, S)
    HH = header_rows * ROW * S
    if not plain:
        HEADERS[name](img, theme, S, random.Random(11 + len(name)), W, HH)
    frame(img, theme, W, H, r, S, HH)
    return img


def build(tex, S, row, chunk, chunks):
    assert row == ROW and chunk * chunks == BW
    providers = []
    for n, (name, h) in enumerate(PANELS):
        full = panel(name, h, S)
        full.save(f"/tmp/panel_{name}.png")
        plain = panel(name, h, S, plain=True)
        parts = [(full, j) for j in range(h)] + [(full, h), (plain, h), (full, h + 1)]
        for j, (src, srow) in enumerate(parts):
            sl = src.crop((0, srow * ROW * S, BW * S, (srow + 1) * ROW * S))
            fname = f"panel_{name}_{j}.png"
            sl.save(f"{tex}/{fname}")
            base = 0xE200 + 64 * n + 8 * j
            providers.append({"type": "bitmap", "file": f"arbuzik-client:font/chat/{fname}",
                              "height": ROW, "ascent": 8,
                              "chars": ["".join(chr(base + k) for k in range(chunks))]})
    return providers


if __name__ == "__main__":
    for name, h in PANELS:
        panel(name, h, 4).save(f"/tmp/panel_{name}.png")
    print("ok")
