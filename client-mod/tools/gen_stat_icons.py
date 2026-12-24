#!/usr/bin/env python3
"""Нарезает иконки статистики из общего листа tools/src/stat-icons.png (4×3, прозрачный фон).

Мод:     textures/gui/stat/<имя>.png — 64×64 (двигает ui/StatIcon.java).
Лаунчер: public/media/stats/<имя>.png — 96×96 (двигает StatIcon.tsx и app.css).
Часы, компас, ботинок и рыба разложены на слои: стрелки, след прыжка, хвост.

Запуск из папки client-mod: python3 tools/gen_stat_icons.py (нужны pillow и numpy).
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
SHEET = ROOT / "tools/src/stat-icons.png"
MOD = ROOT / "src/main/resources/assets/arbuzik-client/textures/gui/stat"
LAUNCHER = ROOT.parent / "launcher/src/renderer/public/media/stats"

NAMES = [["playtime", "distance", "jumps", "deaths"],
         ["kills", "pvp", "blocks", "crafted"],
         ["dealt", "taken", "fish", "trades"]]
XS, YS = [0, 382, 725, 1080, 1448], [0, 380, 708, 1086]
SIDE = 304  # сторона квадрата вокруг иконки: общий масштаб для всего набора

sheet = np.array(Image.open(SHEET).convert("RGBA"))
sheet[sheet[..., 3] < 48] = 0  # мусор вокруг контура
yy, xx = np.mgrid[:sheet.shape[0], :sheet.shape[1]]


def save(layer, box, name, size, folder):
    """Вырезать квадрат и уменьшить без грязной каймы (Pillow сам умножает на альфу)."""
    x, y = box
    img = Image.fromarray(layer).crop((x, y, x + SIDE, y + SIDE))
    img = img.resize((size, size), Image.Resampling.BOX if size > SIDE else Image.Resampling.LANCZOS)
    img.save(folder / f"{name}.png", optimize=True)


def only(src, mask):
    out = src.copy()
    out[~mask] = 0
    return out


def grow(mask, px):
    return np.array(Image.fromarray(mask.astype(np.uint8) * 255).filter(ImageFilter.MaxFilter(px * 2 + 1))) > 0


def split_clock(cell):
    """Циферблат отдельно, часовая и минутная стрелки отдельно; ось — (206.7, 216.7)."""
    cx, cy = 206.7, 216.7
    r = np.hypot(xx - cx, yy - cy)
    dark = (r < 84) & (cell[..., :3].astype(int).sum(-1) < 400)
    hub = r < 20
    face = cell.copy()
    face[grow(dark, 3) & (r < 88)] = np.median(cell[(r < 80) & ~grow(dark, 4)], axis=0)
    minute = only(cell, dark & (hub | (yy < cy)))
    hour = only(cell, dark & (hub | (yy >= cy)))
    return {"playtime-face": face, "playtime-min": minute, "playtime-hour": hour}, (cx, cy)


def split_compass(cell):
    """Корпус отдельно, стрелка отдельно; ось — (555, 215.3)."""
    cx, cy = 555.0, 215.3
    dx, dy = xx - cx, yy - cy
    r = np.hypot(dx, dy)
    rgb = cell[..., :3].astype(int)
    face_c = np.median(cell[(r > 50) & (r < 80) & (rgb.sum(-1) > 600)], axis=0)
    band = np.abs(dx * 0.714 + dy * 0.700) < 27  # поперёк стрелки
    red = (rgb[..., 0] > rgb[..., 1] + 70) & (r < 104)
    needle = (band & (r < 88) & (np.abs(rgb - face_c[:3]).sum(-1) > 40)) | red
    face = cell.copy()
    face[grow(needle, 5) & (r < 90) | red] = face_c
    return {"distance-face": face, "distance-needle": only(cell, needle)}, (cx, cy)


def main():
    for d in (MOD, LAUNCHER):
        d.mkdir(parents=True, exist_ok=True)
    for row, names in enumerate(NAMES):
        for col, name in enumerate(names):
            cell = only(sheet, (xx >= XS[col]) & (xx < XS[col + 1]) & (yy >= YS[row]) & (yy < YS[row + 1]))
            a = cell[..., 3] > 128
            ys, xs = np.where(a.any(1))[0], np.where(a.any(0))[0]
            mid = ((xs[0] + xs[-1] + 1) / 2, (ys[0] + ys[-1] + 1) / 2)
            layers = {name: cell}
            if name == "playtime":
                layers, mid = split_clock(cell)
            elif name == "distance":
                layers, mid = split_compass(cell)
            elif name == "jumps":
                trail = (yy >= 293) | ((yy >= 289) & (xx >= 872) & (xx <= 912))
                # на тёмной плитке след почти не виден — высветляем
                cell[trail, :3] = (cell[trail, :3] * 0.5 + np.array([240, 220, 255]) * 0.5).astype(np.uint8)
                layers = {"jumps-boot": only(cell, ~trail), "jumps-trail": only(cell, trail)}
            elif name == "fish":
                layers = {"fish-tail": only(cell, xx >= 962), "fish-body": only(cell, xx < 973)}
            box = (round(mid[0] - SIDE / 2), round(mid[1] - SIDE / 2))
            for n, layer in layers.items():
                save(layer, box, n, 64, MOD)
                # сглаживание, как у остальных картинок интерфейса мода
                (MOD / f"{n}.png.mcmeta").write_text('{"texture": {"blur": true, "clamp": true}}')
                save(layer, box, n, 96, LAUNCHER)


if __name__ == "__main__":
    main()
