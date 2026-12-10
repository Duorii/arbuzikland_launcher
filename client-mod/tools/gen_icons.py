"""Рисованные иконки меню паузы (белые, раскрашиваются в коде). Запуск из client-mod/: python3 tools/gen_icons.py
Каждая иконка 128×128, линии толщиной ~10 px, скруглённые концы; суперсэмплинг ×4 для гладких краёв."""
import json, math, os
from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/arbuzik-client/textures/gui/icon"
os.makedirs(OUT, exist_ok=True)
S = 4
N = 128
W = (255, 255, 255, 255)
LW = 10


def icon(name):
    def deco(fn):
        img = Image.new("RGBA", (N * S, N * S), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        fn(d, lambda v: v * S)
        img = img.resize((N, N), Image.LANCZOS)
        img.save(f"{OUT}/{name}.png")
        with open(f"{OUT}/{name}.png.mcmeta", "w") as f:
            json.dump({"texture": {"blur": True, "clamp": True}}, f)
        return fn
    return deco


def line(d, s, pts, w=LW):
    pts = [(s(x), s(y)) for x, y in pts]
    d.line(pts, fill=W, width=s(w), joint="curve")
    for x, y in (pts[0], pts[-1]):
        r = s(w) / 2
        d.ellipse([x - r, y - r, x + r, y + r], fill=W)


def rrect(d, s, box, r, w=LW, fill=False):
    b = [s(v) for v in box]
    if fill:
        d.rounded_rectangle(b, radius=s(r), fill=W)
    else:
        d.rounded_rectangle(b, radius=s(r), outline=W, width=s(w))


def circle(d, s, cx, cy, r, w=LW, fill=False):
    b = [s(cx - r), s(cy - r), s(cx + r), s(cy + r)]
    if fill:
        d.ellipse(b, fill=W)
    else:
        d.ellipse(b, outline=W, width=s(w))


def poly(d, s, pts):
    d.polygon([(s(x), s(y)) for x, y in pts], fill=W)


@icon("trophy")
def _(d, s):
    d.chord([s(30), s(-8), s(98), s(76)], 0, 180, fill=W)
    rrect(d, s, (30, 18, 98, 34), 2, fill=True)
    d.arc([s(12), s(24), s(44), s(62)], 90, 270, fill=W, width=s(8))
    d.arc([s(84), s(24), s(116), s(62)], 270, 90, fill=W, width=s(8))
    rrect(d, s, (56, 74, 72, 96), 3, fill=True)
    rrect(d, s, (38, 96, 90, 112), 6, fill=True)


@icon("chart")
def _(d, s):
    for i, h in enumerate((40, 64, 88)):
        x = 22 + i * 32
        rrect(d, s, (x, 108 - h, x + 22, 108), 6, fill=True)
    line(d, s, [(16, 114), (112, 114)], 8)


@icon("display")
def _(d, s):
    rrect(d, s, (12, 20, 116, 90), 14)
    line(d, s, [(64, 92), (64, 106)])
    line(d, s, [(40, 110), (88, 110)])
    poly(d, s, [(58, 40), (78, 55), (58, 70)])


@icon("gear")
def _(d, s):
    cx = cy = 64
    for k in range(8):
        a = math.pi / 4 * k
        pts = []
        for da, r in ((-0.22, 40), (-0.16, 54), (0.16, 54), (0.22, 40)):
            pts.append((cx + math.cos(a + da) * r, cy + math.sin(a + da) * r))
        poly(d, s, pts)
    circle(d, s, cx, cy, 40, fill=True)
    d.ellipse([s(cx - 16), s(cy - 16), s(cx + 16), s(cy + 16)], fill=(0, 0, 0, 0))


@icon("sparkles")
def _(d, s):
    def star(cx, cy, r):
        pts = []
        for k in range(8):
            a = math.pi / 4 * k - math.pi / 2
            rr = r if k % 2 == 0 else r * 0.28
            pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
        poly(d, s, pts)
    star(54, 70, 44)
    star(98, 30, 20)
    star(100, 100, 14)


@icon("exit")
def _(d, s):
    d.line([(s(70), s(16)), (s(28), s(16)), (s(28), s(112)), (s(70), s(112))], fill=W, width=s(LW), joint="curve")
    for p in ((70, 16), (70, 112), (28, 16), (28, 112)):
        circle(d, s, p[0], p[1], 5, fill=True)
    line(d, s, [(54, 64), (112, 64)])
    line(d, s, [(92, 44), (112, 64), (92, 84)])


@icon("people")
def _(d, s):
    circle(d, s, 46, 42, 18, fill=True)
    d.chord([s(14), s(66), s(78), s(130)], 180, 360, fill=W)
    circle(d, s, 88, 46, 14, fill=True)
    d.chord([s(68), s(68), s(116), s(116)], 180, 360, fill=W)


@icon("clock")
def _(d, s):
    circle(d, s, 64, 64, 48)
    line(d, s, [(64, 36), (64, 64), (84, 76)])


@icon("signal")
def _(d, s):
    for i, h in enumerate((24, 44, 64, 84)):
        x = 18 + i * 26
        rrect(d, s, (x, 106 - h, x + 16, 106), 5, fill=True)


@icon("checklist")
def _(d, s):
    for i in range(3):
        y = 26 + i * 38
        line(d, s, [(14, y), (22, y + 8), (36, y - 8)], 8)
        line(d, s, [(52, y), (114, y)], 9)


@icon("ballot")
def _(d, s):
    rrect(d, s, (18, 54, 110, 112), 12)
    rrect(d, s, (40, 12, 88, 66), 6, fill=True)
    d.line([(s(50), s(40)), (s(60), s(50)), (s(78), s(28))], fill=(0, 0, 0, 0), width=s(8), joint="curve")
    line(d, s, [(32, 76), (96, 76)], 8)


@icon("hourglass")
def _(d, s):
    line(d, s, [(30, 16), (98, 16)])
    line(d, s, [(30, 112), (98, 112)])
    d.line([(s(36), s(18)), (s(36), s(36)), (s(64), s(64)), (s(36), s(92)), (s(36), s(110))], fill=W, width=s(9), joint="curve")
    d.line([(s(92), s(18)), (s(92), s(36)), (s(64), s(64)), (s(92), s(92)), (s(92), s(110))], fill=W, width=s(9), joint="curve")
    poly(d, s, [(46, 100), (64, 82), (82, 100)])


@icon("gift")
def _(d, s):
    rrect(d, s, (18, 44, 110, 66), 6, fill=True)
    rrect(d, s, (26, 70, 102, 114), 8, fill=True)
    d.rectangle([s(58), s(40), s(70), s(116)], fill=(0, 0, 0, 0))
    d.arc([s(30), s(16), s(64), s(48)], 180, 30, fill=W, width=s(8))
    d.arc([s(64), s(16), s(98), s(48)], 150, 0, fill=W, width=s(8))


@icon("shirt")
def _(d, s):
    poly(d, s, [(42, 16), (54, 16), (64, 28), (74, 16), (86, 16), (118, 40), (104, 62), (92, 54), (92, 112), (36, 112), (36, 54), (24, 62), (10, 40)])


@icon("globe")
def _(d, s):
    circle(d, s, 64, 64, 48)
    d.ellipse([s(44), s(16), s(84), s(112)], outline=W, width=s(8))
    line(d, s, [(18, 50), (110, 50)], 7)
    line(d, s, [(18, 78), (110, 78)], 7)


@icon("layout")
def _(d, s):
    rrect(d, s, (14, 14, 58, 58), 10, fill=True)
    rrect(d, s, (70, 14, 114, 40), 8, fill=True)
    rrect(d, s, (70, 52, 114, 114), 10, fill=True)
    rrect(d, s, (14, 70, 58, 114), 10, fill=True)


@icon("helmet")
def _(d, s):
    d.chord([s(16), s(14), s(112), s(112)], 180, 360, fill=W)
    rrect(d, s, (16, 56, 112, 78), 4, fill=True)
    rrect(d, s, (16, 74, 40, 108), 6, fill=True)
    rrect(d, s, (88, 74, 112, 108), 6, fill=True)


@icon("chestplate")
def _(d, s):
    poly(d, s, [(14, 20), (44, 14), (64, 40), (84, 14), (114, 20), (114, 60), (98, 60), (98, 112), (30, 112), (30, 60), (14, 60)])
    clear = (0, 0, 0, 0)
    d.line([(s(64), s(52)), (s(64), s(104))], fill=clear, width=s(6))
    d.line([(s(40), s(76)), (s(88), s(76))], fill=clear, width=s(6))


@icon("palette")
def _(d, s):
    d.ellipse([s(10), s(14), s(118), s(114)], fill=W)
    clear = (0, 0, 0, 0)
    for x, y in ((38, 44), (64, 32), (90, 44), (96, 70)):
        d.ellipse([s(x - 9), s(y - 9), s(x + 9), s(y + 9)], fill=clear)
    d.ellipse([s(44), s(74), s(72), s(102)], fill=clear)


@icon("leggings")
def _(d, s):
    rrect(d, s, (26, 14, 102, 38), 4, fill=True)
    poly(d, s, [(26, 34), (60, 34), (58, 114), (32, 114)])
    poly(d, s, [(68, 34), (102, 34), (96, 114), (70, 114)])


@icon("boots")
def _(d, s):
    for ox in (6, 66):
        rrect(d, s, (ox + 4, 18, ox + 30, 90), 4, fill=True)
        rrect(d, s, (ox, 76, ox + 54, 108), 10, fill=True)
        rrect(d, s, (ox, 18, ox + 34, 30), 4, fill=True)


@icon("swords")
def _(d, s):
    line(d, s, [(22, 22), (96, 96)], 11)
    line(d, s, [(106, 22), (32, 96)], 11)
    line(d, s, [(84, 108), (108, 84)], 9)
    line(d, s, [(20, 84), (44, 108)], 9)


@icon("skull")
def _(d, s):
    d.ellipse([s(18), s(12), s(110), s(96)], fill=W)
    rrect(d, s, (36, 80, 92, 114), 8, fill=True)
    clear = (0, 0, 0, 0)
    d.ellipse([s(34), s(44), s(58), s(68)], fill=clear)
    d.ellipse([s(70), s(44), s(94), s(68)], fill=clear)
    d.polygon([(s(64), s(72)), (s(56), s(86)), (s(72), s(86))], fill=clear)
    d.rectangle([s(54), s(98), s(58), s(116)], fill=clear)
    d.rectangle([s(70), s(98), s(74), s(116)], fill=clear)


@icon("pickaxe")
def _(d, s):
    d.arc([s(14), s(10), s(114), s(90)], 200, 340, fill=W, width=s(12))
    line(d, s, [(64, 22), (64, 116)], 11)


@icon("steps")
def _(d, s):
    d.ellipse([s(18), s(48), s(50), s(96)], fill=W)
    d.ellipse([s(24), s(100), s(46), s(120)], fill=W)
    d.ellipse([s(70), s(12), s(102), s(60)], fill=W)
    d.ellipse([s(76), s(64), s(98), s(84)], fill=W)


@icon("melon")
def _(d, s):
    d.pieslice([s(10), s(-30), s(118), s(104)], 0, 180, fill=W)
    clear = (0, 0, 0, 0)
    for x, y in ((40, 52), (64, 60), (88, 52), (52, 76), (76, 76)):
        d.ellipse([s(x - 5), s(y - 7), s(x + 5), s(y + 7)], fill=clear)
@icon("bolt")
def _(d, s):
    poly(d, s, [(74, 8), (24, 72), (60, 72), (50, 120), (104, 52), (68, 52)])


@icon("heart")
def _(d, s):
    d.ellipse([s(10), s(18), s(66), s(74)], fill=W)
    d.ellipse([s(62), s(18), s(118), s(74)], fill=W)
    poly(d, s, [(13, 56), (64, 114), (115, 56), (64, 40)])


@icon("user")
def _(d, s):
    circle(d, s, 64, 40, 24, fill=True)
    d.chord([s(18), s(72), s(110), s(160)], 180, 360, fill=W)


@icon("scroll")
def _(d, s):
    rrect(d, s, (24, 14, 104, 114), 12)
    for y in (42, 62, 82):
        line(d, s, [(44, y), (84, y)], 8)


@icon("list")
def _(d, s):
    rrect(d, s, (14, 14, 114, 114), 16)
    for y in (44, 64, 84):
        circle(d, s, 38, y, 5, fill=True)
        line(d, s, [(54, y), (92, y)], 8)
print("icons ok")
