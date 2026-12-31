import { spawn, type ChildProcess } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { app, net } from 'electron';
import { CONFIG } from '../../shared/config';
import type { Settings } from '../../shared/ipc';
import { assertHttps } from '../auth/http';
import { gameLogFile, safeJoin } from '../paths';
import { log } from '../log';
import { firstRunOptions } from './launch';
import { otherGamesRunning } from './running';
import type { DownloadTask } from './downloader';
import type { GameSession } from '../auth/backend';

/**
 * ЛОКАЛЬНЫЙ ЗАПУСК (тестовая сборка, ARBUZIK_DEMO=1).
 *
 * Пока нет бэкенда и подписанного манифеста, лаунчер сам ставит Minecraft + Fabric + моды + Java
 * прямо из официальных источников и запускает игру под ником аккаунта (вход подтверждает мод arbuzik-guard), сразу подключаясь
 * к localhost:25565.
 *
 *  - Minecraft, библиотеки, ассеты, Java 21 — Mojang (piston-meta / piston-data / libraries / resources);
 *  - Fabric Loader — meta.fabricmc.net + maven.fabricmc.net;
 *  - моды — Modrinth (api.modrinth.com + cdn.modrinth.com).
 * Каждый файл сверяется с SHA-1 источника. Локальный Paper должен быть с online-mode=false.
 */

const MOJANG_VERSIONS = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';
/** Публичный индекс Java-рантаймов Mojang (тот же, что у официального лаунчера). */
const JAVA_RUNTIMES = 'https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';
/** Моды тестового клиента — как в backend/client.config.json. Мод без версии под 1.21.11 пропускается. */
const LOCAL_MODS = ['sodium', 'lithium', 'ferrite-core', 'immediatelyfast', 'entityculling', 'iris', 'modmenu'];
const REQUIRED_MODS = [
  {
    "path": "mods/fabric-api-0.141.7+1.21.11.jar",
    "url": "https://cdn.modrinth.com/data/P7dR8mSH/versions/aBAd8A8F/fabric-api-0.141.7%2B1.21.11.jar",
    "size": 2426111,
    "sha1": "e5805026aba354802b6117cc69ec483650909a73"
  },
  {
    "path": "mods/hand-shaker-fabric-7.0.1-1.21-s.jar",
    "url": "https://cdn.modrinth.com/data/pdGDkQiy/versions/jMuV9ydH/hand-shaker-fabric-7.0.1-1.21-s.jar",
    "size": 3545244,
    "sha1": "a5c0478b79c6e0d617c1ce8968ba55b90a576934"
  },
  {
    "path": "mods/handlib-1.21.11-0.0.2.jar",
    "url": "https://cdn.modrinth.com/data/5fYSeoOc/versions/b87kshIP/handlib-1.21.11-0.0.2.jar",
    "size": 10606,
    "sha1": "b56b9f866ec2737370d19115895fbc0748ed5740"
  },
  // Голос рядом и пластинки с музыкой (/music). Сервер пускает и без него, но тогда их не слышно.
  {
    "path": "mods/plasmovoice-fabric-1.21.11-2.2.1.jar",
    "url": "https://cdn.modrinth.com/data/1bZhdhsH/versions/y1tjWXYx/plasmovoice-fabric-1.21.11-2.2.1.jar",
    "size": 14496290,
    "sha1": "95b4e8b7f1a2884ae426d70580694b1a91bbd818"
  }
];
const PROFILE_FILE = 'local-profile.json';

type Rule = { action: 'allow' | 'disallow'; os?: { name?: string; arch?: string }; features?: Record<string, boolean> };

export interface LocalProfile {
  minecraft: string;
  fabricLoader: string;
  mainClass: string;
  versionName: string;
  assetIndex: string;
  classpath: string[];
  jvmArgs: string[];
  gameArgs: string[];
  java: string;
  /** Обычные файлы (кроме ассетов): путь относительно папки игры + откуда качать. */
  files: { path: string; url: string; size: number; sha1: string; executable?: boolean }[];
  assets: { hash: string; size: number }[];
  /** Симлинки Java на Linux/macOS. */
  links: { path: string; target: string }[];
  mods: string[];
}

const UA = `ArbuzikLandClient/${app.getVersion()} (local test build)`;

async function getJson<T = any>(url: string): Promise<T> {
  assertHttps(url, CONFIG.downloadHosts);
  for (let attempt = 1; ; attempt++) {
    try {
      const res = await net.fetch(url, { headers: { Accept: 'application/json', 'User-Agent': UA }, cache: 'no-store' });
      assertHttps(res.url || url, CONFIG.downloadHosts);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return (await res.json()) as T;
    } catch (e: any) {
      if (attempt >= 3) throw new Error(`Не удалось получить ${new URL(url).hostname}: ${e?.message ?? e}`);
      await new Promise((r) => setTimeout(r, 800 * attempt));
    }
  }
}

async function getText(url: string): Promise<string> {
  assertHttps(url, CONFIG.downloadHosts);
  const res = await net.fetch(url, { headers: { 'User-Agent': UA }, cache: 'no-store' });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  return (await res.text()).trim();
}

const osName = () => (process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'osx' : 'linux');
const archKey = () => (process.arch === 'arm64' ? 'arm64' : 'x64');

function mavenPath(coord: string): string {
  const [group, artifact, version, classifier] = coord.split(':');
  return `${group.replace(/\./g, '/')}/${artifact}/${version}/${artifact}-${version}${classifier ? `-${classifier}` : ''}.jar`;
}

function rulesAllow(rules: Rule[] | undefined): boolean {
  if (!rules?.length) return true;
  let ok = false;
  for (const r of rules) {
    if (r.features) continue;
    const osMatch = !r.os || ((!r.os.name || r.os.name === osName()) && (!r.os.arch || (r.os.arch === 'x86' ? false : r.os.arch === archKey())));
    if (osMatch) ok = r.action === 'allow';
  }
  return ok;
}

function nativeArchOk(name: string): boolean {
  const classifier = name.split(':')[3] ?? '';
  if (!classifier.startsWith('natives-')) return true;
  if (classifier.endsWith('-x86')) return false;
  if (classifier.endsWith('-arm64')) return archKey() === 'arm64';
  if (osName() === 'osx') return true;
  return archKey() === 'x64';
}

function argStrings(list: unknown[] | undefined): string[] {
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

function javaPlatformKey(): string {
  if (process.platform === 'win32') return process.arch === 'arm64' ? 'windows-arm64' : 'windows-x64';
  if (process.platform === 'darwin') return process.arch === 'arm64' ? 'mac-os-arm64' : 'mac-os';
  return 'linux';
}

/** Собирает список всего, что нужно для игры, из официальных источников. */
async function resolveProfile(onStep: (msg: string) => void): Promise<LocalProfile> {
  const mc = CONFIG.minecraftVersion;
  const files: LocalProfile['files'] = [];

  onStep('Minecraft');
  const vm = await getJson(MOJANG_VERSIONS);
  const ver = vm.versions.find((v: any) => v.id === mc);
  if (!ver) throw new Error(`Mojang не знает версию ${mc}`);
  const vjson = await getJson(ver.url);
  const clientRel = `versions/${mc}/${mc}.jar`;
  const cj = vjson.downloads.client;
  files.push({ path: clientRel, url: cj.url, size: cj.size, sha1: cj.sha1 });
  const ai = vjson.assetIndex;
  files.push({ path: `assets/indexes/${ai.id}.json`, url: ai.url, size: ai.size, sha1: ai.sha1 });

  onStep('Fabric');
  const loaders: any[] = await getJson(`https://meta.fabricmc.net/v2/versions/loader/${mc}`);
  const loaderVer = (loaders.find((l) => l.loader?.stable) ?? loaders[0])?.loader?.version;
  if (!loaderVer) throw new Error(`Fabric ещё не вышел для ${mc}`);
  const fabric = await getJson(`https://meta.fabricmc.net/v2/versions/loader/${mc}/${loaderVer}/profile/json`);

  const classpath: string[] = [];
  const seen = new Set<string>();
  const libKey = (name: string) => {
    const [g, a, , c] = name.split(':');
    return `${g}:${a}${c ? ':' + c : ''}`;
  };
  for (const lib of fabric.libraries as { name: string; url?: string; sha1?: string; size?: number }[]) {
    const rel = `libraries/${mavenPath(lib.name)}`;
    const url = (lib.url ?? 'https://maven.fabricmc.net/').replace(/\/?$/, '/') + mavenPath(lib.name);
    const sha1 = lib.sha1 ?? (await getText(`${url}.sha1`)).slice(0, 40);
    files.push({ path: rel, url, size: lib.size ?? 0, sha1 });
    seen.add(libKey(lib.name));
    classpath.push(rel);
  }
  for (const lib of vjson.libraries as { name: string; rules?: Rule[]; downloads?: { artifact?: { path: string; sha1: string; url: string; size: number } } }[]) {
    const art = lib.downloads?.artifact;
    if (!art || !rulesAllow(lib.rules) || !nativeArchOk(lib.name) || seen.has(libKey(lib.name))) continue;
    const rel = `libraries/${art.path}`;
    files.push({ path: rel, url: art.url, size: art.size, sha1: art.sha1 });
    seen.add(libKey(lib.name));
    classpath.push(rel);
  }
  classpath.push(clientRel);

  onStep('моды');
  const mods: string[] = [];
  for (const mod of REQUIRED_MODS) {
    files.push({ ...mod });
    mods.push(path.basename(mod.path));
  }
  for (const slug of LOCAL_MODS) {
    try {
      const q = `loaders=${encodeURIComponent('["fabric"]')}&game_versions=${encodeURIComponent(`["${mc}"]`)}`;
      const versions: any[] = await getJson(`https://api.modrinth.com/v2/project/${slug}/version?${q}`);
      const v = versions.find((x) => x.version_type === 'release') ?? versions[0];
      const f = v && (v.files.find((x: any) => x.primary) ?? v.files[0]);
      if (!f) {
        log.warn(`Локальный клиент: у мода ${slug} нет версии под ${mc} — пропускаю`);
        continue;
      }
      if (!/^[\w.+-]+\.jar$/.test(f.filename)) continue;
      files.push({ path: `mods/${f.filename}`, url: f.url, size: f.size, sha1: f.hashes.sha1 });
      mods.push(f.filename);
    } catch (e) {
      log.warn(`Локальный клиент: мод ${slug} не получен`, e);
    }
  }

  onStep('Java');
  const component: string = vjson.javaVersion?.component ?? 'java-runtime-delta';
  const runtimes = await getJson(JAVA_RUNTIMES);
  const rt = runtimes[javaPlatformKey()]?.[component]?.[0];
  if (!rt) throw new Error(`Mojang не раздаёт Java (${component}) для этой системы`);
  const rtFiles = await getJson<{ files: Record<string, any> }>(rt.manifest.url);
  const rtRoot = `runtime/${component}`;
  const links: LocalProfile['links'] = [];
  for (const [name, f] of Object.entries(rtFiles.files)) {
    if (name.includes('..')) continue;
    const rel = `${rtRoot}/${name}`;
    if (f.type === 'file' && f.downloads?.raw) {
      files.push({ path: rel, url: f.downloads.raw.url, size: f.downloads.raw.size, sha1: f.downloads.raw.sha1, executable: !!f.executable });
    } else if (f.type === 'link' && typeof f.target === 'string') {
      links.push({ path: rel, target: f.target });
    }
  }
  const java =
    process.platform === 'win32' ? `${rtRoot}/bin/javaw.exe` : process.platform === 'darwin' ? `${rtRoot}/jre.bundle/Contents/Home/bin/java` : `${rtRoot}/bin/java`;

  onStep('ассеты');
  const index = await getJson<{ objects: Record<string, { hash: string; size: number }> }>(ai.url);
  const uniq = new Map<string, number>();
  for (const o of Object.values(index.objects)) if (/^[0-9a-f]{40}$/.test(o.hash)) uniq.set(o.hash, o.size);

  return {
    minecraft: mc,
    fabricLoader: loaderVer,
    mainClass: fabric.mainClass,
    versionName: fabric.id ?? `fabric-loader-${loaderVer}-${mc}`,
    assetIndex: ai.id,
    classpath,
    jvmArgs: [...argStrings(vjson.arguments?.jvm), ...argStrings(fabric.arguments?.jvm)],
    gameArgs: [...argStrings(vjson.arguments?.game), ...argStrings(fabric.arguments?.game)],
    java,
    files,
    assets: [...uniq].map(([hash, size]) => ({ hash, size })),
    links,
    mods,
  };
}

export function readCachedProfile(root: string): LocalProfile | null {
  try {
    return JSON.parse(fs.readFileSync(path.join(root, PROFILE_FILE), 'utf8')) as LocalProfile;
  } catch {
    return null;
  }
}

/** Свежий профиль из интернета; без сети — последний сохранённый. */
export async function loadProfile(root: string, onStep: (msg: string) => void): Promise<LocalProfile> {
  try {
    const p = await resolveProfile(onStep);
    fs.mkdirSync(root, { recursive: true });
    fs.writeFileSync(path.join(root, PROFILE_FILE), JSON.stringify(p));
    return p;
  } catch (e) {
    const cached = readCachedProfile(root);
    if (cached && REQUIRED_MODS.every(m => cached.files.some(f => f.path === m.path && f.sha1 === m.sha1 && f.size === m.size))) {
      log.warn('Нет связи с Mojang/Fabric/Modrinth — запускаю последнюю установленную версию', e);
      return cached;
    }
    throw e;
  }
}

function sizeOk(abs: string, size: number): boolean {
  try {
    const st = fs.statSync(abs);
    return st.isFile() && (size === 0 || st.size === size);
  } catch {
    return false;
  }
}

/** Что не хватает (по размеру; хеш проверяется при каждой загрузке). full=true — перекачать всё. */
export function missingFiles(root: string, p: LocalProfile, full = false): DownloadTask[] {
  const out: DownloadTask[] = [];
  for (const f of p.files) {
    const abs = safeJoin(root, f.path);
    if (full || !sizeOk(abs, f.size)) out.push({ url: f.url, dest: abs, size: f.size, hash: f.sha1, algo: 'sha1', executable: f.executable });
  }
  for (const a of p.assets) {
    const abs = safeJoin(root, `assets/objects/${a.hash.slice(0, 2)}/${a.hash}`);
    if (!sizeOk(abs, a.size)) {
      out.push({ url: `https://resources.download.minecraft.net/${a.hash.slice(0, 2)}/${a.hash}`, dest: abs, size: a.size, hash: a.hash, algo: 'sha1' });
    }
  }
  return out;
}

/**
 * Наши моды, вшитые в установщик (resources/mods, туда CI кладёт arbuzik-client и arbuzik-guard).
 * Копируются в mods/ при каждом запуске, если файл отличается.
 */
function installBundledMods(root: string): string[] {
  const dir = app.isPackaged ? path.join(process.resourcesPath, 'mods') : path.join(app.getAppPath(), 'resources', 'mods');
  const names: string[] = [];
  let list: string[] = [];
  try {
    list = fs.readdirSync(dir);
  } catch {
    return names; // в сборке нет вшитых модов
  }
  for (const name of list) {
    if (!/^[\w.+-]+\.jar$/.test(name)) continue;
    const src = path.join(dir, name);
    const dst = path.join(root, 'mods', name);
    try {
      const a = fs.readFileSync(src);
      let same = false;
      try {
        same = crypto.createHash('sha1').update(fs.readFileSync(dst)).digest('hex') === crypto.createHash('sha1').update(a).digest('hex');
      } catch {
        /* ещё не установлен */
      }
      if (!same) {
        fs.mkdirSync(path.dirname(dst), { recursive: true });
        fs.writeFileSync(dst, a);
        log.info(`Установлен встроенный мод ${name}`);
      }
      names.push(name);
    } catch (e) {
      log.warn(`Встроенный мод ${name} не установлен`, e);
    }
  }
  return names;
}

/** Убирает старые версии наших модов (свои моды игрока в mods/ не трогаем) и создаёт симлинки Java. */
export function finishInstall(root: string, p: LocalProfile): void {
  const ours = [...p.mods, ...installBundledMods(root)];
  const stateFile = path.join(root, 'mods', '.arbuzik-local-mods.json');
  let prev: string[] = [];
  try {
    prev = JSON.parse(fs.readFileSync(stateFile, 'utf8'));
  } catch {
    /* первый запуск */
  }
  for (const old of prev) {
    if (!ours.includes(old) && /^[\w.+-]+\.jar$/.test(old)) fs.rmSync(path.join(root, 'mods', old), { force: true });
  }
  fs.mkdirSync(path.dirname(stateFile), { recursive: true });
  fs.writeFileSync(stateFile, JSON.stringify(ours));

  if (process.platform !== 'win32') {
    for (const l of p.links) {
      const abs = safeJoin(root, l.path);
      try {
        fs.rmSync(abs, { force: true });
        fs.mkdirSync(path.dirname(abs), { recursive: true });
        fs.symlinkSync(l.target, abs);
      } catch (e) {
        log.warn(`Симлинк ${l.path}`, e);
      }
    }
  }
  for (const d of ['shaderpacks', 'resourcepacks', 'screenshots']) fs.mkdirSync(path.join(root, d), { recursive: true });
}

/** UUID офлайн-игрока — так же, как его считает сервер с online-mode=false. */
export function offlineUuid(name: string): string {
  const h = crypto.createHash('md5').update(`OfflinePlayer:${name}`, 'utf8').digest();
  h[6] = (h[6] & 0x0f) | 0x30;
  h[8] = (h[8] & 0x3f) | 0x80;
  const x = h.toString('hex');
  return `${x.slice(0, 8)}-${x.slice(8, 12)}-${x.slice(12, 16)}-${x.slice(16, 20)}-${x.slice(20)}`;
}

const STRIPPED_ENV = ['JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'JAVA_OPTIONS', 'CLASSPATH', 'JAVA_HOME'];

export function launchLocal(o: {
  root: string;
  profile: LocalProfile;
  session: GameSession;
  server: string;
  settings: Settings;
  onExit: (code: number | null) => void;
}): ChildProcess {
  const { root, profile: p, settings } = o;
  const java = safeJoin(root, p.java);
  if (!fs.existsSync(java)) throw new Error('Java не скачалась — нажмите «Проверить и восстановить файлы»');
  const sep = process.platform === 'win32' ? ';' : ':';
  const nativesDir = path.join(root, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });
  firstRunOptions(root, settings.lang);
  // Пока идёт игра из другого окна лаунчера, кеш занят ею — не трогаем.
  if (otherGamesRunning() === 0) fs.rmSync(path.join(root, '.fabric', 'processedMods'), { recursive: true, force: true });
  const uuid = offlineUuid(o.session.name);

  const vars: Record<string, string> = {
    auth_player_name: o.session.name,
    auth_uuid: uuid.replace(/-/g, ''),
    auth_access_token: '0',
    auth_session: '0',
    auth_xuid: '0',
    clientid: '0',
    user_type: 'msa',
    user_properties: '{}',
    version_name: p.versionName,
    version_type: 'release',
    game_directory: root,
    assets_root: path.join(root, 'assets'),
    game_assets: path.join(root, 'assets'),
    assets_index_name: p.assetIndex,
    natives_directory: nativesDir,
    library_directory: path.join(root, 'libraries'),
    classpath_separator: sep,
    classpath: p.classpath.map((r) => safeJoin(root, r)).join(sep),
    launcher_name: 'ArbuzikLandClient',
    launcher_version: app.getVersion(),
    resolution_width: String(settings.width),
    resolution_height: String(settings.height),
  };
  const sub = (a: string) => a.replace(/\$\{([a-z_]+)\}/g, (_, k) => vars[k] ?? '');

  const jvmArgs = [
    `-Xms${Math.min(1024, settings.memoryMb)}M`,
    `-Xmx${settings.memoryMb}M`,
    '-XX:+UseG1GC',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:G1NewSizePercent=20',
    '-XX:G1ReservePercent=20',
    '-XX:MaxGCPauseMillis=50',
    '-XX:G1HeapRegionSize=32M',
    ...p.jvmArgs.map(sub),
  ];
  const gameArgs = [
    ...p.gameArgs.map(sub),
    '--width', String(settings.width),
    '--height', String(settings.height),
    ...(settings.fullscreen ? ['--fullscreen'] : []),
    '--quickPlayMultiplayer', o.server,
  ];

  const env: NodeJS.ProcessEnv = { ...process.env };
  for (const k of STRIPPED_ENV) delete env[k];
  // Мод arbuzik-guard подтвердит серверу вход, и /login в игре не понадобится.
  env.ARBUZIK_GUARD_KEY = o.session.guardKey;
  env.ARBUZIK_LAUNCHER_VERSION = app.getVersion();
  env.ARBUZIK_SERVER_ADDRESS = o.server;
  // Мод arbuzik-client уберёт главное меню, одиночную игру и чужие серверы (в других лаунчерах мод их не трогает).
  env.ARBUZIK_ONLY_SERVER = o.server;

  const logFile = gameLogFile();
  fs.mkdirSync(path.dirname(logFile), { recursive: true });
  const out = fs.openSync(logFile, 'w');
  log.info(`Локальный запуск: MC ${p.minecraft}, Fabric ${p.fabricLoader}, ник ${o.session.name}, RAM ${settings.memoryMb}M, сервер ${o.server}`);
  const child = spawn(java, [...jvmArgs, p.mainClass, ...gameArgs], {
    cwd: root,
    env,
    stdio: ['ignore', out, out],
    windowsHide: true,
    detached: false,
  });
  child.on('exit', (code) => {
    fs.closeSync(out);
    log.info(`Игра завершилась с кодом ${code}`);
    o.onExit(code);
  });
  child.on('error', (e) => log.error('Ошибка запуска Java', e));
  return child;
}
