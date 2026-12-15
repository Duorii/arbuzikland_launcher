"""Иконки пустых слотов брони для Esc — контурные силуэты как в инвентаре (по просьбе Виталия).
Берёт силуэты из перекрашенных спрайтов инвентаря мода (assets/minecraft/.../container/slot/*.png),
обводит светлым контуром и увеличивает ×4 без сглаживания. Запуск из client-mod/: python3 tools/gen_slot_icons.py"""
import json
from PIL import Image

SRC = "src/main/resources/assets/minecraft/textures/gui/sprites/container/slot/"
OUT = "src/main/resources/assets/arbuzik-client/textures/gui/icon/"
FILL = (30, 21, 40, 255)
EDGE = (132, 108, 168, 255)
for name in ["helmet", "chestplate", "leggings", "boots"]:
    src = Image.open(SRC + name + ".png").convert("RGBA")
    w, h = src.size
    out = Image.new("RGBA", (w + 2, h + 2))
    sp, op = src.load(), out.load()
    on = lambda x, y: 0 <= x < w and 0 <= y < h and sp[x, y][3] > 0
    for y in range(h + 2):
        for x in range(w + 2):
            sx, sy = x - 1, y - 1
            if on(sx, sy):
                op[x, y] = FILL
            elif any(on(sx + dx, sy + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                op[x, y] = EDGE
    out = out.resize(((w + 2) * 4, (h + 2) * 4), Image.NEAREST)
    out.save(OUT + "slot_" + name + ".png")
    with open(OUT + "slot_" + name + ".png.mcmeta", "w") as f:
        json.dump({"texture": {"blur": False, "clamp": True}}, f)
print("ok")
