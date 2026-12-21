import os from 'node:os';
import { CONFIG } from '../../shared/config';
import type { Account, ApiResult, AuthResult } from '../../shared/ipc';
import { NAME_RE, PASSWORD_MIN } from '../../shared/ipc';
import type { Backend, LoginResponse } from './backend';
import { HttpError } from './http';
import { localBackend } from './localBackend';
import { realBackend } from './realBackend';
import { confirmTo, savedSession, signIn, type MinecraftSession } from './microsoft';
import { clearMicrosoftToken, clearTokens, getAccessToken, getRefreshToken, setMicrosoftToken, setTokens } from './tokenStore';
import { log } from '../log';

export const backend: Backend = CONFIG.demoMode ? localBackend : realBackend;

let account: Account | null = null;
let refreshing: Promise<string | null> | null = null;

const deviceName = () => {
  const osName = process.platform === 'win32' ? 'Windows' : process.platform === 'darwin' ? 'macOS' : 'Linux';
  return `${osName} ${os.release().split('.')[0]} · Arbuzik Land Client`;
};

function accept(r: LoginResponse): Account {
  setTokens(r.accessToken, r.expiresIn, r.refreshToken);
  account = r.account;
  return account;
}

/** Вход под другим ником: лицензия прошлого аккаунта к нему не относится. */
function enter(r: LoginResponse): Account {
  clearMicrosoftToken();
  return accept(r);
}

function errText(e: unknown): string {
  return e instanceof HttpError ? e.message : 'Неизвестная ошибка';
}

/** Возвращает живой access-токен, при необходимости обновляя его по refresh-токену (с ротацией). */
export async function accessToken(): Promise<string | null> {
  const t = getAccessToken();
  if (t) return t;
  const rt = getRefreshToken();
  if (!rt) return null;
  refreshing ??= (async () => {
    try {
      return accept(await backend.refresh(rt)) && getAccessToken();
    } catch (e) {
      if (e instanceof HttpError && (e.status === 401 || e.status === 403)) {
        log.info('Refresh-токен отозван — выходим из аккаунта');
        clearTokens();
        account = null;
      }
      return null;
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}

/**
 * Флаг admin из последнего ответа бэкенда. Он лишь открывает вкладку и разрешает свой адрес сервера:
 * сами админ-действия бэкенд проверяет по нику на своей стороне.
 */
export function isAdminAccount(): boolean {
  return account?.admin === true;
}

export async function currentAccount(): Promise<Account | null> {
  if (account && getAccessToken()) return account;
  return (await accessToken()) ? account : null;
}

/** Свободен ли ник; null — узнать не получилось. */
export async function nickFree(name: unknown): Promise<boolean | null> {
  if (typeof name !== 'string' || !NAME_RE.test(name)) return null;
  return backend.nickFree(name).catch(() => null);
}

export async function login(name: unknown, password: unknown): Promise<AuthResult> {
  if (typeof name !== 'string' || typeof password !== 'string') return { ok: false, error: 'Некорректные данные' };
  if (!NAME_RE.test(name)) return { ok: false, error: 'Ник: 3–16 символов — латиница, цифры и _' };
  if (password.length < PASSWORD_MIN || password.length > 128) return { ok: false, error: 'Неверный ник или пароль' };
  try {
    return { ok: true, account: enter(await backend.login(name, password, deviceName())) };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

export async function register(name: unknown, password: unknown, email: unknown): Promise<AuthResult> {
  if (typeof name !== 'string' || typeof password !== 'string') return { ok: false, error: 'Некорректные данные' };
  if (!NAME_RE.test(name)) return { ok: false, error: 'Ник: 3–16 символов — латиница, цифры и _' };
  if (password.length < PASSWORD_MIN) return { ok: false, error: `Пароль — от ${PASSWORD_MIN} символов` };
  if (password.length > 128) return { ok: false, error: 'Слишком длинный пароль' };
  const mail = typeof email === 'string' && email.trim() ? email.trim() : undefined;
  try {
    return { ok: true, account: enter(await backend.register(name, password, mail, deviceName())) };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

/** Вход владельца лицензии. Свободный ник при этом сразу регистрируется. */
export async function loginMicrosoft(): Promise<AuthResult> {
  try {
    const { session, refresh } = await signIn();
    const serverId = await backend.licenceChallenge();
    await confirmTo(serverId, session);
    const a = accept(await backend.licenceLogin(serverId, session.name, deviceName()));
    setMicrosoftToken(refresh);
    return { ok: true, account: a };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

/** Привязка лицензии к аккаунту, в который игрок вошёл по паролю. */
export function linkMicrosoft(): Promise<ApiResult<null>> {
  return authed(async () => {
    const { session, refresh } = await signIn();
    const serverId = await backend.licenceChallenge();
    await confirmTo(serverId, session);
    const token = await accessToken(); // вход в браузере мог занять дольше, чем живёт токен
    if (!token) throw new HttpError(401, 'Нужно войти в аккаунт');
    await backend.linkLicence(token, serverId, session.name);
    setMicrosoftToken(refresh);
    return null;
  });
}

export function unlinkMicrosoft(): Promise<ApiResult<null>> {
  return authed(async (t) => {
    await backend.unlinkLicence(t);
    clearMicrosoftToken();
    return null;
  });
}

/** Настоящая сессия Minecraft для запуска игры; null — играем по нику и паролю. */
export async function licenceForPlay(): Promise<MinecraftSession | null> {
  try {
    const s = await savedSession();
    return s && s.name === account?.name ? s : null;
  } catch (e) {
    log.warn('Microsoft не отвечает — запускаем без лицензии', errText(e));
    return null;
  }
}

export async function logout(): Promise<void> {
  const rt = getRefreshToken();
  clearTokens();
  account = null;
  if (rt) await backend.logout(rt).catch(() => undefined);
}

/** Обёртка для вызовов, требующих авторизации. */
export async function authed<T>(fn: (token: string) => Promise<T>): Promise<ApiResult<T>> {
  const token = await accessToken();
  if (!token) return { ok: false, error: 'Нужно войти в аккаунт' };
  try {
    return { ok: true, data: await fn(token) };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

export async function open<T>(fn: () => Promise<T>): Promise<ApiResult<T>> {
  try {
    return { ok: true, data: await fn() };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

export async function logoutAll(): Promise<ApiResult<null>> {
  const r = await authed(async (t) => {
    await backend.logoutAll(t);
    return null;
  });
  if (r.ok) {
    clearTokens();
    account = null;
  }
  return r;
}
