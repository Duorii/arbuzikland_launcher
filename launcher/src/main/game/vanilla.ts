import { app, net } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import { CONFIG } from '../../shared/config';
import { assertHttps } from '../auth/http';
import type { DownloadTask } from './downloader';
import { hashFile, pool } from './hash';
import { safeJoin } from '../paths';
import { log } from '../log';

/**
 * Режим vanilla: Minecraft, Java, Fabric и моды качаются напрямую из официальных источников
 * (Mojang, Fabric, Modrinth) и сверяются с их же хешами (SHA-1). Ничего не раздаётся с нашего сервера.
 *
 * Игроку можно менять только ресурспаки, шейдеры, миры, скриншоты, логи и настройки
 * (options.txt, config/). Чужие .jar в mods/ удаляются перед каждым запуском.
 */

const UA = () => `ArbuzikLandClient/${app.getVersion()} (arbuzikland.fun)`;
const JAVA_RUNTIME_INDEX = 'https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';
const VERSION_MANIFEST = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';

type Rule = { action: 'allow' | 'disallow'; os?: { name?: string; arch?: string }; features?: Record<string, boolean> };

export interface VanillaFile {
  rel: string; // путь от корня игры, через '/'
  url: string;
  size: number; // 0 — неизвестен
  sha1: string; // '' — источник не дал хеш (только Fabric-библиотеки без хеша)
  executable?: boolean;
}

export interface VanillaBuild {
  files: VanillaFile[];
  assets: { id: string; indexRel: string };
  links: { rel: string; target: string }[]; // симлинки Java на macOS/Linux
  launch: {
    java: string; // rel
    classpath: string[]; // rel
    mainClass: string;
    versionName: string;
    jvmArgs: string[];
    gameArgs: string[];
  };
}

export interface VanillaPlan {
  build: VanillaBuild;
  downloads: DownloadTask[];
  extras: string[];
}

// ---------- платформа и правила Mojang ----------

const mojangOs = () => (process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'osx' : 'linux');
const isArm = () => process.arch === 'arm64';

function javaPlatform(): string {
  if (process.platform === 'win32') return isArm() ? 'windows-arm64' : 'windows-x64';
  if (process.platform === 'darwin') return isArm() ? 'mac-os-arm64' : 'mac-os';
  return 'linux';
}

export function rulesAllow(rules: Rule[] | undefined): boolean {
  if (!rules?.length) return true;
  let ok = false;
  for (const r of rules) {
    if (r.features) continue; // демо-режим, quickPlay, своё разрешение — лаунчер выставляет сам
    const nameOk = !r.os?.name || r.os.name === mojangOs();
    const archOk = !r.os?.arch || (r.os.arch === 'x86' ? false : r.os.arch === (isArm() ? 'arm64' : 'x86_64'));
    if (nameOk && archOk) ok = r.action === 'allow';
  }
  return ok;
}

/** Отбрасывает нативные библиотеки чужой архитектуры (natives-windows-arm64 на x64 и т.п.). */
export function nativeArchOk(name: string): boolean {
  const classifier = name.split(':')[3] ?? '';
  if (!classifier.startsWith('natives-')) return true;
  if (classifier.endsWith('-x86')) return false;
  if (classifier.endsWith('-arm64')) return isArm();
  if (mojangOs() === 'osx') return true;
  return !isArm();
}

export function argStrings(list: unknown[] | undefined): string[] {
  const out: string[] = [];
  for (const a of list ?? []) {
    if (typeof a === 'string') out.push(a);
    else if (a && typeof a === 'object') {
      const o = a as { rules?: Rule[]; value: string | string[] };
      if (o.rules?.some((r) => r.features)) continue;
      if (rulesAllow(o.rules)) out.push(...(Array.isArray(o.value) ? o.value : [o.value]));
    }
  }
  return out;
}

export function mavenPath(coord: string): string {
  const [group, artifact, version, classifier] = coord.split(':');
  return `${group.replace(/\./g, '/')}/${artifact}/${version}/${artifact}-${version}${classifier ? `-${classifier}` : ''}.jar`;
}

const libKey = (name: string) => {
  const [g, a, , c] = name.split(':');
  return `${g}:${a}${c ? ':' + c : ''}`;
};

// ---------- сеть с запасной копией на диске ----------

/** JSON из сети; при неудаче — последняя сохранённая копия (можно играть без интернета, если всё уже скачано). */
async function getJson<T = any>(root: string, url: string, cacheName: string): Promise<T> {
  assertHttps(url, CONFIG.downloadHosts);
  const cacheFile = path.join(root, '.launcher', 'meta', cacheName);
  try {
    const res = await net.fetch(url, { headers: { 'User-Agent': UA(), Accept: 'application/json' }, cache: 'no-store' });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const text = await res.text();
    const json = JSON.parse(text) as T;
    fs.mkdirSync(path.dirname(cacheFile), { recursive: true });
    fs.writeFileSync(cacheFile, text);
    return json;
  } catch (e: any) {
    try {
      const json = JSON.parse(fs.readFileSync(cacheFile, 'utf8')) as T;
      log.warn(`${url} недоступен (${e?.message ?? e}) — беру сохранённую копию`);
      return json;
    } catch {
      log.warn(`${url}: ${e?.message ?? e}`);
      throw new Error(`Нет связи с ${new URL(url).hostname}. Проверьте интернет и нажмите «Повторить».`);
    }
  }
}

async function getVerifiedJson<T = any>(root: string, url: string, sha1: string, cacheName: string): Promise<T> {
  const data = await getJson<T>(root, url, cacheName);
  const cacheFile = path.join(root, '.launcher', 'meta', cacheName);
  if ((await hashFile(cacheFile, 'sha1')) !== sha1) {
    fs.rmSync(cacheFile, { force: true });
    throw new Error(`Файл ${cacheName} повреждён (SHA-1 не совпал). Попробуйте ещё раз.`);
  }
  return data;
}

// ---------- сборка списка файлов ----------

async function resolveMods(root: string, mc: string): Promise<VanillaFile[]> {
  const q = `loaders=${encodeURIComponent('["fabric"]')}&game_versions=${encodeURIComponent(`["${mc}"]`)}`;
  const files: VanillaFile[] = [];
  const seen = new Set<string>();
  const queue: string[] = [...CONFIG.vanillaMods];
  while (queue.length) {
    const id = queue.shift()!;
    if (seen.has(id)) continue;
    seen.add(id);
    let versions: any[];
    try {
      versions = await getJson<any[]>(root, `https://api.modrinth.com/v2/project/${encodeURIComponent(id)}/version?${q}`, `modrinth-${id}.json`);
    } catch (e: any) {
      log.warn(`Мод ${id} пропущен: ${e?.message ?? e}`);
      continue;
    }
    const v = versions.find((x) => x.version_type === 'release') ?? versions[0];
    if (!v) {
      log.warn(`Мод ${id}: нет версии для Fabric ${mc} — пропускаю`);
      continue;
    }
    seen.add(v.project_id);
    const f = v.files.find((x: any) => x.primary) ?? v.files[0];
    if (!f?.hashes?.sha1 || !/^[\w.+-]+\.jar$/.test(f.filename)) continue;
    files.push({ rel: `mods/${f.filename}`, url: f.url, size: f.size, sha1: f.hashes.sha1 });
    for (const d of v.dependencies ?? []) if (d.dependency_type === 'required' && d.project_id && !seen.has(d.project_id)) queue.push(d.project_id);
  }
  return files;
}

async function resolveJava(root: string, component: string): Promise<{ files: VanillaFile[]; links: { rel: string; target: string }[]; java: string }> {
  const plat = javaPlatform();
  const index = await getJson<any>(root, JAVA_RUNTIME_INDEX, 'java-runtime.json');
  const entry = index?.[plat]?.[component]?.[0];
  if (!entry?.manifest?.url) throw new Error(`Mojang не предоставляет Java (${component}) для ${plat}`);
  const manifest = await getVerifiedJson<any>(root, entry.manifest.url, entry.manifest.sha1, `java-${component}-${plat}.json`);
  const base = `runtime/${component}`;
  const files: VanillaFile[] = [];
  const links: { rel: string; target: string }[] = [];
  for (const [p, f] of Object.entries<any>(manifest.files)) {
    if (p.includes('..')) continue;
    if (f.type === 'file' && f.downloads?.raw) {
      files.push({ rel: `${base}/${p}`, url: f.downloads.raw.url, size: f.downloads.raw.size, sha1: f.downloads.raw.sha1, executable: !!f.executable });
    } else if (f.type === 'link' && process.platform !== 'win32' && typeof f.target === 'string') {
      links.push({ rel: `${base}/${p}`, target: f.target });
    }
  }
  const java =
    process.platform === 'win32' ? `${base}/bin/javaw.exe` : process.platform === 'darwin' ? `${base}/jre.bundle/Contents/Home/bin/java` : `${base}/bin/java`;
  return { files, links, java };
}

export async function resolveBuild(root: string): Promise<VanillaBuild> {
  const mc = CONFIG.minecraftVersion;
  const vm = await getJson<any>(root, VERSION_MANIFEST, 'version_manifest_v2.json');
  const ver = vm.versions?.find((v: any) => v.id === mc);
  if (!ver) throw new Error(`Mojang не знает версию ${mc}`);
  const vjson = await getVerifiedJson<any>(root, ver.url, ver.sha1, `${mc}.json`);

  const files: VanillaFile[] = [];
  const clientRel = `versions/${mc}/${mc}.jar`;
  files.push({ rel: clientRel, url: vjson.downloads.client.url, size: vjson.downloads.client.size, sha1: vjson.downloads.client.sha1 });

  const ai = vjson.assetIndex;
  const indexRel = `assets/indexes/${ai.id}.json`;
  files.push({ rel: indexRel, url: ai.url, size: ai.size, sha1: ai.sha1 });

  const jvmExtra: string[] = [];
  const logCfg = vjson.logging?.client;
  if (logCfg?.file?.url && logCfg.argument) {
    const rel = `assets/log_configs/${logCfg.file.id}`;
    files.push({ rel, url: logCfg.file.url, size: logCfg.file.size, sha1: logCfg.file.sha1 });
    jvmExtra.push(String(logCfg.argument).replace('${path}', '${log_config_path}'));
  }

  // Fabric
  const loaders = await getJson<any[]>(root, `https://meta.fabricmc.net/v2/versions/loader/${mc}`, `fabric-loaders-${mc}.json`);
  const loaderVer = loaders.find((l) => l.loader?.stable)?.loader.version ?? loaders[0]?.loader?.version;
  if (!loaderVer) throw new Error(`Fabric пока не поддерживает Minecraft ${mc}`);
  const fabric = await getJson<any>(root, `https://meta.fabricmc.net/v2/versions/loader/${mc}/${loaderVer}/profile/json`, `fabric-${mc}-${loaderVer}.json`);

  // Библиотеки: Fabric приоритетнее ванилы при совпадении group:artifact.
  const classpath: string[] = [];
  const seenKey = new Set<string>();
  const seenRel = new Set<string>();
  for (const lib of fabric.libraries as { name: string; url?: string; sha1?: string; size?: number }[]) {
    const rel = `libraries/${mavenPath(lib.name)}`;
    if (!seenRel.has(rel)) {
      seenRel.add(rel);
      const repo = (lib.url ?? 'https://maven.fabricmc.net/').replace(/\/?$/, '/');
      files.push({ rel, url: repo + mavenPath(lib.name), size: lib.size ?? 0, sha1: lib.sha1 ?? '' });
    }
    seenKey.add(libKey(lib.name));
    classpath.push(rel);
  }
  for (const lib of vjson.libraries as { name: string; rules?: Rule[]; downloads?: { artifact?: { path: string; sha1: string; size: number; url: string } } }[]) {
    const art = lib.downloads?.artifact;
    if (!art || !rulesAllow(lib.rules) || !nativeArchOk(lib.name) || seenKey.has(libKey(lib.name))) continue;
    const rel = `libraries/${art.path}`;
    if (!seenRel.has(rel)) {
      seenRel.add(rel);
      files.push({ rel, url: art.url, size: art.size, sha1: art.sha1 });
    }
    seenKey.add(libKey(lib.name));
    classpath.push(rel);
  }
  classpath.push(clientRel);

  const java = await resolveJava(root, vjson.javaVersion?.component ?? 'java-runtime-delta');
  files.push(...java.files);
  files.push(...(await resolveMods(root, mc)));

  return {
    files,
    assets: { id: ai.id, indexRel },
    links: java.links,
    launch: {
      java: java.java,
      classpath,
      mainClass: fabric.mainClass,
      versionName: fabric.id ?? `fabric-loader-${loaderVer}-${mc}`,
      jvmArgs: [...jvmExtra, ...argStrings(vjson.arguments?.jvm), ...argStrings(fabric.arguments?.jvm)],
      gameArgs: [...argStrings(vjson.arguments?.game), ...argStrings(fabric.arguments?.game)],
    },
  };
}

// ---------- проверка файлов ----------

/** Кеш проверенных файлов: путь → "размер:mtime:хеш". Повторно хешируем только изменившиеся файлы. */
class VerifiedCache {
  private map: Record<string, string> = {};
  private dirty = false;
  constructor(private file: string) {
    try {
      this.map = JSON.parse(fs.readFileSync(file, 'utf8'));
    } catch {
      this.map = {};
    }
  }
  async matches(abs: string, rel: string, size: number, sha1: string, full: boolean): Promise<boolean> {
    let st: fs.Stats;
    try {
      st = fs.lstatSync(abs);
    } catch {
      return false;
    }
    if (!st.isFile() || (size > 0 && st.size !== size)) return false;
    if (!sha1) return st.size > 0;
    const key = `${st.size}:${Math.floor(st.mtimeMs)}:${sha1}`;
    if (!full && this.map[rel] === key) return true;
    const ok = (await hashFile(abs, 'sha1')) === sha1;
    if (ok) this.map[rel] = key;
    else delete this.map[rel];
    this.dirty = true;
    return ok;
  }
  save(): void {
    if (!this.dirty) return;
    fs.mkdirSync(path.dirname(this.file), { recursive: true });
    fs.writeFileSync(this.file, JSON.stringify(this.map));
  }
}

export async function planVanilla(root: string, full: boolean, onProgress: (done: number, total: number) => void): Promise<VanillaPlan> {
  const build = await resolveBuild(root);
  const cache = new VerifiedCache(path.join(root, '.launcher', 'verified.json'));
  const downloads: DownloadTask[] = [];
  const total = build.files.length;
  let done = 0;

  await pool(build.files, 16, async (f) => {
    const abs = safeJoin(root, f.rel);
    if (!(await cache.matches(abs, f.rel, f.size, f.sha1, full))) {
      downloads.push({ url: f.url, dest: abs, size: f.size, hash: f.sha1, algo: 'sha1', executable: f.executable });
    }
    onProgress(++done, total);
  });

  // Ассеты: сверка по размеру, при «Проверить и восстановить» — ещё и по SHA-1.
  const indexAbs = safeJoin(root, build.assets.indexRel);
  if (!downloads.some((d) => d.dest === indexAbs)) downloads.push(...(await assetTasks(root, build, full, cache)));
  cache.save();

  return { build, downloads, extras: findExtraMods(root, build) };
}

/** Задачи на ассеты по уже скачанному индексу. */
export async function assetTasks(root: string, build: VanillaBuild, full: boolean, cache?: VerifiedCache): Promise<DownloadTask[]> {
  const index = JSON.parse(fs.readFileSync(safeJoin(root, build.assets.indexRel), 'utf8')) as { objects: Record<string, { hash: string; size: number }> };
  const tasks: DownloadTask[] = [];
  const seen = new Set<string>();
  const c = cache ?? new VerifiedCache(path.join(root, '.launcher', 'verified.json'));
  await pool(Object.values(index.objects), 32, async (o) => {
    if (seen.has(o.hash) || !/^[0-9a-f]{40}$/.test(o.hash)) return;
    seen.add(o.hash);
    const rel = `assets/objects/${o.hash.slice(0, 2)}/${o.hash}`;
    const abs = safeJoin(root, rel);
    let ok: boolean;
    if (full) ok = await c.matches(abs, rel, o.size, o.hash, true);
    else {
      try {
        ok = fs.statSync(abs).size === o.size;
      } catch {
        ok = false;
      }
    }
    if (!ok) tasks.push({ url: `https://resources.download.minecraft.net/${o.hash.slice(0, 2)}/${o.hash}`, dest: abs, size: o.size, hash: o.hash, algo: 'sha1' });
  });
  if (!cache) c.save();
  return tasks;
}

/** Любой файл в mods/, которого нет в сборке, удаляется — свои моды ставить нельзя. */
function findExtraMods(root: string, build: VanillaBuild): string[] {
  const expected = new Set(build.files.filter((f) => f.rel.startsWith('mods/')).map((f) => path.normalize(safeJoin(root, f.rel))));
  const dir = path.join(root, 'mods');
  const extras: string[] = [];
  const walk = (d: string) => {
    let entries: fs.Dirent[];
    try {
      entries = fs.readdirSync(d, { withFileTypes: true });
    } catch {
      return;
    }
    for (const e of entries) {
      const p = path.normalize(path.join(d, e.name));
      if (e.isDirectory() && !e.isSymbolicLink()) walk(p);
      else if (!expected.has(p) && !p.endsWith('.part')) extras.push(p);
    }
  };
  walk(dir);
  return extras;
}

/** Симлинки внутри Java (macOS/Linux). */
export function applyLinks(root: string, build: VanillaBuild): void {
  for (const l of build.links) {
    const abs = safeJoin(root, l.rel);
    try {
      const cur = fs.readlinkSync(abs);
      if (cur === l.target) continue;
      fs.rmSync(abs, { force: true });
    } catch {
      /* ссылки ещё нет */
    }
    fs.mkdirSync(path.dirname(abs), { recursive: true });
    fs.symlinkSync(l.target, abs);
  }
}
