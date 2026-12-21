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

export type GearSlot = 'head' | 'chest' | 'legs' | 'feet' | 'hand' | 'offhand';
export const GEAR_SLOTS: readonly GearSlot[] = ['head', 'chest', 'legs', 'feet', 'hand', 'offhand'];

/** Предмет, как его описывает сервер (плагин ArbuzikGuard, PlayerProfiles.java). */
export interface GameItem {
  id: string;
  count: number;
  model?: string;
  /** Чем нарисован на теле: minecraft:diamond → textures/entity/equipment/…/diamond.png */
  asset?: string;
  color?: number;
  trim?: { pattern: string; material: string };
  glint?: boolean;
  /** Остаток прочности 0–1; нет — предмет целый. */
  durability?: number;
  name?: string;
  nameKey?: string;
}

/** Счётчики Minecraft «сырыми»: время — тики, путь — сантиметры, урон — десятые доли единицы здоровья. */
export const GAME_STATS = [
  'playtime', 'distance', 'jumps', 'deaths', 'mobKills', 'playerKills',
  'mined', 'crafted', 'damageDealt', 'damageTaken', 'fish', 'trades',
] as const;
export type GameStat = (typeof GAME_STATS)[number];

/** Игрок глазами сервера. Ранга, денег и вещей может не быть: игрок ещё не заходил или плагин не стоит. */
export interface GameProfile {
  name: string;
  uuid: string;
  online: boolean;
  updatedAt?: number;
  rank?: string;
  rankColor?: string;
  rankIcon?: string;
  coins?: number;
  slices?: number;
  claims?: number;
  skin?: { url: string; slim: boolean; cape?: string } | null;
  equipment?: Partial<Record<GearSlot, GameItem>>;
  stats: Record<GameStat, number>;
}

type Vec3 = [number, number, number];
export interface ModelFace {
  uv?: [number, number, number, number];
  texture: string;
  rotation?: number;
  tint?: number;
}
export interface ModelElement {
  from: Vec3;
  to: Vec3;
  rotation?: { origin: Vec3; axis: 'x' | 'y' | 'z'; angle: number; rescale?: boolean };
  faces: Partial<Record<'down' | 'up' | 'north' | 'south' | 'west' | 'east', ModelFace>>;
}
/** Модель предмета из файлов игры: плоская (layers) или из кубиков (elements). Картинки — data:image/png. */
export interface ItemModel {
  display: { rotation: Vec3; translation: Vec3; scale: Vec3 };
  layers?: { png: string; tint?: number }[];
  elements?: ModelElement[];
  textures?: Record<string, string>;
  glint?: boolean;
}
export interface ArmorPiece {
  /** palette — перекраска отделки: цвета первой картинки меняются на цвета второй. */
  layers: { png: string; tint?: number; palette?: { from: string; to: string } }[];
  glint?: boolean;
}
/** Всё для 3D-персонажа в профиле. Собирает main-процесс (game/character.ts). */
export interface Character {
  /** Меняется вместе с внешностью: одинаковый ключ — сцену можно не пересобирать. */
  key: string;
  skin?: string;
  slim: boolean;
  cape?: string;
  armor: Partial<Record<'head' | 'chest' | 'legs' | 'feet', ArmorPiece>>;
  wings?: ArmorPiece;
  /** Блок на голове (тыква). */
  hat?: ItemModel;
  hand?: ItemModel;
  offhand?: ItemModel;
  glint?: string;
  /** Островок из Esc: блоки текстурами игры. Пусто, пока игра не установлена. */
  island: Partial<Record<'grass' | 'dirt' | 'melon' | 'lantern' | 'poppy' | 'dandelion', ItemModel>>;
  gear: Partial<Record<GearSlot, { name: string; count: number; durability?: number; icon?: ItemModel }>>;
}

export interface Profile {
  name: string;
  createdAt: string;
  /** Данные с сервера; null — бэкенд ещё не видел этого игрока в игре. */
  game: GameProfile | null;
  character?: Character;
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
