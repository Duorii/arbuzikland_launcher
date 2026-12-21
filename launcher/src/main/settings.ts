import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { CONFIG } from '../shared/config';
import type { Settings } from '../shared/ipc';
import { sharedDataDir } from './instance';

/** Настройки общие для всех окон лаунчера (память, разрешение, язык), аккаунты — у каждого окна свои. */
const file = () => path.join(sharedDataDir(), 'settings.json');

export function totalMemoryMb(): number {
  return Math.floor(os.totalmem() / 1024 / 1024);
}

/** Рекомендация: половина ОЗУ, но в пределах 3–6 ГБ — для сборки с Sodium/Lithium больше не нужно. */
export function recommendedMemoryMb(): number {
  const half = Math.floor(totalMemoryMb() / 2 / 512) * 512;
  return Math.max(3072, Math.min(6144, half));
}

export function maxMemoryMb(): number {
  return Math.max(CONFIG.memory.min, Math.min(CONFIG.memory.maxCap, totalMemoryMb() - 2048));
}

function defaults(): Settings {
  return {
    memoryMb: Math.min(recommendedMemoryMb(), maxMemoryMb()),
    width: 1280,
    height: 720,
    fullscreen: false,
    animatedBackground: true,
    motion: true,
    lang: 'ru',
    closeOnLaunch: false,
    closeToTray: true,
  };
}

const listeners = new Set<() => void>();

export function onSettingsChanged(l: () => void): void {
  listeners.add(l);
}

let cache: Settings | null = null;
let cacheMtime = -1;

function fileMtime(): number {
  try {
    return fs.statSync(file()).mtimeMs;
  } catch {
    return 0;
  }
}

/** Если настройки поменяли в другом окне лаунчера, подхватываем их. */
export function getSettings(): Settings {
  const mtime = fileMtime();
  if (cache && mtime === cacheMtime) return cache;
  try {
    cache = sanitize({ ...defaults(), ...JSON.parse(fs.readFileSync(file(), 'utf8')) });
  } catch {
    cache = defaults();
  }
  cacheMtime = mtime;
  return cache;
}

function clampInt(v: unknown, min: number, max: number, def: number): number {
  const n = typeof v === 'number' && Number.isFinite(v) ? Math.round(v) : def;
  return Math.min(max, Math.max(min, n));
}

function sanitize(s: Partial<Settings>): Settings {
  const d = defaults();
  return {
    memoryMb: Math.round(clampInt(s.memoryMb, CONFIG.memory.min, maxMemoryMb(), d.memoryMb) / 256) * 256,
    width: clampInt(s.width, 854, 7680, d.width),
    height: clampInt(s.height, 480, 4320, d.height),
    fullscreen: typeof s.fullscreen === 'boolean' ? s.fullscreen : d.fullscreen,
    animatedBackground: typeof s.animatedBackground === 'boolean' ? s.animatedBackground : d.animatedBackground,
    motion: typeof s.motion === 'boolean' ? s.motion : d.motion,
    lang: s.lang === 'en' ? 'en' : 'ru',
    closeOnLaunch: typeof s.closeOnLaunch === 'boolean' ? s.closeOnLaunch : d.closeOnLaunch,
    closeToTray: typeof s.closeToTray === 'boolean' ? s.closeToTray : d.closeToTray,
  };
}

export function setSettings(patch: unknown): Settings {
  const p = patch && typeof patch === 'object' ? (patch as Partial<Settings>) : {};
  cache = sanitize({ ...getSettings(), ...p });
  fs.mkdirSync(path.dirname(file()), { recursive: true });
  // Атомарно: другое окно лаунчера может читать файл в этот момент.
  const tmp = `${file()}.${process.pid}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(cache, null, 2));
  fs.renameSync(tmp, file());
  cacheMtime = fileMtime();
  for (const l of listeners) l();
  return cache;
}
