import { BrowserWindow, app, session, shell } from 'electron';
import path from 'node:path';
import { CONFIG } from '../shared/config';
import { log } from './log';

const isDev = !app.isPackaged && !!process.env.VITE_DEV_SERVER_URL;

/** Открывает ссылку во внешнем браузере — только HTTPS и только хосты из белого списка. */
export async function openExternalSafe(url: unknown): Promise<boolean> {
  if (typeof url !== 'string') return false;
  try {
    const u = new URL(url);
    if (u.protocol !== 'https:' || !CONFIG.externalHosts.some((h) => u.hostname === h || u.hostname.endsWith('.' + h))) {
      log.warn(`Отклонено открытие ссылки: ${url}`);
      return false;
    }
    await shell.openExternal(u.toString());
    return true;
  } catch {
    return false;
  }
}

export function hardenSession(): void {
  const ses = session.defaultSession;
  // Никаких разрешений (камера, микрофон, уведомления, геолокация...) рендереру не выдаём.
  ses.setPermissionRequestHandler((_wc, _perm, cb) => cb(false));
  ses.setPermissionCheckHandler(() => false);
  // Рендерер не ходит в сеть сам: всё через main. Запрещаем http(s)-запросы, кроме картинок сайта и dev-сервера.
  ses.webRequest.onBeforeRequest((details, cb) => {
    // Запросы самого main-процесса (net.fetch: API, манифест, файлы игры) идут без webContents — их не трогаем,
    // они проверяются в коде (только HTTPS + белый список хостов).
    if (details.webContentsId === undefined) return cb({});
    const url = details.url;
    if (url.startsWith('file:') || url.startsWith('devtools:') || url.startsWith('data:') || url.startsWith('blob:')) return cb({});
    if (isDev && url.startsWith(process.env.VITE_DEV_SERVER_URL!)) return cb({});
    if (isDev && url.startsWith('ws://localhost')) return cb({});
    try {
      const u = new URL(url);
      // Картинки и видео-обложки новостей — только со своих доменов и только по HTTPS.
      if (u.protocol === 'https:' && (details.resourceType === 'image' || details.resourceType === 'media') && (u.hostname === 'arbuzikland.fun' || u.hostname.endsWith('.arbuzikland.fun'))) {
        return cb({});
      }
    } catch {
      /* ignore */
    }
    log.warn(`Заблокирован запрос рендерера: ${url}`);
    cb({ cancel: true });
  });
}

export function createWindow(): BrowserWindow {
  const win = new BrowserWindow({
    width: 1280,
    height: 780,
    minWidth: 1100,
    minHeight: 680,
    frame: false,
    show: false,
    backgroundColor: '#17121f',
    title: CONFIG.clientName,
    ...(app.isPackaged ? {} : { icon: path.join(__dirname, '../../build/icon.png') }),
    webPreferences: {
      preload: path.join(__dirname, '../preload/preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      nodeIntegrationInWorker: false,
      sandbox: true,
      webSecurity: true,
      allowRunningInsecureContent: false,
      webviewTag: false,
      spellcheck: false,
      devTools: !app.isPackaged,
    },
  });

  win.once('ready-to-show', () => win.show());

  // Никаких новых окон и навигации: ссылки — во внешний браузер.
  win.webContents.setWindowOpenHandler(({ url }) => {
    void openExternalSafe(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => {
    if (isDev && url.startsWith(process.env.VITE_DEV_SERVER_URL!)) return;
    e.preventDefault();
    void openExternalSafe(url);
  });
  win.webContents.on('will-attach-webview', (e) => e.preventDefault());

  if (isDev) {
    void win.loadURL(process.env.VITE_DEV_SERVER_URL!);
  } else {
    void win.loadFile(path.join(__dirname, '../renderer/index.html'));
  }
  return win;
}
