import fs from 'node:fs';
import path from 'node:path';
import type { Manifest, ManifestFile } from './manifest';
import { fileUrl } from './manifest';
import type { DownloadTask } from './downloader';
import { hashFile, pool } from './hash';
import { platformKey, safeJoin } from '../paths';
import { log } from '../log';

/**
 * Что игроку можно менять. Эти пути НИКОГДА не попадают в манифест (скрипт сборки их тоже
 * исключает) и не проверяются. Всё остальное, что есть в манифесте, приводится к эталону.
 */
export const MUTABLE_PATHS = [
  'resourcepacks/',
  'shaderpacks/',
  'screenshots/',
  'logs/',
  'options.txt',
  'config/sodium-options.json',
  'config/iris.properties',
];

/** Папки, в которых лишние файлы удаляются целиком (mods) или удаляются лишние .jar. */
const STRICT_DIRS = ['mods'];
const JAR_GUARDED_DIRS = ['libraries', 'versions', 'runtime', 'config', 'mods'];

export function isMutable(rel: string): boolean {
  return MUTABLE_PATHS.some((p) => (p.endsWith('/') ? rel.startsWith(p) : rel === p));
}

export function filesForPlatform(m: Manifest): ManifestFile[] {
  const key = platformKey();
  return m.files.filter((f) => (!f.platform || f.platform === key) && !isMutable(f.path));
}

export interface Plan {
  downloads: DownloadTask[];
  extras: string[]; // абсолютные пути лишних файлов
  checked: number;
}

/**
 * Сравнивает папку игры с манифестом.
 * full=false: размер + SHA-256 для всех файлов манифеста, для ассетов Mojang — только размер.
 * full=true («Проверить и восстановить»): ещё и SHA-1 каждого ассета.
 */
export async function buildPlan(
  root: string,
  m: Manifest,
  full: boolean,
  onProgress: (done: number, total: number) => void,
): Promise<Plan> {
  const files = filesForPlatform(m);
  const downloads: DownloadTask[] = [];
  const expected = new Set<string>();
  let done = 0;

  const assetsIndexFile = files.find((f) => f.path === m.assets.index);
  if (!assetsIndexFile) throw new Error('В манифесте нет asset index');

  const total = files.length;
  await pool(files, 16, async (f) => {
    const abs = safeJoin(root, f.path);
    expected.add(path.normalize(abs));
    if (!(await matches(abs, f.size, f.sha256, 'sha256'))) {
      downloads.push({ url: fileUrl(f), dest: abs, size: f.size, hash: f.sha256, algo: 'sha256', executable: f.executable });
    }
    onProgress(++done, total);
  });

  // Ассеты: индекс сам защищён манифестом, объекты сверяются по SHA-1 из индекса.
  const indexAbs = safeJoin(root, m.assets.index);
  const indexFresh = downloads.some((d) => d.dest === indexAbs);
  if (!indexFresh) {
    const index = JSON.parse(fs.readFileSync(indexAbs, 'utf8')) as { objects: Record<string, { hash: string; size: number }> };
    const objs = Object.values(index.objects);
    const seen = new Set<string>();
    await pool(objs, 32, async (o) => {
      if (seen.has(o.hash) || !/^[0-9a-f]{40}$/.test(o.hash)) return;
      seen.add(o.hash);
      const rel = `assets/objects/${o.hash.slice(0, 2)}/${o.hash}`;
      const abs = safeJoin(root, rel);
      const ok = full ? await matches(abs, o.size, o.hash, 'sha1') : sizeMatches(abs, o.size);
      if (!ok) {
        downloads.push({ url: `${m.assets.baseUrl.replace(/\/$/, '')}/${o.hash.slice(0, 2)}/${o.hash}`, dest: abs, size: o.size, hash: o.hash, algo: 'sha1' });
      }
    });
  }

  const extras = findExtras(root, expected);
  return { downloads, extras, checked: total };
}

/** Вызывается после загрузки свежего asset index (первый запуск / смена версии). */
export async function assetDownloads(root: string, m: Manifest): Promise<DownloadTask[]> {
  const plan = await buildPlan(root, m, false, () => undefined);
  return plan.downloads;
}

async function matches(abs: string, size: number, hash: string, algo: 'sha256' | 'sha1'): Promise<boolean> {
  try {
    const st = fs.statSync(abs);
    if (!st.isFile() || st.size !== size) return false;
    return (await hashFile(abs, algo)) === hash;
  } catch {
    return false;
  }
}

function sizeMatches(abs: string, size: number): boolean {
  try {
    return fs.statSync(abs).size === size;
  } catch {
    return false;
  }
}

function walk(dir: string, out: string[]): void {
  let entries: fs.Dirent[];
  try {
    entries = fs.readdirSync(dir, { withFileTypes: true });
  } catch {
    return;
  }
  for (const e of entries) {
    const p = path.join(dir, e.name);
    if (e.isSymbolicLink()) out.push(p); // симлинки в защищённых папках не допускаются
    else if (e.isDirectory()) walk(p, out);
    else out.push(p);
  }
}

function findExtras(root: string, expected: Set<string>): string[] {
  const extras: string[] = [];
  for (const dir of JAR_GUARDED_DIRS) {
    const all: string[] = [];
    walk(path.join(root, dir), all);
    for (const abs of all) {
      const norm = path.normalize(abs);
      if (expected.has(norm) || norm.endsWith('.part')) continue;
      const rel = path.relative(root, norm).split(path.sep).join('/');
      if (isMutable(rel)) continue;
      const strict = STRICT_DIRS.some((d) => rel.startsWith(d + '/'));
      const isCode = /\.(jar|zip|class|dll|so|dylib|jnilib)$/i.test(norm) || fs.lstatSync(norm).isSymbolicLink();
      if (strict || isCode) extras.push(norm);
    }
  }
  return extras;
}

export function removeExtras(extras: string[]): void {
  for (const f of extras) {
    try {
      fs.rmSync(f, { force: true });
      log.info(`Удалён лишний файл: ${f}`);
    } catch (e) {
      log.warn(`Не удалось удалить ${f}`, e);
      throw new Error(`Не удалось удалить лишний файл ${path.basename(f)} — закройте игру и попробуйте снова`);
    }
  }
}
