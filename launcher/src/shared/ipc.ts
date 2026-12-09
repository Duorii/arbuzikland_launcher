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
  lang: Lang;
  closeOnLaunch: boolean;
}

export interface AppInfo {
  version: string;
  platform: NodeJS.Platform;
  arch: string;
  demoMode: boolean;
  totalMemoryMb: number;
  gameDir: string;
}

export interface Account {
  name: string;
  uuid: string;
  rank: string;
  rankColor?: string;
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
export interface NewsItem {
  id: string;
  kind: NewsKind;
  title: string;
  date: string; // ISO
  cover?: string; // https URL
  body: string; // Markdown
}

export interface WipeInfo {
  nextWipeAt: string; // ISO
  votes: { plan: number; w1: number; w2: number; w3: number };
  myVote: WipeVote | null;
  votingOpen: boolean;
}
export type WipeVote = 'plan' | 'w1' | 'w2' | 'w3';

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
  stats: { label: string; value: string }[];
  links: { id: string; title: string; linked: boolean; handle?: string }[];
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

/** Привязка Microsoft-аккаунта (вход в Minecraft с проверкой покупки). */
export type MsState =
  | { status: 'none' }
  | { status: 'waiting'; userCode: string; verificationUri: string; expiresAt: number }
  | { status: 'linking' }
  | { status: 'linked'; name: string; uuid: string }
  | { status: 'error'; message: string };

export type UpdateState =
  | { status: 'idle' }
  | { status: 'checking' }
  | { status: 'downloading'; percent: number; version: string }
  | { status: 'ready'; version: string; notes?: string }
  | { status: 'error'; message: string };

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
    close(): void;
    openExternal(url: string): Promise<boolean>;
    copyText(text: string): Promise<void>;
  };
  auth: {
    current(): Promise<Account | null>;
    login(name: string, password: string): Promise<AuthResult>;
    register(name: string, password: string, email?: string): Promise<AuthResult>;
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
  ms: {
    state(): Promise<MsState>;
    login(): Promise<MsState>;
    cancel(): Promise<MsState>;
    logout(): Promise<MsState>;
    onState(cb: (s: MsState) => void): () => void;
  };
  settings: {
    get(): Promise<Settings>;
    set(patch: Partial<Settings>): Promise<Settings>;
  };
  updater: {
    state(): Promise<UpdateState>;
    install(): void;
    onState(cb: (s: UpdateState) => void): () => void;
  };
}

/** Белый список каналов invoke/send. Preload отказывается от всего, чего тут нет. */
export const INVOKE_CHANNELS = [
  'app:info',
  'app:openExternal',
  'app:copyText',
  'auth:current',
  'auth:login',
  'auth:register',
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
  'ms:state',
  'ms:login',
  'ms:cancel',
  'ms:logout',
  'settings:get',
  'settings:set',
  'updater:state',
] as const;

export const SEND_CHANNELS = ['win:minimize', 'win:toggleMaximize', 'win:close', 'updater:install'] as const;
export const EVENT_CHANNELS = ['game:state', 'updater:state', 'ms:state'] as const;

export type InvokeChannel = (typeof INVOKE_CHANNELS)[number];
export type SendChannel = (typeof SEND_CHANNELS)[number];
export type EventChannel = (typeof EVENT_CHANNELS)[number];

export const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;
export const PASSWORD_MIN = 8;
