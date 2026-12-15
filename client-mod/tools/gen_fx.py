"""Текстуры лёгких эффектов Esc-меню. Запуск из client-mod/: python3 tools/gen_fx.py <путь к minecraft jar>
- vignette.png — затемнение краёв (одна картинка на весь экран вместо слоёв градиентов);
- flake.png — снежинка с ореолом одной картинкой (раньше два квада на хлопье);
- melon_iso.png — арбузный блок в изометрии из ванильных текстур (раньше 3D-предмет, который перерисовывался каждый кадр)."""
import io, json, math, sys, zipfile
from PIL import Image

OUT = "src/main/resources/assets/arbuzik-client/textures/gui/"


def meta(name, blur=True):
    with open(OUT + name + ".png.mcmeta", "w") as f:
        json.dump({"texture": {"blur": blur, "clamp": True}}, f)


# виньетка: прозрачный центр, плавно темнеющие края (эллипс под 16:9 растягивается по экрану)
N = 256
vig = Image.new("RGBA", (N, N))
px = vig.load()
for y in range(N):
    for x in range(N):
        dx, dy = (x + 0.5) / N * 2 - 1, (y + 0.5) / N * 2 - 1
        d = math.sqrt(dx * dx + dy * dy) / math.sqrt(2)
        t = min(1, max(0, (d - 0.35) / 0.65))
        a = t * t * (3 - 2 * t)
        px[x, y] = (6, 3, 12, int(255 * a))
vig.save(OUT + "vignette.png")
meta("vignette")

# снежинка: ядро + мягкий ореол
N = 64
fl = Image.new("RGBA", (N, N))
px = fl.load()
for y in range(N):
    for x in range(N):
        d = math.hypot(x + 0.5 - N / 2, y + 0.5 - N / 2) / (N / 2)
        core = 1 if d < 0.36 else max(0, 1 - (d - 0.36) / 0.06)
        halo = max(0, 1 - d) ** 2 * 0.22
        a = min(1, core + halo)
        px[x, y] = (247, 250, 255, int(255 * a))
fl.save(OUT + "flake.png")
meta("flake")

# арбуз в изометрии (вид как у предмета-блока в инвентаре)
z = zipfile.ZipFile(sys.argv[1])
side = Image.open(io.BytesIO(z.read("assets/minecraft/textures/block/melon_side.png"))).convert("RGBA")
top = Image.open(io.BytesIO(z.read("assets/minecraft/textures/block/melon_top.png"))).convert("RGBA")
S = 128
iso = Image.new("RGBA", (S, S))
ip = iso.load()
sp, tp = side.load(), top.load()


def shade(c, k):
    return (int(c[0] * k), int(c[1] * k), int(c[2] * k), c[3])


cx = S / 2
w = S * 0.46  # полуширина ромба
hT = w * 0.5  # полувысота верхней грани
hS = w * 1.15  # высота боковых граней
oy = S / 2 - (hT + hS / 2) + hT * 0.0 - 2
for y in range(S):
    for x in range(S):
        X, Y = x + 0.5 - cx, y + 0.5 - (oy + hT)
        # верх: ромб с центром (0, 0)
        u = (X / w + Y / hT) / 2 + 0.5
        v = (-X / w + Y / hT) / 2 + 0.5
        if 0 <= u < 1 and 0 <= v < 1 and Y <= hT:
            ip[x, y] = shade(tp[int(u * 16), int(v * 16)], 1.0)
            continue
        # левая грань
        if -w <= X < 0:
            yy = Y - (hT + X / w * hT * -1) * 1  # верхняя кромка грани
            top_edge = hT * (1 + X / w)
            fy = (Y - top_edge) / hS
            if 0 <= fy < 1:
                ip[x, y] = shade(sp[int((X + w) / w * 16), int(fy * 16)], 0.82)
                continue
        if 0 <= X < w:
            top_edge = hT * (1 - X / w)
            fy = (Y - top_edge) / hS
            if 0 <= fy < 1:
                ip[x, y] = shade(sp[int(X / w * 16), int(fy * 16)], 0.62)
iso.save(OUT + "melon_iso.png")
meta("melon_iso", blur=False)
print("ok")
