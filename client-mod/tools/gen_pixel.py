"""Пиксельные спрайты для TAB, скорборда и HUD (без размытия — рисуются «ступеньками», как Minecraft).
Запуск из client-mod/: python3 tools/gen_pixel.py"""
import os
from PIL import Image

OUT = "src/main/resources/assets/arbuzik-client/textures/gui/pix"
os.makedirs(OUT, exist_ok=True)

PAL = {
    ".": (0, 0, 0, 0),
    "o": (20, 44, 30, 255),     # контур листа
    "d": (47, 122, 72, 255),    # тёмный лист
    "g": (95, 208, 138, 255),   # лист
    "l": (168, 240, 196, 255),  # блик
    "s": (60, 92, 44, 255),     # стебель
    "k": (90, 52, 14, 255),     # контур золота
    "y": (255, 196, 77, 255),   # золото
    "Y": (255, 240, 180, 255),  # блик золота
    "a": (232, 154, 44, 255),   # тень золота
    "r": (255, 90, 110, 255),   # рубин
    # для пиксельных иконок меню
    "K": (28, 18, 34, 255),     # контур
    "w": (255, 246, 236, 255),  # белый
    "W": (200, 190, 205, 255),  # светло-серый
    "G": (95, 208, 138, 255),   # зелёный
    "D": (47, 140, 80, 255),    # тёмно-зелёный
    "R": (255, 90, 110, 255),   # красный
    "M": (190, 40, 70, 255),    # тёмно-красный
    "B": (120, 190, 255, 255),  # голубой
    "N": (70, 110, 190, 255),   # синий
    "P": (183, 155, 255, 255),  # сиреневый
    "O": (255, 190, 90, 255),   # оранжевый
    "C": (150, 98, 56, 255),    # коричневый
    "S": (240, 190, 150, 255),  # кожа
    "t": (70, 64, 84, 255),     # тёмно-серый
}

SPRITES = {
    # гроздь листьев для углов панелей
    "leaves": """
....oo......
...ogdo..oo.
..oglgdoogdo
..oggdddgldo
...oddsgggo.
.oo..os.oo..
oglo.os.....
ogdddso.....
.oggds......
..ooso......
....so......
.....s......
""",
    # горизонтальная лоза с листиками
    "vine": """
......oo..............oo......
.....ogdo............ogdo.....
..oo.oddo....oo......oddo.oo..
.oglo.oso...ogdo......oso.oglo
ssddsssssssssddssssssssssssddo
.oo.......so..o.....so...oo...
..........ogo.......ogo.......
...........o.........o........
""",
    # корона лучшего игрока
    "crown": """
y...y...y
yk.kYk.ky
yykyyykyy
yyyyryyyy
ayyyyyyya
kaaaaaaak
""",
    # пиксельная монетка
    "coin": """
..kkkkk..
.kyYYyyk.
kyYyyyyak
kYyykyyak
kyyykyyak
kyyykyyak
kyyyyyaak
.kyaaaak.
..kkkkk..
""",
}

# цветные иконки меню — в tools/gen_pixel_icons.py

for name, art in SPRITES.items():
    rows = [r for r in art.strip("\n").split("\n")]
    w = max(len(r) for r in rows)
    img = Image.new("RGBA", (w, len(rows)), (0, 0, 0, 0))
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            img.putpixel((x, y), PAL[c])
    img.save(f"{OUT}/{name}.png")
    print(name, img.size)

# зеркальные копии (в GUI отрицательный масштаб может отсекаться)
from PIL import ImageOps
for name in ("leaves", "vine"):
    ImageOps.mirror(Image.open(f"{OUT}/{name}.png")).save(f"{OUT}/{name}_r.png")

# снежная шапка для углов плашек (32×9) и снежное пятно для островка (16×8)
SNOW = (250, 252, 255, 255); SNOW_S = (200, 220, 245, 255); SNOW_O = (120, 140, 180, 255)
cap_top = [6, 5, 4, 3, 3, 2, 2, 2, 3, 3, 2, 1, 1, 1, 1, 2, 2, 3, 3, 2, 2, 1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 6]
drips = {5: 7, 6: 8, 13: 7, 21: 8, 22: 7, 27: 7}
cap = Image.new("RGBA", (32, 9), (0, 0, 0, 0))
for x, top in enumerate(cap_top):
    bottom = drips.get(x, 6)
    for y in range(top, bottom + 1):
        col = SNOW if y < top + 2 else SNOW_S
        if y == bottom:
            col = SNOW_O if bottom == 6 else SNOW_S
        cap.putpixel((x, y), col)
    if top - 1 >= 0:
        cap.putpixel((x, top - 1), (255, 255, 255, 120))
cap.save(f"{OUT}/snowcap.png")
patch = Image.new("RGBA", (16, 8), (0, 0, 0, 0))
from PIL import ImageDraw as _D
d = _D.Draw(patch)
d.ellipse([0, 1, 15, 7], fill=SNOW_S)
d.ellipse([1, 0, 14, 5], fill=SNOW)
patch.save(f"{OUT}/snowpatch.png")
