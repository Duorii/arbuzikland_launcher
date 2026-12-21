import crypto from 'node:crypto';
import { env } from '../env.js';
import { ApiError } from './errors.js';
import { dashed } from './crypto.js';

/** Подтверждённый Mojang профиль лицензии: точный ник и UUID с дефисами. */
export interface LicenceProfile {
  name: string;
  uuid: string;
}

const TIMEOUT_MS = 10_000;
const UNAVAILABLE = 'Серверы Microsoft сейчас не отвечают. Попробуй ещё раз или войди по нику и паролю.';

async function call(url: string, init?: RequestInit): Promise<{ status: number; body: any }> {
  try {
    const r = await fetch(url, { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) });
    const text = await r.text();
    return { status: r.status, body: text ? JSON.parse(text) : null };
  } catch {
    throw new ApiError(502, UNAVAILABLE, 'microsoft_unavailable');
  }
}
const postJson = (url: string, body: unknown) =>
  call(url, { method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json' }, body: JSON.stringify(body) });

function profileOf(b: any): LicenceProfile {
  const id = String(b?.id ?? '').toLowerCase();
  if (!/^[0-9a-f]{32}$/.test(id) || typeof b?.name !== 'string') throw new ApiError(502, UNAVAILABLE, 'microsoft_unavailable');
  return { name: b.name, uuid: dashed(id) };
}

// ---------- лаунчер: тот же приём, которым лицензию проверяет игровой сервер ----------
// Лаунчер сообщает Mojang одноразовый код (join), мы спрашиваем Mojang, кто его прислал (hasJoined).
// Токен Microsoft при этом не покидает компьютер игрока.

const CHALLENGE_TTL_MS = 2 * 60_000;
const challenges = new Map<string, number>();

export function newChallenge(): string {
  const now = Date.now();
  for (const [k, exp] of challenges) if (exp < now) challenges.delete(k);
  const id = crypto.randomBytes(20).toString('hex');
  challenges.set(id, now + CHALLENGE_TTL_MS);
  return id;
}

export async function verifyChallenge(serverId: string, name: string): Promise<LicenceProfile> {
  const exp = challenges.get(serverId);
  challenges.delete(serverId);
  if (!exp || exp < Date.now()) throw new ApiError(400, 'Время на вход вышло, попробуй ещё раз', 'challenge_expired');
  const q = new URLSearchParams({ username: name, serverId });
  const r = await call(`https://sessionserver.mojang.com/session/minecraft/hasJoined?${q}`);
  if (r.status !== 200 || !r.body) throw new ApiError(401, 'Mojang не подтвердил лицензию', 'licence_rejected');
  return profileOf(r.body);
}

// ---------- сайт: OAuth Microsoft → Xbox Live → Minecraft ----------

const redirectUri = () => `${env.apiPublicUrl}/api/site/microsoft/callback`;
export const microsoftEnabled = () => !!(env.msClientId && env.msClientSecret);

export function authorizeUrl(state: string, challenge: string): string {
  const q = new URLSearchParams({
    client_id: env.msClientId,
    response_type: 'code',
    redirect_uri: redirectUri(),
    scope: 'XboxLive.signin',
    state,
    code_challenge: challenge,
    code_challenge_method: 'S256',
    prompt: 'select_account',
  });
  return `https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize?${q}`;
}

export async function profileFromCode(code: string, verifier: string): Promise<LicenceProfile> {
  const token = await call('https://login.microsoftonline.com/consumers/oauth2/v2.0/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      client_id: env.msClientId,
      client_secret: env.msClientSecret,
      grant_type: 'authorization_code',
      code,
      redirect_uri: redirectUri(),
      code_verifier: verifier,
    }),
  });
  if (token.status !== 200) throw new ApiError(401, 'Microsoft не подтвердил вход, попробуй ещё раз', 'microsoft_rejected');

  const xbl = await postJson('https://user.auth.xboxlive.com/user/authenticate', {
    Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${token.body.access_token}` },
    RelyingParty: 'http://auth.xboxlive.com',
    TokenType: 'JWT',
  });
  if (xbl.status !== 200) throw new ApiError(401, 'Xbox Live не принял вход', 'microsoft_rejected');

  const xsts = await postJson('https://xsts.auth.xboxlive.com/xsts/authorize', {
    Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.body.Token] },
    RelyingParty: 'rp://api.minecraftservices.com/',
    TokenType: 'JWT',
  });
  if (xsts.status !== 200) throw new ApiError(401, xstsError(xsts.body?.XErr), 'microsoft_rejected');

  const mc = await postJson('https://api.minecraftservices.com/authentication/login_with_xbox', {
    identityToken: `XBL3.0 x=${xsts.body.DisplayClaims.xui[0].uhs};${xsts.body.Token}`,
  });
  if (mc.status !== 200) throw new ApiError(401, 'Minecraft не принял вход', 'microsoft_rejected');

  const profile = await call('https://api.minecraftservices.com/minecraft/profile', { headers: { Authorization: `Bearer ${mc.body.access_token}` } });
  if (profile.status !== 200) throw new ApiError(403, 'На этом аккаунте Microsoft нет Minecraft: Java Edition. Войди по нику и паролю.', 'no_licence');
  return profileOf(profile.body);
}

function xstsError(code: unknown): string {
  if (code === 2148916233) return 'У этого аккаунта Microsoft нет профиля Xbox. Создай его на xbox.com и попробуй снова.';
  if (code === 2148916238) return 'Детский аккаунт Microsoft: взрослый должен добавить его в семейную группу.';
  return 'Xbox Live не принял вход';
}
