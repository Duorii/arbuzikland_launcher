import crypto from 'node:crypto';
import type { FastifyInstance, FastifyReply } from 'fastify';
import { db, userByName, userByUuid, type UserRow } from '../db.js';
import { env } from '../env.js';
import { sha256 } from '../lib/crypto.js';
import { authenticate } from '../lib/auth.js';

/**
 * Yggdrasil-совместимый сервер авторизации для authlib-injector
 * (спецификация: https://github.com/yushijinhun/authlib-injector/wiki).
 *
 * Корень API: https://api.arbuzikland.fun/api/yggdrasil
 *   - клиент (через authlib-injector в лаунчере) вызывает sessionserver/.../join;
 *   - Minecraft-сервер (тоже с authlib-injector, online-mode=true) вызывает .../hasJoined.
 * Токен для join выдаёт ТОЛЬКО эндпоинт лаунчера /api/launcher/game-session.
 * Вход по паролю из сторонних лаунчеров (authserver/authenticate) намеренно отключён.
 */

const GAME_SESSION_TTL_MS = 24 * 3600_000;
const JOIN_WINDOW_MS = 30_000;

let keys: { priv: crypto.KeyObject; pubPem: string } | null = null;
function signingKeys() {
  if (!keys) {
    const priv = crypto.createPrivateKey(env.yggPrivateKey);
    keys = { priv, pubPem: crypto.createPublicKey(priv).export({ type: 'spki', format: 'pem' }).toString() };
  }
  return keys;
}

function yggError(reply: FastifyReply, status: number, error: string, errorMessage: string) {
  return reply.code(status).send({ error, errorMessage });
}

/** Профиль с текстурами. signed=true — свойство textures подписывается SHA1withRSA (как у Mojang). */
function profileJson(u: UserRow, signed: boolean) {
  const textures = {
    timestamp: Date.now(),
    profileId: u.uuid,
    profileName: u.name,
    signatureRequired: signed,
    textures: {
      SKIN: {
        url: env.skinUrlTemplate.replace('{name}', encodeURIComponent(u.name)),
        ...(u.slim ? { metadata: { model: 'slim' } } : {}),
      },
    },
  };
  const value = Buffer.from(JSON.stringify(textures)).toString('base64');
  const prop: { name: string; value: string; signature?: string } = { name: 'textures', value };
  if (signed) prop.signature = crypto.sign('sha1', Buffer.from(value), signingKeys().priv).toString('base64');
  return { id: u.uuid, name: u.name, properties: [prop] };
}

interface GameSessionRow {
  token_hash: string;
  user_id: number;
  session_id: string;
  guard_key: string;
  created_at: number;
  expires_at: number;
  server_id: string | null;
  join_ip: string | null;
  joined_at: number | null;
}

export function validGameSession(accessToken: string): GameSessionRow | undefined {
  const g = db.prepare('SELECT * FROM game_sessions WHERE token_hash = ?').get(sha256(accessToken)) as GameSessionRow | undefined;
  if (!g || g.expires_at < Date.now()) return undefined;
  const s = db.prepare('SELECT revoked FROM sessions WHERE id = ?').get(g.session_id) as { revoked: number } | undefined;
  return s && !s.revoked ? g : undefined;
}

/** POST /api/launcher/game-session — выдача игровой сессии лаунчеру (Bearer access-токен сайта). */
export async function gameSessionRoute(app: FastifyInstance) {
  app.post('/launcher/game-session', { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } }, async (req) => {
    const { user, sid } = await authenticate(req);
    const accessToken = crypto.randomBytes(32).toString('hex');
    const guardKey = crypto.randomBytes(32).toString('hex');
    const now = Date.now();
    // Одна активная игровая сессия на аккаунт: предыдущие токены перестают работать.
    db.prepare('DELETE FROM game_sessions WHERE user_id = ?').run(user.id);
    db.prepare(
      'INSERT INTO game_sessions (token_hash, user_id, session_id, guard_key, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(sha256(accessToken), user.id, sid, guardKey, now, now + GAME_SESSION_TTL_MS);
    return { ok: true, accessToken, uuid: user.uuid, name: user.name, guardKey };
  });
}

export async function yggdrasilRoutes(app: FastifyInstance) {
  // Метаданные API (authlib-injector читает их при старте игры и сервера).
  app.get('/', async () => {
    const host = new URL(env.publicUrl).hostname;
    return {
      meta: {
        serverName: 'Arbuzik Land',
        implementationName: 'arbuzik-yggdrasil',
        implementationVersion: '1.0.0',
        links: { homepage: env.publicUrl, register: env.publicUrl }, // регистрация — прямо в лаунчере
        'feature.non_email_login': true,
        'feature.no_mojang_namespace': true,
        'feature.enable_profile_key': false,
        'feature.username_check': true,
      },
      skinDomains: [host, `.${host}`],
      signaturePublickey: signingKeys().pubPem,
    };
  });

  // ---- authserver: вход по паролю только через лаунчер ----
  app.post('/authserver/authenticate', async (_req, reply) =>
    yggError(reply, 403, 'ForbiddenOperationException', 'Вход на Arbuzik Land возможен только через Arbuzik Land Client — https://arbuzikland.fun'),
  );
  app.post('/authserver/refresh', async (_req, reply) =>
    yggError(reply, 403, 'ForbiddenOperationException', 'Используйте Arbuzik Land Client'),
  );
  app.post('/authserver/signout', async (_req, reply) =>
    yggError(reply, 403, 'ForbiddenOperationException', 'Используйте Arbuzik Land Client'),
  );
  app.post('/authserver/validate', async (req, reply) => {
    const token = String((req.body as any)?.accessToken ?? '');
    return validGameSession(token) ? reply.code(204).send() : yggError(reply, 403, 'ForbiddenOperationException', 'Invalid token.');
  });
  app.post('/authserver/invalidate', async (req, reply) => {
    const token = String((req.body as any)?.accessToken ?? '');
    db.prepare('DELETE FROM game_sessions WHERE token_hash = ?').run(sha256(token));
    return reply.code(204).send();
  });

  // ---- sessionserver ----
  app.post('/sessionserver/session/minecraft/join', { config: { rateLimit: { max: 30, timeWindow: '1 minute' } } }, async (req, reply) => {
    const b = (req.body ?? {}) as { accessToken?: string; selectedProfile?: string; serverId?: string };
    const g = validGameSession(String(b.accessToken ?? ''));
    const u = g ? db.prepare('SELECT * FROM users WHERE id = ?').get(g.user_id) as UserRow | undefined : undefined;
    if (!g || !u || String(b.selectedProfile ?? '').replace(/-/g, '').toLowerCase() !== u.uuid) {
      return yggError(reply, 403, 'ForbiddenOperationException', 'Invalid token.');
    }
    const serverId = String(b.serverId ?? '').slice(0, 64);
    if (!serverId) return yggError(reply, 400, 'IllegalArgumentException', 'serverId is required');
    db.prepare('UPDATE game_sessions SET server_id = ?, join_ip = ?, joined_at = ? WHERE token_hash = ?').run(serverId, req.ip, Date.now(), g.token_hash);
    return reply.code(204).send();
  });

  app.get('/sessionserver/session/minecraft/hasJoined', async (req, reply) => {
    const q = req.query as { username?: string; serverId?: string; ip?: string };
    const u = q.username ? userByName(String(q.username)) : undefined;
    if (!u || !q.serverId) return reply.code(204).send();
    const g = db
      .prepare('SELECT * FROM game_sessions WHERE user_id = ? AND server_id = ? AND joined_at > ? AND expires_at > ?')
      .get(u.id, String(q.serverId), Date.now() - JOIN_WINDOW_MS, Date.now()) as GameSessionRow | undefined;
    if (!g) return reply.code(204).send();
    if (q.ip && g.join_ip && q.ip !== g.join_ip) return reply.code(204).send(); // prevent-proxy-connections
    db.prepare('UPDATE game_sessions SET server_id = NULL WHERE token_hash = ?').run(g.token_hash); // serverId одноразовый
    return profileJson(u, true);
  });

  app.get('/sessionserver/session/minecraft/profile/:uuid', async (req, reply) => {
    const u = userByUuid(String((req.params as any).uuid));
    if (!u) return reply.code(204).send();
    const unsigned = String((req.query as any).unsigned ?? 'true') !== 'false';
    return profileJson(u, !unsigned);
  });

  // ---- поиск профилей по нику ----
  const bulk = async (names: unknown) => {
    if (!Array.isArray(names)) return [];
    return names
      .slice(0, 10)
      .map((n) => (typeof n === 'string' ? userByName(n) : undefined))
      .filter((u): u is UserRow => !!u)
      .map((u) => ({ id: u.uuid, name: u.name }));
  };
  app.post('/api/profiles/minecraft', async (req) => bulk(req.body));
  app.post('/minecraftservices/minecraft/profile/lookup/bulk/byname', async (req) => bulk(req.body));
  app.get('/minecraftservices/minecraft/profile/lookup/name/:name', async (req, reply) => {
    const u = userByName(String((req.params as any).name));
    return u ? { id: u.uuid, name: u.name } : reply.code(404).send({ error: 'NOT_FOUND', errorMessage: 'Not found' });
  });
  app.get('/minecraftservices/player/attributes', async () => ({
    privileges: {
      onlineChat: { enabled: true },
      multiplayerServer: { enabled: true },
      multiplayerRealms: { enabled: false },
      telemetry: { enabled: false },
    },
    profanityFilterPreferences: { profanityFilterOn: false },
  }));
}

