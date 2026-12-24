#!/usr/bin/env python3
"""Неоновые рамки голограмм (ArbuzikLand_Core, /голограмма), шрифт arbuzik:holo.

Сама рамка (ступенчатые уголки, светящаяся линия, полупрозрачное поле) рисуется здесь, значки и украшения
лежат в tools/holo_parts/ — вырезаны с картинки-примера. Два пикселя картинки = один пиксель текста.

Глиф не больше 256×256, поэтому рамка разрезана на четыре; строку из них собирает HologramFrame в ArbuzikLand_Core.
Числа TOP + PAD_TOP, LINES и коды символов повторены там же, менять вместе.
Запуск: python3 client-mod/tools/gen_holo_frames.py [предпросмотр.png]
"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parent / "src/main/resources/assets/arbuzik"

WIDTH, HEIGHT = 420, 330    # по внешнему краю светящейся линии
SIDE = 12                   # поля вокруг: контур, свечение, искры
TOP, BOTTOM = 22, 16
PAD_TOP = 24                # от линии до верха текста
STEP, STEPS = 10, 3         # ступеньки уголка
RAIL, OUTLINE = 4, 6
ALPHA = 0x78                # поле: мир сквозь него виден, а текст читается и на небе, и на снегу
DARK = (0x12, 0x10, 0x22)

# имя, первый символ, цвет линии, цвет поля, детали: (файл, x, y от угла линии)
FRAMES = [
    ("online", 0xE010, (0xBE, 0x62, 0xFF), (0x1C, 0x14, 0x38), [("hourglass", 34, 13), ("crystals", 177, 294)]),
    ("kills", 0xE014, (0xFF, 0x44, 0x68), (0x2C, 0x0E, 0x20), [("skull_red", 34, 13), ("heart", 119, 296)]),
    ("fishing", 0xE018, (0x46, 0xF0, 0xC0), (0x08, 0x26, 0x30), [("hook", 32, 11), ("waves", 136, 294)]),
    ("tournament", 0xE01C, (0x4F, 0xE3, 0xF2), (0x0A, 0x20, 0x34),
     [("hook_cup", 17, 13), ("medal1", 26, 91), ("medal2", 26, 151), ("medal3", 26, 211), ("waves_line", 70, 264)]),
    ("deaths", 0xE020, (0xFF, 0x58, 0x92), (0x26, 0x10, 0x26), [("skull", 58, 13), ("grave", 89, 290)]),
    ("slices", 0xE024, (0x5C, 0xF0, 0x8C), (0x0A, 0x28, 0x22), [("slice", 40, 15), ("melons", 77, 292)]),
]

W, H = WIDTH + 2 * SIDE, TOP + HEIGHT + BOTTOM
CX = W // 2


def board(grow):
    """Поле со ступенчатыми уголками, раздутое наружу (или сжатое внутрь) на grow пикселей."""
    m = np.zeros((H, W), bool)
    for i in range(STEPS + 1):
        dx, dy = i * STEP, (STEPS - i) * STEP
        m[max(0, TOP + dy - grow):TOP + HEIGHT - dy + grow, max(0, SIDE + dx - grow):SIDE + WIDTH - dx + grow] = True
    return m


def gaps():
    """Разрывы линии посередине каждой стороны: точка, чёрточка, просвет под украшение."""
    m = np.zeros((H, W), bool)
    for y0, y1, inner in ((0, TOP + 40, 14), (TOP + HEIGHT - 40, H, 66)):
        for sign in (-1, 1):
            for a, b in ((0, inner), (inner + 14, inner + 20), (inner + 26, inner + 32)):
                xs = sorted((CX + sign * a, CX + sign * b))
                m[y0:y1, xs[0]:xs[1]] = True
    cy = TOP + HEIGHT // 2
    for a, b in ((-18, -12), (-6, 6), (12, 18)):
        m[cy + a:cy + b, :SIDE + 20] = m[cy + a:cy + b, W - SIDE - 20:] = True
    return m


def over(dst, rgb, alpha):
    """Положить цвет поверх рисунка; dst — RGBA в float, непредумноженный."""
    a = alpha[..., None]
    out = a + dst[..., 3:] * (1 - a)
    dst[..., :3] = (np.asarray(rgb, float) * a + dst[..., :3] * dst[..., 3:] * (1 - a)) / np.maximum(out, 1e-6)
    dst[..., 3:] = out


def blur(mask, radius):
    return np.asarray(Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(radius)), float) / 255


def build(neon, tint, parts):
    neon = np.array(neon, float)
    light = neon + (255 - neon) * 0.3
    img = np.zeros((H, W, 4))
    inside = board(-RAIL)

    line = board(0) & ~inside & ~gaps()
    # ромб из четырёх огоньков сверху
    yy, xx = np.mgrid[:H, :W]
    top = TOP + 1
    gem = np.zeros((H, W), bool)
    for dx, dy in ((-9, 0), (8, 0), (0, -8), (0, 9)):
        ax, ay = np.abs(xx - CX - dx + .5), np.abs(yy - top - dy + .5)
        gem |= (ax < 4) & (ay < 2) | (ax < 2) & (ay < 4)
    # искры у уголков
    sparks = np.zeros((H, W), bool)
    for x, y, s in ((-2, -4, 8), (3, 9, 7)):
        for fx in (False, True):
            for fy in (False, True):
                x0 = W - SIDE - x - s if fx else SIDE + x
                y0 = TOP + HEIGHT - y - s if fy else TOP + y
                sparks[y0:y0 + s, x0:x0 + s] = True

    # свечение снаружи, тёмный контур, поле, свечение внутрь
    glow = np.clip(blur(line | gem | sparks, 5) * 1.3, 0, 1)
    over(img, neon, glow * 0.45)
    dark = board(OUTLINE) & ~inside
    dark |= (np.abs(xx - CX + .5) + np.abs(yy - top + .5) < 23) & ~inside
    img[inside] = 0
    over(img, tint, inside * (ALPHA / 255))
    over(img, DARK, dark * 0.92)
    over(img, neon, np.clip(blur(line | gem, 7) * 1.2, 0, 1) * (inside | dark) * 0.5)
    over(img, neon, (line | gem) * 1.0)
    core = board(-1) & ~board(-RAIL + 1) & ~gaps()
    over(img, light, (core | gem) * 1.0)
    over(img, light, sparks * 1.0)

    out = np.clip(np.dstack([img[..., :3], img[..., 3] * 255]) + .5, 0, 255).astype(np.uint8)
    # меньше 0.1 непрозрачности игра всё равно не рисует
    out[out[..., 3] < 26] = 0
    res = Image.fromarray(out, "RGBA")
    for name, x, y in parts:
        res.alpha_composite(Image.open(HERE / f"holo_parts/{name}.png").convert("RGBA"), (SIDE + x, TOP + y))
    return res


def main():
    out = ASSETS / "textures/font/holo"
    out.mkdir(parents=True, exist_ok=True)
    assert W % 4 == 0 and H % 4 == 0 and W <= 512 and H <= 512, (W, H)
    providers = [{"type": "space", "advances": {"\uf000": -1, "\uf001": -W // 2 - 1}}]
    made = []
    for name, code, neon, tint, parts in FRAMES:
        img = build(neon, tint, parts)
        made.append(img)
        for i in range(4):
            x, y = (i % 2) * W // 2, (i // 2) * H // 2
            tile = img.crop((x, y, x + W // 2, y + H // 2))
            # ширину глифа игра считает до последнего непустого столбца; альфа 1 — непусто, но не видно
            if not tile.getpixel((tile.width - 1, 0))[3]:
                tile.putpixel((tile.width - 1, 0), (0, 0, 0, 1))
            tile.save(out / f"{name}_{i}.png", optimize=True)
            providers.append({"type": "bitmap", "file": f"arbuzik:font/holo/{name}_{i}.png",
                              "height": H // 4, "ascent": 7 - (i // 2) * H // 4, "chars": [chr(code + i)]})
    (ASSETS / "font/holo.json").write_text(json.dumps({"providers": providers}, indent=2, ensure_ascii=True) + "\n")
    print(W, H, "верх текста:", TOP + PAD_TOP)
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (W * 3, H * 2), (130, 170, 255, 255))
        for i, m in enumerate(made):
            sheet.alpha_composite(m, (W * (i % 3), H * (i // 3)))
        sheet.convert("RGB").save(sys.argv[1])


if __name__ == "__main__":
    main()
