import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { net } from 'electron';
import { CONFIG } from '../../shared/config';
import {
  GEAR_SLOTS,
  type ArmorPiece,
  type Character,
  type GameItem,
  type GameProfile,
  type ItemModel,
  type Lang,
  type ModelElement,
} from '../../shared/ipc';
import { log } from '../log';
import { gameDir } from '../paths';
import { ZipReader } from './zip';

/**
 * Персонаж для профиля: тот же скин, броня и предметы, что видны в Esc на сервере.
 *
 * Что надето, говорит сервер, а картинки и модели берём из уже установленной игры
 * (versions/…/….jar и мод arbuzik-client), поэтому своих копий текстур Minecraft в лаунчере нет.
 * Игра ещё не установлена — вернём скин без брони.
 */

const ID = /^[a-z0-9_.-]+:[a-z0-9_./-]+$/;
const TEXTURE_URL = /^https?:\/\/textures\.minecraft\.net\/texture\/([0-9a-f]{32,64})$/;
/** Порядок из DefaultSkinHelper игры: по нему без своего скина достаётся Стив, Алекс и остальные. */
const DEFAULT_SKINS = ['alex', 'ari', 'efe', 'kai', 'makena', 'noor', 'steve', 'sunny', 'zuri'];

const full = (id: string) => (id.includes(':') ? id : `minecraft:${id}`);
const dataUrl = (png: Buffer) => `data:image/png;base64,${png.toString('base64')}`;

// ---------------- файлы игры ----------------

class GameAssets {
  constructor(private readonly jars: ZipReader[]) {}

  read(kind: string, id: string, ext: string): Buffer | undefined {
    const name = full(id);
    if (!ID.test(name)) return undefined;
    const [ns, rest] = name.split(':');
    for (const jar of this.jars) {
      const found = jar.read(`assets/${ns}/${kind}/${rest}${ext}`);
      if (found) return found;
    }
    return undefined;
  }
  json(kind: string, id: string): any {
    const raw = this.read(kind, id, '.json');
    return raw && JSON.parse(raw.toString('utf8'));
  }
  png(id: string): string | undefined {
    const raw = this.read('textures', id, '.png');
    return raw && dataUrl(raw);
  }
}

let opened: { stamp: string; assets: GameAssets } | null = null;

function gameAssets(): GameAssets | null {
  const root = gameDir();
  const client = path.join(root, 'versions', CONFIG.minecraftVersion, `${CONFIG.minecraftVersion}.jar`);
  const mods = path.join(root, 'mods');
  try {
    const ours = fs.existsSync(mods) ? fs.readdirSync(mods).filter((f) => /^arbuzik-client.*\.jar$/.test(f)).map((f) => path.join(mods, f)) : [];
    const files = [client, ...ours];
    const stamp = files.map((f) => `${f}:${fs.statSync(f).mtimeMs}`).join('|');
    if (opened?.stamp !== stamp) opened = { stamp, assets: new GameAssets(files.map((f) => ZipReader.open(f))) };
    return opened.assets;
  } catch (e: any) {
    if (e?.code !== 'ENOENT') log.warn('Файлы игры для профиля не прочитаны', e?.message ?? e); // ENOENT — игра ещё не установлена
    return null;
  }
}

/** Названия предметов на языке лаунчера: английские лежат в jar, остальные — среди ассетов игры. */
const languages = new Map<string, Record<string, string>>();

function language(lang: Lang, assets: GameAssets): Record<string, string> {
  if (lang === 'en') return assets.json('lang', 'en_us') ?? {};
  const root = path.join(gameDir(), 'assets');
  const known = languages.get(lang);
  if (known) return known;
  try {
    const indexes = path.join(root, 'indexes');
    const newest = fs
      .readdirSync(indexes)
      .filter((f) => f.endsWith('.json'))
      .sort((a, b) => fs.statSync(path.join(indexes, b)).mtimeMs - fs.statSync(path.join(indexes, a)).mtimeMs)[0];
    const hash: string = JSON.parse(fs.readFileSync(path.join(indexes, newest), 'utf8')).objects['minecraft/lang/ru_ru.json'].hash;
    const words = JSON.parse(fs.readFileSync(path.join(root, 'objects', hash.slice(0, 2), hash), 'utf8'));
    languages.set(lang, words);
    return words;
  } catch {
    return language('en', assets);
  }
}

// ---------------- модели предметов ----------------

interface Picked {
  model: string;
  tints: any[];
  /** Модель, которую игра рисует кодом: щит, сундук, голова… */
  special?: string;
}

/** assets/…/items/<id>.json: какую модель взять для предмета в покое. */
function pick(node: any, context: string, item: GameItem): Picked | undefined {
  switch (String(node?.type).replace('minecraft:', '')) {
    case 'model':
      return { model: node.model, tints: node.tints ?? [] };
    case 'special':
      return { model: node.base, tints: [], special: String(node.model?.type).replace('minecraft:', '') };
    case 'condition':
      return pick(node.on_false, context, item);
    case 'range_dispatch':
      return pick(node.fallback ?? node.entries?.[0]?.model, context, item);
    case 'composite':
      return pick(node.models?.[0], context, item);
    case 'select': {
      const property = String(node.property).replace('minecraft:', '');
      const value = property === 'display_context' ? context : property === 'trim_material' ? item.trim?.material : undefined;
      const hit = value && node.cases?.find((c: any) => [c.when].flat().includes(value));
      return pick(hit ? hit.model : node.fallback, context, item);
    }
    default:
      return undefined;
  }
}

function tintOf(tint: any, item: GameItem): number | undefined {
  if (!tint) return undefined;
  if (tint.type === 'minecraft:dye' && item.color !== undefined) return item.color;
  if (tint.type === 'minecraft:grass') return 0x7cbd6b;
  const n = tint.default ?? tint.value;
  return typeof n === 'number' ? n & 0xffffff : undefined;
}

/** Щит игра рисует кодом (ShieldModel). Здесь — те же две коробки, записанные как обычная модель. */
const box = (from: number[], to: number[], u: number, v: number): ModelElement => {
  const [w, h, d] = [0, 1, 2].map((i) => to[i] - from[i]);
  const face = (x: number, y: number, fw: number, fh: number) => ({ uv: [x / 4, y / 4, (x + fw) / 4, (y + fh) / 4] as [number, number, number, number], texture: 'shield' });
  return {
    from: from as ModelElement['from'],
    to: to as ModelElement['to'],
    faces: { west: face(u, v + d, d, h), south: face(u + d, v + d, w, h), east: face(u + d + w, v + d, d, h), north: face(u + 2 * d + w, v + d, w, h), up: face(u + d, v, w, d), down: face(u + d + w, v, w, d) },
  };
};
const SHIELD = [box([-6, -11, 1], [6, 11, 2], 0, 0), box([-1, -3, -5], [1, 3, 1], 26, 0)];

type Context = 'gui' | 'head' | 'thirdperson_righthand' | 'thirdperson_lefthand';

function itemModel(assets: GameAssets, item: GameItem, context: Context): ItemModel | undefined {
  const def = assets.json('items', item.model ?? item.id);
  let picked = pick(def?.model, context, item);
  // Трезубец и другие рисованные кодом: в руку кладём их плоскую картинку из инвентаря.
  if (picked?.special && picked.special !== 'shield' && context !== 'gui') {
    const flat = pick(def.model, 'gui', item);
    if (flat && !flat.special) picked = flat;
  }
  if (!picked?.model) return undefined;

  const textures: Record<string, unknown> = {};
  const display: Record<string, any> = {};
  let elements: any[] | undefined;
  let flat = false;
  for (let id: string | undefined = picked.model, depth = 0; id && depth < 16; depth++) {
    if (full(id) === 'minecraft:builtin/generated') {
      flat = true;
      break;
    }
    const m = assets.json('models', id);
    if (!m) break;
    for (const [k, v] of Object.entries(m.textures ?? {})) textures[k] ??= v;
    for (const [k, v] of Object.entries(m.display ?? {})) display[k] ??= v;
    elements ??= m.elements;
    id = m.parent;
  }
  const texture = (ref: string): string | undefined => {
    let v: unknown = ref;
    for (let i = 0; i < 16 && typeof v === 'string' && v.startsWith('#'); i++) v = textures[v.slice(1)];
    return typeof v === 'string' && !v.startsWith('#') ? v : undefined;
  };

  const d = display[context] ?? (context === 'thirdperson_lefthand' ? display.thirdperson_righthand : undefined) ?? {};
  const model: ItemModel = {
    display: { rotation: d.rotation ?? [0, 0, 0], translation: d.translation ?? [0, 0, 0], scale: d.scale ?? [1, 1, 1] },
    ...(item.glint ? { glint: true } : {}),
  };

  if (picked.special) {
    const png = picked.special === 'shield' ? assets.png('entity/shield_base_nopattern') : undefined;
    return png ? { ...model, elements: SHIELD, textures: { shield: png } } : undefined;
  }
  if (flat) {
    model.layers = [];
    for (let i = 0; textures[`layer${i}`]; i++) {
      const id = texture(`#layer${i}`);
      const png = id && assets.png(id);
      if (png) model.layers.push({ png, tint: tintOf(picked.tints[i], item) });
    }
    return model.layers.length ? model : undefined;
  }
  if (!elements?.length) return undefined;
  model.textures = {};
  model.elements = [];
  for (const e of elements) {
    const faces: ModelElement['faces'] = {};
    for (const [side, f] of Object.entries<any>(e.faces ?? {})) {
      const id = texture(f.texture);
      if (!id) continue;
      const png = model.textures[id] ?? assets.png(id);
      if (!png) continue;
      model.textures[id] = png;
      faces[side as keyof typeof faces] = { uv: f.uv, texture: id, rotation: f.rotation, tint: f.tintindex === undefined ? undefined : tintOf(picked.tints[f.tintindex], item) };
    }
    model.elements.push({ from: e.from, to: e.to, rotation: e.rotation, faces });
  }
  return model;
}

// ---------------- броня ----------------

function armorPiece(assets: GameAssets, item: GameItem | undefined, kind: 'humanoid' | 'humanoid_leggings' | 'wings'): ArmorPiece | undefined {
  if (!item?.asset) return undefined;
  const layers: ArmorPiece['layers'] = [];
  for (const l of assets.json('equipment', item.asset)?.layers?.[kind] ?? []) {
    const [ns, name] = full(l.texture).split(':');
    const png = assets.png(`${ns}:entity/equipment/${kind}/${name}`);
    if (!png) continue;
    // Слой «только для крашеных» (default не задан) у некрашеной брони не виден.
    const tint = l.dyeable ? (item.color ?? l.dyeable.color_when_undyed) : undefined;
    if (l.dyeable && tint === undefined) continue;
    layers.push({ png, tint: tint === undefined ? undefined : tint & 0xffffff });
  }
  if (!layers.length) return undefined;
  if (item.trim && kind !== 'wings') {
    const [ns, pattern] = full(item.trim.pattern).split(':');
    const material = full(item.trim.material).split(':')[1];
    const base = full(item.asset).split(':')[1];
    const png = assets.png(`${ns}:trims/entity/${kind}/${pattern}`);
    const from = assets.png('trims/color_palettes/trim_palette');
    // Отделка из того же металла, что и броня, в игре темнее — иначе её не видно.
    const to = (material === base && assets.png(`trims/color_palettes/${material}_darker`)) || assets.png(`trims/color_palettes/${material}`);
    if (png && from && to) layers.push({ png, palette: { from, to } });
  }
  return { layers, ...(item.glint ? { glint: true } : {}) };
}

// ---------------- скин ----------------

const downloaded = new Map<string, string>();

async function mojangTexture(url: string | undefined): Promise<string | undefined> {
  const hash = url && TEXTURE_URL.exec(url)?.[1];
  if (!hash) return undefined;
  const known = downloaded.get(hash);
  if (known) return known;
  try {
    const res = await net.fetch(`https://textures.minecraft.net/texture/${hash}`, { redirect: 'error', signal: AbortSignal.timeout(8000) });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const png = Buffer.from(await res.arrayBuffer());
    if (png.length > 512 * 1024 || png.toString('latin1', 1, 4) !== 'PNG') throw new Error('это не PNG');
    downloaded.set(hash, dataUrl(png));
    return downloaded.get(hash);
  } catch (e: any) {
    log.warn('Скин не скачался', e?.message ?? e);
    return undefined;
  }
}

/** Как в игре: без своего скина внешность зависит от UUID (UUID.hashCode по модулю 18, сначала «тонкие»). */
function defaultSkin(uuid: string): { name: string; slim: boolean } {
  const hex = uuid.replace(/-/g, '').padEnd(32, '0');
  let hash = 0;
  for (let i = 0; i < 32; i += 8) hash ^= parseInt(hex.slice(i, i + 8), 16);
  const n = DEFAULT_SKINS.length * 2;
  const i = (((hash | 0) % n) + n) % n;
  return { name: DEFAULT_SKINS[i % DEFAULT_SKINS.length], slim: i < DEFAULT_SKINS.length };
}

// ---------------- всё вместе ----------------

const ISLAND = { grass: 'grass_block', dirt: 'dirt', melon: 'melon', lantern: 'lantern', poppy: 'poppy', dandelion: 'dandelion' } as const;

export async function loadCharacter(game: Pick<GameProfile, 'uuid' | 'skin' | 'equipment'>, lang: Lang): Promise<Character> {
  const assets = gameAssets();
  const [own, cape] = await Promise.all([mojangTexture(game.skin?.url), mojangTexture(game.skin?.cape)]);
  const standard = defaultSkin(game.uuid);
  const c: Character = {
    key: '',
    skin: own ?? assets?.png(`entity/player/${standard.slim ? 'slim' : 'wide'}/${standard.name}`),
    slim: own ? game.skin!.slim : standard.slim,
    cape,
    armor: {},
    island: {},
    gear: {},
  };
  const worn = game.equipment ?? {};
  if (assets) {
    c.armor = {
      head: armorPiece(assets, worn.head, 'humanoid'),
      chest: armorPiece(assets, worn.chest, 'humanoid'),
      legs: armorPiece(assets, worn.legs, 'humanoid_leggings'),
      feet: armorPiece(assets, worn.feet, 'humanoid'),
    };
    c.wings = armorPiece(assets, worn.chest, 'wings');
    if (worn.head && !c.armor.head) c.hat = itemModel(assets, worn.head, 'head');
    if (worn.hand) c.hand = itemModel(assets, worn.hand, 'thirdperson_righthand');
    if (worn.offhand) c.offhand = itemModel(assets, worn.offhand, 'thirdperson_lefthand');
    c.glint = assets.png('misc/enchanted_glint_armor');
    for (const [k, id] of Object.entries(ISLAND)) c.island[k as keyof typeof ISLAND] = itemModel(assets, { id: `minecraft:${id}`, count: 1 }, 'gui');
  }
  // Без установленной игры нет ни рисунков, ни русских названий — в ячейке останется id предмета.
  const words = assets ? language(lang, assets) : {};
  for (const slot of GEAR_SLOTS) {
    const item = worn[slot];
    if (!item) continue;
    const name = item.name ?? words[item.nameKey ?? ''] ?? item.id.replace('minecraft:', '');
    c.gear[slot] = { name, count: item.count, durability: item.durability, icon: assets ? itemModel(assets, item, 'gui') : undefined };
  }
  c.key = crypto.createHash('sha1').update(JSON.stringify({ ...c, gear: null })).digest('hex');
  return c;
}
