import type { ArmorPiece, Character, ItemModel, ModelElement } from '../../shared/ipc';

/**
 * Персонаж из меню Esc: игрок со своим скином, в своей броне и с предметом в руке стоит на травяном
 * островке. Голова следит за курсором сильнее, корпус — чуть-чуть, как в моде arbuzik-client
 * (PauseScreen.drawCenter). Перетаскиванием его можно повернуть спиной и рассмотреть плащ.
 *
 * Размеры и повороты — из моделей самой игры, единица — один пиксель скина. В игре у моделей ось Y
 * смотрит вниз, а лицо — в −Z; у нас наоборот, поэтому игровые координаты живут внутри группы,
 * повёрнутой на 180° вокруг X.
 */

// three.js и движок voxel.js — обычные скрипты сайта без типов, см. site3d.ts
type Three = any;

export interface CharacterHandle {
  destroy(): void;
}

const rad = (deg: number) => (deg * Math.PI) / 180;

// ---------------- картинки ----------------

function image(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const im = new Image();
    im.onload = () => resolve(im);
    im.onerror = () => reject(new Error('Картинка не открылась'));
    im.src = src;
  });
}

function canvas(w: number, h: number): [HTMLCanvasElement, CanvasRenderingContext2D] {
  const c = document.createElement('canvas');
  c.width = w;
  c.height = h;
  const g = c.getContext('2d', { willReadFrequently: true })!;
  g.imageSmoothingEnabled = false;
  return [c, g];
}

function eachPixel(g: CanvasRenderingContext2D, w: number, h: number, fn: (px: Uint8ClampedArray, i: number) => void): void {
  const data = g.getImageData(0, 0, w, h);
  for (let i = 0; i < data.data.length; i += 4) if (data.data[i + 3]) fn(data.data, i);
  g.putImageData(data, 0, 0);
}

const multiply = (tint: number) => (px: Uint8ClampedArray, i: number) => {
  px[i] = (px[i] * (tint >> 16)) / 255;
  px[i + 1] = (px[i + 1] * ((tint >> 8) & 255)) / 255;
  px[i + 2] = (px[i + 2] * (tint & 255)) / 255;
};

/** Перекраска отделки брони: оттенки серого из общей палитры → цвета материала. */
async function repaint(from: string, to: string): Promise<(px: Uint8ClampedArray, i: number) => void> {
  const [a, b] = await Promise.all(
    [from, to].map(async (src) => {
      const im = await image(src);
      const [, g] = canvas(im.width, 1);
      g.drawImage(im, 0, 0);
      return g.getImageData(0, 0, im.width, 1).data;
    }),
  );
  return (px, i) => {
    for (let k = 0; k < a.length; k += 4) {
      if (a[k] === px[i] && a[k + 1] === px[i + 1] && a[k + 2] === px[i + 2]) {
        px.set(b.subarray(k, k + 3), i);
        return;
      }
    }
  };
}

type Layer = ArmorPiece['layers'][number];

/** Складывает слои предмета или брони в одну картинку. Анимированные текстуры — первым кадром. */
async function flatten(layers: Layer[], square: boolean): Promise<HTMLCanvasElement> {
  const images = await Promise.all(layers.map((l) => image(l.png)));
  const w = Math.max(...images.map((im) => im.width));
  const h = square ? w : Math.max(...images.map((im) => im.height));
  const [out, g] = canvas(w, h);
  for (const [n, l] of layers.entries()) {
    const im = images[n];
    const ih = square ? im.width : im.height;
    const [c, cg] = canvas(im.width, ih);
    cg.drawImage(im, 0, 0);
    if (l.palette) eachPixel(cg, im.width, ih, await repaint(l.palette.from, l.palette.to));
    if (l.tint !== undefined) eachPixel(cg, im.width, ih, multiply(l.tint));
    g.drawImage(c, 0, 0, w, h);
  }
  return out;
}

/** Скин 64×64. У старых 64×32 левые рука и нога — зеркало правых. */
async function skinCanvas(src: string): Promise<HTMLCanvasElement> {
  const im = await image(src);
  const [c, g] = canvas(64, 64);
  if (im.height === im.width) g.drawImage(im, 0, 0, 64, 64);
  else {
    g.drawImage(im, 0, 0);
    const mirror = (sx: number, sy: number, w: number, h: number, dx: number, dy: number) => {
      g.save();
      g.translate(dx + w, dy);
      g.scale(-1, 1);
      g.drawImage(im, sx, sy, w, h, 0, 0, w, h);
      g.restore();
    };
    for (const [from, to] of [[0, 16], [40, 32]]) {
      mirror(from + 4, 16, 4, 4, to + 4, 48);
      mirror(from + 8, 16, 4, 4, to + 8, 48);
      mirror(from, 20, 4, 12, to + 8, 52);
      mirror(from + 4, 20, 4, 12, to + 4, 52);
      mirror(from + 8, 20, 4, 12, to, 52);
      mirror(from + 12, 20, 4, 12, to + 12, 52);
    }
  }
  return c;
}

type Side = keyof ModelElement['faces'];
/** Углы грани: низ-лево, низ-право, верх-право, верх-лево, если смотреть снаружи. */
const CORNERS: Record<Side, [number, number, number][]> = {
  east: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]],
  west: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]],
  up: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]],
  down: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]],
  south: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]],
  north: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]],
};
const NORMAL: Record<Side, number[]> = { east: [1, 0, 0], west: [-1, 0, 0], up: [0, 1, 0], down: [0, -1, 0], south: [0, 0, 1], north: [0, 0, -1] };
const defaultUv = (side: Side, [x0, y0, z0]: number[], [x1, y1, z1]: number[]): number[] =>
  ({ up: [x0, z0, x1, z1], down: [x0, 16 - z1, x1, 16 - z0], north: [16 - x1, 16 - y1, 16 - x0, 16 - y0], south: [x0, 16 - y1, x1, 16 - y0], west: [z0, 16 - y1, z1, 16 - y0], east: [16 - z1, 16 - y1, 16 - z0, 16 - y0] })[side];

/** Текстура кубика: у блоков квадратная (анимация — первым кадром), у щита — целым листом. */
const cubeTexture = (textures: Record<string, string>, id: string, tint?: number) => flatten([{ png: textures[id], tint }], !id.startsWith('shield'));

/** Иконка предмета для ячейки: плоская картинка или модель в изометрии, как в инвентаре. */
export async function itemIcon(model: ItemModel): Promise<string | null> {
  if (model.layers) return (await flatten(model.layers, true)).toDataURL();
  if (!model.elements || !model.textures) return null;
  // Камера инвентаря: сверху, справа — северная сторона, слева — восточная.
  const flat = ([x, y, z]: number[]) => [-x - z, x / 2 - z / 2 - y * 1.1];
  const faces = model.elements
    .toSorted((p, q) => p.to[0] + p.to[1] - p.from[2] - (q.to[0] + q.to[1] - q.from[2]))
    .flatMap((e) =>
      (['up', 'east', 'north'] as const).flatMap((side) => {
        const face = e.faces[side];
        const corners = CORNERS[side].map((c) => flat(c.map((far, i) => (far ? e.to[i] : e.from[i]))));
        return face ? [{ face, corners, uv: face.uv ?? defaultUv(side, e.from, e.to), shade: { up: 0, east: 0.2, north: 0.4 }[side] }] : [];
      }),
    );
  if (!faces.length) return null;
  const xs = faces.flatMap((f) => f.corners.map((c) => c[0]));
  const ys = faces.flatMap((f) => f.corners.map((c) => c[1]));
  const [x0, x1, y0, y1] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
  const SIZE = 64;
  const k = SIZE / Math.max(x1 - x0, y1 - y0);
  const [c, g] = canvas(SIZE, SIZE);
  for (const { face, corners, uv, shade } of faces) {
    const tex = await cubeTexture(model.textures, face.texture, face.tint);
    // corners: 0 — низ-лево, 2 — верх-право, 3 — верх-лево; поворот текстуры сдвигает их по кругу
    const turn = (face.rotation ?? 0) / 90;
    const at = (n: number) => corners[(n - turn + 4) % 4];
    const [o, u, v] = [at(3), at(2), at(0)];
    g.setTransform(
      (u[0] - o[0]) * k, (u[1] - o[1]) * k, (v[0] - o[0]) * k, (v[1] - o[1]) * k,
      SIZE / 2 + (o[0] - (x0 + x1) / 2) * k, SIZE / 2 + (o[1] - (y0 + y1) / 2) * k,
    );
    const [sx, sy] = [tex.width / 16, tex.height / 16];
    g.filter = `brightness(${1 - shade})`;
    g.drawImage(tex, uv[0] * sx, uv[1] * sy, (uv[2] - uv[0]) * sx, (uv[3] - uv[1]) * sy, 0, 0, 1, 1);
  }
  return c.toDataURL();
}

// ---------------- сцена ----------------

export function mountCharacter(host: HTMLElement, nick: string, look: Character | undefined, still: boolean): CharacterHandle {
  const T: Three = window.THREE;
  const V: Three = window.VOX;
  const view = document.createElement('canvas');
  view.className = 'skin-canvas';
  host.prepend(view);
  const renderer = new T.WebGLRenderer({ canvas: view, antialias: true, alpha: true });
  renderer.outputColorSpace = T.SRGBColorSpace;
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  const scene = new T.Scene();
  const camera = new T.PerspectiveCamera(24, 1, 1, 400);
  camera.position.set(0, 24, 140);
  camera.lookAt(0, 6, 0);
  scene.add(new T.AmbientLight(0xffffff, 1.9));
  const key = new T.DirectionalLight(0xfff1e0, 1.9);
  key.position.set(-30, 55, 60);
  scene.add(key);

  const garbage: { dispose(): void }[] = [];
  const own = <X extends { dispose(): void }>(x: X): X => (garbage.push(x), x);
  let alive = true;

  const texture = (source: HTMLCanvasElement | HTMLImageElement): Three => {
    const t = own(new T.CanvasTexture(source));
    t.magFilter = t.minFilter = T.NearestFilter;
    t.generateMipmaps = false;
    t.colorSpace = T.SRGBColorSpace;
    return t;
  };
  const cutout = (map: Three): Three => own(new T.MeshLambertMaterial({ map, alphaTest: 0.1, side: T.DoubleSide }));

  // Блеск зачарованных вещей: бегущая текстура игры поверх уже нарисованных пикселей (depthFunc Equal).
  let glint: Three = null;
  const addGlint = (mesh: Three) => {
    if (!glint || !mesh.geometry.getAttribute('uv')) return;
    const shine = new T.Mesh(mesh.geometry, glint);
    shine.renderOrder = 2;
    mesh.add(shine);
  };

  /** Коробка модели Minecraft: угол развёртки (u, v) на текстуре tw×th. */
  const boxGeometry = (w: number, h: number, d: number, u: number, v: number, inflate: number, th: number): Three => {
    const geo = own(V.skinBoxGeometry(w, h, d, u, v, inflate));
    if (th !== 64) {
      const uv = geo.getAttribute('uv');
      for (let i = 0; i < uv.count; i++) uv.setY(i, 1 - (1 - uv.getY(i)) * (64 / th));
    }
    return geo;
  };

  // ---- игрок ----
  const base = V.defaultSkin(nick);
  const player = V.human(base, (map: Three, outer: boolean) =>
    own(new T.MeshLambertMaterial(outer ? { map, alphaTest: 0.1, side: T.DoubleSide } : { map })), { srgb: true, slim: !!look?.slim });
  player.traverse((o: Three) => o.geometry && own(o.geometry));
  const { head, body, armR, armL, legR, legL, tex } = player.userData;
  own(tex);
  // Скрываем, пока скин и броня не загрузятся: иначе на миг виден чужой персонаж.
  player.visible = !look;

  const wear = async (piece: ArmorPiece, slot: 'head' | 'chest' | 'legs' | 'feet') => {
    const sheet = await flatten(piece.layers, false);
    const map = texture(sheet);
    const material = cutout(map);
    const th = (64 * sheet.height) / sheet.width;
    const put = (to: Three, size: [number, number, number], u: number, v: number, inflate: number, y: number, mirror = false, x = 0) => {
      const mesh = new T.Mesh(boxGeometry(...size, u, v, inflate, th), material);
      mesh.position.set(x, y, 0);
      if (mirror) mesh.scale.x = -1;
      to.add(mesh);
      if (piece.glint) addGlint(mesh);
    };
    // Размеры и «припуск» — как у слоёв брони в игре: внешний 1 пиксель, поножи 0,5.
    if (slot === 'head') put(head, [8, 8, 8], 0, 0, 1, 4);
    if (slot === 'chest') {
      const shift = look?.slim ? 0.5 : 0;
      put(body, [8, 12, 4], 16, 16, 1, -6);
      put(armR, [4, 12, 4], 40, 16, 1, -4, false, -shift);
      put(armL, [4, 12, 4], 40, 16, 1, -4, true, shift);
    }
    if (slot === 'legs') {
      put(body, [8, 12, 4], 16, 16, 0.5, -6);
      put(legR, [4, 12, 4], 0, 16, 0.4, -6);
      put(legL, [4, 12, 4], 0, 16, 0.4, -6, true);
    }
    if (slot === 'feet') {
      put(legR, [4, 12, 4], 0, 16, 0.9, -6);
      put(legL, [4, 12, 4], 0, 16, 0.9, -6, true);
    }
  };

  const wearCape = async (src: string, overArmor: boolean) => {
    const im = await image(src);
    const pivot = new T.Group();
    pivot.position.set(0, 0, overArmor ? -3.1 : -2.4);
    pivot.rotation.x = rad(6);
    const mesh = new T.Mesh(boxGeometry(10, 16, 1, 0, 0, 0, (64 * im.height) / im.width), cutout(texture(im)));
    mesh.position.set(0, -8, -0.5);
    mesh.rotation.y = Math.PI;
    pivot.add(mesh);
    body.add(pivot);
  };

  const wearWings = async (piece: ArmorPiece) => {
    const sheet = await flatten(piece.layers, false);
    const material = cutout(texture(sheet));
    const back = new T.Group();
    back.rotation.x = Math.PI;
    back.position.z = -2;
    for (const side of [1, -1]) {
      const wing = new T.Group();
      wing.position.set(5 * side, 0, 0);
      wing.rotation.set(rad(15), 0, rad(-15) * side, 'ZYX');
      const mesh = new T.Mesh(boxGeometry(10, 20, 2, 22, 0, 1, (64 * sheet.height) / sheet.width), material);
      mesh.position.set(-5 * side, 10, 1);
      mesh.rotation.x = Math.PI;
      mesh.scale.x = side;
      wing.add(mesh);
      if (piece.glint) addGlint(mesh);
      back.add(wing);
    }
    body.add(back);
  };

  // ---- предметы и блоки ----

  /** Плоский предмет, выдавленный на пиксель в толщину, как в игре. Координаты модели — 0…16. */
  const flatItem = async (layers: Layer[]): Promise<Three> => {
    const c = await flatten(layers, true);
    const n = c.width;
    const px = c.getContext('2d')!.getImageData(0, 0, n, n).data;
    const solid = (x: number, y: number) => x >= 0 && y >= 0 && x < n && y < n && px[(y * n + x) * 4 + 3] > 25;
    const k = 16 / n;
    const pos: number[] = [];
    const nor: number[] = [];
    const uv: number[] = [];
    const idx: number[] = [];
    const quad = (p: number[][], normal: number[], x: number, y: number) => {
      const b = pos.length / 3;
      for (const v of p) {
        pos.push(v[0] * k, 16 - v[1] * k, v[2]);
        nor.push(...normal);
        // передняя и задняя стороны — своя точка текстуры, рёбра — цвет своего пикселя
        uv.push((x + 0.5 + (v[0] - x - 0.5) * 0.98) / n, 1 - (y + 0.5 + (v[1] - y - 0.5) * 0.98) / n);
      }
      idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
    };
    const [z0, z1] = [7.5, 8.5];
    for (let y = 0; y < n; y++) {
      for (let x = 0; x < n; x++) {
        if (!solid(x, y)) continue;
        const [X, Y] = [x + 1, y + 1];
        quad([[x, Y, z1], [X, Y, z1], [X, y, z1], [x, y, z1]], [0, 0, 1], x, y);
        quad([[X, Y, z0], [x, Y, z0], [x, y, z0], [X, y, z0]], [0, 0, -1], x, y);
        if (!solid(x, y - 1)) quad([[x, y, z1], [X, y, z1], [X, y, z0], [x, y, z0]], [0, 1, 0], x, y);
        if (!solid(x, y + 1)) quad([[x, Y, z0], [X, Y, z0], [X, Y, z1], [x, Y, z1]], [0, -1, 0], x, y);
        if (!solid(x + 1, y)) quad([[X, Y, z1], [X, Y, z0], [X, y, z0], [X, y, z1]], [1, 0, 0], x, y);
        if (!solid(x - 1, y)) quad([[x, Y, z0], [x, Y, z1], [x, y, z1], [x, y, z0]], [-1, 0, 0], x, y);
      }
    }
    const geo = own(new T.BufferGeometry());
    geo.setAttribute('position', new T.Float32BufferAttribute(pos, 3));
    geo.setAttribute('normal', new T.Float32BufferAttribute(nor, 3));
    geo.setAttribute('uv', new T.Float32BufferAttribute(uv, 2));
    geo.setIndex(idx);
    return new T.Mesh(geo, cutout(texture(c)));
  };

  /** Модель из кубиков — блоки, щит. */
  const cubes = async (elements: ModelElement[], textures: Record<string, string>): Promise<Three> => {
    const group = new T.Group();
    const materials = new Map<string, Three>();
    const material = async (id: string, tint?: number) => {
      const k = `${id}|${tint}`;
      if (!materials.has(k)) materials.set(k, cutout(texture(await cubeTexture(textures, id, tint))));
      return materials.get(k);
    };
    for (const [n, e] of elements.entries()) {
      const holder = new T.Group();
      if (e.rotation) {
        const { origin, axis, angle } = e.rotation;
        holder.position.set(...origin);
        holder.rotation[axis] = rad(angle);
      }
      const o = e.rotation?.origin ?? [0, 0, 0];
      for (const side of Object.keys(e.faces) as Side[]) {
        const f = e.faces[side]!;
        const [u0, v0, u1, v1] = f.uv ?? defaultUv(side, e.from, e.to);
        const uv = [[u0, v1], [u1, v1], [u1, v0], [u0, v0]];
        const turn = (f.rotation ?? 0) / 90;
        const geo = own(new T.BufferGeometry());
        geo.setAttribute('position', new T.Float32BufferAttribute(CORNERS[side].flatMap((c) => c.map((s, i) => (s ? e.to[i] : e.from[i]) - o[i])), 3));
        geo.setAttribute('normal', new T.Float32BufferAttribute([0, 1, 2, 3].flatMap(() => NORMAL[side]), 3));
        geo.setAttribute('uv', new T.Float32BufferAttribute([0, 1, 2, 3].flatMap((i) => { const [u, v] = uv[(i + turn) % 4]; return [u / 16, 1 - v / 16]; }), 2));
        geo.setIndex([0, 1, 2, 0, 2, 3]);
        const mesh = new T.Mesh(geo, await material(f.texture, f.tint));
        mesh.renderOrder = n ? 1 : 0; // травяная кромка — второй куб поверх первого, того же размера
        holder.add(mesh);
      }
      group.add(holder);
    }
    if (elements.length > 1) for (const m of materials.values()) m.depthFunc = T.LessEqualDepth;
    return group;
  };

  /** Предмет с центром в начале координат. */
  const build = async (m: ItemModel): Promise<Three> => {
    const inner = m.layers ? await flatItem(m.layers) : await cubes(m.elements!, m.textures!);
    if (m.glint) {
      const meshes: Three[] = [];
      inner.traverse((o: Three) => o.isMesh && meshes.push(o));
      meshes.forEach(addGlint);
    }
    inner.position.set(-8, -8, -8);
    return new T.Group().add(inner);
  };

  /** Как HeldItemFeatureRenderer: поворот к кулаку, затем «display» из модели предмета. */
  const hold = async (m: ItemModel, arm: Three, side: 1 | -1) => {
    const item = await build(m);
    const { rotation: r, translation: t, scale } = m.display;
    item.position.set(t[0] * side, t[1], t[2]);
    item.rotation.set(rad(r[0]), rad(r[1]) * side, rad(r[2]) * side, 'XYZ');
    item.scale.set(...scale);
    const fist = new T.Group().add(item);
    fist.position.set(side, 2, -10);
    const turn = new T.Group().add(fist);
    turn.rotation.set(-Math.PI / 2, Math.PI, 0, 'XYZ');
    const game = new T.Group().add(turn);
    game.rotation.x = Math.PI;
    game.position.x = side; // плечо в игре на пиксель ближе к телу, чем центр руки
    arm.add(game);
  };

  // ---- островок ----
  const island = new T.Group();
  scene.add(island);
  const hero = new T.Group().add(player);
  island.add(hero);

  /** Пока игра не установлена, её текстур нет — блоки рисуем своими, как в сценах сайта. */
  const ownBlock = (top: string, side: string, bottom: string): ItemModel => {
    const textures: Record<string, string> = {};
    for (const t of [top, side, bottom]) textures[t] = V.texCanvas(t).toDataURL();
    const f = (t: string) => ({ texture: t });
    return {
      display: { rotation: [0, 0, 0], translation: [0, 0, 0], scale: [1, 1, 1] },
      textures,
      elements: [{ from: [0, 0, 0], to: [16, 16, 16], faces: { up: f(top), down: f(bottom), north: f(side), south: f(side), west: f(side), east: f(side) } }],
    };
  };

  const buildIsland = async () => {
    const parts = look?.island ?? {};
    const B = 8; // ребро блока: герой стоит на стыке четырёх, как в Esc
    const place = (proto: Three, x: number, y: number, z: number, size: number) => {
      const o = proto.clone();
      o.position.set(x, y, z);
      o.scale.setScalar(size / 16);
      ground.add(o);
    };
    /** То же, но место — как видит зритель: x вправо, z к нему (сами блоки стоят углом вперёд). */
    const put = (proto: Three, x: number, z: number, size: number, height = size) => place(proto, (x - z) * Math.SQRT1_2, height / 2, (x + z) * Math.SQRT1_2, size);
    const ground = new T.Group();
    ground.rotation.y = Math.PI / 4;
    const [grass, dirt, melon] = await Promise.all([
      build(parts.grass ?? ownBlock('snow_top', 'snow_side', 'dirt')),
      build(parts.dirt ?? ownBlock('dirt', 'dirt', 'dirt')),
      build(parts.melon ?? ownBlock('melon_top', 'melon', 'melon_top')),
    ]);
    const h = B / 2;
    for (const x of [-h, h]) for (const z of [-h, h]) place(grass, x, -h, z, B);
    for (const [x, z, s] of [[-h, h, 1], [h, -h, 0.94], [h, h, 1], [-h, -h, 0.94]]) place(dirt, x, -h - B * 0.98, z, B * s);
    place(dirt, h, -h - B * 1.9, h, B * 0.86);
    put(melon, 6.6, -3.4, 4);
    if (parts.poppy) put(await build(parts.poppy), -5, -4.6, 5);
    if (parts.dandelion) put(await build(parts.dandelion), -6.4, 2.6, 4.2);
    if (parts.lantern) put(await build(parts.lantern), -9, -0.6, 6.5);
    // пятна снега на траве
    const snow = own(new T.MeshLambertMaterial({ color: 0xf4f7ff }));
    for (const [x, z, w, d] of [[4, 6, 4, 2.4], [6.6, 2, 1.6, 2.4], [-1.6, 6.4, 2.4, 1.6], [6, -3, 2.4, 1.6], [-5.6, 3.4, 2, 2.4], [1, -6.4, 3, 1.6]]) {
      const m = new T.Mesh(own(new T.BoxGeometry(w, 0.3, d)), snow);
      m.position.set(x, 0.1, z);
      ground.add(m);
    }
    const lamp = new T.PointLight(0xffb45a, 260, 40, 2);
    lamp.position.set(-10, 5, 4);
    island.add(ground, lamp);
    return melon;
  };

  const melons: { o: Three; x: number; y: number; phase: number }[] = [];
  const floatMelons = (melon: Three) => {
    for (const [x, y, z, s] of [[-19, 30, -22, 4.2], [20, 34, -30, 3.6], [15, -14, -8, 3.2]]) {
      const o = melon.clone();
      o.scale.setScalar(s / 16);
      o.position.set(x, y, z);
      scene.add(o);
      melons.push({ o, x, y, phase: x + y });
    }
  };

  // снегопад
  const FLAKES = 70;
  const flakes = new Float32Array(FLAKES * 3);
  for (let i = 0; i < FLAKES; i++) flakes.set([(Math.random() - 0.5) * 70, Math.random() * 60 - 18, (Math.random() - 0.5) * 50], i * 3);
  const snowGeometry = own(new T.BufferGeometry());
  snowGeometry.setAttribute('position', new T.BufferAttribute(flakes, 3));
  const [dot, dg] = canvas(16, 16);
  dg.fillStyle = '#fff';
  dg.arc(8, 8, 7, 0, 7);
  dg.fill();
  scene.add(new T.Points(snowGeometry, own(new T.PointsMaterial({ map: own(new T.CanvasTexture(dot)), size: 0.8, transparent: true, opacity: 0.75, depthWrite: false }))));

  // ---- загрузка ----
  const load = async () => {
    if (look?.glint) {
      const map = own(new T.Texture(await image(look.glint)));
      map.wrapS = map.wrapT = T.RepeatWrapping;
      map.repeat.set(1.5, 1.5);
      map.rotation = rad(20);
      map.needsUpdate = true;
      glint = own(new T.MeshBasicMaterial({ map, blending: T.AdditiveBlending, transparent: true, opacity: 0.6, depthWrite: false, depthFunc: T.EqualDepth, side: T.DoubleSide }));
    }
    const melon = await buildIsland();
    floatMelons(melon);
    if (!look) return;
    const jobs: Promise<unknown>[] = [];
    if (look.skin) jobs.push(skinCanvas(look.skin).then((c) => ((tex.image = c), (tex.needsUpdate = true))));
    for (const slot of ['head', 'chest', 'legs', 'feet'] as const) {
      const piece = look.armor[slot];
      if (piece) jobs.push(wear(piece, slot));
    }
    if (look.wings) jobs.push(wearWings(look.wings));
    else if (look.cape) jobs.push(wearCape(look.cape, !!look.armor.chest));
    if (look.hat) {
      const hat = look.hat;
      jobs.push(build(hat).then((o) => {
        o.scale.setScalar(0.625);
        o.position.y = 4;
        o.rotation.y = Math.PI;
        head.add(o);
      }));
    }
    if (look.hand) jobs.push(hold(look.hand, armR, 1));
    if (look.offhand) jobs.push(hold(look.offhand, armL, -1));
    // Одна битая картинка не должна оставить островок без героя.
    for (const r of await Promise.allSettled(jobs)) if (r.status === 'rejected') console.warn('Персонаж: часть не загрузилась', r.reason);
    player.visible = true;
  };

  // ---- движение ----
  let turn = 0;
  let spin = 0;
  let dragging: number | null = null;
  let cursor = { x: 0, y: 0 };
  let yaw = 0;
  let neck = 0;
  let pitch = 0;
  const listeners = new AbortController();
  const on = { signal: listeners.signal };
  host.addEventListener('pointerdown', (e) => {
    dragging = e.clientX;
    spin = 0;
    host.setPointerCapture(e.pointerId);
    host.classList.add('grab');
  }, on);
  const release = () => {
    dragging = null;
    host.classList.remove('grab');
  };
  host.addEventListener('pointerup', release, on);
  host.addEventListener('pointercancel', release, on);
  host.addEventListener('dblclick', () => ((turn = 0), (spin = 0)), on);
  window.addEventListener('pointermove', (e) => {
    const r = host.getBoundingClientRect();
    cursor = { x: e.clientX - (r.left + r.width / 2), y: e.clientY - (r.top + r.height * 0.25) };
    if (dragging === null) return;
    spin = (e.clientX - dragging) * 0.012;
    turn += spin;
    dragging = e.clientX;
  }, on);
  host.tabIndex = 0;
  host.addEventListener('keydown', (e) => {
    if (e.key === 'ArrowLeft') turn -= 0.3;
    if (e.key === 'ArrowRight') turn += 0.3;
  }, on);

  const resize = () => {
    const { width, height } = host.getBoundingClientRect();
    if (!width || !height) return;
    renderer.setSize(width, height, false);
    camera.aspect = width / height;
    camera.updateProjectionMatrix();
  };
  resize();
  const sizes = new ResizeObserver(resize);
  sizes.observe(host);

  let raf = 0;
  let last = performance.now();
  let t = 0;
  const frame = (now: number) => {
    raf = requestAnimationFrame(frame);
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    if (!still) t += dt;
    if (dragging === null) {
      turn += spin;
      spin *= Math.pow(0.02, dt);
    }
    // Те же доли, что в Esc: корпус 45 % поворота к курсору, голова ещё 65 % (не дальше 40°).
    const aside = Math.atan(cursor.x / 260);
    const down = Math.atan(cursor.y / 260);
    const ease = still ? 1 : Math.min(1, dt * 7);
    yaw += (aside * 0.45 - yaw) * ease;
    neck += (Math.max(-0.7, Math.min(0.7, aside * 0.65)) - neck) * ease;
    pitch += (Math.max(-0.44, Math.min(0.44, down * 0.7)) - pitch) * ease;
    hero.rotation.y = turn + yaw;
    head.rotation.set(pitch, neck, 0, 'YXZ');
    // Покачивание рук — BipedEntityModel; рука с предметом приподнята на 18°.
    const swayZ = Math.cos(t * 1.8) * 0.05 + 0.05;
    const swayX = Math.sin(t * 1.34) * 0.05;
    armR.rotation.set(-swayX - (look?.hand ? Math.PI / 10 : 0), 0, -swayZ);
    armL.rotation.set(swayX - (look?.offhand ? Math.PI / 10 : 0), 0, swayZ);
    island.position.y = Math.sin(t * 0.9) * 0.35;
    for (const m of melons) {
      m.o.position.y = m.y + Math.sin(t * 0.7 + m.phase) * 1.2;
      m.o.rotation.set(0.45, t * 0.35 + m.phase, 0.2);
    }
    if (!still) {
      for (let i = 0; i < FLAKES; i++) {
        flakes[i * 3] += Math.sin(t * 0.8 + i) * dt * 0.8;
        flakes[i * 3 + 1] -= dt * (2.2 + (i % 5) * 0.5);
        if (flakes[i * 3 + 1] < -20) flakes[i * 3 + 1] = 42;
      }
      snowGeometry.attributes.position.needsUpdate = true;
      if (glint) glint.map.offset.set(-t * 0.06, t * 0.03);
    }
    renderer.render(scene, camera);
  };
  void load()
    .catch((e) => console.warn('Персонаж не собрался', e))
    .finally(() => {
      if (alive) player.visible = true;
      else garbage.forEach((g) => g.dispose());
    });
  raf = requestAnimationFrame(frame);

  return {
    destroy() {
      alive = false;
      cancelAnimationFrame(raf);
      listeners.abort();
      sizes.disconnect();
      garbage.forEach((g) => g.dispose());
      renderer.dispose();
      renderer.forceContextLoss();
      view.remove();
    },
  };
}
