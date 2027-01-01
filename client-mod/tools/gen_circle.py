#!/usr/bin/env python3
"""Картинки круга чар Чародея: textures/entity/circle/{ring,rune,spark}.png.

Бирюзовая руна — как на плашке ранга, снаружи арбуз: полосатая корка и розовая мякоть с семечками.
Рисуется крупно и ужимается до 128 px, под линиями — мягкое свечение. Запуск: python3 tools/gen_circle.py
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/arbuzik-client/textures/entity/circle")
TEAL, TEAL_HI, TEAL_LO = (47, 224, 200), (200, 255, 246), (14, 104, 100)
MELON, SEED = (255, 84, 112), (255, 240, 205)
N, K = 128, 8  # итоговый размер и запас на сглаживание
S = N * K
C = S / 2


def layer():
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    return im, ImageDraw.Draw(im)


def box(r):
    return [C - r * K, C - r * K, C + r * K, C + r * K]


def at(r, t):
    """Точка на радиусе r (в итоговых пикселях) под углом t."""
    return C + math.cos(t) * r * K, C + math.sin(t) * r * K


def finish(im, glow):
    """Ужать и подложить свечение цвета линий."""
    small = im.resize((N, N), Image.LANCZOS)
    halo = small.filter(ImageFilter.GaussianBlur(2.6))
    halo.putalpha(halo.getchannel("A").point(lambda a: min(255, int(a * glow))))
    # цвет под прозрачными пикселями — бирюзовый, иначе по краям линий видна тёмная кайма
    base = Image.new("RGBA", (N, N), (*TEAL, 0))
    base.putalpha(halo.getchannel("A"))
    return Image.alpha_composite(base, small)


def ring():
    im, d = layer()
    d.ellipse(box(61), fill=(*TEAL_HI, 255))
    d.ellipse(box(59), fill=(*TEAL, 245))
    for i in range(18):  # полосатая корка
        t = 360 * i / 18
        d.pieslice(box(59), t, t + 9, fill=(*TEAL_LO, 245))
    d.ellipse(box(53), fill=(*TEAL_HI, 255))
    d.ellipse(box(51.6), fill=(*MELON, 225))
    d.ellipse(box(42), fill=(*TEAL, 255))
    d.ellipse(box(40.4), fill=(*TEAL, 30))
    for i in range(12):  # семечки: капельки носиком к центру
        t = math.tau * i / 12
        pts = [at(43.6, t)]
        for j in range(13):
            b = -math.pi / 2 + math.pi * j / 12
            x, y = at(48.2, t)
            pts.append((x + math.cos(t + b) * 1.9 * K, y + math.sin(t + b) * 1.9 * K))
        d.polygon(pts, fill=(*SEED, 255))
    return finish(im, 0.9)


def outline(d, pts, rgb, w, a=255):
    pts = pts + pts[:2]
    d.line(pts, fill=(*rgb, a), width=int(w * K), joint="curve")


def rune():
    im, d = layer()
    for k in (0, 1):  # восьмиконечная звезда
        outline(d, [at(60, math.tau * (i * 2 + k) / 8) for i in range(4)], TEAL, 2.0)
    d.ellipse(box(41), outline=(*TEAL, 190), width=int(1.3 * K))
    diamond = lambda r: [at(r, math.tau * i / 4) for i in range(4)]
    d.polygon(diamond(25), fill=(*TEAL, 50))
    outline(d, diamond(25), TEAL_HI, 2.8)  # ромб в ромбе, как на плашке
    d.polygon(diamond(12), fill=(*MELON, 235))
    for i in range(4):  # лучи со стрелками
        t = math.tau * i / 4
        d.line([at(25, t), at(38, t)], fill=(*TEAL_HI, 255), width=int(2.6 * K))
        x, y = at(38, t)
        for s in (-1, 1):
            d.line([(x, y), (x - math.cos(t + s * 0.8) * 8 * K, y - math.sin(t + s * 0.8) * 8 * K)],
                   fill=(*TEAL_HI, 255), width=int(2.4 * K))
    for i in range(8):  # точки на концах звезды
        x, y = at(50, math.tau * (i + 0.5) / 8)
        d.ellipse([x - 2.2 * K, y - 2.2 * K, x + 2.2 * K, y + 2.2 * K], fill=(*MELON, 255))
    return finish(im, 1.1)


def spark():
    im = Image.new("RGBA", (5, 5), (*TEAL, 0))
    for x in range(5):
        for y in range(5):
            d = abs(x - 2) + abs(y - 2)
            if d <= 2:
                im.putpixel((x, y), (*(TEAL_HI if d < 2 else TEAL), (255, 230, 130)[d]))
    return im


os.makedirs(OUT, exist_ok=True)
for name, im in (("ring", ring()), ("rune", rune()), ("spark", spark())):
    im.save(os.path.join(OUT, name + ".png"), optimize=True)
