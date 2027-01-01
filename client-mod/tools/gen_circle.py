#!/usr/bin/env python3
"""Круг чар Чародея: textures/entity/circle/{circle,circle_far,spark}.png из рисунка Виталия tools/src/magic_circle.png.

Рисунок делится на четыре кольца, которые в игре крутятся отдельно (границы — в MagicCircle.java, RINGS). У рисунка
центры колец чуть расходятся, поэтому каждое ставится ровно по центру, иначе при вращении оно бы «билось». Тонкие линии
утолщаются и получают свечение; circle_far — мелкая копия с линиями потолще, чтобы издалека круг не рябил.
Запуск: python3 tools/gen_circle.py
"""
import os

import numpy as np
from PIL import Image, ImageFilter

HERE = os.path.dirname(__file__)
OUT = os.path.join(HERE, "..", "src/main/resources/assets/arbuzik-client/textures/entity/circle")
HALF = 640  # половина стороны картинки в пикселях рисунка
# внутренний и внешний радиус кольца, его центр на рисунке
RINGS = [(0, 198, 624, 620), (198, 379, 622.25, 622), (379, 494, 625, 621), (494, 640, 623, 622.5)]
VIOLET = (150, 58, 255)

src = np.asarray(Image.open(os.path.join(HERE, "src/magic_circle.png")).convert("RGBA")).astype(float)
src[src[..., 3] < 16] = 0  # почти прозрачный мусор вокруг линий
pre = src.copy()
pre[..., :3] *= src[..., 3:] / 255
pre = Image.fromarray(pre.round().astype("uint8"), "RGBA")

n = HALF * 2
yy, xx = np.mgrid[0:n, 0:n] + 0.5 - HALF
r = np.hypot(xx, yy)
whole = np.zeros((n, n, 4))
for r0, r1, cx, cy in RINGS:
    moved = pre.transform((n, n), Image.AFFINE, (1, 0, cx - HALF + 0.5, 0, 1, cy - HALF + 0.5), Image.BILINEAR)
    band = (r >= r0) & (r < r1)
    whole[band] = np.asarray(moved)[band]
whole = Image.fromarray(whole.astype("uint8"), "RGBA")


def save(name, size, thick, glow):
    bold = whole.filter(ImageFilter.MaxFilter(thick)).filter(ImageFilter.GaussianBlur(thick / 4))
    lines = np.asarray(bold.resize((size, size), Image.BOX)).astype(float) / 255
    halo = np.asarray(bold.filter(ImageFilter.GaussianBlur(11)).resize((size, size), Image.BOX)).astype(float)[..., 3] / 255
    halo = np.clip(halo * glow, 0, 0.62)
    a = lines[..., 3]
    full = a + halo * (1 - a)
    rgb = lines[..., :3] + np.array(VIOLET) / 255 * (halo * (1 - a))[..., None]
    rgb = np.where(full[..., None] > 0.004, rgb / np.maximum(full, 0.004)[..., None], np.array(VIOLET) / 255)
    out = np.dstack([np.clip(rgb, 0, 1), np.clip(full, 0, 1)])
    Image.fromarray((out * 255).round().astype("uint8"), "RGBA").save(os.path.join(OUT, name + ".png"), optimize=True)


def spark():
    im = Image.new("RGBA", (5, 5), (*VIOLET, 0))
    for x in range(5):
        for y in range(5):
            d = abs(x - 2) + abs(y - 2)
            if d <= 2:
                im.putpixel((x, y), (*((240, 220, 255) if d < 2 else VIOLET), (255, 230, 130)[d]))
    im.save(os.path.join(OUT, "spark.png"), optimize=True)


os.makedirs(OUT, exist_ok=True)
save("circle", 512, 5, 1.6)
save("circle_far", 160, 11, 1.2)
spark()
for name in ("circle", "circle_far"):
    with open(os.path.join(OUT, name + ".png.mcmeta"), "w") as f:
        f.write('{ "texture": { "blur": true, "clamp": true } }\n')
