/**
 * Контракт IPC между renderer и main. Preload пробрасывает ТОЛЬКО эти каналы.
 * Каждый обработчик в main валидирует аргументы — renderer считается недоверенным.
 */

export type Lang = 'ru' | 'en';

export interface Settings {
  memoryMb: number;
  width: number;
  height: number;
  fullscreen: boolean;
  animatedBackground: boolean;
  /** Анимации интерфейса. Своя настройка лаунчера — не зависит от «эффектов анимации» Windows. */
  motion: boolean;
  lang: Lang;
  closeOnLaunch: boolean;
  /**
   * Адрес сервера для кнопки «Играть» (host:port). Пусто — основной сервер из config.ts.
   * Учитывается только у админов (флаг admin выдаёт бэкенд), у остальных игнорируется.
   */
  serverAddress: string;
}

export interface AppInfo {
  version: string;
  platform: NodeJS.Platform;
  arch: string;
  demoMode: boolean;
  totalMemoryMb: number;
  gameDir: string;
  /** Номер окна лаунчера: 1 — основное, 2+ — дополнительные (свой аккаунт в каждом). */
  instance: number;
}

export interface Account {
  name: string;
  uuid: string;
  rank: string;
  rankColor?: string;
  /** Выдаёт только бэкенд (ADMIN_NAMES). Админ-запросы сервер всё равно проверяет сам. */
  admin?: boolean;
}

export interface AuthResult {
  ok: boolean;
  account?: Account;
  error?: string;
}

export interface ServerStatus {
  online: boolean;
  players: number;
  max: number;
  version?: string;
}

export type NewsKind = 'news' | 'update' | 'event';
/** Встроенные анимированные обложки новостей (рисует сам лаунчер, ничего не качается). */
export const NEWS_ARTS = ['winter', 'update', 'wipe', 'vote', 'fishing', 'farm', 'event', 'news', 'build'] as const;
export type NewsArt = (typeof NEWS_ARTS)[number];
export interface NewsItem {
  id: string;
  kind: NewsKind;
  title: string;
  date: string; // ISO
  /** https-ссылка: картинка (в т.ч. анимированная webp/gif) или видео mp4/webm. */
  cover?: string;
  /** Анимированная обложка из набора лаунчера. Если нет ни cover, ни art — подбирается по теме новости. */
  art?: NewsArt;
  body: string; // Markdown
}

/** m1 — вайп на неделю раньше, plan — по плану, w1..w3 — продлить на 1–3 недели. */
export const WIPE_VOTES = ['m1', 'plan', 'w1', 'w2', 'w3'] as const;
export type WipeVote = (typeof WIPE_VOTES)[number];
export interface WipeInfo {
  nextWipeAt: string; // ISO
  /** Начало текущего сезона (после прошлого вайпа). */
  seasonStartAt?: string;
  /** Когда откроется голосование (половина сезона). */
  votingOpensAt?: string;
  votes: Record<WipeVote, number>;
  myVote: WipeVote | null;
  votingOpen: boolean;
}

export interface Profile {
  name: string;
  uuid: string;
  rank: string;
  rankColor?: string;
  balance: number; // арбузики
  skinUrl?: string;
  skinDataUrl?: string; // скин, загруженный main-процессом (data:image/png)
  slimModel?: boolean;
  createdAt: string;
  /** key — для иконки и анимации: playtime, melons, fish, quests, top, claims, blocks, kills, deaths, distance… */
  stats: { key?: string; label: string; value: string }[];
  links: { id: string; title: string; linked: boolean; handle?: string }[];
  /** К аккаунту привязана лицензия Minecraft: на сервере не нужен /login. */
  licence?: boolean;
}

export interface SessionInfo {
  id: string;
  device: string;
  ip: string;
  lastSeen: string;
  current: boolean;
}

export interface ChangelogEntry {
  version: string;
  date: string;
  changes: string[];
}

export type PlayPhase =
  | 'idle'
  | 'checking'
  | 'downloading'
  | 'needs-update'
  | 'ready'
  | 'launching'
  | 'running'
  | 'error';

export interface PlayState {
  phase: PlayPhase;
  /** 0..1 */
  progress?: number;
  message?: string;
  bytesDone?: number;
  bytesTotal?: number;
  filesDone?: number;
  filesTotal?: number;
  speedBps?: number;
}

export type UpdateState =
  | { status: 'idle' }
  | { status: 'checking' }
  | { status: 'latest'; checkedAt: string }
  | { status: 'downloading'; percent: number; version: string }
  | { status: 'ready'; version: string; notes?: string }
  | { status: 'error'; message: string };

export interface WindowState {
  maximized: boolean;
  fullscreen: boolean;
}

export interface AdminNewsInput {
  kind: NewsKind;
  title: string;
  body: string;
  art?: NewsArt;
  cover?: string;
}
export interface AdminWipeInput {
  seasonStartAt?: string;
  nextWipeAt?: string;
  votingOpen?: boolean;
  resetVotes?: boolean;
}
export interface AdminPromoInput {
  code: string;
  reward: number;
  maxUses: number;
}

export interface ApiResult<T> {
  ok: boolean;
  data?: T;
  error?: string;
}

/** Методы, доступные из renderer (invoke). */
export interface ArbuzikApi {
  app: {
    info(): Promise<AppInfo>;
    minimize(): void;
    toggleMaximize(): void;
    toggleFullscreen(): void;
    close(): void;
    windowState(): Promise<WindowState>;
    onWindowState(cb: (s: WindowState) => void): () => void;
    openExternal(url: string): Promise<boolean>;
    copyText(text: string): Promise<void>;
  };
  auth: {
    current(): Promise<Account | null>;
    /** Свободен ли ник для регистрации; null — узнать не получилось. */
    nickFree(name: string): Promise<boolean | null>;
    login(name: string, password: string): Promise<AuthResult>;
    register(name: string, password: string, email?: string): Promise<AuthResult>;
    /** Вход по лицензии: откроется страница Microsoft в браузере. */
    loginMicrosoft(): Promise<AuthResult>;
    linkMicrosoft(): Promise<ApiResult<null>>;
    unlinkMicrosoft(): Promise<ApiResult<null>>;
    logout(): Promise<void>;
    logoutAll(): Promise<ApiResult<null>>;
    sessions(): Promise<ApiResult<SessionInfo[]>>;
    revokeSession(id: string): Promise<ApiResult<null>>;
    changePassword(oldPassword: string, newPassword: string): Promise<ApiResult<null>>;
  };
  data: {
    status(): Promise<ApiResult<ServerStatus>>;
    news(): Promise<ApiResult<NewsItem[]>>;
    wipe(): Promise<ApiResult<WipeInfo>>;
    voteWipe(option: WipeVote): Promise<ApiResult<WipeInfo>>;
    profile(): Promise<ApiResult<Profile>>;
    redeemPromo(code: string): Promise<ApiResult<{ message: string }>>;
    changelog(): Promise<ApiResult<ChangelogEntry[]>>;
  };
  game: {
    state(): Promise<PlayState>;
    check(): Promise<PlayState>;
    play(): Promise<PlayState>;
    repair(): Promise<PlayState>;
    openFolder(which: 'resourcepacks' | 'shaderpacks' | 'logs' | 'screenshots' | 'root'): Promise<void>;
    readLog(): Promise<string>;
    onState(cb: (s: PlayState) => void): () => void;
  };
  settings: {
    get(): Promise<Settings>;
    set(patch: Partial<Settings>): Promise<Settings>;
  };
  updater: {
    state(): Promise<UpdateState>;
    install(): void;
    /** Проверить обновления прямо сейчас (кнопка в настройках). */
    check(): void;
    onState(cb: (s: UpdateState) => void): () => void;
  };
  /** Админ-режим: вызовы уходят на бэкенд с токеном игрока, права проверяет сервер. */
  admin: {
    news(n: AdminNewsInput): Promise<ApiResult<null>>;
    wipe(w: AdminWipeInput): Promise<ApiResult<WipeInfo>>;
    promo(p: AdminPromoInput): Promise<ApiResult<null>>;
  };
}

/** Белый список каналов invoke/send. Preload отказывается от всего, чего тут нет. */
export const INVOKE_CHANNELS = [
  'app:info',
  'app:windowState',
  'app:openExternal',
  'app:copyText',
  'auth:current',
  'auth:nickFree',
  'auth:login',
  'auth:register',
  'auth:loginMicrosoft',
  'auth:linkMicrosoft',
  'auth:unlinkMicrosoft',
  'auth:logout',
  'auth:logoutAll',
  'auth:sessions',
  'auth:revokeSession',
  'auth:changePassword',
  'data:status',
  'data:news',
  'data:wipe',
  'data:voteWipe',
  'data:profile',
  'data:redeemPromo',
  'data:changelog',
  'game:state',
  'game:check',
  'game:play',
  'game:repair',
  'game:openFolder',
  'game:readLog',
  'settings:get',
  'settings:set',
  'updater:state',
  'admin:news',
  'admin:wipe',
  'admin:promo',
] as const;

export const SEND_CHANNELS = ['win:minimize', 'win:toggleMaximize', 'win:toggleFullscreen', 'win:close', 'updater:install', 'updater:check'] as const;
export const EVENT_CHANNELS = ['game:state', 'updater:state', 'win:state'] as const;

export type InvokeChannel = (typeof INVOKE_CHANNELS)[number];
export type SendChannel = (typeof SEND_CHANNELS)[number];
export type EventChannel = (typeof EVENT_CHANNELS)[number];

export const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;
export const PASSWORD_MIN = 8;
/** host:port или просто host — для адреса сервера в админ-режиме. */
export const SERVER_ADDRESS_RE = /^(?:localhost|(?:\d{1,3}\.){3}\d{1,3}|[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+)(?::\d{2,5})?$/i;
