import { BrowserWindow, app, clipboard, ipcMain, net, shell, type IpcMainInvokeEvent } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import { CONFIG } from '../shared/config';
import type { AdminNewsInput, AdminPromoInput, AdminWipeInput, AppInfo, InvokeChannel, WindowState } from '../shared/ipc';
import { INVOKE_CHANNELS, NEWS_ARTS, WIPE_VOTES } from '../shared/ipc';
import * as account from './auth/account';
import { backend } from './auth/account';
import { gameService } from './game/service';
import { gameDir, gameLogFile, launcherLogFile } from './paths';
import { instanceSlot } from './instance';
import { getSettings, setSettings, totalMemoryMb } from './settings';
import { checkUpdates, getUpdateState, installUpdate } from './updater';
import { openExternalSafe } from './window';
import { log } from './log';

const str = (v: unknown, max = 256): string => (typeof v === 'string' ? v.slice(0, max) : '');

/** Регистрирует обработчик, проверяя, что запрос пришёл из нашего главного окна и нашей страницы. */
function handle(channel: InvokeChannel, fn: (...args: any[]) => unknown): void {
  if (!INVOKE_CHANNELS.includes(channel)) throw new Error(`channel not whitelisted: ${channel}`);
  ipcMain.handle(channel, (e: IpcMainInvokeEvent, ...args: unknown[]) => {
    const url = e.senderFrame?.url ?? '';
    const trusted = url.startsWith('file://') || (!app.isPackaged && !!process.env.VITE_DEV_SERVER_URL && url.startsWith(process.env.VITE_DEV_SERVER_URL));
    if (!trusted) {
      log.warn(`IPC ${channel} от недоверенного источника ${url}`);
      throw new Error('forbidden');
    }
    return fn(...args);
  });
}

async function skinDataUrl(url?: string): Promise<string | undefined> {
  if (!url) return undefined;
  try {
    const u = new URL(url);
    if (u.protocol !== 'https:' || !(u.hostname === 'arbuzikland.fun' || u.hostname.endsWith('.arbuzikland.fun'))) return undefined;
    const res = await net.fetch(u.toString(), { redirect: 'error' });
    if (!res.ok) return undefined;
    const buf = Buffer.from(await res.arrayBuffer());
    if (buf.length > 512 * 1024 || buf.subarray(1, 4).toString() !== 'PNG') return undefined;
    return `data:image/png;base64,${buf.toString('base64')}`;
  } catch {
    return undefined;
  }
}

function tail(file: string, maxBytes = 200_000): string {
  try {
    const st = fs.statSync(file);
    const fd = fs.openSync(file, 'r');
    const len = Math.min(st.size, maxBytes);
    const buf = Buffer.alloc(len);
    fs.readSync(fd, buf, 0, len, st.size - len);
    fs.closeSync(fd);
    return buf.toString('utf8');
  } catch {
    return '';
  }
}

const isoOrUndef = (v: unknown): string | undefined => (typeof v === 'string' && !Number.isNaN(Date.parse(v)) ? new Date(v).toISOString() : undefined);

export function registerIpc(win: BrowserWindow): void {
  // ---- окно (send, без ответа) ----
  const winState = (): WindowState => ({ maximized: win.isMaximized(), fullscreen: win.isFullScreen() });
  const pushWinState = () => win.webContents.send('win:state', winState());
  for (const ev of ['maximize', 'unmaximize', 'enter-full-screen', 'leave-full-screen'] as const) win.on(ev as any, pushWinState);
  ipcMain.on('win:minimize', (e) => BrowserWindow.fromWebContents(e.sender)?.minimize());
  ipcMain.on('win:toggleMaximize', (e) => {
    const w = BrowserWindow.fromWebContents(e.sender);
    if (!w) return;
    if (w.isFullScreen()) return w.setFullScreen(false);
    if (w.isMaximized()) w.unmaximize();
    else w.maximize();
  });
  ipcMain.on('win:toggleFullscreen', (e) => {
    const w = BrowserWindow.fromWebContents(e.sender);
    if (w) w.setFullScreen(!w.isFullScreen());
  });
  // F11 — как в браузере и в самой игре; Esc выходит из полноэкранного режима.
  win.webContents.on('before-input-event', (ev, input) => {
    if (input.type !== 'keyDown') return;
    if (input.key === 'F11') {
      ev.preventDefault();
      win.setFullScreen(!win.isFullScreen());
    } else if (input.key === 'Escape' && win.isFullScreen()) {
      win.setFullScreen(false);
    }
  });
  ipcMain.on('win:close', (e) => BrowserWindow.fromWebContents(e.sender)?.close());
  ipcMain.on('updater:install', () => installUpdate(gameService.isRunning()));
  ipcMain.on('updater:check', () => checkUpdates());

  // ---- приложение ----
  handle('app:info', (): AppInfo => ({
    version: app.getVersion(),
    platform: process.platform,
    arch: process.arch,
    demoMode: CONFIG.demoMode,
    totalMemoryMb: totalMemoryMb(),
    gameDir: gameDir(),
    instance: instanceSlot(),
  }));
  handle('app:windowState', () => winState());
  handle('app:openExternal', (url) => openExternalSafe(url));
  handle('app:copyText', (text) => clipboard.writeText(str(text, 200)));

  // ---- аккаунт ----
  handle('auth:current', () => account.currentAccount());
  handle('auth:nickFree', (name) => account.nickFree(name));
  handle('auth:login', (name, password) => account.login(name, password));
  handle('auth:register', (name, password, email) => account.register(name, password, email));
  handle('auth:loginMicrosoft', () => account.loginMicrosoft());
  handle('auth:linkMicrosoft', () => account.linkMicrosoft());
  handle('auth:unlinkMicrosoft', () => account.unlinkMicrosoft());
  handle('auth:logout', () => account.logout());
  handle('auth:logoutAll', () => account.logoutAll());
  handle('auth:sessions', () => account.authed((t) => backend.sessions(t)));
  handle('auth:revokeSession', (id) => account.authed(async (t) => (await backend.revokeSession(t, str(id, 64)), null)));
  handle('auth:changePassword', (oldP, newP) => {
    const o = str(oldP, 128);
    const n = str(newP, 128);
    if (n.length < 8) return { ok: false, error: 'Новый пароль — от 8 символов' };
    return account.authed(async (t) => (await backend.changePassword(t, o, n), null));
  });

  // ---- данные ----
  handle('data:status', () => account.open(() => backend.status()));
  handle('data:news', () => account.open(() => backend.news()));
  handle('data:wipe', async () => account.open(async () => backend.wipe(await account.accessToken())));
  handle('data:voteWipe', (opt) => {
    if (!WIPE_VOTES.includes(opt)) return { ok: false, error: 'Некорректный вариант' };
    return account.authed((t) => backend.voteWipe(t, opt));
  });
  handle('data:profile', () =>
    account.authed(async (t) => {
      const p = await backend.profile(t);
      return { ...p, skinDataUrl: await skinDataUrl(p.skinUrl) };
    }),
  );
  handle('data:redeemPromo', (code) => {
    const c = str(code, 64).trim();
    if (!/^[A-Za-z0-9_-]{3,64}$/.test(c)) return { ok: false, error: 'Некорректный промокод' };
    return account.authed(async (t) => ({ message: await backend.redeemPromo(t, c) }));
  });
  handle('data:changelog', () => account.open(() => backend.changelog()));

  // ---- игра ----
  handle('game:state', () => gameService.getState());
  handle('game:check', () => gameService.check());
  handle('game:play', () => gameService.play());
  handle('game:repair', () => gameService.repair());
  handle('game:openFolder', async (which) => {
    const allowed = ['resourcepacks', 'shaderpacks', 'logs', 'screenshots', 'root'];
    if (!allowed.includes(which)) return;
    const dir = which === 'root' ? gameDir() : path.join(gameDir(), which);
    fs.mkdirSync(dir, { recursive: true });
    await shell.openPath(dir);
  });
  handle('game:readLog', () => {
    const game = tail(gameLogFile(), 120_000);
    const launcher = tail(launcherLogFile(), 60_000);
    return `===== launcher.log =====\n${launcher}\n\n===== игра =====\n${game || '(игра ещё не запускалась)'}`;
  });

  // ---- админ-режим (права проверяет бэкенд; здесь — только чистка данных) ----
  const notAdmin = { ok: false, error: 'Админ-режим доступен только администраторам сервера' };
  handle('admin:news', (raw) => {
    if (!account.isAdminAccount()) return notAdmin;
    const r = (raw ?? {}) as Partial<AdminNewsInput>;
    const n: AdminNewsInput = {
      kind: r.kind === 'update' || r.kind === 'event' ? r.kind : 'news',
      title: str(r.title, 200).trim(),
      body: str(r.body, 20000).trim(),
      art: NEWS_ARTS.includes(r.art as any) ? r.art : undefined,
      cover: str(r.cover, 500).trim().startsWith('https://') ? str(r.cover, 500).trim() : undefined,
    };
    if (!n.title || !n.body) return { ok: false, error: 'Нужны заголовок и текст' };
    return account.authed(async (t) => (await backend.adminNews(t, n), null));
  });
  handle('admin:wipe', (raw) => {
    if (!account.isAdminAccount()) return notAdmin;
    const r = (raw ?? {}) as Partial<AdminWipeInput>;
    const w: AdminWipeInput = {
      seasonStartAt: isoOrUndef(r.seasonStartAt),
      nextWipeAt: isoOrUndef(r.nextWipeAt),
      votingOpen: typeof r.votingOpen === 'boolean' ? r.votingOpen : undefined,
      resetVotes: r.resetVotes === true,
    };
    return account.authed(async (t) => {
      await backend.adminWipe(t, w);
      return backend.wipe(t);
    });
  });
  handle('admin:promo', (raw) => {
    if (!account.isAdminAccount()) return notAdmin;
    const r = (raw ?? {}) as Partial<AdminPromoInput>;
    const p: AdminPromoInput = {
      code: str(r.code, 64).trim(),
      reward: Math.max(1, Math.min(1_000_000, Math.round(Number(r.reward) || 0))),
      maxUses: Math.max(1, Math.min(100_000, Math.round(Number(r.maxUses) || 1))),
    };
    if (!/^[A-Za-z0-9_-]{3,64}$/.test(p.code)) return { ok: false, error: 'Код: 3–64 символа, латиница, цифры, _ и -' };
    return account.authed(async (t) => (await backend.adminPromo(t, p), null));
  });

  // ---- настройки ----
  handle('settings:get', () => getSettings());
  handle('settings:set', (patch) => setSettings(patch));
  handle('updater:state', () => getUpdateState());

  gameService.subscribe((s) => win.webContents.send('game:state', s));
}
