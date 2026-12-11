"""Генерирует текстуры интерфейса мода (запускать из client-mod/: python3 tools/gen_assets.py).
Всё рисуется с суперсэмплингом, чтобы края были гладкими; в игре текстуры фильтруются линейно (blur: true)."""
import json, math, os
from PIL import Image, ImageDraw, ImageFilter

OUT = "src/main/resources/assets/arbuzik-client/textures/gui"
os.makedirs(OUT, exist_ok=True)
SS = 4  # суперсэмплинг


def save(img, name, blur=True):
    img.save(f"{OUT}/{name}.png")
    with open(f"{OUT}/{name}.png.mcmeta", "w") as f:
        json.dump({"texture": {"blur": blur, "clamp": True}}, f)


def aa(size, draw_fn):
    big = Image.new("RGBA", (size * SS, size * SS), (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(big), SS)
    return big.resize((size, size), Image.LANCZOS)


# Скруглённый прямоугольник: углы радиусом 64 px, 9-slice в коде (угол = 64 px текстуры).
def rr(d, s):
    d.rounded_rectangle([0, 0, 130 * s - 1, 130 * s - 1], radius=64 * s, fill=(255, 255, 255, 255))
save(aa(130, rr), "rr")

# Мягкая тень: размытый прямоугольник. Угол 9-slice = 96 px (из них ~48 px размытия снаружи).
sh = Image.new("L", (194, 194), 0)
ImageDraw.Draw(sh).rounded_rectangle([48, 48, 145, 145], radius=24, fill=255)
sh = sh.filter(ImageFilter.GaussianBlur(16))
shadow = Image.new("RGBA", sh.size, (255, 255, 255, 0))
shadow.putalpha(sh)
save(shadow, "shadow")

# Круг и кольцо
save(aa(128, lambda d, s: d.ellipse([0, 0, 128 * s - 1, 128 * s - 1], fill=(255, 255, 255, 255))), "circle")
save(aa(128, lambda d, s: d.ellipse([4 * s, 4 * s, 124 * s, 124 * s], outline=(255, 255, 255, 255), width=5 * s)), "ring")

# Радиальное свечение (для фона и подсветок)
g = Image.new("L", (256, 256), 0)
px = g.load()
for y in range(256):
    for x in range(256):
        r = math.hypot(x - 127.5, y - 127.5) / 128
        px[x, y] = int(255 * max(0.0, 1 - r) ** 2.2)
glow = Image.new("RGBA", g.size, (255, 255, 255, 0))
glow.putalpha(g)
save(glow, "glow")

# Значок «играть» (скруглённый треугольник)
def play(d, s):
    pts = [(30 * s, 18 * s), (106 * s, 64 * s), (30 * s, 110 * s)]
    d.polygon(pts, fill=(255, 255, 255, 255))
    for p in pts:
        d.ellipse([p[0] - 8 * s, p[1] - 8 * s, p[0] + 8 * s, p[1] + 8 * s], fill=(255, 255, 255, 255))
save(aa(128, play), "play")

# Ромбик-разделитель
save(aa(64, lambda d, s: d.polygon([(32 * s, 4 * s), (60 * s, 32 * s), (32 * s, 60 * s), (4 * s, 32 * s)], outline=(255, 255, 255, 255), width=5 * s)), "diamond")

# Арбузная семечка (частицы фона)
def seed(d, s):
    d.ellipse([20 * s, 8 * s, 44 * s, 56 * s], fill=(255, 255, 255, 255))
    d.polygon([(22 * s, 26 * s), (32 * s, 2 * s), (42 * s, 26 * s)], fill=(255, 255, 255, 255))
save(aa(64, seed), "seed")

# Снежинка-искорка
def spark(d, s):
    c = 32 * s
    for a in range(0, 180, 45):
        dx, dy = math.cos(math.radians(a)) * 28 * s, math.sin(math.radians(a)) * 28 * s
        d.line([(c - dx, c - dy), (c + dx, c + dy)], fill=(255, 255, 255, 255), width=5 * s)
    d.ellipse([c - 7 * s, c - 7 * s, c + 7 * s, c + 7 * s], fill=(255, 255, 255, 255))
save(aa(64, spark), "spark")

# Стрелка «>»
save(aa(64, lambda d, s: d.line([(22 * s, 12 * s), (42 * s, 32 * s), (22 * s, 52 * s)], fill=(255, 255, 255, 255), width=8 * s, joint="curve")), "chevron")

# Галочка
save(aa(64, lambda d, s: d.line([(12 * s, 34 * s), (26 * s, 48 * s), (52 * s, 18 * s)], fill=(255, 255, 255, 255), width=8 * s, joint="curve")), "check")


# Логотип: долька арбуза с ручкой-«сумочкой» (как на иконке лаунчера), прозрачный фон
def logo(d, s):
    W = 256 * s
    cx, cy = W / 2, 112 * s
    R = 112 * s
    # ручка
    d.arc([cx - 70 * s, cy - 70 * s, cx + 70 * s, cy + 70 * s], 180, 360, fill=(214, 178, 122, 255), width=8 * s)
    d.ellipse([cx - 12 * s, cy - 82 * s, cx + 12 * s, cy - 58 * s], fill=(255, 214, 138, 255))
    # корка, белая прослойка, мякоть
    d.pieslice([cx - R, cy - R, cx + R, cy + R], 0, 180, fill=(63, 168, 102, 255))
    r2 = R - 16 * s
    d.pieslice([cx - r2, cy - r2, cx + r2, cy + r2], 0, 180, fill=(246, 236, 214, 255))
    r3 = r2 - 12 * s
    d.pieslice([cx - r3, cy - r3, cx + r3, cy + r3], 0, 180, fill=(255, 90, 110, 255))
    # блик на мякоти
    d.chord([cx - r3, cy - r3, cx + r3, cy + r3], 0, 180, fill=None)
    # семечки
    for (sx, sy) in [(-46, 24), (-14, 18), (20, 26), (50, 22), (-28, 54), (8, 58), (36, 52), (-4, 82)]:
        x, y = cx + sx * s, cy + sy * s
        d.ellipse([x - 7 * s, y - 10 * s, x + 7 * s, y + 10 * s], fill=(35, 22, 30, 255))
    # верхняя кромка мякоти — светлая полоска
    d.line([(cx - r3, cy), (cx + r3, cy)], fill=(255, 140, 150, 255), width=4 * s)
    # новогодняя шапка на ручке-«сумочке»: красный колпак набок, белая опушка и помпон
    P = lambda x, y: (cx + x * s, y * s)
    d.polygon([P(-62, 62), P(-40, 30), P(-4, 12), P(38, 10), P(78, 26), P(96, 52), P(70, 38), P(40, 34), P(54, 60)],
              fill=(214, 40, 56, 255))
    d.polygon([P(-40, 30), P(-4, 12), P(38, 10), P(20, 24), P(-20, 36)], fill=(240, 72, 86, 255))  # блик
    d.rounded_rectangle([cx - 70 * s, 54 * s, cx + 62 * s, 76 * s], radius=11 * s, fill=(250, 246, 240, 255))
    d.ellipse([cx + 84 * s, 42 * s, cx + 112 * s, 70 * s], fill=(250, 246, 240, 255))
save(aa(256, logo), "logo")

# Контуры скруглённых прямоугольников (9-slice, угол 64 px как у rr). Толщина линии в игре = stroke * r / 64,
# поэтому несколько текстур: код выбирает ближайшую к нужной толщине.
for stroke in (2, 3, 4, 6, 8, 12):
    def line(d, s, st=stroke):
        d.rounded_rectangle([0, 0, 130 * s - 1, 130 * s - 1], radius=64 * s, outline=(255, 255, 255, 255), width=st * s)
    save(aa(130, line), f"rrline{stroke}")

# Пунктирное кольцо (подиум под игроком)
def dashed(d, s):
    c = 128 * s
    for i in range(36):
        a0 = i * 10
        d.arc([6 * s, 6 * s, 250 * s, 250 * s], a0, a0 + 5, fill=(255, 255, 255, 255), width=5 * s)
save(aa(256, dashed), "dashring")

# Четырёхлучевая искра (блики на кнопках и всплеск у логотипа)
def star4(d, s):
    c = 32 * s
    pts = []
    for k in range(8):
        ang = math.pi / 4 * k - math.pi / 2
        r = (30 if k % 2 == 0 else 7) * s
        pts.append((c + math.cos(ang) * r, c + math.sin(ang) * r))
    d.polygon(pts, fill=(255, 255, 255, 255))
save(aa(64, star4), "star4")
print("ok")


# Шрифты сайта (Unbounded — заголовки, Nunito — текст) в лестнице размеров.
# Глифы TTF в Minecraft фильтруются «ближайшим соседом», поэтому код выбирает размер,
# совпадающий с реальными пикселями экрана, — тогда текст чёткий при любом разрешении.
FONT_DIR = "src/main/resources/assets/arbuzik-client/font"
SIZES = [10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 44, 48, 52, 56, 60, 64, 72, 80, 88, 96]
for fam, prefix in (("nunito", "n"), ("unbounded", "u")):
    for size in SIZES:
        providers = [
            {"type": "ttf", "file": f"arbuzik-client:{fam}-latin.ttf", "size": size, "oversample": 1.0},
            {"type": "ttf", "file": f"arbuzik-client:{fam}-cyrillic.ttf", "size": size, "oversample": 1.0},
            {"type": "reference", "id": "minecraft:default"},
        ]
        with open(f"{FONT_DIR}/{prefix}{size}.json", "w") as f:
            json.dump({"providers": providers}, f, indent=1)
