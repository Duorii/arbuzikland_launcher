import { spawn, type ChildProcess } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { app } from 'electron';
import { CONFIG } from '../../shared/config';
import type { Settings } from '../../shared/ipc';
import type { GameSession } from '../auth/backend';
import type { MinecraftSession } from '../auth/microsoft';
import type { Manifest } from './manifest';
import { gameLogFile, platformKey, safeJoin } from '../paths';
import { log } from '../log';
import { otherGamesRunning } from './running';

/** Переменные окружения, через которые в JVM можно подсунуть агент или чужие моды. */
const STRIPPED_ENV = ['JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'JAVA_OPTIONS', 'CLASSPATH', 'JAVA_HOME'];

/**
 * Куда подключаться сразу после запуска. Тестовая сборка играет офлайн — на сервере этого ПК.
 * Стандартный порт не пишем: игрок видит просто play.arbuzikland.fun, а Minecraft сам учтёт SRV-запись.
 */
export function serverAddress(): string {
  if (CONFIG.demoMode) return 'localhost:25565';
  const { host, port } = CONFIG.server;
  return port === 25565 ? host : `${host}:${port}`;
}

/** Самый первый запуск: игра сразу на языке лаунчера и без экрана «Welcome to Minecraft» перед входом на сервер. */
export function firstRunOptions(root: string, lang: Settings['lang']): void {
  const options = `version:4671\nlang:${lang === 'en' ? 'en_us' : 'ru_ru'}\nonboardAccessibility:false\n`;
  try {
    fs.writeFileSync(path.join(root, 'options.txt'), options, { flag: 'wx' }); // wx: настройки игрока не трогаем
  } catch (e: any) {
    if (e?.code !== 'EEXIST') log.warn('Не удалось записать options.txt', e);
  }
}

export interface LaunchOptions {
  root: string;
  manifest: Manifest;
  session: GameSession;
  /** Лицензия: с ней игра входит как обычный Minecraft; без неё — офлайн, вход подтверждает arbuzik-guard. */
  licence: MinecraftSession | null;
  settings: Settings;
  onExit: (code: number | null) => void;
}

export async function launchGame(o: LaunchOptions): Promise<ChildProcess> {
  const { root, manifest: m, session, licence, settings } = o;
  const plat = m.launch.platforms[platformKey()];
  if (!plat) throw new Error(`Платформа ${platformKey()} не поддерживается этой сборкой клиента`);

  const java = safeJoin(root, plat.java);
  if (!fs.existsSync(java)) throw new Error('Java не найдена — запустите «Проверить и восстановить файлы»');
  const sep = process.platform === 'win32' ? ';' : ':';
  const classpath = plat.classpath.map((p) => safeJoin(root, p)).join(sep);
  const nativesDir = path.join(root, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });

  firstRunOptions(root, settings.lang);

  // Кеш распакованных вложенных модов Fabric пересоздаётся при каждом запуске.
  // Пока идёт игра из другого окна лаунчера, кеш занят ею — не трогаем.
  if (otherGamesRunning() === 0) fs.rmSync(path.join(root, '.fabric', 'processedMods'), { recursive: true, force: true });

  const vars: Record<string, string> = {
    auth_player_name: session.name,
    auth_uuid: licence?.uuid ?? session.uuid,
    auth_access_token: licence?.accessToken ?? '0',
    auth_session: licence?.accessToken ?? '0',
    auth_xuid: '0',
    clientid: '0',
    user_type: licence ? 'msa' : 'legacy',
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

  const jvmArgs = [
    `-Xms${Math.min(1024, settings.memoryMb)}M`,
    `-Xmx${settings.memoryMb}M`,
    '-XX:+UseG1GC',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:G1NewSizePercent=20',
    '-XX:G1ReservePercent=20',
    '-XX:MaxGCPauseMillis=50',
    '-XX:G1HeapRegionSize=32M',
    ...(plat.jvmArgs ?? []).map(sub),
    ...m.launch.jvmArgs.map(sub),
  ];
  const gameArgs = [
    ...m.launch.gameArgs.map(sub),
    '--width', String(settings.width),
    '--height', String(settings.height),
    ...(settings.fullscreen ? ['--fullscreen'] : []),
    '--quickPlayMultiplayer', serverAddress(),
  ];

  const env: NodeJS.ProcessEnv = { ...process.env };
  for (const k of STRIPPED_ENV) delete env[k];
  // Ключ отчёта arbuzik-guard передаётся через окружение, а не через аргументы (не виден в списке процессов).
  env.ARBUZIK_GUARD_KEY = session.guardKey;
  env.ARBUZIK_MANIFEST_VERSION = String(m.version);
  env.ARBUZIK_LAUNCHER_VERSION = app.getVersion();
  // Мод arbuzik-client уберёт главное меню, одиночную игру и чужие серверы (в других лаунчерах мод их не трогает).
  env.ARBUZIK_ONLY_SERVER = serverAddress();

  const logFile = gameLogFile();
  fs.mkdirSync(path.dirname(logFile), { recursive: true });
  const out = fs.openSync(logFile, 'w');

  log.info(`Запуск игры: manifest v${m.version}, RAM ${settings.memoryMb}M, сервер ${serverAddress()}`);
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
