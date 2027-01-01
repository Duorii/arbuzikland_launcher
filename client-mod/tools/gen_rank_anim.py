#!/usr/bin/env python3
"""Переливающиеся плашки Колдуна и Чародея: 24 кадра из готовых badge_scroll.png и badge_rune.png.

По плашке бежит волна цвета и света, надпись остаётся на месте и читается. Кадры зациклены.
Кладёт textures/font/rank_anim/<значок>_NN.png и font/rank_anim.json (U+E000.. — Колдун, U+E100.. — Чародей).
Перерисовали плашки в ArbuzikLand_Ranks/tools/gen_art.py — запустите и это: python3 tools/gen_rank_anim.py
"""
import json
import os

import numpy as np
from PIL import Image

RES = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets")
SRC = os.path.join(RES, "arbuzik/textures/font/ranks")
OUT = os.path.join(RES, "arbuzik-client/textures/font/rank_anim")
FRAMES = 24
HUE = {"scroll": 30, "rune": 26}  # размах цвета в единицах H из 256: фиолетовый в розовый и синий, бирюза в зелень и голубой

os.makedirs(OUT, exist_ok=True)
providers = []
for base, name in ((0xE000, "scroll"), (0xE100, "rune")):
    src = Image.open(os.path.join(SRC, f"badge_{name}.png")).convert("RGBA")
    rgb, alpha = src.convert("RGB"), src.getchannel("A")
    hsv = np.asarray(rgb.convert("HSV")).astype(float)
    h, w = hsv.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w]
    for f in range(FRAMES):
        wave = np.sin(2 * np.pi * ((xx + yy * 0.6) / w - f / FRAMES))
        out = hsv.copy()
        # меняются только цветные места: кремовые буквы остаются как были
        out[..., 0] = (hsv[..., 0] + HUE[name] * wave * np.clip((hsv[..., 1] - 70) / 60, 0, 1)) % 256
        out[..., 2] = np.clip(hsv[..., 2] * (1 + 0.28 * wave * hsv[..., 1] / 255), 0, 255)
        im = Image.fromarray(out.astype("uint8"), "HSV").convert("RGB").quantize(128).convert("RGB")
        im.putalpha(alpha)
        file = f"{name}_{f:02d}.png"
        im.save(os.path.join(OUT, file), optimize=True)
        providers.append({"type": "bitmap", "file": f"arbuzik-client:font/rank_anim/{file}", "height": 9, "ascent": 8,
                          "chars": [chr(base + f)]})
with open(os.path.join(RES, "arbuzik-client/font/rank_anim.json"), "w") as fp:
    json.dump({"providers": providers}, fp, indent=1)
