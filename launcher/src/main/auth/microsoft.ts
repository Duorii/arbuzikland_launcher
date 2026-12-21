import crypto from 'node:crypto';
import http from 'node:http';
import type { AddressInfo } from 'node:net';
import { net, shell } from 'electron';
import { CONFIG } from '../../shared/config';
import { HttpError } from './http';
import { clearMicrosoftToken, getMicrosoftToken, setMicrosoftToken } from './tokenStore';

/**
 * Вход владельца лицензии: Microsoft → Xbox Live → Minecraft.
 *
 * Страница входа открывается в обычном браузере игрока (пароль Microsoft лаунчер не видит), ответ
 * приходит на http://localhost:<порт> только на время входа. Токены остаются на этом компьютере:
 * нашему бэкенду лицензию подтверждает сам Mojang (см. confirmTo).
 */
export interface MinecraftSession {
  name: string;
  uuid: string; // без дефисов
  accessToken: string;
}

const AUTHORITY = 'https://login.microsoftonline.com/consumers/oauth2/v2.0';
const SCOPE = 'XboxLive.signin offline_access';
const LOGIN_TIMEOUT_MS = 5 * 60_000;

async function call(url: string, init: { method?: string; headers?: Record<string, string>; body?: string } = {}): Promise<{ status: number; body: any }> {
  try {
    const res = await net.fetch(url, { ...init, cache: 'no-store', redirect: 'error', signal: AbortSignal.timeout(15_000) });
    const text = await res.text();
    return { status: res.status, body: text ? JSON.parse(text) : null };
  } catch {
    throw new HttpError(0, 'Серверы Microsoft не отвечают. Попробуйте позже или войдите по нику и паролю.');
  }
}
const postJson = (url: string, body: unknown) =>
  call(url, { method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json' }, body: JSON.stringify(body) });

const page = (text: string) =>
  `<!doctype html><meta charset="utf-8"><title>Arbuzik Land</title><body style="margin:0;height:100vh;display:grid;place-items:center;background:#17121f;color:#fff6ec;font:700 20px system-ui">${text}</body>`;

/** Открывает страницу Microsoft и ждёт код входа. */
function requestCode(verifier: string): Promise<{ code: string; redirectUri: string }> {
  const state = crypto.randomBytes(24).toString('base64url');
  return new Promise((resolve, reject) => {
    let redirectUri = '';
    const server = http.createServer((req, res) => {
      const url = new URL(req.url ?? '/', 'http://localhost');
      if (url.pathname !== '/' || url.searchParams.get('state') !== state) {
        res.writeHead(404).end();
        return;
      }
      const code = url.searchParams.get('code');
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', Connection: 'close' });
      res.end(page(code ? 'Готово! Возвращайся в лаунчер 🍉' : 'Вход отменён. Можно закрыть эту вкладку.'));
      finish(code ? { code } : { error: 'Вход через Microsoft отменён' });
    });
    const timer = setTimeout(() => finish({ error: 'Время на вход вышло, попробуйте ещё раз' }), LOGIN_TIMEOUT_MS);
    const finish = (r: { code: string } | { error: string }) => {
      clearTimeout(timer);
      server.close();
      if ('code' in r) resolve({ code: r.code, redirectUri });
      else reject(new HttpError(0, r.error));
    };
    server.on('error', () => finish({ error: 'Не удалось начать вход через Microsoft' }));
    server.listen(0, '127.0.0.1', () => {
      redirectUri = `http://localhost:${(server.address() as AddressInfo).port}`;
      const q = new URLSearchParams({
        client_id: CONFIG.microsoftClientId,
        response_type: 'code',
        redirect_uri: redirectUri,
        scope: SCOPE,
        state,
        code_challenge: crypto.createHash('sha256').update(verifier).digest('base64url'),
        code_challenge_method: 'S256',
        prompt: 'select_account',
      });
      void shell.openExternal(`${AUTHORITY}/authorize?${q}`);
    });
  });
}

async function exchange(params: Record<string, string>): Promise<{ access: string; refresh: string }> {
  const r = await call(`${AUTHORITY}/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ client_id: CONFIG.microsoftClientId, scope: SCOPE, ...params }).toString(),
  });
  if (r.status !== 200) throw new HttpError(401, 'Microsoft не подтвердил вход. Войдите ещё раз.', 'microsoft_rejected');
  return { access: r.body.access_token, refresh: r.body.refresh_token };
}

function xstsError(code: unknown): string {
  if (code === 2148916233) return 'У этого аккаунта Microsoft нет профиля Xbox. Создайте его на xbox.com и попробуйте снова.';
  if (code === 2148916238) return 'Детский аккаунт Microsoft: взрослый должен добавить его в семейную группу.';
  return 'Xbox Live не принял вход';
}

async function minecraftSession(microsoftToken: string): Promise<MinecraftSession> {
  const xbl = await postJson('https://user.auth.xboxlive.com/user/authenticate', {
    Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${microsoftToken}` },
    RelyingParty: 'http://auth.xboxlive.com',
    TokenType: 'JWT',
  });
  if (xbl.status !== 200) throw new HttpError(401, 'Xbox Live не принял вход');
  const xsts = await postJson('https://xsts.auth.xboxlive.com/xsts/authorize', {
    Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.body.Token] },
    RelyingParty: 'rp://api.minecraftservices.com/',
    TokenType: 'JWT',
  });
  if (xsts.status !== 200) throw new HttpError(401, xstsError(xsts.body?.XErr));
  const mc = await postJson('https://api.minecraftservices.com/authentication/login_with_xbox', {
    identityToken: `XBL3.0 x=${xsts.body.DisplayClaims.xui[0].uhs};${xsts.body.Token}`,
  });
  if (mc.status !== 200) throw new HttpError(401, 'Minecraft не принял вход');
  const p = await call('https://api.minecraftservices.com/minecraft/profile', { headers: { Authorization: `Bearer ${mc.body.access_token}` } });
  if (p.status !== 200) throw new HttpError(403, 'На этом аккаунте Microsoft нет Minecraft: Java Edition. Войдите по нику и паролю.');
  return { name: p.body.name, uuid: p.body.id, accessToken: mc.body.access_token };
}

/** Вход с участием игрока. Токен сохраняет вызывающий — когда бэкенд принял аккаунт. */
export async function signIn(): Promise<{ session: MinecraftSession; refresh: string }> {
  if (!CONFIG.microsoftClientId) throw new HttpError(0, 'Вход через Microsoft пока не подключён');
  const verifier = crypto.randomBytes(48).toString('base64url');
  const { code, redirectUri } = await requestCode(verifier);
  const t = await exchange({ grant_type: 'authorization_code', code, redirect_uri: redirectUri, code_verifier: verifier });
  return { session: await minecraftSession(t.access), refresh: t.refresh };
}

/** Тихий вход перед запуском игры. null — лицензия на этом компьютере не подключена или отозвана. */
export async function savedSession(): Promise<MinecraftSession | null> {
  const refresh = getMicrosoftToken();
  if (!refresh || !CONFIG.microsoftClientId) return null;
  try {
    const t = await exchange({ grant_type: 'refresh_token', refresh_token: refresh });
    setMicrosoftToken(t.refresh);
    return await minecraftSession(t.access);
  } catch (e) {
    if (e instanceof HttpError && e.code === 'microsoft_rejected') {
      clearMicrosoftToken();
      return null;
    }
    throw e;
  }
}

/** Подтверждает лицензию бэкенду через Mojang — так же, как клиент игры при входе на сервер. */
export async function confirmTo(serverId: string, s: MinecraftSession): Promise<void> {
  const r = await postJson('https://sessionserver.mojang.com/session/minecraft/join', { accessToken: s.accessToken, selectedProfile: s.uuid, serverId });
  if (r.status !== 204) throw new HttpError(401, 'Mojang не подтвердил лицензию');
}
