#!/usr/bin/env python3
"""Рамки голограмм с топами (ArbuzikLand_Core, /голограмма), шрифт arbuzik:holo.

Рисунок — по картинке-примеру пользователя: tools/holo_frames/*.png это её доски, выпрямленные в прямоугольник.
Здесь из них берутся детали (уголки, планки, верхнее украшение, камень снизу) и собираются рамки нужной высоты,
симметричные и без текста. Два пикселя картинки = один пиксель текста голограммы.

Глиф не больше 256×256, поэтому рамка разрезана на четыре; строку из них собирает HologramFrame в ArbuzikLand_Core,
размеры (WIDTH, TOP, PAD_TOP, строки) повторены там же.
Запуск: python3 client-mod/tools/gen_holo_frames.py [предпросмотр.png]
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parent / "src/main/resources/assets/arbuzik"

SRC_X, SRC_Y = 24, 90       # угол планки на выпрямленных картинках
ALPHA = 0x70                # фон внутри: заметно прозрачный, но текст читается и на небе, и на снегу

WIDTH = 420                 # планка снаружи
SIDE = 12                   # уголки выступают за планку
TOP = 84                    # место под украшение
BOTTOM = 16
PAD_TOP, PAD_BOTTOM = 24, 28  # от края планки до текста
LINE = 20

CORNER = 66
RAIL = 20                   # планка с контуром

# имя, исходник, строк текста, украшение (x0, x1 на исходнике), первый символ, фон в тон рамке
FRAMES = [
    ("online", "online", 13, (118, 338), 0xE000, (0x3A, 0x24, 0x10)),
    ("kills", "kills", 13, (118, 340), 0xE004, (0x40, 0x0C, 0x18)),
    ("fishing", "fishing", 13, (118, 340), 0xE008, (0x06, 0x34, 0x44)),
    ("tournament", "fishing", 11, (118, 340), 0xE00C, (0x06, 0x34, 0x44)),
]


# камень снизу у примера стоит не ровно посередине
GEM_SHIFT = {"online": 4, "kills": 0, "fishing": -5}

LEFTOVERS = {
    "online": [(53, 338, 90, 374), (264, 105, 283, 112)],
    "kills": [(62, 338, 90, 372), (68, 338, 90, 374), (251, 106, 266, 112)],
    "fishing": [(54, 338, 92, 370), (76, 338, 92, 372)],
}


def is_fill(a):
    """Тёмно-синее поле доски, на котором у примера написан текст."""
    r, g, b = (a[..., i].astype(int) for i in range(3))
    return (abs(r - 50) < 16) & (abs(g - 58) < 16) & (abs(b - 90) < 20) & (b - r > 22)


def components(mask):
    """Связные куски маски (8 соседей): списки индексов (ys, xs)."""
    seen = ~mask
    h, w = mask.shape
    for y0, x0 in zip(*np.nonzero(mask)):
        if seen[y0, x0]:
            continue
        seen[y0, x0] = True
        q = [(y0, x0)]
        for y, x in q:
            for v in range(max(0, y - 1), min(h, y + 2)):
                for u in range(max(0, x - 1), min(w, x + 2)):
                    if not seen[v, u]:
                        seen[v, u] = True
                        q.append((v, u))
        yield tuple(np.array(q).T)


def load(name):
    """Доска с примера, но поле внутри чистое: без текста и без тёмной полосы от травы за ней."""
    s = np.array(Image.open(HERE / f"holo_frames/{name}.png").convert("RGBA"))
    sw, sh = s.shape[1] - 48, s.shape[0] - 110
    flat = (50, 58, 90, 255)
    # полоса над нижней планкой: там сквозь доску видна трава
    y0, y1 = SRC_Y + sh - 40, SRC_Y + sh - 17
    band = s[y0:y1, SRC_X + 44:SRC_X + sw - 44]
    dark = (band[..., :3].max(axis=2) < 74) & (band[..., 3] > 0)
    band[dark] = flat
    # буквы не касаются рамки
    for c in components((s[..., 3] > 0) & ~is_fill(s)):
        if c[0].min() > SRC_Y + 12 and c[0].max() < SRC_Y + sh - 14 and c[1].min() > SRC_X + 16 and c[1].max() < SRC_X + sw - 16:
            s[c] = flat
    # цифры «10» у нижнего уголка и точки над «й» в заголовке прилипли к рамке
    for x0, y0, x1, y1 in LEFTOVERS[name]:
        s[y0:y1, x0:x1] = flat
    # обрывки соседних досок и горизонта снаружи
    s[SRC_Y + 20:, :SRC_X - 7] = 0
    s[SRC_Y + 20:, SRC_X + sw + 7:] = 0
    # контур рамки тёмный: светлые пиксели снаружи от него — остатки неба и травы
    for _ in range(3):
        empty = np.pad(s[..., 3] == 0, 1, constant_values=True)
        edge = empty[:-2, 1:-1] | empty[2:, 1:-1] | empty[1:-1, :-2] | empty[1:-1, 2:]
        light = edge & (s[..., :3].max(axis=2) > 76)
        light[:SRC_Y + 20] = False
        s[light] = 0
    for c in components(s[..., 3] > 0):
        if len(c[0]) < 400 and c[0].max() > SRC_Y + 30:
            s[c] = 0
    return s


def clean(part, fill):
    out = part.copy()
    out[is_fill(part) & (part[..., 3] > 0)] = fill
    return out


def paste(dst, part, x, y):
    h, w = part.shape[:2]
    view = dst[y:y + h, x:x + w]
    m = part[..., 3] > 0
    view[m] = part[m]


def profile(strip, axis):
    """Планка без случайных пятен: медиана вдоль неё."""
    med = np.median(strip, axis=axis).astype(np.uint8)
    med[..., 3] = np.where(med[..., 3] > 127, 255, 0)
    return med


def build(src, lines, orn, tint):
    fill = tint + (ALPHA,)
    s = load(src)
    sw, sh = s.shape[1] - 48, s.shape[0] - 110
    h = PAD_TOP + lines * LINE + PAD_BOTTOM
    dst = np.zeros((TOP + h + BOTTOM, WIDTH + 2 * SIDE, 4), np.uint8)
    X, Y = SIDE, TOP
    dst[Y + 6:Y + h - 6, X + 6:X + WIDTH - 6] = fill

    o = 4                                                  # планки брать с запасом наружу
    top = clean(profile(s[SRC_Y - o:SRC_Y + RAIL, 92:112], 1)[:, None], fill)
    bot = clean(profile(s[SRC_Y + sh - RAIL:SRC_Y + sh + o, 100:160], 1)[:, None], fill)
    left = clean(profile(s[170:320, SRC_X - o:SRC_X + RAIL], 0)[None], fill)
    paste(dst, np.repeat(top, WIDTH - 40, 1), X + 20, Y - o)
    paste(dst, np.repeat(bot, WIDTH - 40, 1), X + 20, Y + h - RAIL)
    paste(dst, np.repeat(left, h - 40, 0), X - o, Y + 20)
    paste(dst, np.repeat(left[:, ::-1], h - 40, 0), X + WIDTH - RAIL, Y + 20)

    e = 10                                                 # выступ уголков
    tl = clean(s[SRC_Y - e:SRC_Y + CORNER - 14, SRC_X - e:SRC_X + CORNER - 4], fill)
    bl = clean(s[SRC_Y + sh - CORNER + 14:SRC_Y + sh + e, SRC_X - e:SRC_X + (90 if src == "fishing" else CORNER - 4)], fill)
    for part, y in ((tl, Y - e), (bl, Y + h - CORNER + 14)):
        # под уголком могла остаться планка: сначала вырезать угол
        for flip in (False, True):
            p = part[:, ::-1] if flip else part
            x = X + WIDTH + e - p.shape[1] if flip else X - e
            dst[y:y + p.shape[0], x:x + p.shape[1]] = 0
            paste(dst, p, x, y)

    x0, x1 = orn
    cx = (X + WIDTH // 2) - (x1 - x0) // 2
    part = clean(s[SRC_Y - 82:SRC_Y + RAIL, x0:x1], fill)
    # низ планки ровный: оттуда у примера берём только середину украшения
    part[82 + 15:, :(x1 - x0) // 2 - 21] = 0
    part[82 + 15:, (x1 - x0) // 2 + 21:] = 0
    paste(dst, part, cx, Y - 82)
    gx = SRC_X + sw // 2 + GEM_SHIFT[src]
    gem = clean(s[SRC_Y + sh - 26:SRC_Y + sh + 12, gx - 22:gx + 22], fill)
    paste(dst, gem, X + WIDTH // 2 - 22, Y + h - 26)
    return Image.fromarray(dst, "RGBA")


def main():
    out = ASSETS / "textures/font/holo"
    out.mkdir(parents=True, exist_ok=True)
    providers = [{"type": "space", "advances": {"\uf000": -1, "\uf001": -(WIDTH + 2 * SIDE) // 2 - 1}}]
    made = []
    for name, src, lines, orn, code, tint in FRAMES:
        img = build(src, lines, orn, tint)
        w, h = img.size
        assert w % 4 == 0 and h % 4 == 0 and w <= 512 and h <= 512, (w, h)
        made.append(img)
        for i in range(4):
            x, y = (i % 2) * w // 2, (i // 2) * h // 2
            tile = img.crop((x, y, x + w // 2, y + h // 2))
            # ширину глифа игра считает до последнего непустого столбца; альфа 1 — непусто, но не видно
            if not tile.getpixel((tile.width - 1, 0))[3]:
                tile.putpixel((tile.width - 1, 0), (0, 0, 0, 1))
            tile.save(out / f"{name}_{i}.png", optimize=True)
            providers.append({"type": "bitmap", "file": f"arbuzik:font/holo/{name}_{i}.png",
                              "height": h // 4, "ascent": 7 - (i // 2) * h // 4, "chars": [chr(code + i)]})
        print(name, w, h)
    (ASSETS / "font/holo.json").write_text(json.dumps({"providers": providers}, indent=2, ensure_ascii=True) + "\n")
    if len(sys.argv) > 1:
        w, h = made[0].size
        sheet = Image.new("RGBA", (w * 2, h * 2), (130, 170, 255, 255))
        for i, m in enumerate(made):
            sheet.alpha_composite(m, (w * (i % 2), h * (i // 2)))
        sheet.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST).convert("RGB").save(sys.argv[1])


if __name__ == "__main__":
    main()
