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
