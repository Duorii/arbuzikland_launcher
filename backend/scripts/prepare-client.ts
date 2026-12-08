/**
 * Сборка клиента Arbuzik Land и черновика manifest.json.
 *
 *   npm run client:prepare     → client-work/manifest.unsigned.json + файлы для хостинга в CLIENT_DIR
 *   npm run client:sign        → CLIENT_DIR/manifest.json (подписанный Ed25519)
 *
 * Что делает:
 *  1. Mojang: версия, client.jar, библиотеки, asset index — НЕ перезаливаются, в манифесте ссылка на
 *     официальный CDN + наш SHA-256 (лицензия Mojang запрещает раздавать игру со своего сервера).
 *  2. Fabric Loader (meta.fabricmc.net) — библиотеки с maven.fabricmc.net.
 *  3. Моды с Modrinth — последние релизы под нужную версию игры (ссылка на cdn.modrinth.com).
 *  4. Eclipse Temurin JRE 21 для каждой платформы — распаковывается и раздаётся с вашего сервера.
 *  5. authlib-injector — раздаётся с вашего сервера.
 *  6. client-overrides/ (arbuzik-guard, конфиги) — раздаётся с вашего сервера.
 * Каждый скачанный файл сверяется с хешем источника (sha1/sha512/sha256).
 */
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fabricModIds, readTarGz, readZip } from './lib/archive.js';

const ROOT = process.cwd();
const WORK = path.join(ROOT, 'client-work');
const CACHE = path.join(WORK, 'cache');
const OUT = path.resolve(process.env.CLIENT_DIR ?? './client-dist');
const UA = 'client-builder/1.0 (fabric modpack builder)';

const MUTABLE = ['resourcepacks/', 'shaderpacks/', 'screenshots/', 'logs/', 'options.txt', 'config/sodium-options.json', 'config/iris.properties'];
const isMutable = (p: string) => MUTABLE.some((m) => (m.endsWith('/') ? p.startsWith(m) : p === m));

interface Cfg {
  minecraft: string;
  fabricLoader: string;
  mods: { slug: string; version?: string }[];
  authlibInjector: { latestJson: string };
  java: { featureVersion: number; platforms: string[] };
  overridesDir: string;
}
interface MFile {
  path: string;
  size: number;
  sha256: string;
  url?: string;
  platform?: string;
  executable?: boolean;
}
type Rule = { action: 'allow' | 'disallow'; os?: { name?: string; arch?: string }; features?: Record<string, boolean> };

const cfg: Cfg = JSON.parse(fs.readFileSync(path.join(ROOT, 'client.config.json'), 'utf8'));
const sha = (algo: string, b: Buffer) => crypto.createHash(algo).update(b).digest('hex');

async function getJson<T = any>(url: string): Promise<T> {
  const r = await fetch(url, { headers: { 'User-Agent': UA, Accept: 'application/json' } });
  if (!r.ok) throw new Error(`${url} → HTTP ${r.status}`);
  return (await r.json()) as T;
}

/** Скачивает с кешем и проверкой хеша источника. */
async function fetchFile(url: string, expect?: { algo: 'sha1' | 'sha256' | 'sha512'; hash: string }): Promise<Buffer> {
  if (!url.startsWith('https://')) throw new Error(`Только HTTPS: ${url}`);
  const key = sha('sha256', Buffer.from(url));
  const cached = path.join(CACHE, key);
  if (fs.existsSync(cached)) {
    const b = fs.readFileSync(cached);
    if (!expect || sha(expect.algo, b) === expect.hash.toLowerCase()) return b;
  }
  for (let attempt = 1; ; attempt++) {
    try {
      const r = await fetch(url, { headers: { 'User-Agent': UA } });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const b = Buffer.from(await r.arrayBuffer());
      if (expect && sha(expect.algo, b) !== expect.hash.toLowerCase()) throw new Error(`${expect.algo} не совпал`);
      fs.mkdirSync(CACHE, { recursive: true });
      fs.writeFileSync(cached, b);
      return b;
    } catch (e) {
      if (attempt >= 4) throw new Error(`${url}: ${(e as Error).message}`);
      await new Promise((r) => setTimeout(r, 1000 * attempt));
    }
  }
}

function mavenPath(coord: string): string {
  const [group, artifact, version, classifier] = coord.split(':');
  return `${group.replace(/\./g, '/')}/${artifact}/${version}/${artifact}-${version}${classifier ? `-${classifier}` : ''}.jar`;
}

const osName = (plat: string) => (plat.startsWith('win') ? 'windows' : plat.startsWith('mac') ? 'osx' : 'linux');
const archOf = (plat: string) => plat.split('-')[1];

function rulesAllow(rules: Rule[] | undefined, plat: string): boolean {
  if (!rules?.length) return true;
  let ok = false;
  for (const r of rules) {
    if (r.features) continue; // фичи (demo, quickPlay, своё разрешение) лаунчер выставляет сам
    const osMatch = !r.os || ((!r.os.name || r.os.name === osName(plat)) && (!r.os.arch || (r.os.arch === 'x86' ? false : r.os.arch === archOf(plat))));
    if (osMatch) ok = r.action === 'allow';
  }
  return ok;
}

/** Отбрасывает нативные библиотеки чужой архитектуры (natives-windows-arm64 на x64 и т.п.). */
function nativeArchOk(name: string, plat: string): boolean {
  const classifier = name.split(':')[3] ?? '';
  if (!classifier.startsWith('natives-')) return true;
  const arch = archOf(plat);
  if (classifier.endsWith('-x86')) return false;
  if (classifier.endsWith('-arm64')) return arch === 'arm64';
  if (osName(plat) === 'osx') return true;
  return arch === 'x64';
}

function argStrings(list: unknown[] | undefined, plat: string): string[] {
  const out: string[] = [];
  for (const a of list ?? []) {
    if (typeof a === 'string') out.push(a);
    else if (a && typeof a === 'object') {
      const o = a as { rules?: Rule[]; value: string | string[] };
      if (o.rules?.some((r) => r.features)) continue;
      if (rulesAllow(o.rules, plat)) out.push(...(Array.isArray(o.value) ? o.value : [o.value]));
    }
  }
  return out;
}

function hostFile(rel: string, data: Buffer, executable = false, platform?: string): MFile {
  const abs = path.join(OUT, ...rel.split('/'));
  fs.mkdirSync(path.dirname(abs), { recursive: true });
  fs.writeFileSync(abs, data);
  return { path: rel, size: data.length, sha256: sha('sha256', data), ...(platform ? { platform } : {}), ...(executable ? { executable } : {}) };
}

async function main() {
  fs.mkdirSync(WORK, { recursive: true });
  fs.rmSync(path.join(OUT, 'runtime'), { recursive: true, force: true });
  fs.mkdirSync(OUT, { recursive: true });
  const files: MFile[] = [];
  const add = (f: MFile) => {
    if (isMutable(f.path)) throw new Error(`Путь ${f.path} изменяемый — его нельзя класть в манифест`);
    files.push(f);
  };
  const mc = cfg.minecraft;

  // ---------- 1. Mojang ----------
  console.log(`▸ Minecraft ${mc}`);
  const vm = await getJson('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json');
  const ver = vm.versions.find((v: any) => v.id === mc);
  if (!ver) throw new Error(`Версия ${mc} не найдена у Mojang`);
  const vjson = JSON.parse((await fetchFile(ver.url, { algo: 'sha1', hash: ver.sha1 })).toString('utf8'));
  if (vjson.javaVersion?.majorVersion && vjson.javaVersion.majorVersion > cfg.java.featureVersion) {
    throw new Error(`Minecraft ${mc} требует Java ${vjson.javaVersion.majorVersion}, а в client.config.json указана ${cfg.java.featureVersion}`);
  }
  const cj = vjson.downloads.client;
  const clientJar = await fetchFile(cj.url, { algo: 'sha1', hash: cj.sha1 });
  const clientRel = `versions/${mc}/${mc}.jar`;
  add({ path: clientRel, size: clientJar.length, sha256: sha('sha256', clientJar), url: cj.url });

  const ai = vjson.assetIndex;
  const indexBuf = await fetchFile(ai.url, { algo: 'sha1', hash: ai.sha1 });
  const indexRel = `assets/indexes/${ai.id}.json`;
  add({ path: indexRel, size: indexBuf.length, sha256: sha('sha256', indexBuf), url: ai.url });

  // ---------- 2. Fabric ----------
  const loaderVer =
    cfg.fabricLoader === 'latest'
      ? (await getJson(`https://meta.fabricmc.net/v2/versions/loader/${mc}`)).find((l: any) => l.loader.stable)?.loader.version
      : cfg.fabricLoader;
  if (!loaderVer) throw new Error('Не найден стабильный Fabric Loader');
  console.log(`▸ Fabric Loader ${loaderVer}`);
  const fabric = await getJson(`https://meta.fabricmc.net/v2/versions/loader/${mc}/${loaderVer}/profile/json`);

  // Библиотеки: общий пул + classpath по платформам (Fabric приоритетнее ванилы при совпадении group:artifact).
  const libByPath = new Map<string, MFile>();
  const classpath: Record<string, string[]> = Object.fromEntries(cfg.java.platforms.map((p) => [p, [] as string[]]));
  const seenKey: Record<string, Set<string>> = Object.fromEntries(cfg.java.platforms.map((p) => [p, new Set<string>()]));
  const libKey = (name: string) => {
    const [g, a, , c] = name.split(':');
    return `${g}:${a}${c ? ':' + c : ''}`;
  };

  for (const lib of fabric.libraries as { name: string; url: string; sha1?: string }[]) {
    const rel = `libraries/${mavenPath(lib.name)}`;
    const url = lib.url.replace(/\/?$/, '/') + mavenPath(lib.name);
    if (!libByPath.has(rel)) {
      const b = await fetchFile(url, lib.sha1 ? { algo: 'sha1', hash: lib.sha1 } : undefined);
      libByPath.set(rel, { path: rel, size: b.length, sha256: sha('sha256', b), url });
    }
    for (const p of cfg.java.platforms) {
      seenKey[p].add(libKey(lib.name));
      classpath[p].push(rel);
    }
  }
  for (const lib of vjson.libraries as { name: string; rules?: Rule[]; downloads?: { artifact?: { path: string; sha1: string; url: string } } }[]) {
    const art = lib.downloads?.artifact;
    if (!art) continue;
    for (const p of cfg.java.platforms) {
      if (!rulesAllow(lib.rules, p) || !nativeArchOk(lib.name, p) || seenKey[p].has(libKey(lib.name))) continue;
      const rel = `libraries/${art.path}`;
      if (!libByPath.has(rel)) {
        const b = await fetchFile(art.url, { algo: 'sha1', hash: art.sha1 });
        libByPath.set(rel, { path: rel, size: b.length, sha256: sha('sha256', b), url: art.url });
      }
      seenKey[p].add(libKey(lib.name));
      classpath[p].push(rel);
    }
  }
  libByPath.forEach(add);
  for (const p of cfg.java.platforms) classpath[p].push(clientRel);
  console.log(`  библиотек: ${libByPath.size}`);

  // ---------- 3. Моды с Modrinth ----------
  const modJars: Buffer[] = [];
  const lock: Record<string, string> = {};
  const projectIds = new Set<string>();
  const required = new Map<string, string>();
  for (const m of cfg.mods) {
    const q = `loaders=${encodeURIComponent('["fabric"]')}&game_versions=${encodeURIComponent(`["${mc}"]`)}`;
    const versions: any[] = await getJson(`https://api.modrinth.com/v2/project/${m.slug}/version?${q}`);
    const v = m.version ? versions.find((x) => x.id === m.version || x.version_number === m.version) : (versions.find((x) => x.version_type === 'release') ?? versions[0]);
    if (!v) throw new Error(`Modrinth: нет версии ${m.slug} для Fabric ${mc}`);
    const f = v.files.find((x: any) => x.primary) ?? v.files[0];
    const b = await fetchFile(f.url, { algo: 'sha512', hash: f.hashes.sha512 });
    add({ path: `mods/${f.filename}`, size: b.length, sha256: sha('sha256', b), url: f.url });
    modJars.push(b);
    lock[m.slug] = `${v.version_number} (${v.id})`;
    projectIds.add(v.project_id);
    for (const d of v.dependencies ?? []) if (d.dependency_type === 'required' && d.project_id) required.set(d.project_id, m.slug);
    console.log(`▸ ${m.slug} ${v.version_number}`);
  }
  for (const [pid, by] of required) if (!projectIds.has(pid)) console.warn(`⚠ ${by} требует проект ${pid}, которого нет в client.config.json`);

  // ---------- 4. client-overrides ----------
  const ovr = path.join(ROOT, cfg.overridesDir);
  const walk = (dir: string): string[] =>
    fs.existsSync(dir)
      ? fs.readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? walk(path.join(dir, e.name)) : [path.join(dir, e.name)]))
      : [];
  let guardFound = false;
  for (const abs of walk(ovr)) {
    const rel = path.relative(ovr, abs).split(path.sep).join('/');
    if (path.basename(rel).startsWith('.') || rel === 'README.md') continue;
    const b = fs.readFileSync(abs);
    add(hostFile(rel, b));
    if (/^mods\/.+\.jar$/.test(rel)) {
      modJars.push(b);
      if (/arbuzik-guard/.test(rel)) guardFound = true;
    }
  }
  if (!guardFound) console.warn('⚠ В client-overrides/mods нет arbuzik-guard*.jar — без него сервер будет кикать игроков');

  // ---------- 5. authlib-injector ----------
  const ali = await getJson(cfg.authlibInjector.latestJson);
  const aliBuf = await fetchFile(ali.download_url, { algo: 'sha256', hash: ali.checksums.sha256 });
  add(hostFile('authlib-injector.jar', aliBuf));
  console.log(`▸ authlib-injector ${ali.version}`);

  // ---------- 6. Java (Temurin JRE) ----------
  const platformLaunch: Record<string, { java: string; classpath: string[]; jvmArgs: string[] }> = {};
  for (const p of cfg.java.platforms) {
    const os = osName(p) === 'osx' ? 'mac' : osName(p);
    const arch = archOf(p) === 'arm64' ? 'aarch64' : 'x64';
    const rel: any[] = await getJson(
      `https://api.adoptium.net/v3/assets/latest/${cfg.java.featureVersion}/hotspot?image_type=jre&os=${os}&architecture=${arch}&vendor=eclipse`,
    );
    const pkg = rel[0]?.binary?.package;
    if (!pkg) throw new Error(`Temurin JRE не найден для ${p}`);
    const archive = await fetchFile(pkg.link, { algo: 'sha256', hash: pkg.checksum });
    const entries = pkg.name.endsWith('.zip') ? readZip(archive) : readTarGz(archive);
    let count = 0;
    for (const e of entries) {
      let name = e.name.split('/').slice(1).join('/'); // убираем корневую папку jdk-21.x-jre
      if (os === 'mac') {
        if (!name.startsWith('Contents/Home/')) continue;
        name = name.slice('Contents/Home/'.length);
      }
      if (!name || name.includes('..')) continue;
      add(hostFile(`runtime/${p}/${name}`, e.data, e.executable || name.startsWith('bin/') || name.endsWith('/jspawnhelper'), p));
      count++;
    }
    platformLaunch[p] = {
      java: `runtime/${p}/bin/${os === 'windows' ? 'javaw.exe' : 'java'}`,
      classpath: classpath[p],
      jvmArgs: [...argStrings(vjson.arguments?.jvm, p), ...argStrings(fabric.arguments?.jvm, p)],
    };
    console.log(`▸ Temurin ${rel[0].release_name} ${p}: ${count} файлов`);
  }

  // ---------- 7. эталон для arbuzik-guard ----------
  const modIds = [...new Set(modJars.flatMap((j) => fabricModIds(j)))].sort();

  const manifest = {
    format: 1,
    version: 0, // проставит sign-manifest
    createdAt: '',
    minecraft: mc,
    fabricLoader: loaderVer,
    files: files.sort((a, b) => a.path.localeCompare(b.path)),
    assets: { id: ai.id, index: indexRel, baseUrl: 'https://resources.download.minecraft.net' },
    launch: {
      mainClass: fabric.mainClass,
      versionName: fabric.id ?? `fabric-loader-${loaderVer}-${mc}`,
      jvmArgs: [],
      gameArgs: [...argStrings(vjson.arguments?.game, cfg.java.platforms[0]), ...argStrings(fabric.arguments?.game, cfg.java.platforms[0])],
      authlibInjector: 'authlib-injector.jar',
      platforms: platformLaunch,
    },
    guard: { modIds },
  };
  fs.writeFileSync(path.join(WORK, 'manifest.unsigned.json'), JSON.stringify(manifest, null, 2));
  fs.writeFileSync(path.join(WORK, 'mods.lock.json'), JSON.stringify({ minecraft: mc, fabricLoader: loaderVer, mods: lock }, null, 2));
  console.log(`\n✔ Файлов в манифесте: ${files.length}. Дальше: npm run client:sign`);
}

main().catch((e) => {
  console.error('✖', e.message);
  process.exit(1);
});
