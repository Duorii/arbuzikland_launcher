import { spawn, type ChildProcess } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { app, net } from 'electron';
import { CONFIG } from '../../shared/config';
import type { Settings } from '../../shared/ipc';
import { gameLogFile } from '../paths';
import { log } from '../log';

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

/** Всё, что нужно для запуска, в абсолютных путях. Собирается режимом vanilla или server. */
export interface LaunchSpec {
  root: string;
  java: string;
  classpath: string[];
  mainClass: string;
  versionName: string;
  assetsId: string;
  jvmArgs: string[]; // из версии Mojang/Fabric, с ${…}
  gameArgs: string[]; // из версии Mojang/Fabric, с ${…}
  extraVars?: Record<string, string>;
  auth: { name: string; uuid: string; accessToken: string; xuid: string; userType: 'msa' | 'mojang' };
  /** Только режим server: authlib-injector, направленный на наш сервер авторизации. */
  authlibAgent?: string;
  /** Только режим server: сразу подключиться к серверу. */
  quickPlay?: { host: string; port: number };
  env?: Record<string, string>;
  settings: Settings;
  onExit: (code: number | null) => void;
}

export async function launchGame(o: LaunchSpec): Promise<ChildProcess> {
  const { root, settings } = o;
  if (!fs.existsSync(o.java)) throw new Error('Java не найдена — нажмите «Проверить и восстановить файлы» в настройках');
  const sep = process.platform === 'win32' ? ';' : ':';
  const nativesDir = path.join(root, 'natives');
  fs.mkdirSync(nativesDir, { recursive: true });

  // Кеш распакованных вложенных модов Fabric пересоздаётся при каждом запуске.
  fs.rmSync(path.join(root, '.fabric', 'processedMods'), { recursive: true, force: true });

  const vars: Record<string, string> = {
    auth_player_name: o.auth.name,
    auth_uuid: o.auth.uuid,
    auth_access_token: o.auth.accessToken,
    auth_session: o.auth.accessToken,
    auth_xuid: o.auth.xuid,
    clientid: CONFIG.microsoft.clientId || '0',
    user_type: o.auth.userType,
    user_properties: '{}',
    version_name: o.versionName,
    version_type: 'release',
    game_directory: root,
    assets_root: path.join(root, 'assets'),
    game_assets: path.join(root, 'assets'),
    assets_index_name: o.assetsId,
    natives_directory: nativesDir,
    library_directory: path.join(root, 'libraries'),
    classpath_separator: sep,
    classpath: o.classpath.join(sep),
    launcher_name: 'ArbuzikLandClient',
    launcher_version: app.getVersion(),
    resolution_width: String(settings.width),
    resolution_height: String(settings.height),
    ...o.extraVars,
  };
  const sub = (a: string) => a.replace(/\$\{([a-z_]+)\}/g, (_, k) => vars[k] ?? '');

  const authArgs: string[] = [];
  if (o.authlibAgent) {
    const ygg = await prefetchYggdrasil();
    authArgs.push(
      `-javaagent:${o.authlibAgent}=${CONFIG.yggdrasilUrl}`,
      '-Dauthlibinjector.mojangNamespace=disabled',
      '-Dauthlibinjector.noShowServerName',
      ...(ygg ? [`-Dauthlibinjector.yggdrasil.prefetched=${ygg}`] : []),
    );
  }

  const jvmArgs = [
    `-Xms${Math.min(1024, settings.memoryMb)}M`,
    `-Xmx${settings.memoryMb}M`,
    '-XX:+UseG1GC',
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:G1NewSizePercent=20',
    '-XX:G1ReservePercent=20',
    '-XX:MaxGCPauseMillis=50',
    '-XX:G1HeapRegionSize=32M',
    ...authArgs,
    ...o.jvmArgs.map(sub),
  ];
  const gameArgs = [
    ...o.gameArgs.map(sub),
    '--width', String(settings.width),
    '--height', String(settings.height),
    ...(settings.fullscreen ? ['--fullscreen'] : []),
    ...(o.quickPlay ? ['--quickPlayMultiplayer', `${o.quickPlay.host}:${o.quickPlay.port}`] : []),
  ];

  const env: NodeJS.ProcessEnv = { ...process.env, ...o.env };
  for (const k of STRIPPED_ENV) delete env[k];

  const logFile = gameLogFile();
  fs.mkdirSync(path.dirname(logFile), { recursive: true });
  const out = fs.openSync(logFile, 'w');

  log.info(`Запуск игры: ${o.versionName}, RAM ${settings.memoryMb}M, игрок ${o.auth.name}`);
  const child = spawn(o.java, [...jvmArgs, o.mainClass, ...gameArgs], {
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
