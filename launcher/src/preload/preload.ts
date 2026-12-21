import { contextBridge, ipcRenderer, type IpcRendererEvent } from 'electron';
import type { ArbuzikApi, EventChannel, InvokeChannel, PlayState, SendChannel, UpdateState, WindowState } from '../shared/ipc';
import { EVENT_CHANNELS, INVOKE_CHANNELS, SEND_CHANNELS } from '../shared/ipc';

/**
 * Единственный мост между страницей и Node. Наружу отдаём только функции с фиксированными
 * каналами из белого списка — сам ipcRenderer странице недоступен.
 */
const invoke = <T>(ch: InvokeChannel, ...args: unknown[]): Promise<T> => {
  if (!INVOKE_CHANNELS.includes(ch)) return Promise.reject(new Error('blocked'));
  return ipcRenderer.invoke(ch, ...args) as Promise<T>;
};
const send = (ch: SendChannel): void => {
  if (SEND_CHANNELS.includes(ch)) ipcRenderer.send(ch);
};
const on = <T>(ch: EventChannel, cb: (v: T) => void): (() => void) => {
  if (!EVENT_CHANNELS.includes(ch)) return () => undefined;
  const h = (_e: IpcRendererEvent, v: T) => cb(v);
  ipcRenderer.on(ch, h);
  return () => ipcRenderer.removeListener(ch, h);
};

const api: ArbuzikApi = {
  app: {
    info: () => invoke('app:info'),
    minimize: () => send('win:minimize'),
    toggleMaximize: () => send('win:toggleMaximize'),
    toggleFullscreen: () => send('win:toggleFullscreen'),
    close: () => send('win:close'),
    windowState: () => invoke('app:windowState'),
    onWindowState: (cb) => on<WindowState>('win:state', cb),
    openExternal: (url) => invoke('app:openExternal', url),
    copyText: (text) => invoke('app:copyText', text),
  },
  auth: {
    current: () => invoke('auth:current'),
    nickFree: (n) => invoke('auth:nickFree', n),
    login: (n, p) => invoke('auth:login', n, p),
    register: (n, p, e) => invoke('auth:register', n, p, e),
    loginMicrosoft: () => invoke('auth:loginMicrosoft'),
    linkMicrosoft: () => invoke('auth:linkMicrosoft'),
    unlinkMicrosoft: () => invoke('auth:unlinkMicrosoft'),
    logout: () => invoke('auth:logout'),
    logoutAll: () => invoke('auth:logoutAll'),
    sessions: () => invoke('auth:sessions'),
    revokeSession: (id) => invoke('auth:revokeSession', id),
    changePassword: (o, n) => invoke('auth:changePassword', o, n),
  },
  data: {
    status: () => invoke('data:status'),
    news: () => invoke('data:news'),
    wipe: () => invoke('data:wipe'),
    voteWipe: (o) => invoke('data:voteWipe', o),
    profile: () => invoke('data:profile'),
    redeemPromo: (c) => invoke('data:redeemPromo', c),
    changelog: () => invoke('data:changelog'),
  },
  game: {
    state: () => invoke('game:state'),
    check: () => invoke('game:check'),
    play: () => invoke('game:play'),
    repair: () => invoke('game:repair'),
    openFolder: (w) => invoke('game:openFolder', w),
    readLog: () => invoke('game:readLog'),
    onState: (cb) => on<PlayState>('game:state', cb),
  },
  settings: {
    get: () => invoke('settings:get'),
    set: (p) => invoke('settings:set', p),
  },
  updater: {
    state: () => invoke('updater:state'),
    install: () => send('updater:install'),
    check: () => send('updater:check'),
    onState: (cb) => on<UpdateState>('updater:state', cb),
  },
  admin: {
    news: (n) => invoke('admin:news', n),
    wipe: (w) => invoke('admin:wipe', w),
    promo: (p) => invoke('admin:promo', p),
  },
};

contextBridge.exposeInMainWorld('arbuzik', Object.freeze(api));
