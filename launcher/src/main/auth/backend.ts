import type {
  Account,
  AdminNewsInput,
  AdminPromoInput,
  AdminWipeInput,
  ChangelogEntry,
  NewsItem,
  Profile,
  ServerStatus,
  SessionInfo,
  WipeInfo,
  WipeVote,
} from '../../shared/ipc';

export interface LoginResponse {
  accessToken: string;
  expiresIn: number;
  refreshToken: string;
  account: Account;
}

export interface GameSession {
  /** Yggdrasil accessToken для authlib-injector (живёт, пока игра запущена, ~сутки). */
  accessToken: string;
  uuid: string; // без дефисов
  name: string;
  /** Ключ HMAC для отчёта arbuzik-guard, привязан к этой игровой сессии. */
  guardKey: string;
}

/** Всё, что лаунчер умеет спрашивать у бэкенда. Реализации: настоящий API и мок. */
export interface Backend {
  login(name: string, password: string, device: string): Promise<LoginResponse>;
  register(name: string, password: string, email: string | undefined, device: string): Promise<LoginResponse>;
  refresh(refreshToken: string): Promise<LoginResponse>;
  logout(refreshToken: string): Promise<void>;
  logoutAll(token: string): Promise<void>;
  sessions(token: string): Promise<SessionInfo[]>;
  revokeSession(token: string, id: string): Promise<void>;
  changePassword(token: string, oldPassword: string, newPassword: string): Promise<void>;

  status(): Promise<ServerStatus>;
  news(): Promise<NewsItem[]>;
  wipe(token: string | null): Promise<WipeInfo>;
  voteWipe(token: string, option: WipeVote): Promise<WipeInfo>;
  profile(token: string): Promise<Profile>;
  redeemPromo(token: string, code: string): Promise<string>;
  changelog(): Promise<ChangelogEntry[]>;
  gameSession(token: string): Promise<GameSession>;

  /** Админ-режим: сервер сам проверяет, что ник игрока в ADMIN_NAMES. */
  adminNews(token: string, n: AdminNewsInput): Promise<void>;
  adminWipe(token: string, w: AdminWipeInput): Promise<void>;
  adminPromo(token: string, p: AdminPromoInput): Promise<void>;
}
