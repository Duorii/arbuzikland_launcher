"""Перекрашивает ванильные текстуры интерфейса в арбузную ночную палитру сайта.

Запуск (из client-mod/): python3 tools/recolor_gui.py <папка с распакованным client.jar>
Берёт assets/minecraft/textures/gui/... из ванильного клиента и кладёт перекрашенные копии в
src/main/resources/assets/minecraft/textures/gui/... — мод подменяет ими ванильные (ресурспаки игрока главнее).

Перекрашиваются только серые пиксели (r≈g≈b): фон окон, ячейки, рамки, стрелки. Цветные — предметы,
огонь, книги, значки — остаются как есть. Серый уровень → цвет по опорным точкам ниже (линейно между ними).
"""
import os
import shutil
import sys
from PIL import Image

SRC = os.path.join(sys.argv[1], "assets/minecraft/textures/gui")
DST = "src/main/resources/assets/minecraft/textures/gui"

# серый уровень → (r, g, b): сливовая ночь сайта, светлые кромки — сумеречный фиолет с тёплым оттенком
POINTS = [
    (0, (8, 6, 12)),
    (55, (12, 9, 17)),       # тёмная кромка ячеек
    (85, (40, 30, 52)),      # тень
    (139, (18, 14, 25)),     # фон ячеек — темнее окна, как в примерах
    (160, (24, 19, 33)),
    (198, (30, 24, 41)),     # фон окна #1E1829 (тот же цвет рисует HandledScreenMixin под окном)
    (220, (52, 40, 66)),
    (255, (78, 52, 96)),     # светлая кромка ячеек: сливово-фиолетовый акцент
]

# «пергаментные» тона (поле ввода наковальни, ячейки чар, окно камнереза): по красному каналу → сливовый
KHAKI = [
    (0, (6, 5, 9)),
    (33, (10, 8, 14)),
    (81, (17, 13, 24)),
    (107, (34, 26, 46)),
    (160, (40, 31, 54)),
    (224, (92, 62, 108)),
    (255, (120, 84, 138)),
]


def is_khaki(r, g, b):
    return r >= g >= b and r > 20 and 0.17 * r <= r - b <= 0.36 * r and g - b >= 0.5 * (r - b)


INCLUDE = [
    "container",
    "sprites/container",
    "sprites/recipe_book",
    "recipe_book.png",
    "menu_background.png",
    "inworld_menu_background.png",
    "menu_list_background.png",
    "inworld_menu_list_background.png",
    "header_separator.png",
    "footer_separator.png",
    "inworld_header_separator.png",
    "inworld_footer_separator.png",
    "tab_header_background.png",
    "sprites/widget",
]
# не трогаем: цветные значки, которые и так хорошо смотрятся
SKIP_NAMES = {"gamemode_switcher.png"}
# окна сложной формы — рамку оставляем
NO_STRIP = {"gamemode_switcher.png"}


def gray_to_rgb(v, points=POINTS):
    for (a, ca), (b, cb) in zip(points, points[1:]):
        if a <= v <= b:
            t = (v - a) / (b - a) if b > a else 0
            return tuple(round(ca[i] + (cb[i] - ca[i]) * t) for i in range(3))
    return points[-1][1]


def outside_mask(im):
    """Прозрачные пиксели, связанные с краем картинки (снаружи окна)."""
    px = im.load()
    w, h = im.size
    out = [[False] * w for _ in range(h)]
    stack = [(x, y) for x in range(w) for y in (0, h - 1)] + [(x, y) for y in range(h) for x in (0, w - 1)]
    while stack:
        x, y = stack.pop()
        if x < 0 or y < 0 or x >= w or y >= h or out[y][x] or px[x, y][3] != 0:
            continue
        out[y][x] = True
        stack += [(x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)]
    return out


def strip_frame(im, depth=3):
    """Убирает ванильную квадратную рамку окна (до depth пикселей от внешней пустоты):
    под окном мод рисует своё скруглённое окно того же цвета."""
    px = im.load()
    w, h = im.size
    out = outside_mask(im)
    kill = []
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0 or max(r, g, b) - min(r, g, b) > 6:
                continue
            near = False
            for dy in range(-depth, depth + 1):
                yy = y + dy
                for dx in range(-depth, depth + 1):
                    xx = x + dx
                    # за краем картинки — тоже «снаружи»
                    if xx < 0 or yy < 0 or xx >= w or yy >= h or out[yy][xx]:
                        near = True
                        break
                if near:
                    break
            if near:
                kill.append((x, y))
    for x, y in kill:
        px[x, y] = (0, 0, 0, 0)


def is_panel(path_in):
    rel = os.path.relpath(path_in, SRC).replace(os.sep, "/")
    return rel.startswith("container/") and "/creative_inventory/" not in "/" + rel and rel.count("/") == 1


def recolor(path_in, path_out):
    im = Image.open(path_in).convert("RGBA")
    if is_panel(path_in) and os.path.basename(path_in) not in NO_STRIP:
        strip_frame(im)
    px = im.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            if max(r, g, b) - min(r, g, b) <= 6:
                nr, ng, nb = gray_to_rgb((r + g + b) // 3)
                px[x, y] = (nr, ng, nb, a)
            elif is_khaki(r, g, b):
                px[x, y] = (*gray_to_rgb(r, KHAKI), a)
    os.makedirs(os.path.dirname(path_out), exist_ok=True)
    im.save(path_out)


count = 0
for item in INCLUDE:
    src = os.path.join(SRC, item)
    if os.path.isfile(src):
        files = [(src, os.path.join(DST, item))]
    else:
        files = []
        for root, _, names in os.walk(src):
            for n in names:
                p = os.path.join(root, n)
                files.append((p, os.path.join(DST, os.path.relpath(p, SRC))))
    for fin, fout in files:
        if os.path.basename(fin) in SKIP_NAMES:
            continue
        if fin.endswith(".png"):
            recolor(fin, fout)
            count += 1
        elif fin.endswith(".mcmeta"):
            os.makedirs(os.path.dirname(fout), exist_ok=True)
            shutil.copyfile(fin, fout)
print("перекрашено:", count)
