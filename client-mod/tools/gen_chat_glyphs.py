"""Глифы чата для серверного плагина ArbuzikLand_Chat (шрифт arbuzik-client:chat).

Запуск из client-mod/:  python3 tools/gen_chat_glyphs.py  [путь к ascii.png Minecraft]
  → textures/font/chat/*.png и font/chat.json

Что внутри шрифта (коды должны совпадать с плагином, см. Glyphs.java там):
  U+E000..E007  иконки перед сообщениями 16×16 (глобус, метка, алмаз, подарок, кирка, арбуз, плюс, минус),
                рисуются высотой 8 — как строчная буква, в том же «объёмном» пиксельном стиле, что иконки Esc
  U+E100+64·s+8·p+k  баннер стиля s (0 арбуз, 1 событие, 2 важное), полоса p, кусок k (0..4, по 60 пикселей;
                между кусками плагин ставит U+F805 = −1). Полосы высотой ровно в строку чата (9):
                p=0 и 1 — шапка с надписью «Arbuzik Land», 2 — строка под текст, 3 — низ,
                4 — пустая полоса для дополнительных строк текста (ставится между 1 и 2)
  U+E200+64·n+8·j+k  плашки-панели (gen_chat_panels.py): n — панель (0 приветствие, 1 PvP вкл, 2 PvP выкл,
                3 защита новичка, 4 «Ищи подарки»), j — полоса (0..h−1 шапка с рисунком, h — строка под текст, h+1 — пустая полоса
                для доп. строк, h+2 — низ), k — кусок по 60 пикселей; ширина 300, как у баннера
  U+F801..F806  пробелы-сдвиги для сборки баннера (назад на ширину баннера, отступ под текст и т.п.)

Каждая полоса баннера — отдельный глиф своей строки, поэтому фон чата под ним ровный, а текст плагин
кладёт поверх полосы +2 (сдвиг назад на ширину баннера + отступ).
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = "src/main/resources/assets/arbuzik-client"
TEX = f"{ROOT}/textures/font/chat"
S = 4                    # пикселей текстуры на один GUI-пиксель
BW = 300                 # ширина баннера в GUI-пикселях
ROW = 9                  # высота строки чата
TEXT_X = 12              # отступ текста внутри баннера (GUI)
ICON = 16                # размер иконок
CHUNK = 60               # ширина одного глифа полосы (GUI), CHUNK·S ≤ 256
CHUNKS = BW // CHUNK     # глифов в полосе; между ними сдвиг −1, чтобы не было щели

ASCII = sys.argv[1] if len(sys.argv) > 1 else "/tmp/mcassets/assets/minecraft/textures/font/ascii.png"

# ------------------------------------------------------------------ шрифт Minecraft (только для надписи)

_font = Image.open(ASCII).convert("RGBA")


def glyph_cols(ch):
    code = ord(ch)
    gx, gy = (code % 16) * 8, (code // 16) * 8
    if ch == " ":
        return None, 4
    rows = [[_font.getpixel((gx + x, gy + y))[3] > 0 for x in range(8)] for y in range(8)]
    w = max((x for y in range(8) for x in range(8) if rows[y][x]), default=-1) + 1
    return rows, w + 1


def text_mask(s, px, bold=True):
    """Маска пиксельного текста: px — размер пикселя шрифта в пикселях текстуры; bold — как §l в Minecraft."""
    total = sum(glyph_cols(c)[1] + (1 if bold else 0) for c in s)
    img = Image.new("L", (total * px, 8 * px), 0)
    d = ImageDraw.Draw(img)
    x = 0
    for c in s:
        rows, adv = glyph_cols(c)
        if rows:
            for yy in range(8):
                for xx in range(8):
                    if rows[yy][xx]:
                        d.rectangle([(x + xx) * px, yy * px, (x + xx + 1 + (1 if bold else 0)) * px - 1, (yy + 1) * px - 1], fill=255)
        x += adv + (1 if bold and rows else 0)
    return img


# ------------------------------------------------------------------ утилиты

def hexc(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(4))


def rounded_mask(w, h, r):
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, w - 1, h - 1], r, fill=255)
    return m


def paste_color(base, mask, color):
    layer = Image.new("RGBA", base.size, color)
    base.alpha_composite(Image.composite(layer, Image.new("RGBA", base.size, (0, 0, 0, 0)), mask))


def star(d, cx, cy, r, color):
    """Четырёхлучевая искорка."""
    pts = []
    for i in range(8):
        a = math.pi / 4 * i - math.pi / 2
        rr = r if i % 2 == 0 else r * 0.28
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    d.polygon(pts, fill=color)


# ------------------------------------------------------------------ баннер

STYLES = [
    # имя, фон слева, фон справа, рамка сверху-слева, рамка снизу-справа, акцент (полоса), искры
    dict(name="arbuz", bg0="#1c0f29", bg1="#3b1452", edge0="#ff5fae", edge1="#9b5cff", accent="#5fe08a",
         sparks=["#ff7cc0", "#7dff9a", "#ffd36b", "#c9a6ff"], tree="#130a20", tree2="#2a1840"),
    dict(name="event", bg0="#221022", bg1="#4a2416", edge0="#ffc24d", edge1="#ff6f9c", accent="#ffc24d",
         sparks=["#ffd36b", "#ff9a5c", "#fff1b8", "#ff7cc0"], tree="#170b12", tree2="#33181f"),
    dict(name="alert", bg0="#200c1c", bg1="#4a1024", edge0="#ff5a6e", edge1="#ff9a5c", accent="#ff5a6e",
         sparks=["#ff7c8c", "#ffd36b", "#ffffff", "#ff9a5c"], tree="#160812", tree2="#331424"),
]


def banner(style, filler=False):
    """filler=True — тот же фон без ёлок, надписи и искр: полоса для дополнительных строк текста."""
    W, H = BW * S, ROW * 4 * S
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    rnd = random.Random(7 + len(style["name"]))

    # 1. фон: градиент слева направо + лёгкое свечение сверху
    bg = Image.new("RGBA", (W, H))
    bgp = bg.load()
    c0, c1 = hexc(style["bg0"], 238), hexc(style["bg1"], 238)
    for x in range(W):
        t = (x / W) ** 1.3
        col = lerp(c0, c1, t)
        for y in range(H):
            v = 1 - y / H
            bgp[x, y] = (min(255, int(col[0] + 18 * v)), min(255, int(col[1] + 6 * v)), min(255, int(col[2] + 22 * v)), col[3])
    r = 4 * S
    img.alpha_composite(Image.composite(bg, Image.new("RGBA", (W, H), (0, 0, 0, 0)), rounded_mask(W, H, r)))

    # 2. ёлочки со снегом внизу справа + снежинки
    d = ImageDraw.Draw(img)
    hills = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    hd = ImageDraw.Draw(hills)
    for layer, (col, base_y, scale) in enumerate(((style["tree2"], H - 1, 0.8), (style["tree"], H - 1, 1.0))):
        x = int(W * 0.52) + layer * 40
        while x < W - 6 * S:
            th = int((rnd.uniform(12, 17.5) if layer else rnd.uniform(9, 15)) * S * scale)
            tw = int(th * 0.62)
            tiers = 3
            for i in range(tiers):
                ty = base_y - th + i * th // (tiers + 1)
                ww = tw * (i + 2) // (tiers + 1)
                hd.polygon([(x, ty), (x - ww // 2, ty + th // 2), (x + ww // 2, ty + th // 2)], fill=hexc(col))
                # снег на ярусе
                hd.polygon([(x, ty), (x - ww // 5, ty + th // 9), (x + ww // 5, ty + th // 9)], fill=(235, 230, 255, 225))
            hd.rectangle([x - S // 2, base_y - th // 8, x + S // 2, base_y], fill=hexc(col))
            x += int(rnd.uniform(9, 17) * S)
    fade = Image.new("L", (W, H), 0)
    fp = fade.load()
    for x in range(W):
        a = max(0, min(255, int((x / W - 0.5) * 2.4 * 255)))
        for y in range(H):
            fp[x, y] = a
    if filler:
        hills = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    clip = Image.composite(hills, Image.new("RGBA", (W, H), (0, 0, 0, 0)), Image.composite(fade, Image.new("L", (W, H), 0), rounded_mask(W, H, r)))
    img.alpha_composite(clip)

    if filler:
        return frame(img, style, rnd, W, H, r, sparks=False)
    # 3. надпись «Arbuzik Land»: свечение, обводка, два тона как пиксельный текст в Esc
    px = 6  # 1.5 GUI-пикселя на пиксель шрифта
    tx, ty = TEXT_X * S, 3 * S
    word1, word2 = "Arbuzik", "Land"
    m1 = text_mask(word1, px)
    m2 = text_mask(word2, px)
    gap = 4 * px
    title = Image.new("RGBA", (m1.width + gap + m2.width + 4 * px, 12 * px), (0, 0, 0, 0))
    # свечение
    glow = Image.new("RGBA", title.size, (0, 0, 0, 0))
    paste_at = lambda dst, mask, ox, oy, col: dst.alpha_composite(
        Image.composite(Image.new("RGBA", mask.size, col), Image.new("RGBA", mask.size, (0, 0, 0, 0)), mask), (ox, oy))
    paste_at(glow, m1, px, px, hexc("#ff4fa3", 170))
    paste_at(glow, m2, px + m1.width + gap, px, hexc("#4fff86", 150))
    glow = glow.filter(ImageFilter.GaussianBlur(3 * S))
    img.alpha_composite(glow, (tx - px, ty - px))
    # обводка и тень (как Ui.pixel в моде: тень вниз на 1 пиксель шрифта)
    out = hexc("#1a0f1e")
    for m, ox in ((m1, 0), (m2, m1.width + gap)):
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1), (-1, 1), (1, 1), (0, 2), (-1, 2), (1, 2)):
            paste_at(img, m, tx + ox + dx * px // 2, ty + dy * px // 2, out)
    # заливка: верх светлее, низ насыщеннее
    def two_tone(m, top, bottom):
        t = Image.new("RGBA", m.size, (0, 0, 0, 0))
        tp = t.load()
        mp = m.load()
        for y in range(m.height):
            col = hexc(top) if y < 4 * px else hexc(bottom)
            for x in range(m.width):
                if mp[x, y]:
                    tp[x, y] = col
        return t
    img.alpha_composite(two_tone(m1, "#ff8ac4", "#ff3d8b"), (tx, ty))
    img.alpha_composite(two_tone(m2, "#a6ffb8", "#3ed46a"), (tx + m1.width + gap, ty))

    return frame(img, style, rnd, W, H, r, sparks=True)


def frame(img, style, rnd, W, H, r, sparks):
    # 4. искорки справа сверху
    d = ImageDraw.Draw(img)
    for i in range(7 if sparks else 0):
        sx = rnd.uniform(0.55, 0.96) * W
        sy = rnd.uniform(0.12, 0.62) * H
        rr = rnd.uniform(1.2, 2.6) * S
        col = hexc(rnd.choice(style["sparks"]), 235)
        sg = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        star(ImageDraw.Draw(sg), sx, sy, rr * 2.2, col[:3] + (90,))
        img.alpha_composite(sg.filter(ImageFilter.GaussianBlur(S)))
        star(d, sx, sy, rr, col)
    for i in range(26 if sparks else 0):  # снежинки
        sx = rnd.uniform(0.45, 0.99) * W
        sy = rnd.uniform(0.08, 0.9) * H
        a = rnd.randint(70, 170)
        d.rectangle([sx, sy, sx + S // 2, sy + S // 2], fill=(240, 236, 255, a))

    # 5. зелёная (акцентная) полоска слева и «прогресс» под текстом
    acc = hexc(style["accent"])
    ag = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    agd = ImageDraw.Draw(ag)
    agd.rounded_rectangle([4 * S, 3 * S, 5 * S + S // 2, H - 3 * S], S, fill=acc[:3] + (200,))
    agd.rounded_rectangle([TEXT_X * S, 30 * S, 72 * S, 31 * S], S // 2, fill=acc[:3] + (200,))
    img.alpha_composite(ag.filter(ImageFilter.GaussianBlur(1.6 * S)))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([4 * S, 3 * S, 5 * S + S // 2, H - 3 * S], S // 2, fill=acc)
    d.rounded_rectangle([TEXT_X * S, 30 * S, 72 * S, 31 * S - 1], S // 2, fill=acc)
    d.rectangle([72 * S - 1, 30 * S, 110 * S, 31 * S - 1], fill=acc[:3] + (60,))

    # 6. неоновая рамка: градиент edge0 → edge1, тонкое внутреннее свечение
    e0, e1 = hexc(style["edge0"]), hexc(style["edge1"])
    ring = Image.new("L", (W, H), 0)
    ImageDraw.Draw(ring).rounded_rectangle([0, 0, W - 1, H - 1], r, outline=255, width=S)
    grad = Image.new("RGBA", (W, H))
    gp = grad.load()
    for x in range(W):
        for y in range(H):
            t = min(1.0, max(0.0, (x / W) * 0.8 + (y / H) * 0.2))
            gp[x, y] = lerp(e0, e1, t)
    inner = ring.filter(ImageFilter.GaussianBlur(2.2 * S))
    inner = Image.composite(inner, Image.new("L", (W, H), 0), rounded_mask(W, H, r))
    soft = grad.copy()
    soft.putalpha(inner.point(lambda v: int(v * 0.55)))
    img.alpha_composite(soft)
    hard = grad.copy()
    hard.putalpha(ring)
    img.alpha_composite(hard)
    return img


# ------------------------------------------------------------------ иконки 16×16 (стиль gen_pixel_icons.py)

N = ICON
OUTLINE = (30, 16, 38, 255)


def shade(c, k):
    r, g, b = c[:3]
    if k > 0:
        return (int(r + (255 - r) * k), int(g + (255 - g) * k), int(b + (255 - b) * k), 255)
    k = -k
    return (int(r * (1 - k)), int(g * (1 - k)), int(b * (1 - k)), 255)


def finish(img):
    px = img.load()
    out = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    po = out.load()
    filled = lambda x, y: 0 <= x < N and 0 <= y < N and px[x, y][3] > 0
    same = lambda x, y, c: filled(x, y) and px[x, y][:3] == c[:3]
    for y in range(N):
        for x in range(N):
            if not filled(x, y):
                if any(filled(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    po[x, y] = OUTLINE
                continue
            c = px[x, y]
            if c[:3] == OUTLINE[:3] or c[3] == 254:
                po[x, y] = (c[0], c[1], c[2], 255)
                continue
            col = c
            if not same(x, y - 1, c) or not same(x - 1, y, c):
                col = shade(c, 0.38)
            elif not same(x, y + 1, c) or not same(x + 1, y, c):
                col = shade(c, -0.32)
            po[x, y] = col
    return out


FLAT = lambda c: (c[0], c[1], c[2], 254)
W_ = (250, 246, 240, 255)
PINK = (255, 80, 150, 255)
GREEN = (80, 205, 110, 255)
BLUE = (70, 150, 255, 255)
CYAN = (90, 225, 235, 255)
GOLD = (255, 190, 50, 255)
RED = (240, 60, 80, 255)
BROWN = (150, 95, 50, 255)
MELON = (255, 90, 110, 255)


def icon_globe(d):
    d.ellipse([1, 1, 14, 14], fill=BLUE)
    # материки (плоские пятна, без тонировки — чтобы читались)
    g = FLAT(GREEN)
    for box in ([3, 3, 7, 6], [4, 6, 6, 9], [8, 2, 11, 4], [9, 7, 13, 10], [10, 10, 11, 12], [3, 10, 4, 11]):
        d.rectangle(box, fill=g)
    d.point([(4, 3), (5, 2)], fill=FLAT((160, 235, 255, 255)))


def icon_pin(d):
    d.ellipse([2, 0, 13, 11], fill=PINK)
    d.polygon([(4, 8), (11, 8), (7, 15), (8, 15)], fill=PINK)
    d.ellipse([5, 3, 10, 8], fill=FLAT(W_))


def icon_diamond(d):
    d.polygon([(3, 2), (12, 2), (15, 6), (7, 14), (8, 14), (0, 6)], fill=CYAN)
    d.line([(0, 6), (15, 6)], fill=FLAT((40, 160, 190, 255)))
    d.line([(5, 2), (7, 6)], fill=FLAT((200, 250, 255, 255)))


def icon_gift(d):
    d.rectangle([1, 6, 14, 15], fill=GOLD)
    d.rectangle([0, 4, 15, 7], fill=GOLD)
    d.rectangle([7, 4, 8, 15], fill=FLAT(RED))
    d.rectangle([0, 6, 15, 6], fill=FLAT((200, 140, 30, 255)))
    d.ellipse([3, 0, 7, 4], outline=FLAT(RED))
    d.ellipse([8, 0, 12, 4], outline=FLAT(RED))


def icon_pickaxe(d):
    d.line([(3, 14), (11, 6)], fill=FLAT(BROWN), width=2)
    d.arc([1, 0, 15, 14], 200, 340, fill=CYAN, width=3)


def icon_melon(d):
    d.pieslice([0, -6, 15, 14], 20, 160, fill=MELON)
    d.arc([0, -6, 15, 14], 20, 160, fill=FLAT(GREEN), width=2)
    for p in ((5, 6), (8, 8), (11, 6)):
        d.point(p, fill=FLAT((40, 20, 30, 255)))


def icon_join(d):
    """Зелёный плюсик в скруглённом квадрате — «игрок зашёл»."""
    d.rounded_rectangle([0, 0, 15, 15], 4, fill=GREEN)
    d.rectangle([6, 3, 9, 12], fill=FLAT(W_))
    d.rectangle([3, 6, 12, 9], fill=FLAT(W_))


def icon_quit(d):
    """Розовый минус — «игрок вышел»."""
    d.rounded_rectangle([0, 0, 15, 15], 4, fill=MELON)
    d.rectangle([3, 6, 12, 9], fill=FLAT(W_))


ICONS = [("globe", icon_globe), ("pin", icon_pin), ("diamond", icon_diamond),
         ("gift", icon_gift), ("pickaxe", icon_pickaxe), ("melon", icon_melon),
         ("join", icon_join), ("quit", icon_quit)]


def main():
    os.makedirs(TEX, exist_ok=True)
    providers = []
    for i, (name, fn) in enumerate(ICONS):
        img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        fn(ImageDraw.Draw(img))
        finish(img).save(f"{TEX}/icon_{name}.png")
        providers.append({"type": "bitmap", "file": f"arbuzik-client:font/chat/icon_{name}.png",
                          "height": 8, "ascent": 7, "chars": [chr(0xE000 + i)]})
    for s, st in enumerate(STYLES):
        full = banner(st)
        full.save(f"/tmp/banner_{st['name']}.png")
        fill = banner(st, filler=True)
        for part in range(5):
            src, row = (fill, 2) if part == 4 else (full, part)
            sl = src.crop((0, row * ROW * S, BW * S, (row + 1) * ROW * S))
            fname = f"banner_{st['name']}_{part}.png"
            sl.save(f"{TEX}/{fname}")
            # Атлас шрифта — страницы 256×256, широкий глиф туда не влезет. Поэтому полоса — это
            # CHUNKS глифов по CHUNK GUI-пикселей (одна текстура, CHUNKS колонок в строке chars).
            # Высота 9 и ascent 8: полоса закрывает строку чата целиком (фон строки = 9 пикселей).
            base = 0xE100 + 64 * s + 8 * part
            providers.append({"type": "bitmap", "file": f"arbuzik-client:font/chat/{fname}",
                              "height": ROW, "ascent": 8,
                              "chars": ["".join(chr(base + k) for k in range(CHUNKS))]})
    import gen_chat_panels
    providers += gen_chat_panels.build(TEX, S, ROW, CHUNK, CHUNKS)
    providers.append({"type": "space", "advances": {
        "": -(BW + 1),        # назад на ширину полосы баннера (ширина глифа + 1)
        "": TEXT_X,           # отступ текста внутри баннера
        "": -4,               # баннер начинается от края фона чата
        "": 1,
        "": -1,
        "": 4,
    }})
    providers.append({"type": "reference", "id": "minecraft:default"})
    with open(f"{ROOT}/font/chat.json", "w", encoding="utf-8") as f:
        json.dump({"providers": providers}, f, ensure_ascii=True, indent=1)
    print("ok", len(providers))


if __name__ == "__main__":
    main()
