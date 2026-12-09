import { app, type BrowserWindow } from 'electron';
import { autoUpdater } from 'electron-updater';
import type { UpdateState } from '../shared/ipc';
import { log } from './log';

/**
 * Автообновление лаунчера: боевая сборка — generic provider (electron-builder.yml → publish.url),
 * тестовая — GitHub Releases (electron-builder.demo.yml).
 * Проверка при запуске и каждые 30 минут, тихая загрузка, затем окно «Доступно обновление».
 * На Windows electron-updater сверяет подпись установщика с publisherName из конфига сборки:
 * неподписанное или подписанное чужим сертификатом обновление НЕ будет установлено.
 */
let state: UpdateState = { status: 'idle' };
let win: BrowserWindow | null = null;

function set(s: UpdateState): void {
  state = s;
  win?.webContents.send('updater:state', s);
}

export function getUpdateState(): UpdateState {
  return state;
}

export function initUpdater(w: BrowserWindow): void {
  win = w;
  if (!app.isPackaged) {
    log.info('Автообновление отключено (запуск из исходников)');
    return;
  }
  autoUpdater.logger = { info: (m: unknown) => log.info('[updater]', m), warn: (m: unknown) => log.warn('[updater]', m), error: (m: unknown) => log.error('[updater]', m), debug: () => undefined };
  autoUpdater.autoDownload = true;
  autoUpdater.autoInstallOnAppQuit = true;
  autoUpdater.allowDowngrade = false;
  autoUpdater.allowPrerelease = false;

  autoUpdater.on('checking-for-update', () => {
    if (state.status !== 'ready') set({ status: 'checking' });
  });
  autoUpdater.on('update-not-available', () => {
    if (state.status !== 'ready') set({ status: 'idle' });
  });
  autoUpdater.on('download-progress', (p) => {
    set({ status: 'downloading', percent: Math.round(p.percent), version: (state as any).version ?? '' });
  });
  autoUpdater.on('update-available', (info) => set({ status: 'downloading', percent: 0, version: info.version }));
  autoUpdater.on('update-downloaded', (info) => {
    const notes = typeof info.releaseNotes === 'string' ? info.releaseNotes : undefined;
    set({ status: 'ready', version: info.version, notes });
  });
  autoUpdater.on('error', (e) => {
    log.error('[updater]', e);
    if (state.status !== 'ready') set({ status: 'error', message: 'Не удалось проверить обновления' });
  });

  const check = () => autoUpdater.checkForUpdates().catch((e) => log.warn('[updater] check failed', e));
  void check();
  setInterval(check, 30 * 60 * 1000);
}

export function installUpdate(gameRunning: boolean): void {
  if (state.status !== 'ready') return;
  if (gameRunning) {
    log.info('Игра запущена — обновление установится при выходе из лаунчера');
    return;
  }
  autoUpdater.quitAndInstall(true, true);
}
