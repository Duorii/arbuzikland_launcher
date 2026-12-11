"""Объёмные пиксельные иконки меню 20×20 (стиль примера Виталия): фигуры рисуются плоскими цветами,
потом автоматически — блик сверху-слева, тень снизу-справа и тёмный контур. Запуск из client-mod/:
python3 tools/gen_pixel_icons.py  →  textures/gui/pix/i_<name>.png"""
import math, os
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/arbuzik-client/textures/gui/pix"
N = 20
OUTLINE = (30, 16, 38, 255)


def shade(c, k):
    r, g, b = c[:3]
    if k > 0:
        return (int(r + (255 - r) * k), int(g + (255 - g) * k), int(b + (255 - b) * k), 255)
    k = -k
    return (int(r * (1 - k)), int(g * (1 - k)), int(b * (1 - k)), 255)


def finish(img, name):
    px = img.load()
    out = Image.new("RGBA", (N, N), (0, 0, 0, 0))
    po = out.load()
    filled = lambda x, y: 0 <= x < N and 0 <= y < N and px[x, y][3] > 0
    same = lambda x, y, c: filled(x, y) and px[x, y][:3] == c[:3]
    for y in range(N):
        for x in range(N):
            if not filled(x, y):
                # контур вокруг фигуры
                if any(filled(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    po[x, y] = OUTLINE
                continue
            c = px[x, y]
            if c[:3] == OUTLINE[:3] or c[3] == 254:  # детали и «плоские» пиксели не тонируем
                po[x, y] = (c[0], c[1], c[2], 255)
                continue
            col = c
            if not same(x, y - 1, c) or not same(x - 1, y, c):
                col = shade(c, 0.38)
            elif not same(x, y + 1, c) or not same(x + 1, y, c):
                col = shade(c, -0.32)
            po[x, y] = col
    out.save(f"{OUT}/i_{name}.png")
    return out


ICONS = {}


def icon(name):
    def deco(fn):
        img = Image.new("RGBA", (N, N), (0, 0, 0, 0))
        fn(ImageDraw.Draw(img), img)
        ICONS[name] = finish(img, name)
        return fn
    return deco


FLAT = lambda c: (c[0], c[1], c[2], 254)
K = OUTLINE
W = (250, 246, 240, 255)
RED = (240, 60, 80, 255)
PINK = (255, 80, 140, 255)
GREEN = (80, 200, 110, 255)
DGREEN = (40, 140, 70, 255)
BLUE = (80, 170, 255, 255)
DBLUE = (50, 100, 200, 255)
GOLD = (255, 190, 50, 255)
BROWN = (150, 95, 50, 255)
GRAY = (170, 170, 190, 255)
SKIN = (245, 195, 150, 255)
PURPLE = (170, 130, 255, 255)
CYAN = (90, 220, 230, 255)


@icon("friends")
def _(d, img):
    teal = (60, 190, 170, 255)
    d.pieslice([8, 9, 19, 24], 180, 360, fill=teal)
    d.ellipse([10, 1, 17, 8], fill=SKIN)
    d.chord([10, 1, 17, 8], 180, 360, fill=(90, 60, 40, 255))
    d.pieslice([0, 12, 12, 28], 180, 360, fill=GREEN)
    d.ellipse([2, 3, 10, 11], fill=SKIN)
    d.chord([2, 3, 10, 11], 180, 360, fill=BROWN)
    d.rectangle([0, 19, 19, 19], fill=(0, 0, 0, 0))
    d.point([(4, 8), (7, 8), (12, 5), (15, 5)], fill=FLAT(K))


@icon("slice")
def _(d, img):
    d.pieslice([0, -7, 19, 17], 0, 180, fill=DGREEN)
    d.pieslice([1, -7, 18, 15], 0, 180, fill=GREEN)
    d.pieslice([2, -7, 17, 13], 0, 180, fill=W)
    d.pieslice([3, -7, 16, 12], 0, 180, fill=RED)
    d.rectangle([0, 0, 19, 4], fill=(0, 0, 0, 0))
    for p in [(6, 7), (9, 9), (12, 7), (10, 6), (7, 10)]:
        d.point(p, fill=FLAT(K))


@icon("board")
def _(d, img):
    d.rounded_rectangle([3, 3, 16, 18], 2, fill=BROWN)
    d.rectangle([5, 5, 14, 16], fill=W)
    d.rectangle([7, 1, 12, 4], fill=GRAY)
    for y, c, l in [(7, GREEN, 6), (10, PINK, 7), (13, BLUE, 5)]:
        d.line([7, y, 7 + l - 1, y], fill=FLAT(c))


@icon("hud")
def _(d, img):
    d.rounded_rectangle([1, 2, 18, 14], 2, fill=(70, 60, 90, 255))
    d.rectangle([3, 4, 8, 7], fill=GREEN); d.rectangle([10, 4, 16, 7], fill=PINK)
    d.rectangle([3, 9, 11, 12], fill=BLUE); d.rectangle([13, 9, 16, 12], fill=GOLD)
    d.rectangle([8, 15, 11, 16], fill=GRAY); d.rectangle([5, 17, 14, 18], fill=GRAY)


@icon("book")
def _(d, img):
    d.polygon([(1, 4), (9, 3), (9, 17), (1, 17)], fill=PURPLE)
    d.polygon([(10, 3), (18, 4), (18, 17), (10, 17)], fill=PURPLE)
    d.rectangle([2, 4, 8, 15], fill=W); d.rectangle([11, 4, 17, 15], fill=W)
    for y in (6, 9, 12):
        d.line([3, y, 7, y], fill=FLAT(GRAY)); d.line([12, y, 16, y], fill=FLAT(GRAY))


@icon("person")
def _(d, img):
    d.ellipse([0, 0, 19, 19], fill=DBLUE)
    d.ellipse([6, 3, 13, 10], fill=SKIN)
    d.chord([6, 3, 13, 10], 180, 360, fill=BROWN)
    d.pieslice([3, 11, 16, 26], 180, 360, fill=CYAN)
    d.point([(8, 7), (11, 7)], fill=FLAT(K))


@icon("heart")
def _(d, img):
    hp = (255, 70, 125, 255)
    d.ellipse([1, 2, 10, 11], fill=hp); d.ellipse([9, 2, 18, 11], fill=hp)
    d.polygon([(1.5, 8), (17.5, 8), (9.5, 17)], fill=hp)
    d.point([(4, 4), (5, 4), (3, 5), (3, 6)], fill=FLAT(W))


@icon("globe")
def _(d, img):
    d.ellipse([1, 1, 18, 18], fill=BLUE)
    d.polygon([(5, 4), (9, 3), (10, 7), (7, 9), (4, 8)], fill=GREEN)
    d.polygon([(11, 9), (15, 8), (16, 12), (12, 15), (10, 12)], fill=GREEN)
    d.polygon([(4, 12), (6, 12), (6, 15), (4, 14)], fill=GREEN)


@icon("bolt")
def _(d, img):
    d.polygon([(11, 0), (3, 11), (9, 11), (7, 19), (16, 7), (10, 7), (13, 0)], fill=GOLD)


@icon("sword")
def _(d, img):
    d.line([6, 13, 17, 2], fill=GRAY, width=3)
    d.line([3, 10, 9, 16], fill=GOLD, width=2)
    d.line([2, 17, 6, 13], fill=BROWN, width=2)


@icon("skull")
def _(d, img):
    d.ellipse([2, 1, 17, 14], fill=W); d.rectangle([5, 12, 14, 17], fill=W)
    d.rectangle([5, 6, 8, 9], fill=FLAT(K)); d.rectangle([11, 6, 14, 9], fill=FLAT(K))
    d.point([(9, 11), (10, 11)], fill=FLAT(K))
    for x in (7, 9, 11, 13):
        d.line([x, 15, x, 17], fill=FLAT(K))


@icon("pickaxe")
def _(d, img):
    d.arc([1, 1, 18, 16], 200, 340, fill=CYAN, width=3)
    d.line([9, 5, 9, 19], fill=BROWN, width=2)


@icon("boots")
def _(d, img):
    d.polygon([(4, 2), (10, 2), (10, 11), (17, 13), (17, 17), (4, 17)], fill=BROWN)
    d.rectangle([4, 15, 17, 17], fill=(90, 60, 40, 255))
    d.line([5, 5, 9, 5], fill=FLAT(GOLD)); d.line([5, 8, 9, 8], fill=FLAT(GOLD))


@icon("gear")
def _(d, img):
    cx = cy = 9.5
    for a in range(0, 360, 45):
        r = math.radians(a)
        x, y = cx + math.cos(r) * 7, cy + math.sin(r) * 7
        d.rectangle([x - 1.6, y - 1.6, x + 1.6, y + 1.6], fill=BLUE)
    d.ellipse([3, 3, 16, 16], fill=BLUE)
    d.ellipse([7, 7, 12, 12], fill=(0, 0, 0, 0))


@icon("monitor")
def _(d, img):
    d.rounded_rectangle([1, 2, 18, 14], 2, fill=GRAY)
    d.rectangle([3, 4, 16, 12], fill=BLUE)
    d.polygon([(4, 11), (8, 7), (11, 10), (13, 8), (16, 11), (16, 12), (3, 12)], fill=GREEN)
    d.rectangle([8, 15, 11, 16], fill=GRAY); d.rectangle([5, 17, 14, 18], fill=GRAY)


@icon("trophy")
def _(d, img):
    d.pieslice([3, -6, 16, 12], 0, 180, fill=GOLD)
    d.rectangle([3, 1, 16, 3], fill=GOLD)
    d.arc([0, 2, 6, 9], 90, 270, fill=GOLD, width=2)
    d.arc([13, 2, 19, 9], 270, 90, fill=GOLD, width=2)
    d.rectangle([8, 12, 11, 14], fill=GOLD)
    d.rectangle([5, 15, 14, 18], fill=BROWN)


@icon("chart")
def _(d, img):
    d.rectangle([2, 11, 5, 18], fill=BLUE)
    d.rectangle([8, 6, 11, 18], fill=CYAN)
    d.rectangle([14, 2, 17, 18], fill=GREEN)


@icon("exit")
def _(d, img):
    d.rounded_rectangle([1, 1, 10, 18], 1, fill=(150, 60, 90, 255))
    d.rectangle([3, 3, 8, 16], fill=(90, 30, 60, 255))
    d.polygon([(8, 8), (13, 8), (13, 5), (18, 9.5), (13, 14), (13, 11), (8, 11)], fill=RED)


@icon("gift")
def _(d, img):
    d.rectangle([2, 8, 17, 18], fill=RED)
    d.rectangle([1, 5, 18, 8], fill=RED)
    d.rectangle([8, 5, 11, 18], fill=GOLD)
    d.ellipse([4, 1, 9, 6], outline=GOLD, width=2); d.ellipse([10, 1, 15, 6], outline=GOLD, width=2)


@icon("hourglass")
def _(d, img):
    d.rectangle([3, 1, 16, 3], fill=BROWN); d.rectangle([3, 16, 16, 18], fill=BROWN)
    d.polygon([(5, 4), (14, 4), (10, 10), (14, 15), (5, 15), (9, 10)], fill=(200, 230, 255, 255))
    d.polygon([(7, 6), (12, 6), (9.5, 9)], fill=GOLD)
    d.polygon([(6, 15), (13, 15), (9.5, 12)], fill=GOLD)


@icon("star")
def _(d, img):
    pts = []
    for i in range(10):
        r = 9 if i % 2 == 0 else 4
        a = math.radians(-90 + i * 36)
        pts.append((9.5 + math.cos(a) * r, 10 + math.sin(a) * r))
    d.polygon(pts, fill=GOLD)


@icon("menu")
def _(d, img):
    # меню сервера: четыре цветные плитки 2×2
    d.rounded_rectangle([1, 1, 8, 8], 1, fill=RED)
    d.rounded_rectangle([11, 1, 18, 8], 1, fill=GOLD)
    d.rounded_rectangle([1, 11, 8, 18], 1, fill=GREEN)
    d.rounded_rectangle([11, 11, 18, 18], 1, fill=PURPLE)


# лист для проверки
sheet = Image.new("RGBA", (len(ICONS) * 88, 88), (45, 30, 60, 255))
for i, (n, im) in enumerate(ICONS.items()):
    sheet.alpha_composite(im.resize((80, 80), Image.NEAREST), (i * 88 + 4, 4))
sheet.save("/tmp/icn/sheet.png")
print(len(ICONS), "icons")
