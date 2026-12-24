import { CONFIG } from '../../shared/config';
import type { Account, ApiResult, AuthResult, SavedAccountInfo } from '../../shared/ipc';
import { NAME_RE, PASSWORD_MIN } from '../../shared/ipc';
import type { Backend, LoginResponse } from './backend';
import { deviceName } from './device';
import { HttpError } from './http';
import { localBackend } from './localBackend';
import { realBackend } from './realBackend';
import { confirmTo, savedSession, signIn, type MinecraftSession } from './microsoft';
import {
  activeAccount,
  addAccount,
  dropAccount,
  findAccount,
  liveAccess,
  saveAccounts,
  savedAccounts,
  setAccess,
  setActive,
  type SavedAccount,
} from './savedAccounts';
import { log } from '../log';

export const backend: Backend = CONFIG.demoMode ? localBackend : realBackend;

const EXPIRED = 'Вход устарел — введите пароль ещё раз';
const refreshing = new Map<SavedAccount, Promise<string>>();

const revoke = (token: string | null) => void (token && backend.logout(token).catch(() => undefined));

/** Новый вход: аккаунт попадает в список и становится активным, остальные остаются сохранёнными. */
function enter(r: LoginResponse, microsoft: string | null): Account {
  // Вход из старой версии, который сервер так и не подтвердил: чей он, неизвестно — в списке его не показать.
  for (const x of savedAccounts().filter((x) => !x.account)) {
    revoke(x.refresh);
    dropAccount(x);
  }
  let s = findAccount(r.account.name);
  if (s) {
    revoke(s.refresh); // прошлый вход в этот же аккаунт больше не нужен
    Object.assign(s, { account: r.account, refresh: r.refreshToken, microsoft });
  } else {
    s = { account: r.account, refresh: r.refreshToken, microsoft };
    addAccount(s);
  }
  setAccess(s, r.accessToken, r.expiresIn);
  setActive(s);
  saveAccounts();
  return r.account;
}

function errText(e: unknown): string {
  return e instanceof HttpError ? e.message : 'Неизвестная ошибка';
}

/** Живой access-токен аккаунта, при необходимости обновлённый по refresh-токену (с ротацией). */
async function tokenOf(s: SavedAccount): Promise<string> {
  const live = liveAccess(s);
  if (live) return live;
  let job = refreshing.get(s);
  if (!job) {
    job = renew(s).finally(() => refreshing.delete(s));
    refreshing.set(s, job);
  }
  return job;
}

async function renew(s: SavedAccount): Promise<string> {
  const rt = s.refresh;
  if (!rt) throw new HttpError(401, EXPIRED);
  try {
    const r = await backend.refresh(rt);
    // Пока ждали ответа, в этот же аккаунт могли войти по паролю: тот вход новее.
    if (s.refresh !== rt) {
      revoke(r.refreshToken);
      return liveAccess(s) ?? r.accessToken;
    }
    const twin = findAccount(r.account.name);
    if (twin && twin !== s) dropAccount(twin);
    s.account = r.account;
    s.refresh = r.refreshToken;
    setAccess(s, r.accessToken, r.expiresIn);
    saveAccounts();
    return r.accessToken;
  } catch (e) {
    if (e instanceof HttpError && (e.status === 401 || e.status === 403) && s.refresh === rt) {
      log.info('Refresh-токен отозван — нужен новый вход');
      s.refresh = null;
      s.microsoft = null;
      if (activeAccount() === s) setActive(null);
      if (!s.account) dropAccount(s);
      saveAccounts();
      throw new HttpError(401, EXPIRED);
    }
    throw e;
  }
}

export async function accessToken(): Promise<string | null> {
  const s = activeAccount();
  return s ? tokenOf(s).catch(() => null) : null;
}

export async function currentAccount(): Promise<Account | null> {
  return (await accessToken()) ? (activeAccount()?.account ?? null) : null;
}

/** Список для меню аккаунтов. Токены наружу не отдаём. */
export function listAccounts(): SavedAccountInfo[] {
  return savedAccounts().flatMap((s) => (s.account ? [{ ...s.account, skin: s.skin, active: s === activeAccount(), expired: !s.refresh }] : []));
}

/** Переключение на сохранённый аккаунт. Не вышло — активным остаётся прежний. */
export async function switchAccount(name: unknown): Promise<AuthResult> {
  const s = typeof name === 'string' ? findAccount(name) : undefined;
  if (!s) return { ok: false, error: 'Этого аккаунта уже нет в списке' };
  try {
    await tokenOf(s);
  } catch (e) {
    return { ok: false, error: errText(e), expired: !s.refresh };
  }
  if (!s.account || !savedAccounts().includes(s)) return { ok: false, error: 'Этого аккаунта уже нет в списке' };
  setActive(s);
  saveAccounts();
  return { ok: true, account: s.account };
}

/** Убирает аккаунт с этого компьютера и завершает его сессию. Сам аккаунт на сервере остаётся. */
export async function removeAccount(name: unknown): Promise<void> {
  const s = typeof name === 'string' ? findAccount(name) : undefined;
  if (s) await forget(s);
}

async function forget(s: SavedAccount): Promise<void> {
  dropAccount(s);
  saveAccounts();
  await refreshing.get(s)?.catch(() => undefined); // обновление могло как раз сменить токен
  if (s.refresh) await backend.logout(s.refresh).catch(() => undefined);
}

/** Запоминает скин и ранг с сервера, чтобы в списке было лицо, а не буква. */
export function rememberLook(name: string, skin: string | undefined, rank: string | undefined, rankColor: string | undefined): void {
  const s = findAccount(name);
  if (!s?.account) return;
  const look = skin && skin.length < 100_000 ? skin : s.skin;
  const account = rank ? { ...s.account, rank, rankColor } : s.account;
  if (look === s.skin && account.rank === s.account.rank && account.rankColor === s.account.rankColor) return;
  s.skin = look;
  s.account = account;
  saveAccounts();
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
    return { ok: true, account: enter(await backend.login(name, password, deviceName()), null) };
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
    return { ok: true, account: enter(await backend.register(name, password, mail, deviceName()), null) };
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
    return { ok: true, account: enter(await backend.licenceLogin(serverId, session.name, deviceName()), refresh) };
  } catch (e) {
    return { ok: false, error: errText(e) };
  }
}

/** Привязка лицензии к аккаунту, в который игрок вошёл по паролю. */
export function linkMicrosoft(): Promise<ApiResult<null>> {
  return authed(async (_t, s) => {
    const { session, refresh } = await signIn();
    const serverId = await backend.licenceChallenge();
    await confirmTo(serverId, session);
    // Вход в браузере мог занять дольше, чем живёт токен, а активным мог стать другой аккаунт.
    await backend.linkLicence(await tokenOf(s), serverId, session.name);
    s.microsoft = refresh;
    saveAccounts();
    return null;
  });
}

export function unlinkMicrosoft(): Promise<ApiResult<null>> {
  return authed(async (t, s) => {
    await backend.unlinkLicence(t);
    s.microsoft = null;
    saveAccounts();
    return null;
  });
}

/** Настоящая сессия Minecraft для запуска игры; null — играем по нику и паролю. */
export async function licenceForPlay(): Promise<MinecraftSession | null> {
  const saved = activeAccount();
  if (!saved?.microsoft) return null;
  try {
    const s = await savedSession(saved.microsoft, (token) => {
      saved.microsoft = token;
      saveAccounts();
    });
    return s && s.name === saved.account?.name ? s : null;
  } catch (e) {
    log.warn('Microsoft не отвечает — запускаем без лицензии', errText(e));
    return null;
  }
}

export async function logout(): Promise<void> {
  const s = activeAccount();
  if (s) await forget(s);
}

/** Обёртка для вызовов, требующих авторизации. */
export async function authed<T>(fn: (token: string, s: SavedAccount) => Promise<T>): Promise<ApiResult<T>> {
  const s = activeAccount();
  const token = s && (await tokenOf(s).catch(() => null));
  if (!token) return { ok: false, error: 'Нужно войти в аккаунт' };
  try {
    return { ok: true, data: await fn(token, s) };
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

export function logoutAll(): Promise<ApiResult<null>> {
  return authed(async (t, s) => {
    await backend.logoutAll(t);
    dropAccount(s);
    saveAccounts();
    return null;
  });
}
