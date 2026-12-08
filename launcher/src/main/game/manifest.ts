import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { net } from 'electron';
import { CONFIG } from '../../shared/config';
import { assertHttps } from '../auth/http';
import { launcherDataDir } from '../paths';

/**
 * Формат manifest.json на сервере обновлений:
 *   { "format": "arbuzik-manifest-v1", "payload": "<base64 JSON>", "signature": "<base64 Ed25519>" }
 * Подписываются ровно байты payload — никакой канонизации JSON не нужно.
 */
export interface ManifestFile {
  path: string; // относительный, через '/'
  size: number;
  sha256: string; // hex
  url?: string; // если нет — gameUpdatesBase + path
  platform?: string; // win-x64 | linux-x64 | mac-arm64 ... ; нет — для всех
  executable?: boolean;
}

export interface PlatformLaunch {
  java: string; // путь к java(w) внутри корня игры
  classpath: string[]; // относительные пути
  jvmArgs?: string[];
}

export interface Manifest {
  format: 1;
  version: number;
  createdAt: string;
  minecraft: string;
  fabricLoader: string;
  files: ManifestFile[];
  assets: { id: string; index: string; baseUrl: string };
  launch: {
    mainClass: string;
    versionName: string;
    jvmArgs: string[];
    gameArgs: string[];
    authlibInjector: string;
    platforms: Record<string, PlatformLaunch>;
  };
}

const HEX64 = /^[0-9a-f]{64}$/;

function validate(m: any): Manifest {
  const fail = (why: string): never => {
    throw new Error(`Манифест повреждён: ${why}`);
  };
  if (!m || m.format !== 1) fail('format');
  if (!Number.isInteger(m.version) || m.version < 1) fail('version');
  if (!Array.isArray(m.files)) fail('files');
  for (const f of m.files) {
    if (typeof f.path !== 'string' || !Number.isInteger(f.size) || f.size < 0 || !HEX64.test(f.sha256)) fail(`file ${f?.path}`);
    if (f.url !== undefined) assertHttps(f.url, CONFIG.downloadHosts);
  }
  if (!m.assets || typeof m.assets.index !== 'string' || typeof m.assets.id !== 'string') fail('assets');
  assertHttps(m.assets.baseUrl, CONFIG.downloadHosts);
  const l = m.launch;
  if (!l || typeof l.mainClass !== 'string' || !Array.isArray(l.jvmArgs) || !Array.isArray(l.gameArgs)) fail('launch');
  if (typeof l.authlibInjector !== 'string' || typeof l.platforms !== 'object') fail('launch.platforms');
  return m as Manifest;
}

export function publicKey(): crypto.KeyObject {
  try {
    return crypto.createPublicKey({ key: Buffer.from(CONFIG.manifestPublicKey, 'base64'), format: 'der', type: 'spki' });
  } catch {
    throw new Error('В config.ts не задан корректный manifestPublicKey (см. README → «Ключи»)');
  }
}

/** Проверяет подпись и структуру. Бросает исключение при любой ошибке. */
export function parseSignedManifest(raw: string, key = publicKey()): Manifest {
  const env = JSON.parse(raw);
  if (env?.format !== 'arbuzik-manifest-v1' || typeof env.payload !== 'string' || typeof env.signature !== 'string') {
    throw new Error('Неизвестный формат манифеста');
  }
  const payload = Buffer.from(env.payload, 'base64');
  const sig = Buffer.from(env.signature, 'base64');
  if (sig.length !== 64 || !crypto.verify(null, payload, key, sig)) {
    throw new Error('Подпись манифеста недействительна — файлы с сервера обновлений не будут использованы');
  }
  return validate(JSON.parse(payload.toString('utf8')));
}

const stateFile = () => path.join(launcherDataDir(), 'manifest-state.json');

function lastSeenVersion(): number {
  try {
    return JSON.parse(fs.readFileSync(stateFile(), 'utf8')).version ?? 0;
  } catch {
    return 0;
  }
}

/** Скачивает и проверяет манифест. Защита от отката: версия не может уменьшиться. */
export async function fetchManifest(): Promise<Manifest> {
  const url = new URL('manifest.json', CONFIG.gameUpdatesBase).toString();
  assertHttps(url);
  const res = await net.fetch(`${url}?t=${Date.now()}`, { cache: 'no-store', redirect: 'error' });
  if (!res.ok) throw new Error(`Сервер обновлений ответил ${res.status}`);
  const manifest = parseSignedManifest(await res.text());
  const seen = lastSeenVersion();
  if (manifest.version < seen) {
    throw new Error(`Сервер прислал устаревший манифест (v${manifest.version} < v${seen}). Попробуйте позже.`);
  }
  if (manifest.version !== seen) {
    fs.mkdirSync(path.dirname(stateFile()), { recursive: true });
    fs.writeFileSync(stateFile(), JSON.stringify({ version: manifest.version }));
  }
  return manifest;
}

export function fileUrl(f: ManifestFile): string {
  const url = f.url ?? new URL(f.path.split('/').map(encodeURIComponent).join('/'), CONFIG.gameUpdatesBase).toString();
  assertHttps(url, CONFIG.downloadHosts);
  return url;
}
