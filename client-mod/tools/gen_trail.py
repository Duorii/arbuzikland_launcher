#!/usr/bin/env python3
"""Частицы за спиной: textures/entity/trail/{star,crystal,rune}.png, пиксель-арт 9x9. Запуск: python3 tools/gen_trail.py"""
import os

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/arbuzik-client/textures/entity/trail")
ART = {
    # Рыцарь: золотая звезда
    "star": ({"#": (255, 196, 84, 255), "+": (255, 244, 200, 255)}, """
....#....
...#+#...
...#+#...
.##+++##.
#+++++++#
.##+++##.
...#+#...
...#+#...
....#...."""),
    # Колдун: осколок кристалла
    "crystal": ({"#": (150, 84, 240, 255), "+": (232, 200, 255, 255), ".": (92, 44, 170, 255)}, """
    +
   +##
   +##
  ++##.
  ++##.
  ++##.
   +#.
   +#.
    ."""),
    # Чародей: ромб-руна с плашки
    "rune": ({"#": (47, 224, 200, 255), "+": (210, 255, 248, 255), ".": (255, 90, 110, 255)}, """
    +
   # #
  #   #
 #  .  #
+  ...  +
 #  .  #
  #   #
   # #
    +"""),
}

os.makedirs(OUT, exist_ok=True)
for name, (colors, art) in ART.items():
    im = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    for y, row in enumerate(art.strip("\n").split("\n")):
        for x, c in enumerate(row):
            if c in colors:
                im.putpixel((x, y), colors[c])
    im.save(os.path.join(OUT, name + ".png"), optimize=True)
