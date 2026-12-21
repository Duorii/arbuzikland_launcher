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
  uuid: string; // без дефисов
  name: string;
  /** Ключ, которым мод arbuzik-guard подтверждает серверу вход: пароль в игре вводить не нужно. */
  guardKey: string;
}

/** Всё, что лаунчер умеет спрашивать у бэкенда. Реализации: настоящий API и мок. */
export interface Backend {
  nickFree(name: string): Promise<boolean>;
  login(name: string, password: string, device: string): Promise<LoginResponse>;
  register(name: string, password: string, email: string | undefined, device: string): Promise<LoginResponse>;
  /** Лицензия: одноразовый код, который лаунчер подтверждает у Mojang (auth/microsoft.ts). */
  licenceChallenge(): Promise<string>;
  licenceLogin(serverId: string, name: string, device: string): Promise<LoginResponse>;
  linkLicence(token: string, serverId: string, name: string): Promise<void>;
  unlinkLicence(token: string): Promise<void>;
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
  /** licensed — игра запустится с настоящей сессией Minecraft. */
  gameSession(token: string, licensed: boolean): Promise<GameSession>;

  /** Админ-режим: сервер сам проверяет, что ник игрока в ADMIN_NAMES. */
  adminNews(token: string, n: AdminNewsInput): Promise<void>;
  adminWipe(token: string, w: AdminWipeInput): Promise<void>;
  adminPromo(token: string, p: AdminPromoInput): Promise<void>;
}
