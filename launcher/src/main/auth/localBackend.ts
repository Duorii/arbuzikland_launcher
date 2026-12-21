import { CONFIG } from '../../shared/config';
import type { Backend, LoginResponse } from './backend';
import type { GameProfile } from '../../shared/ipc';
import { deviceName } from './device';
import { HttpError } from './http';
import { demoAccount, mockBackend } from './mockBackend';

/**
 * Тестовая сборка: новости и голосование — демо-данные, а аккаунты, статистика и онлайн настоящие. Их ведёт Minecraft-сервер
 * на этом же ПК: плагин ArbuzikGuard с local-accounts: true работает с базой AuthMe.
 * Поэтому ник, занятый на сервере, занят и здесь, а войти без регистрации нельзя.
 */
const OFFLINE = 'Сервер на этом компьютере не запущен. Запустите его и попробуйте ещё раз.';

async function call<T>(path: string, body: Record<string, string>): Promise<T> {
  let res: Response;
  try {
    res = await fetch(CONFIG.localAccounts + path, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Arbuzik-Launcher': '1' },
      body: JSON.stringify(body),
      signal: AbortSignal.timeout(10_000),
    });
  } catch {
    throw new HttpError(0, OFFLINE);
  }
  const json = (await res.json().catch(() => null)) as (T & { ok?: boolean; error?: string; code?: string }) | null;
  if (!res.ok || !json?.ok) throw new HttpError(res.status, json?.error ?? `HTTP ${res.status}`, json?.code);
  return json;
}

interface Session {
  name: string;
  token: string;
  rank?: string;
  rankColor?: string;
}

/** Токен сервера живёт 30 дней и служит и access-, и refresh-токеном. */
const entered = ({ name, token, rank, rankColor }: Session): LoginResponse => ({
  accessToken: token,
  expiresIn: 900,
  refreshToken: token,
  account: demoAccount(name, rank, rankColor),
});

export const localBackend: Backend = {
  ...mockBackend,
  nickFree: async (name) => (await call<{ available: boolean }>('/nick', { name })).available,
  register: async (name, password) => entered(await call<Session>('/register', { name, password })),
  login: async (name, password) => entered(await call<Session>('/login', { name, password })),
  async refresh(token) {
    try {
      return entered(await call<Session>('/session', { token }));
    } catch (e) {
      // Лаунчер открыли раньше сервера: показываем аккаунт, а вход проверим по кнопке «Играть».
      const name = /^([A-Za-z0-9_]{3,16})\.\d+\.[0-9a-f]{64}$/.exec(token)?.[1];
      if (e instanceof HttpError && e.status === 0 && name) return entered({ name, token });
      throw e;
    }
  },
  profile: async (token) => {
    const { registeredAt, game } = await call<{ registeredAt: number; game: GameProfile }>('/profile', { token });
    return { name: game.name, createdAt: new Date(registeredAt).toISOString(), game, links: [] };
  },
  status: async () => {
    const s = await call<{ players: number; max: number; version: string }>('/status', {}).catch(() => null);
    return s ? { online: true, players: s.players, max: s.max, version: s.version } : { online: false, players: 0, max: 0 };
  },
  // Вход подписан сервером и нигде не записан, поэтому знаем только про это окно.
  sessions: async () => [{ id: 'this', device: deviceName(), ip: '127.0.0.1', lastSeen: new Date().toISOString(), current: true }],
  revokeSession: async () => undefined,
  logoutAll: async () => undefined,
  changePassword: async (token, oldPassword, newPassword) => {
    await call('/password', { token, oldPassword, newPassword });
  },
  gameSession: async (token) => {
    const s = await call<{ name: string; guardKey: string }>('/game', { token });
    return { name: s.name, guardKey: s.guardKey, uuid: demoAccount(s.name).uuid };
  },
};
