import { spawn, type ChildProcess } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { app, net } from 'electron';
import { CONFIG } from '../../shared/config';
import type { Settings } from '../../shared/ipc';
import type { GameSession } from '../auth/backend';
import { isAdminAccount } from '../auth/account';
import type { Manifest } from './manifest';
import { gameLogFile, platformKey, safeJoin } from '../paths';
import { log } from '../log';
import { otherGamesRunning } from './running';

/** Переменные окружения, через которые в JVM можно подсунуть агент или чужие моды. */
const STRIPPED_ENV = ['JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'JAVA_OPTIONS', 'CLASSPATH', 'JAVA_HOME'];

async function prefetchYggdrasil(): Promise<string | null> {
  try {
    const res = await net.fetch(CONFIG.yggdrasilUrl, { cache: 'no-store', redirect: 'error' });
    if (!res.ok) return null;
    return Buffer.from(await res.text(), 'utf8').toString('base64');
  } catch {
    return null;
  }
}

/**
 * Куда подключаться сразу после запуска. Свой адрес (например localhost:25565 для теста сервера на своём ПК)
 * работает только у админов — флаг admin приходит от бэкенда. Остальные всегда идут на основной сервер.
 */
export function serverAddress(settings: Settings): string {
  const own = settings.serverAddress ? (settings.serverAddress.includes(':') ? settings.serverAddress : `${settings.serverAddress}:25565`) : '';
  // Тестовая сборка играет офлайн, поэтому по умолчанию — свой сервер на этом ПК.
  if (CONFIG.demoMode) return own || 'localhost:25565';
  const main = `${CONFIG.server.host}:${CONFIG.server.port}`;
  if (!settings.serverAddress || !isAdminAccount()) return main;
  return settings.serverAddress.includes(':') ? settings.serverAddress : `${settings.serverAddress}:25565`;
}

export interface LaunchOptions {
  root: string;
  manifest: Manifest;
  session: GameSession;
  settings: Settings;
  onExit: (code: number | null) => void;
}

export async function launchGame(o: LaunchOptions): Promise<ChildProcess> {
  const { root, manifest: m, session, settings } = o;
  const plat = m.launch.platforms[platformKey()];
  if (!plat) throw new Error(`Платформа ${platformKey()} не поддерживается этой сборкой клиента`);

  const java = safeJoin(root, plat.java);
  if (!fs.existsSync(java)) throw new Error('Java не найдена — запустите «Проверить и восстановить файлы»');
  const sep = process.platform === 'win32' ? ';' : ':';
  const classpath = plat.classpath.map((p) => safeJoin(root, p)).join(sep);
  const nativesDir = path.join(root, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });

  // Кеш распакованных вложенных модов Fabric пересоздаётся при каждом запуске.
  // Пока идёт игра из другого окна лаунчера, кеш занят ею — не трогаем.
  if (otherGamesRunning() === 0) fs.rmSync(path.join(root, '.fabric', 'processedMods'), { recursive: true, force: true });

  const vars: Record<string, string> = {
    auth_player_name: session.name,
    auth_uuid: session.uuid,
    auth_access_token: session.accessToken,
    auth_session: session.accessToken,
    auth_xuid: '0',
    clientid: '0',
    user_type: 'mojang',
    user_properties: '{}',
    version_name: m.launch.versionName,
    version_type: 'release',
    game_directory: root,
    assets_root: path.join(root, 'assets'),
    game_assets: path.join(root, 'assets'),
    assets_index_name: m.assets.id,
    natives_directory: nativesDir,
    library_directory: path.join(root, 'libraries'),
    classpath_separator: sep,
    classpath,
    launcher_name: 'ArbuzikLandClient',
    launcher_version: app.getVersion(),
    resolution_width: String(settings.width),
    resolution_height: String(settings.height),
  };
  const sub = (a: string) => a.replace(/\$\{([a-z_]+)\}/g, (_, k) => vars[k] ?? '');

  const ygg = await prefetchYggdrasil();
  const agent = safeJoin(root, m.launch.authlibInjector);
  const jvmArgs = [
    `-Xms${Math.min(1024, settings.memoryMb)}M`,
    `-Xmx${settings.memoryMb}M`,
    '-XX:+UseG1GC',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:G1NewSizePercent=20',
    '-XX:G1ReservePercent=20',
    '-XX:MaxGCPauseMillis=50',
    '-XX:G1HeapRegionSize=32M',
    `-javaagent:${agent}=${CONFIG.yggdrasilUrl}`,
    '-Dauthlibinjector.mojangNamespace=disabled',
    '-Dauthlibinjector.noShowServerName',
    ...(ygg ? [`-Dauthlibinjector.yggdrasil.prefetched=${ygg}`] : []),
    ...(plat.jvmArgs ?? []).map(sub),
    ...m.launch.jvmArgs.map(sub),
  ];
  const gameArgs = [
    ...m.launch.gameArgs.map(sub),
    '--width', String(settings.width),
    '--height', String(settings.height),
    ...(settings.fullscreen ? ['--fullscreen'] : []),
    '--quickPlayMultiplayer', serverAddress(settings),
  ];

  const env: NodeJS.ProcessEnv = { ...process.env };
  for (const k of STRIPPED_ENV) delete env[k];
  // Ключ отчёта arbuzik-guard передаётся через окружение, а не через аргументы (не виден в списке процессов).
  env.ARBUZIK_GUARD_KEY = session.guardKey;
  env.ARBUZIK_MANIFEST_VERSION = String(m.version);
  env.ARBUZIK_LAUNCHER_VERSION = app.getVersion();

  const logFile = gameLogFile();
  fs.mkdirSync(path.dirname(logFile), { recursive: true });
  const out = fs.openSync(logFile, 'w');

  log.info(`Запуск игры: manifest v${m.version}, RAM ${settings.memoryMb}M, сервер ${serverAddress(settings)}`);
  const child = spawn(java, [...jvmArgs, m.launch.mainClass, ...gameArgs], {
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
