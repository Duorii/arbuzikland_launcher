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

ICONS = {
    "friends": """
............
.KKKK.......
KCCCCK.KKKK.
KSKSSKKOOOOK
KSSSSKKSKSSK
.KKKKKKSSSSK
KGGGGKKKKKK.
KGGGGGKBBBBK
KGGGGGKBBBBK
KGGGGGKBBBBK
KKKKKKKKKKKK
""",
    "slice": """
............
KKKKKKKKKKKK
KRRRRRRRRRRK
KRRKRRRRKRRK
.KRRRRKRRRK.
.KRRKRRRRRK.
..KRRRRRRK..
..KwwwwwwK..
...KGGGGK...
....KKKK....
""",
    "board": """
....KKKK....
.KKKOOOOKKK.
.KCKKKKKKCK.
.KCwwwwwwCK.
.KCwGGGwwCK.
.KCwwwwwwCK.
.KCwRRRRwCK.
.KCwwwwwwCK.
.KCwBBwwwCK.
.KCwwwwwwCK.
.KCCCCCCCCK.
.KKKKKKKKKK.
""",
    "hud": """
KKKKKKKKKKKK
KttttttttttK
KtGGGtRRRRtK
KtGGGtRRRRtK
KttttttttttK
KtBBBBBtOOtK
KtBBBBBtOOtK
KttttttttttK
KKKKKKKKKKKK
....KttK....
..KKKKKKKK..
""",
    "book": """
............
.KKKK..KKKK.
KwwwwKKwwwwK
KwKKwKKwKKwK
KwwwwKKwwwwK
KwKKwKKwKKwK
KwwwwKKwwwwK
KwKKwKKwKKwK
KwwwwKKwwwwK
KPPPPKKPPPPK
.KKKKKKKKKK.
""",
    "person": """
...KKKKKK...
..KCCCCCCK..
..KCSSSSCK..
..KSKSSKSK..
..KSSSSSSK..
..KSSCCSSK..
...KKKKKK...
.KKBBBBBBKK.
KBBBBBBBBBBK
KBBBBBBBBBBK
KBBBBBBBBBBK
KKKKKKKKKKKK
""",
    "heart": """
............
.KKK...KKK..
KRwRK.KRRRK.
KwRRRKRRRRRK
KRRRRRRRRRRK
KRRRRRRRRRRK
.KRRRRRRRRK.
..KRRRRRRK..
...KRRRRK...
....KRRK....
.....KK.....
""",
    "globe": """
...KKKKKK...
..KBBGGBBK..
.KBGGGGBBBK.
KBBGGGBBGGBK
KBBBGBBGGGBK
KBBBBBBBGGBK
KBGGBBBBBBBK
KBGGGBBBBBBK
.KBGGBBBGBK.
..KBBBBBBK..
...KKKKKK...
""",
    "bolt": """
......KKKK..
.....KOOK...
....KOOK....
...KOOK.....
..KOOOKKKK..
..KKKKOOOK..
.....KOOK...
....KOOK....
...KOOK.....
...KOK......
...KK.......
""",
    "sword": """
.........KKK
........KwwK
.......KwWK.
......KwWK..
..KK.KwWK...
..KCKwWK....
...KCWK.....
...KKCK.....
..KCKKCK....
.KCK..KK....
.KK.........
""",
    "skull": """
...KKKKKK...
..KwwwwwwK..
.KwwwwwwwwK.
.KwKKwwKKwK.
.KwKKwwKKwK.
.KwwwwwwwwK.
..KwwKKwwK..
..KwwwwwwK..
...KwKwKK...
...KKKKK....
""",
    "pickaxe": """
..KKKKKKK...
.KBBBBBBBK..
KBBKKKKKBBK.
KBK..KCK.KBK
.K...KCK..K.
.....KCK....
.....KCK....
.....KCK....
.....KCK....
.....KCK....
......K.....
""",
    "boots": """
...KKKK.....
...KCCK.....
...KCCK.....
...KOOK.....
...KCCK.....
...KCCKKKK..
..KCCCCCCCK.
..KCCCCCCCK.
..KttttttttK
..KKKKKKKKK.
""",
}
for name, art in ICONS.items():
    rows = art.strip("\n").split("\n")
    w = max(len(r) for r in rows)
    hgt = len(rows)
    size = max(w, hgt)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    oy = (size - hgt) // 2
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            img.putpixel((x, y + oy), PAL[c])
    img.save(f"{OUT}/i_{name}.png")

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
