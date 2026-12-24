"""Рисует пиксельные сцены для окна заданий: фон карточек (120×90) и дворик Деда Арбузыча (110×270).

Запуск из client-mod/:  python3 tools/gen_quest_scenes.py
Результат: src/main/resources/assets/arbuzik-client/textures/gui/quests/*.png
Имена сцен — то, что пишут в поле scene файла quests.yml плагина ArbuzikLand_Quests.
"""
import math
import os
import random

from PIL import Image, ImageDraw

OUT = "src/main/resources/assets/arbuzik-client/textures/gui/quests"
W, H = 120, 90
BAYER = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


class Scene:
    def __init__(self, sky, w=W, h=H, seed=1, bands=9):
        self.w, self.h = w, h
        self.im = Image.new("RGB", (w, h))
        self.d = ImageDraw.Draw(self.im)
        self.r = random.Random(seed)
        stops = [rgb(c) for c in sky]
        for y in range(h):
            for x in range(w):
                t = y / (h - 1) * bands
                t = min(bands, math.floor(t) + (1 if (t % 1) * 16 > BAYER[y % 4][x % 4] + 0.5 else 0)) / bands
                k = t * (len(stops) - 1)
                i = min(int(k), len(stops) - 2)
                self.im.putpixel((x, y), mix(stops[i], stops[i + 1], k - i))

    def ridge(self, base, amp, color, top=None, step=1, seed=0, depth=3):
        """Холмы или горы; top — цвет кромки. Возвращает высоту в каждой точке."""
        r = random.Random(seed)
        ph = [r.uniform(0, 6.28) for _ in range(3)]
        ys = []
        for x in range(self.w):
            q = x // step * step
            n = math.sin(q / 17 + ph[0]) * 0.5 + math.sin(q / 9 + ph[1]) * 0.3 + math.sin(q / 4.5 + ph[2]) * 0.2
            y = int(base - amp * n)
            ys.append(y)
            self.d.line([x, y, x, self.h], fill=rgb(color))
            if top:
                self.d.line([x, y, x, y + depth - 1], fill=rgb(top))
        return ys

    def speckle(self, box, colors, n, size=(2, 1)):
        for _ in range(n):
            x, y = self.r.randrange(box[0], box[2]), self.r.randrange(box[1], box[3])
            self.d.rectangle([x, y, x + size[0] - 1, y + size[1] - 1], fill=rgb(self.r.choice(colors)))

    def stars(self, n, bottom):
        for _ in range(n):
            x, y = self.r.randrange(self.w), self.r.randrange(bottom)
            self.im.putpixel((x, y), rgb(self.r.choice(["fff6dc", "b9c6f2", "8593cc"])))

    def disc(self, cx, cy, rad, color, halo=None):
        if halo:
            for k in (3, 2, 1):
                self.blend_disc(cx, cy, rad + k * 4, halo, 0.10)
        self.d.ellipse([cx - rad, cy - rad, cx + rad, cy + rad], fill=rgb(color))

    def blend_disc(self, cx, cy, rad, color, a):
        for y in range(max(0, int(cy - rad)), min(self.h, int(cy + rad) + 1)):
            for x in range(max(0, int(cx - rad)), min(self.w, int(cx + rad) + 1)):
                if (x - cx) ** 2 + (y - cy) ** 2 <= rad * rad:
                    self.im.putpixel((x, y), mix(self.im.getpixel((x, y)), rgb(color), a))

    def cloud(self, x, y, s, color, shade):
        for dx, dy, w in ((0, 0, 18), (4, -3, 9), (9, -2, 6)):
            self.d.rectangle([x + dx * s, y + dy * s, x + (dx + w) * s, y + 3 * s], fill=rgb(color))
        self.d.rectangle([x, y + 3 * s, x + 18 * s, y + 3 * s + 1], fill=rgb(shade))

    def tree(self, x, y, s, leaf, light, dark, trunk="5b3d2a"):
        """Лиственное дерево в стиле Minecraft: ствол и кубы листвы."""
        self.d.rectangle([x - s // 4, y - s, x + s // 4, y], fill=rgb(trunk))
        self.d.line([x + s // 4, y - s, x + s // 4, y], fill=mix(rgb(trunk), (0, 0, 0), 0.3))
        for w, y0, y1 in ((s, y - 2 * s, y - s), (s * 2 // 3, y - 2 * s - s // 2, y - 2 * s)):
            self.d.rectangle([x - w, y0, x + w, y1], fill=rgb(leaf))
            self.d.line([x - w, y0, x + w, y0], fill=rgb(light))
            self.d.rectangle([x - w, y1 - 1, x + w, y1], fill=rgb(dark))
            for _ in range(w):
                px, py = self.r.randrange(x - w, x + w), self.r.randrange(y0 + 1, max(y0 + 2, y1 - 1))
                self.d.rectangle([px, py, px + 1, py], fill=rgb(self.r.choice([light, dark])))

    def spruce(self, x, y, s, leaf, dark, snow=None):
        self.d.rectangle([x - 1, y - 4, x + 1, y], fill=rgb("4a3226"))
        for i in range(4):
            w, top = s - i * s // 5, y - 3 - (i + 1) * s * 2 // 5
            for k in range(s // 2 + 1):
                ww = max(1, w * (k + 1) // (s // 2 + 1))
                self.d.line([x - ww, top + k, x + ww, top + k], fill=rgb(leaf))
            self.d.line([x - w, top + s // 2, x + w, top + s // 2], fill=rgb(dark))
            if snow:
                self.d.line([x - w // 2, top + 1, x + w // 2 - 1, top + 1], fill=rgb(snow))
                self.d.line([x - w + 1, top + s // 2 - 1, x - w // 3, top + s // 2 - 1], fill=rgb(snow))

    def house(self, x, y, w, h, wall, beam, roof, snow=None, windows=True):
        self.d.rectangle([x, y - h, x + w, y], fill=rgb(wall))
        for bx in (x, x + w):
            self.d.rectangle([bx - 1, y - h, bx + 1, y], fill=rgb(beam))
        for i in range(w // 2 + 4):
            self.d.line([x - 4 + i, y - h - i * 2 // 3, x + w + 4 - i, y - h - i * 2 // 3], fill=rgb(roof))
            if snow:
                for sx in (x - 4 + i, x + w + 4 - i):
                    self.d.rectangle([sx - 1, y - h - i * 2 // 3 - 2, sx + 1, y - h - i * 2 // 3 - 1], fill=rgb(snow))
        if not windows:
            return
        ww = max(4, w // 5)
        for wx in (x + w // 5, x + w - w // 5 - ww):
            wy = y - h * 2 // 3
            self.blend_disc(wx + ww // 2, wy + ww // 2, ww * 2, "ffb84d", 0.18)
            self.d.rectangle([wx - 1, wy - 1, wx + ww + 1, wy + ww + 1], fill=rgb(beam))
            self.d.rectangle([wx, wy, wx + ww, wy + ww], fill=rgb("ffcf6e"))
            self.d.line([wx + ww // 2, wy, wx + ww // 2, wy + ww], fill=rgb(beam))

    def melon(self, x, y, s):
        self.d.rectangle([x, y - s, x + s, y], fill=rgb("5fae3c"))
        for i in range(1, s, 3):
            self.d.line([x + i, y - s, x + i, y], fill=rgb("35752b"))
        self.d.line([x, y - s, x + s, y - s], fill=rgb("93d65a"))
        self.d.line([x, y, x + s, y], fill=rgb("28591f"))

    def flakes(self, n):
        for _ in range(n):
            x, y = self.r.randrange(self.w), self.r.randrange(self.h)
            s = self.r.choice([0, 0, 1])
            self.d.rectangle([x, y, x + s, y + s], fill=rgb("ffffff" if s else "d5e4ff"))

    def save(self, name):
        self.im.save(os.path.join(OUT, name + ".png"))


def field():
    s = Scene(["5aa9e6", "a8dcf5", "ffeec2"], seed=2)
    s.disc(96, 18, 7, "fff3b0", "fff3b0")
    s.cloud(10, 16, 1, "ffffff", "d6e9f7")
    s.cloud(52, 27, 1, "ffffff", "d6e9f7")
    s.ridge(50, 7, "7cb86a", "93cc7a", 3, 4)
    s.ridge(58, 4, "5d9e4c", "74b75d", 2, 9)
    s.tree(12, 62, 8, "3f8a3c", "5fae4c", "2d6b30")
    s.tree(108, 60, 7, "3f8a3c", "5fae4c", "2d6b30")
    for i, y in enumerate((64, 70, 77, 85)):
        s.d.rectangle([0, y, W, y + 3 + i], fill=rgb("6b4226"))
        s.d.line([0, y, W, y], fill=rgb("8a5a35"))
        step = 5 + i
        for x in range(-2 + i * 2, W, step):
            g = 4 + i * 2
            s.d.line([x, y - g, x, y], fill=rgb("d9a93a"))
            s.d.line([x + 1, y - g + 1, x + 1, y], fill=rgb("b5832a"))
            s.d.rectangle([x, y - g - 1, x + 1, y - g + 1], fill=rgb("f5d565"))
    s.melon(6, 88, 11)
    s.melon(102, 88, 13)
    s.save("field")


def forest():
    s = Scene(["8fd3e8", "c9efd9", "f3f7c6"], seed=3)
    for x in range(4, W, 13):
        s.tree(x, 58 + x % 5, 7, "8cc79a", "a5d9ae", "77b388", "7d9a86")
    for x in range(-2, W + 8, 22):
        s.tree(x, 68 + x % 4, 11, "4f9a55", "6fb868", "387a45", "5f4a38")
    s.ridge(70, 2, "4b8b3f", "6cb052", 2, 3)
    for x, sz in ((6, 17), (114, 18)):
        s.tree(x, 88, sz, "2f7a3b", "4f9e4a", "1f5a2e")
    s.speckle((0, 74, W, H), ["6cb052", "3c7534", "82c862"], 90)
    for x, y, c in ((32, 82, "ff6b7e"), (46, 78, "ffd35a"), (76, 84, "ffffff"), (88, 79, "ff6b7e"), (62, 87, "ffd35a")):
        s.d.line([x, y, x, y + 3], fill=rgb("2f6b2c"))
        s.d.rectangle([x - 1, y - 1, x + 1, y], fill=rgb(c))
    s.save("forest")


def cave():
    s = Scene(["17131f", "2b2636", "1b1724"], seed=4)
    # каменные блоки 10×10 стенами и потолком, в середине — пещера
    for by in range(0, H, 10):
        for bx in range(0, W, 10):
            cx, cy = (bx + 5 - 60) / 48, (by + 5 - 48) / 34
            dist = cx * cx + cy * cy
            if dist < 0.85:
                continue
            k = min(1, (dist - 0.85) / 1.6)
            base = mix(rgb("6c6779"), rgb("37323f"), k)
            s.d.rectangle([bx, by, bx + 9, by + 9], fill=base)
            s.d.line([bx, by, bx + 9, by], fill=mix(base, (255, 255, 255), 0.13))
            s.d.line([bx, by + 9, bx + 9, by + 9], fill=mix(base, (0, 0, 0), 0.28))
            s.d.line([bx + 9, by, bx + 9, by + 9], fill=mix(base, (0, 0, 0), 0.18))
            for _ in range(5):
                x, y = bx + s.r.randrange(8), by + 1 + s.r.randrange(7)
                s.d.rectangle([x, y, x + 1, y], fill=mix(base, (0, 0, 0) if s.r.random() < .6 else (255, 255, 255), 0.15))
    for bx, by, c in ((10, 20, "6ff2ea"), (100, 60, "6ff2ea"), (0, 60, "ffcf5a"), (110, 10, "ffcf5a"), (20, 80, "ff5a5a"),
                      (90, 80, "e8b99a"), (30, 0, "e8b99a"), (80, 0, "5fe08a")):
        for dx, dy, w in ((2, 2, 2), (5, 4, 3), (2, 6, 2), (6, 7, 1)):
            s.d.rectangle([bx + dx, by + dy, bx + dx + w - 1, by + dy + 1], fill=rgb(c))
            s.im.putpixel((bx + dx, by + dy), mix(rgb(c), (255, 255, 255), 0.6))
    for x, y in ((25, 47), (95, 47)):
        for k, a in ((20, .10), (14, .12), (8, .18)):
            s.blend_disc(x, y - 3, k, "ff9d3c", a)
        s.d.rectangle([x, y, x + 1, y + 6], fill=rgb("8a5a35"))
        s.d.rectangle([x, y - 2, x + 1, y - 1], fill=rgb("fff0a0"))
    s.save("cave")


def night():
    s = Scene(["0d1030", "1f2558", "4a3a78"], seed=5)
    s.stars(70, 52)
    s.disc(92, 18, 9, "f4f0dc", "aab4ff")
    s.d.rectangle([88, 14, 91, 16], fill=rgb("d8d2bd"))
    s.d.rectangle([94, 20, 96, 22], fill=rgb("d8d2bd"))
    s.ridge(54, 7, "262a5c", "30366e", 3, 7)
    for x in range(3, W, 11):
        s.spruce(x, 66 + x % 3, 7, "1d2450", "151a3d")
    s.ridge(66, 3, "233a3c", "31524c", 2, 5)
    for x, y in ((14, 80), (30, 76), (90, 77), (106, 82)):
        s.d.rectangle([x - 4, y - 9, x + 4, y], fill=rgb("5d6480"))
        s.d.rectangle([x - 3, y - 11, x + 3, y - 10], fill=rgb("5d6480"))
        s.d.line([x - 3, y - 11, x + 3, y - 11], fill=rgb("8890ad"))
        s.d.line([x + 4, y - 9, x + 4, y], fill=rgb("40465f"))
        s.d.line([x - 1, y - 8, x - 1, y - 4], fill=rgb("40465f"))
        s.d.line([x - 2, y - 7, x, y - 7], fill=rgb("40465f"))
    s.speckle((0, 72, W, H), ["31524c", "1a2c30", "3d6558"], 70)
    s.save("night")


def water():
    s = Scene(["ff9e7a", "ffc98a", "ffe9b8"], seed=6)
    s.disc(60, 42, 11, "fff4cf", "fff0b0")
    s.cloud(8, 14, 1, "ffd9c0", "f2ab95")
    s.cloud(86, 22, 1, "ffd9c0", "f2ab95")
    s.ridge(42, 5, "a5688a", "b87a96", 3, 3)
    top, bot = rgb("4aa3c7"), rgb("1d4f86")
    for y in range(46, H):
        s.d.line([0, y, W, y], fill=mix(top, bot, (y - 46) / (H - 46)))
    for y in range(47, H, 3):
        w = max(2, 13 - (y - 46) // 5)
        s.d.rectangle([60 - w + s.r.randrange(-2, 3), y, 60 + w + s.r.randrange(-2, 3), y], fill=rgb("ffe2a6"))
    for _ in range(46):
        x, y = s.r.randrange(W), s.r.randrange(48, H)
        s.d.line([x, y, x + 3 + (y - 46) // 9, y], fill=rgb(s.r.choice(["7cc8dc", "2f6fa3"])))
    s.d.rectangle([0, 76, 30, 79], fill=rgb("8a5a35"))
    s.d.line([0, 76, 30, 76], fill=rgb("b57d4b"))
    for x in (5, 16, 27):
        s.d.rectangle([x, 72, x + 2, 89], fill=rgb("6b4226"))
        s.d.line([x, 72, x + 2, 72], fill=rgb("b57d4b"))
    for x in (98, 103, 107, 112, 116):
        h = 16 + x % 9
        s.d.line([x, 89 - h, x, 89], fill=rgb("3c7a3a"))
        s.d.rectangle([x - 1, 89 - h - 5, x + 1, 89 - h], fill=rgb("6b3f22"))
    s.save("water")


def village():
    s = Scene(["6db7ea", "b5e2f5", "ffe9c4"], seed=7)
    s.cloud(14, 14, 1, "ffffff", "d6e9f7")
    s.cloud(82, 20, 1, "ffffff", "d6e9f7")
    s.ridge(52, 5, "86bf74", "9bd086", 3, 8)
    s.house(44, 62, 30, 15, "d9c3a0", "6b4a30", "9c4a3a")
    s.ridge(62, 1, "5f9f4c", "7cbc5e", 3, 2)
    s.house(4, 74, 32, 20, "e4d0ae", "5b3d2a", "b05540")
    s.house(84, 74, 32, 20, "e4d0ae", "5b3d2a", "4e7fa6")
    for y in range(64, H):
        w = 7 + (y - 62) * 2 // 3
        s.d.line([60 - w, y, 60 + w, y], fill=rgb("c9a76b"))
    s.speckle((44, 74, 76, H), ["b08f56", "dcbd84"], 40)
    s.speckle((0, 78, 34, H), ["7cbc5e", "4c873c"], 25)
    s.speckle((86, 78, W, H), ["7cbc5e", "4c873c"], 25)
    s.save("village")


def snow():
    s = Scene(["2b3f78", "6a86c4", "f0c8d8"], seed=8)
    s.stars(28, 26)
    s.ridge(44, 11, "7f98cc", "f4f8ff", 2, 4, 5)
    for x in range(4, W, 12):
        s.spruce(x, 62 + x % 4, 8, "3b6a78", "2b4f60", "eaf3ff")
    s.ridge(63, 2, "d3e2f7", "ffffff", 2, 6)
    s.house(76, 74, 30, 15, "8a5f42", "4a3226", "6e3b34", "ffffff")
    s.spruce(16, 82, 17, "2c6350", "1e4a3e", "ffffff")
    for x, y, c in ((12, 72, "ff5a6e"), (20, 66, "ffc46b"), (15, 60, "7fc8ff"), (22, 75, "5fd08a"), (10, 78, "ffc46b"), (17, 53, "ff5a6e")):
        s.d.rectangle([x, y, x + 1, y + 1], fill=rgb(c))
    s.speckle((0, 72, W, H), ["ffffff", "b9cdee"], 60, (3, 1))
    s.flakes(60)
    s.save("snow")


def nether():
    s = Scene(["2a0a12", "6b1a1c", "c2401f"], seed=9)
    s.ridge(48, 10, "4a1218", "64181d", 4, 3)
    r = random.Random(3)
    for x in range(0, W, 5):
        h = 8 + int(8 * abs(math.sin(x / 11))) + r.randrange(5)
        s.d.rectangle([x, 0, x + 4, h], fill=rgb("3a0d14"))
        s.d.rectangle([x, h - 1, x + 4, h], fill=rgb("551419"))
        if x in (25, 30, 90, 95):
            s.d.rectangle([x, h, x + 4, h + 4], fill=rgb("ffb84d"))
            s.d.rectangle([x + 1, h + 1, x + 2, h + 2], fill=rgb("fff0a8"))
    s.d.rectangle([16, 40, 19, 70], fill=rgb("ff8a2a"))
    s.d.rectangle([17, 40, 17, 70], fill=rgb("ffd35a"))
    for y in range(66, H):
        s.d.line([0, y, W, y], fill=mix(rgb("ffa030"), rgb("d8401a"), (y - 66) / 24))
    s.speckle((0, 67, W, H), ["ffd35a", "ff7a24", "b82f14"], 80, (5, 1))
    s.d.rectangle([34, 74, 86, 89], fill=rgb("5a171c"))
    s.d.rectangle([28, 80, 92, 89], fill=rgb("48121a"))
    s.d.line([34, 74, 86, 74], fill=rgb("8a2a2a"))
    s.speckle((36, 76, 84, 88), ["701f22", "360c13"], 34)
    for _ in range(26):
        s.im.putpixel((s.r.randrange(W), s.r.randrange(20, 70)), rgb("ffb84d"))
    s.save("nether")


def road():
    s = Scene(["ffb58a", "ffd9a8", "fff2cf"], seed=10)
    s.disc(30, 26, 8, "fff7da", "fff0b0")
    s.ridge(44, 13, "b08fb8", "e9d9ee", 2, 11, 4)
    s.ridge(54, 6, "7fae78", "98c48a", 3, 6)
    s.ridge(62, 3, "639a52", "7eb866", 2, 1)
    for y in range(62, H):
        t = (y - 62) / 28
        c, w = 74 - 22 * t + 9 * math.sin(t * 5), 3 + 17 * t
        s.d.line([c - w, y, c + w, y], fill=rgb("d9b678"))
        s.d.line([c - w, y, c - w + 1 + t * 2, y], fill=rgb("b8925a"))
    s.speckle((0, 66, 36, H), ["7eb866", "4d8042"], 40)
    s.speckle((86, 66, W, H), ["7eb866", "4d8042"], 40)
    s.tree(106, 74, 10, "4f9148", "74b45c", "386f38")
    s.d.rectangle([17, 64, 19, 84], fill=rgb("6b4226"))
    s.d.rectangle([9, 65, 28, 72], fill=rgb("a8713f"))
    s.d.line([9, 65, 28, 65], fill=rgb("cf9558"))
    s.d.polygon([(28, 65), (32, 68), (28, 72)], fill=rgb("a8713f"))
    s.d.line([12, 68, 25, 68], fill=rgb("5b3820"))
    s.save("road")


def yard():
    """Дворик Деда: ночь, снег, избушка с гирляндой, ёлка и арбузы под ногами."""
    s = Scene(["0f1538", "2a3a78", "6d6fb4", "c99bb8"], 110, 270, 11, 16)
    s.stars(120, 150)
    s.disc(84, 38, 10, "f7f2dc", "aab4ff")
    s.ridge(150, 16, "5c74b0", "e6eeff", 2, 5, 6)
    for x in range(2, 110, 13):
        s.spruce(x, 178 + x % 5, 11, "2e5568", "213f50", "dfeaff")
    s.ridge(178, 3, "b9ccec", "e8f1ff", 2, 3)
    s.house(16, 212, 78, 48, "7d543a", "4a3226", "6e3b34", "ffffff", windows=False)
    for y in range(168, 212, 6):
        s.d.line([18, y, 92, y], fill=rgb("6a4630"))
    for wx in (28, 70):
        s.blend_disc(wx + 6, 184, 17, "ffb84d", 0.22)
        s.d.rectangle([wx - 1, 177, wx + 13, 191], fill=rgb("4a3226"))
        s.d.rectangle([wx, 178, wx + 12, 190], fill=rgb("ffcf6e"))
        s.d.line([wx + 6, 178, wx + 6, 190], fill=rgb("4a3226"))
        s.d.line([wx, 184, wx + 12, 184], fill=rgb("4a3226"))
        s.d.rectangle([wx - 2, 191, wx + 14, 192], fill=rgb("ffffff"))
    cols = ["ff5a6e", "ffc46b", "5fd08a", "7fc8ff"]
    for i, x in enumerate(range(14, 98, 7)):
        y = 166 + int(3 * abs(math.sin((x - 14) / 9)))
        s.d.line([x, y, x + 6, 166 + int(3 * abs(math.sin((x - 8) / 9)))], fill=rgb("2a1a24"))
        s.blend_disc(x + 1, y + 2, 4, cols[i % 4], 0.35)
        s.d.rectangle([x, y + 1, x + 1, y + 3], fill=rgb(cols[i % 4]))
    s.ridge(214, 2, "d3e2f7", "ffffff", 2, 8)
    s.speckle((0, 220, 110, 270), ["ffffff", "b9cdee", "c6d8f3"], 110, (4, 1))
    s.spruce(10, 240, 20, "2c6350", "1e4a3e", "ffffff")
    for x, y, c in ((5, 230, 0), (14, 224, 1), (8, 216, 3), (16, 232, 2), (11, 206, 0)):
        s.d.rectangle([x, y, x + 1, y + 1], fill=rgb(cols[c]))
    s.melon(84, 246, 17)
    s.melon(96, 256, 13)
    s.melon(3, 262, 15)
    for x, y, w in ((84, 228, 17), (96, 242, 13), (3, 246, 15)):
        s.d.rectangle([x, y, x + w, y + 2], fill=rgb("ffffff"))
    s.flakes(150)
    s.save("yard")


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for draw in (field, forest, cave, night, water, village, snow, nether, road, yard):
        draw()
    print(sorted(os.listdir(OUT)))
