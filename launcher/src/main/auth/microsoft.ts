import { net, safeStorage } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import { CONFIG } from '../../shared/config';
import type { MsState } from '../../shared/ipc';
import { launcherDataDir } from '../paths';
import { log } from '../log';

/**
 * Вход в Minecraft через Microsoft-аккаунт — так же, как в официальном лаунчере:
 *   1. Microsoft OAuth, «вход по коду» (device code): игрок открывает microsoft.com/link и вводит код;
 *   2. Xbox Live → XSTS → Minecraft Services: получаем токен игры;
 *   3. профиль Minecraft: если его нет — Minecraft: Java Edition на аккаунте не куплен, запуск запрещён.
 * На диске (зашифровано safeStorage) хранится только refresh-токен Microsoft и ник; токен игры — в памяти.
 */

const SCOPE = 'XboxLive.signin offline_access';
const MS_BASE = 'https://login.microsoftonline.com/consumers/oauth2/v2.0';
const HOSTS = ['login.microsoftonline.com', 'user.auth.xboxlive.com', 'xsts.auth.xboxlive.com', 'api.minecraftservices.com'];

export interface McSession {
  name: string;
  uuid: string; // без дефисов
  accessToken: string;
  xuid: string;
}

interface Stored {
  refreshToken: string;
  name: string;
  uuid: string;
}

const file = () => path.join(launcherDataDir(), 'microsoft.bin');

let state: MsState = { status: 'none' };
let stored: Stored | null = null;
let session: (McSession & { expiresAt: number }) | null = null;
let pollAbort: AbortController | null = null;
const listeners = new Set<(s: MsState) => void>();

class MsError extends Error {}

function set(s: MsState): MsState {
  state = s;
  for (const l of listeners) l(s);
  return s;
}

export function subscribeMs(l: (s: MsState) => void): () => void {
  listeners.add(l);
  return () => listeners.delete(l);
}

function clientId(): string {
  const id = CONFIG.microsoft.clientId;
  if (!id) {
    throw new MsError('Вход через Microsoft ещё не настроен: в config.ts не указан Client ID приложения Azure (README → «Вход через Microsoft»).');
  }
  return id;
}

// ---------- хранение ----------

function load(): Stored | null {
  if (stored) return stored;
  try {
    if (!safeStorage.isEncryptionAvailable()) return null;
    stored = JSON.parse(safeStorage.decryptString(fs.readFileSync(file())));
    return stored;
  } catch {
    return null;
  }
}

function save(s: Stored): void {
  stored = s;
  try {
    if (!safeStorage.isEncryptionAvailable()) {
      log.warn('safeStorage недоступен — вход через Microsoft не сохранится после перезапуска');
      return;
    }
    fs.mkdirSync(path.dirname(file()), { recursive: true });
    const tmp = file() + '.tmp';
    fs.writeFileSync(tmp, safeStorage.encryptString(JSON.stringify(s)), { mode: 0o600 });
    fs.renameSync(tmp, file());
  } catch (e) {
    log.error('Не удалось сохранить вход Microsoft', e);
  }
}

function forget(): void {
  stored = null;
  session = null;
  try {
    fs.rmSync(file(), { force: true });
  } catch {
    /* ignore */
  }
}

// ---------- HTTP ----------

async function request(url: string, init: { method?: string; form?: Record<string, string>; json?: unknown; token?: string }): Promise<{ status: number; body: any }> {
  const u = new URL(url);
  if (u.protocol !== 'https:' || !HOSTS.includes(u.hostname)) throw new Error(`Хост не в белом списке: ${u.hostname}`);
  const headers: Record<string, string> = { Accept: 'application/json' };
  let body: string | undefined;
  if (init.form) {
    headers['Content-Type'] = 'application/x-www-form-urlencoded';
    body = new URLSearchParams(init.form).toString();
  } else if (init.json !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(init.json);
  }
  if (init.token) headers.Authorization = `Bearer ${init.token}`;
  let res: Response;
  try {
    res = await net.fetch(url, { method: init.method ?? (body ? 'POST' : 'GET'), headers, body, redirect: 'error', cache: 'no-store' });
  } catch {
    throw new MsError('Нет соединения с серверами Microsoft. Проверьте интернет.');
  }
  let json: any = null;
  try {
    json = await res.json();
  } catch {
    /* пустой ответ */
  }
  return { status: res.status, body: json };
}

const XERR: Record<string, string> = {
  '2148916233': 'К этому Microsoft-аккаунту не привязан профиль Xbox. Войдите один раз на minecraft.net или xbox.com и попробуйте снова.',
  '2148916235': 'Xbox Live недоступен в вашей стране.',
  '2148916236': 'Аккаунту нужна проверка возраста на xbox.com.',
  '2148916237': 'Аккаунту нужна проверка возраста на xbox.com.',
  '2148916238': 'Это детский аккаунт: взрослый должен добавить его в семейную группу Microsoft.',
};

/** Microsoft-токен → токен Minecraft и профиль. Бросает MsError с понятным текстом. */
async function minecraftFromMs(msAccess: string): Promise<McSession & { expiresAt: number }> {
  const xbl = await request('https://user.auth.xboxlive.com/user/authenticate', {
    json: {
      Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${msAccess}` },
      RelyingParty: 'http://auth.xboxlive.com',
      TokenType: 'JWT',
    },
  });
  if (xbl.status !== 200 || !xbl.body?.Token) throw new MsError(`Xbox Live отказал во входе (HTTP ${xbl.status}).`);
  const uhs: string = xbl.body.DisplayClaims?.xui?.[0]?.uhs;

  const xsts = await request('https://xsts.auth.xboxlive.com/xsts/authorize', {
    json: {
      Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.body.Token] },
      RelyingParty: 'rp://api.minecraftservices.com/',
      TokenType: 'JWT',
    },
  });
  if (xsts.status !== 200 || !xsts.body?.Token) {
    const code = String(xsts.body?.XErr ?? '');
    throw new MsError(XERR[code] ?? `Xbox Live отказал во входе (HTTP ${xsts.status}${code ? `, код ${code}` : ''}).`);
  }
  const xuid: string = xsts.body.DisplayClaims?.xui?.[0]?.xid ?? '0';

  const mc = await request('https://api.minecraftservices.com/authentication/login_with_xbox', {
    json: { identityToken: `XBL3.0 x=${uhs};${xsts.body.Token}` },
  });
  if (mc.status !== 200 || !mc.body?.access_token) {
    if (mc.status === 403) {
      throw new MsError('Microsoft пока не одобрил это приложение Azure для входа в Minecraft. Подайте заявку (README → «Вход через Microsoft») и дождитесь одобрения.');
    }
    throw new MsError(`Сервис Minecraft отказал во входе (HTTP ${mc.status}).`);
  }
  const mcToken: string = mc.body.access_token;

  // Наличие Java-профиля = игра куплена (или есть Game Pass). Без него запуск запрещён.
  const prof = await request('https://api.minecraftservices.com/minecraft/profile', { token: mcToken });
  if (prof.status === 404) {
    throw new MsError('На этом Microsoft-аккаунте нет Minecraft: Java Edition. Купите игру на minecraft.net или войдите другим аккаунтом.');
  }
  if (prof.status !== 200 || !prof.body?.id || !prof.body?.name) throw new MsError(`Не удалось получить профиль Minecraft (HTTP ${prof.status}).`);

  return {
    name: String(prof.body.name),
    uuid: String(prof.body.id).replace(/-/g, ''),
    accessToken: mcToken,
    xuid,
    expiresAt: Date.now() + Math.max(60, Number(mc.body.expires_in ?? 3600) - 300) * 1000,
  };
}

async function refreshMs(refreshToken: string): Promise<{ access: string; refresh: string }> {
  const r = await request(`${MS_BASE}/token`, {
    form: { client_id: clientId(), grant_type: 'refresh_token', refresh_token: refreshToken, scope: SCOPE },
  });
  if (r.status !== 200 || !r.body?.access_token) {
    if (r.body?.error === 'invalid_grant') {
      forget();
      set({ status: 'none' });
      throw new MsError('Вход через Microsoft устарел — войдите заново.');
    }
    throw new MsError(`Microsoft не обновил вход (${r.body?.error ?? `HTTP ${r.status}`}).`);
  }
  return { access: r.body.access_token, refresh: r.body.refresh_token ?? refreshToken };
}

// ---------- публичные функции ----------

export function msState(): MsState {
  if (state.status === 'none') {
    const s = load();
    if (s) state = { status: 'linked', name: s.name, uuid: s.uuid };
  }
  return state;
}

/** Начинает «вход по коду». Возвращает код сразу; дальше состояние меняется событиями ms:state. */
export async function msLogin(): Promise<MsState> {
  pollAbort?.abort();
  try {
    const r = await request(`${MS_BASE}/devicecode`, { form: { client_id: clientId(), scope: SCOPE } });
    if (r.status !== 200 || !r.body?.device_code) {
      const err = r.body?.error_description ?? r.body?.error ?? `HTTP ${r.status}`;
      throw new MsError(`Microsoft не выдал код входа: ${String(err).split('\r\n')[0]}`);
    }
    const { device_code, user_code, verification_uri, expires_in, interval } = r.body;
    const ctrl = new AbortController();
    pollAbort = ctrl;
    void poll(device_code, Math.max(1, Number(interval) || 5), Date.now() + Number(expires_in) * 1000, ctrl.signal);
    return set({ status: 'waiting', userCode: user_code, verificationUri: verification_uri, expiresAt: Date.now() + Number(expires_in) * 1000 });
  } catch (e) {
    return set({ status: 'error', message: e instanceof MsError ? e.message : 'Не удалось начать вход через Microsoft' });
  }
}

async function poll(deviceCode: string, intervalSec: number, deadline: number, signal: AbortSignal): Promise<void> {
  let wait = intervalSec;
  while (!signal.aborted) {
    await new Promise((r) => setTimeout(r, wait * 1000));
    if (signal.aborted) return;
    if (Date.now() > deadline) {
      set({ status: 'error', message: 'Код входа истёк. Нажмите «Войти через Microsoft» ещё раз.' });
      return;
    }
    try {
      const r = await request(`${MS_BASE}/token`, {
        form: { client_id: clientId(), grant_type: 'urn:ietf:params:oauth:grant-type:device_code', device_code: deviceCode },
      });
      if (signal.aborted) return;
      if (r.status === 200 && r.body?.access_token) {
        set({ status: 'linking' });
        const mc = await minecraftFromMs(r.body.access_token);
        session = mc;
        save({ refreshToken: r.body.refresh_token, name: mc.name, uuid: mc.uuid });
        log.info(`Microsoft-аккаунт привязан: ${mc.name}`);
        set({ status: 'linked', name: mc.name, uuid: mc.uuid });
        return;
      }
      const err = r.body?.error;
      if (err === 'authorization_pending') continue;
      if (err === 'slow_down') {
        wait += 5;
        continue;
      }
      if (err === 'authorization_declined') return void set({ status: 'error', message: 'Вход отменён в окне Microsoft.' });
      if (err === 'expired_token') return void set({ status: 'error', message: 'Код входа истёк. Попробуйте ещё раз.' });
      set({ status: 'error', message: `Microsoft отказал во входе (${err ?? `HTTP ${r.status}`}).` });
      return;
    } catch (e) {
      if (signal.aborted) return;
      log.error('Вход Microsoft', e);
      set({ status: 'error', message: e instanceof MsError ? e.message : 'Ошибка входа через Microsoft' });
      return;
    }
  }
}

export function msCancel(): MsState {
  pollAbort?.abort();
  pollAbort = null;
  state = { status: 'none' };
  return set(msState());
}

export function msLogout(): MsState {
  pollAbort?.abort();
  forget();
  return set({ status: 'none' });
}

/** Свежая игровая сессия для запуска. Бросает Error с понятным текстом. */
export async function minecraftSession(): Promise<McSession> {
  if (session && Date.now() < session.expiresAt) return session;
  const s = load();
  if (!s) throw new Error('Войдите через Microsoft-аккаунт, на котором куплен Minecraft.');
  try {
    const ms = await refreshMs(s.refreshToken);
    const mc = await minecraftFromMs(ms.access);
    session = mc;
    save({ refreshToken: ms.refresh, name: mc.name, uuid: mc.uuid });
    if (mc.name !== s.name) set({ status: 'linked', name: mc.name, uuid: mc.uuid });
    return mc;
  } catch (e) {
    if (e instanceof MsError) throw new Error(e.message);
    throw e;
  }
}
