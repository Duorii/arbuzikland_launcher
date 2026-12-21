import crypto from 'node:crypto';
import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { env } from '../env.js';
import { db, userById } from '../db.js';
import { changePassword, licenceLogin, linkLicence, login, nickStatus, register, unlinkLicence, type Login } from '../accounts/service.js';
import { ApiError, activeSessions, createSiteSession, keepOnlySession, revokeOthers, siteSession } from '../lib/auth.js';
import { authorizeUrl, microsoftEnabled, profileFromCode } from '../lib/microsoft.js';
import { randomToken, sha256 } from '../lib/crypto.js';
import { serverStatus, voteWipe, wipeInfo, type Vote } from './data.js';

/**
 * Личный кабинет arbuzikland.fun. Сайт лежит на Vercel, бэкенд — на поддомене api: для браузера это
 * один сайт, поэтому cookie SameSite=Strict работает, а посторонним страницам запросы закрыты
 * проверкой Origin (она же заменяет CSRF-токен: все изменяющие запросы — только JSON со своих адресов).
 */
const SID = 'al_sid';
const STATE = 'al_ms';
const COOKIE_PATH = '/api/site';
const STATE_TTL_MS = 10 * 60_000;

/** Сайт называет варианты вайпа числом недель. */
const SITE_VOTES: Record<string, Vote> = { '0': 'plan', '1': 'w1', '2': 'w2', '3': 'w3' };

const str = (v: unknown, max: number) => (typeof v === 'string' && v.length <= max ? v : '');

function cookie(req: FastifyRequest, name: string): string | undefined {
  for (const part of (req.headers.cookie ?? '').split(';')) {
    const i = part.indexOf('=');
    if (i > 0 && part.slice(0, i).trim() === name) return part.slice(i + 1).trim();
  }
  return undefined;
}
function setCookie(reply: FastifyReply, name: string, value: string, sameSite: 'Strict' | 'Lax', maxAgeSec: number | null): void {
  reply.header('Set-Cookie', `${name}=${value}; Path=${COOKIE_PATH}; HttpOnly; Secure; SameSite=${sameSite}${maxAgeSec === null ? '' : `; Max-Age=${maxAgeSec}`}`);
}

function deviceOf(req: FastifyRequest): string {
  const ua = String(req.headers['user-agent'] ?? '');
  const os = /iPhone|iPad/.test(ua) ? 'iOS' : /Android/.test(ua) ? 'Android' : /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Linux/.test(ua) ? 'Linux' : 'Устройство';
  const browser = /YaBrowser/.test(ua) ? 'Яндекс Браузер' : /Edg\//.test(ua) ? 'Edge' : /OPR\//.test(ua) ? 'Opera' : /Firefox/.test(ua) ? 'Firefox' : /Chrome/.test(ua) ? 'Chrome' : /Safari/.test(ua) ? 'Safari' : 'браузер';
  return `Сайт · ${os} · ${browser}`;
}

interface PendingState {
  mode: 'login' | 'link';
  userId: number | null;
  verifier: string;
  expires: number;
}

export async function siteRoutes(app: FastifyInstance) {
  const states = new Map<string, PendingState>();
  const strict = { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } };

  app.addHook('onRequest', async (req, reply) => {
    const origin = req.headers.origin;
    reply.header('Vary', 'Origin');
    if (origin && env.siteOrigins.includes(origin)) {
      reply.header('Access-Control-Allow-Origin', origin);
      reply.header('Access-Control-Allow-Credentials', 'true');
      reply.header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
      reply.header('Access-Control-Allow-Headers', 'Content-Type');
      reply.header('Access-Control-Max-Age', '600');
    } else if (req.method !== 'GET') {
      throw new ApiError(403, 'Запрос не с сайта Arbuzik Land', 'bad_origin');
    }
  });
  app.options('/*', async (_req, reply) => reply.code(204).send());

  const current = async (req: FastifyRequest) => {
    const s = await siteSession(cookie(req, SID));
    if (!s) throw new ApiError(401, 'Нужно войти в аккаунт', 'unauthorized');
    return s;
  };
  const enter = (req: FastifyRequest, reply: FastifyReply, l: Login, remember: boolean) => {
    const s = createSiteSession(l, deviceOf(req), req.ip, remember);
    setCookie(reply, SID, s.token, 'Strict', s.maxAgeSec);
  };

  app.get('/status', async () => ({ ok: true, ...(await serverStatus()) }));
  app.get('/config', async () => ({ ok: true, microsoft: microsoftEnabled() }));

  app.get('/nick/:name', { config: { rateLimit: { max: 60, timeWindow: '1 minute' } } }, async (req) => ({
    ok: true,
    ...(await nickStatus(str((req.params as { name: string }).name, 64))),
  }));

  app.post('/register', strict, async (req, reply) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    enter(req, reply, await register(str(b.nick, 16), str(b.password, 128), null, req.ip), true);
    return { ok: true };
  });

  app.post('/login', strict, async (req, reply) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    enter(req, reply, await login(str(b.nick, 16), str(b.password, 128), req.ip), b.remember === true);
    return { ok: true };
  });

  app.post('/logout', async (req, reply) => {
    const token = cookie(req, SID);
    if (token) db.prepare('UPDATE sessions SET revoked = 1 WHERE token_hash = ?').run(sha256(token));
    setCookie(reply, SID, '', 'Strict', 0);
    return { ok: true };
  });

  app.post('/logout-all', async (req) => {
    const { user, sid } = await current(req);
    revokeOthers(user.id, sid);
    return { ok: true };
  });

  app.get('/me', async (req) => {
    const { user, account } = await current(req);
    return {
      ok: true,
      nick: account.name,
      rank: { name: user.rank, color: user.rank_color },
      registeredAt: account.registeredAt ? new Date(account.registeredAt).toISOString() : null,
      lastLoginAt: account.lastLogin ? new Date(account.lastLogin).toISOString() : null,
      online: account.online,
      licence: !!user.licence_uuid,
    };
  });

  app.get('/sessions', async (req) => {
    const { user, sid } = await current(req);
    return {
      ok: true,
      items: activeSessions(user.id).map((s) => ({ device: s.device, lastActive: new Date(s.last_seen).toISOString(), current: s.id === sid })),
    };
  });

  app.post('/change-password', strict, async (req) => {
    const { user, sid } = await current(req);
    const b = (req.body ?? {}) as Record<string, unknown>;
    keepOnlySession(user.id, sid, await changePassword(user, str(b.oldPassword, 128), str(b.newPassword, 128)));
    return { ok: true };
  });

  // ---- вайп ----
  app.get('/wipe', async (req) => {
    const s = await siteSession(cookie(req, SID));
    const w = wipeInfo(s?.user.id ?? null);
    const mine = Object.entries(SITE_VOTES).find(([, v]) => v === w.myVote);
    return {
      ok: true,
      baseDate: w.nextWipeAt,
      options: Object.entries(SITE_VOTES).map(([id, v]) => ({ id, votes: w.votes[v] })),
      myVote: mine?.[0] ?? null,
      loggedIn: !!s,
      votingOpen: w.votingOpen,
      votingOpensAt: w.votingOpensAt,
    };
  });
  app.post('/wipe/vote', strict, async (req) => {
    const { user } = await current(req);
    voteWipe(user.id, SITE_VOTES[str((req.body as { option?: unknown } | null)?.option, 4)]);
    return { ok: true };
  });

  // ---- вход и привязка лицензии через Microsoft ----
  app.post('/licence/unlink', strict, async (req) => {
    await unlinkLicence((await current(req)).user);
    return { ok: true };
  });

  // Сайту уходит только код: тексты у него свои, и чужая ссылка не подсунет игроку произвольное сообщение.
  const back = (reply: FastifyReply, result: string) => reply.redirect(`${env.siteOrigins[0]}/cabinet.html#ms=${encodeURIComponent(result)}`);

  app.get('/microsoft/start', strict, async (req, reply) => {
    if (!microsoftEnabled()) return back(reply, 'microsoft_off');
    const link = (req.query as { mode?: string }).mode === 'link';
    const session = link ? await siteSession(cookie(req, SID)) : null;
    if (link && !session) return back(reply, 'login_required');
    const now = Date.now();
    for (const [k, v] of states) if (v.expires < now) states.delete(k);
    const state = randomToken();
    const verifier = randomToken(48);
    states.set(state, { mode: link ? 'link' : 'login', userId: session?.user.id ?? null, verifier, expires: now + STATE_TTL_MS });
    // Lax, а не Strict: на callback браузер приходит переходом с login.microsoftonline.com.
    setCookie(reply, STATE, state, 'Lax', STATE_TTL_MS / 1000);
    return reply.redirect(authorizeUrl(state, crypto.createHash('sha256').update(verifier).digest('base64url')));
  });

  app.get('/microsoft/callback', strict, async (req, reply) => {
    const q = req.query as { code?: string; state?: string };
    const p = q.state && q.state === cookie(req, STATE) ? states.get(q.state) : undefined;
    if (q.state) states.delete(q.state);
    if (!p || p.expires < Date.now() || !q.code) return back(reply, 'cancelled');
    try {
      const profile = await profileFromCode(String(q.code), p.verifier);
      if (p.mode === 'link') {
        const user = p.userId ? userById(p.userId) : undefined;
        if (!user) return back(reply, 'login_required');
        await linkLicence(user, profile);
        return back(reply, 'linked');
      }
      enter(req, reply, await licenceLogin(profile, req.ip), true);
      return back(reply, 'ok');
    } catch (e) {
      if (e instanceof ApiError) return back(reply, e.code);
      throw e;
    }
  });
}
