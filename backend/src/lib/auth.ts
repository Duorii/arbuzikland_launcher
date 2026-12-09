import crypto from 'node:crypto';
import type { FastifyReply, FastifyRequest } from 'fastify';
import { SignJWT, jwtVerify } from 'jose';
import { db, tx, userById, type UserRow } from '../db.js';
import { env } from '../env.js';
import { randomToken, sha256 } from './crypto.js';

export const ACCESS_TTL_SEC = 15 * 60;
export const REFRESH_TTL_MS = 30 * 86400_000;

export class ApiError extends Error {
  constructor(
    public status: number,
    message: string,
    public code = 'error',
  ) {
    super(message);
  }
}

export interface SessionRow {
  id: string;
  user_id: number;
  token_hash: string;
  prev_hash: string | null;
  device: string;
  client: string;
  ip: string;
  created_at: number;
  last_seen: number;
  expires_at: number;
  revoked: number;
}

/** Админ ли игрок: решает только список ADMIN_NAMES на сервере. */
export function isAdmin(u: Pick<UserRow, 'name'>): boolean {
  return env.adminNames.includes(u.name.toLowerCase());
}

export function accountOf(u: UserRow) {
  return { name: u.name, uuid: u.uuid, rank: u.rank, rankColor: u.rank_color ?? undefined, admin: isAdmin(u) };
}

async function accessToken(u: UserRow, sid: string): Promise<string> {
  return new SignJWT({ name: u.name, ver: u.token_version, sid })
    .setProtectedHeader({ alg: 'HS256' })
    .setSubject(String(u.id))
    .setIssuedAt()
    .setIssuer('arbuzikland')
    .setAudience('arbuzikland-api')
    .setExpirationTime(`${ACCESS_TTL_SEC}s`)
    .sign(env.jwtSecret);
}

/** Новая сессия устройства: access (15 мин) + refresh (30 дней, в БД только хеш). */
export async function createSession(u: UserRow, device: string, client: string, ip: string) {
  const sid = crypto.randomUUID();
  const refresh = randomToken();
  const now = Date.now();
  db.prepare(
    `INSERT INTO sessions (id, user_id, token_hash, device, client, ip, created_at, last_seen, expires_at)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`,
  ).run(sid, u.id, sha256(refresh), device.slice(0, 80), client.slice(0, 20), ip, now, now, now + REFRESH_TTL_MS);
  return { accessToken: await accessToken(u, sid), expiresIn: ACCESS_TTL_SEC, refreshToken: refresh, account: accountOf(u) };
}

/**
 * Ротация refresh-токена. Если предъявлен уже использованный (prev_hash) токен — это признак
 * кражи: сессия отзывается целиком.
 */
export async function rotateSession(refresh: string, ip: string) {
  const h = sha256(refresh);
  const now = Date.now();
  const res = tx(() => {
    const s = db.prepare('SELECT * FROM sessions WHERE token_hash = ?').get(h) as SessionRow | undefined;
    if (!s) {
      const reused = db.prepare('SELECT * FROM sessions WHERE prev_hash = ?').get(h) as SessionRow | undefined;
      if (reused) db.prepare('UPDATE sessions SET revoked = 1 WHERE id = ?').run(reused.id);
      return null;
    }
    if (s.revoked || s.expires_at < now) return null;
    const next = randomToken();
    db.prepare('UPDATE sessions SET prev_hash = token_hash, token_hash = ?, last_seen = ?, ip = ?, expires_at = ? WHERE id = ?').run(
      sha256(next),
      now,
      ip,
      now + REFRESH_TTL_MS,
      s.id,
    );
    return { s, next };
  });
  if (!res) throw new ApiError(401, 'Сессия истекла, войдите снова', 'session_expired');
  const u = userById(res.s.user_id);
  if (!u) throw new ApiError(401, 'Аккаунт не найден', 'session_expired');
  return { accessToken: await accessToken(u, res.s.id), expiresIn: ACCESS_TTL_SEC, refreshToken: res.next, account: accountOf(u) };
}

export interface AuthCtx {
  user: UserRow;
  sid: string;
}

/** Проверка Bearer access-токена: подпись, срок, версия токенов пользователя, живость сессии. */
export async function authenticate(req: FastifyRequest): Promise<AuthCtx> {
  const h = req.headers.authorization;
  if (!h?.startsWith('Bearer ')) throw new ApiError(401, 'Нужно войти в аккаунт', 'unauthorized');
  let payload;
  try {
    ({ payload } = await jwtVerify(h.slice(7), env.jwtSecret, { issuer: 'arbuzikland', audience: 'arbuzikland-api', algorithms: ['HS256'] }));
  } catch {
    throw new ApiError(401, 'Токен недействителен', 'unauthorized');
  }
  const user = userById(Number(payload.sub));
  const sid = String(payload.sid ?? '');
  if (!user || user.token_version !== payload.ver) throw new ApiError(401, 'Сессия завершена', 'unauthorized');
  const s = db.prepare('SELECT revoked, expires_at FROM sessions WHERE id = ?').get(sid) as Pick<SessionRow, 'revoked' | 'expires_at'> | undefined;
  if (!s || s.revoked || s.expires_at < Date.now()) throw new ApiError(401, 'Сессия завершена', 'unauthorized');
  return { user, sid };
}

/** Выход со всех устройств: все сессии отозваны, все access-токены перестают проходить проверку версии. */
export function revokeAll(userId: number): void {
  tx(() => {
    db.prepare('UPDATE sessions SET revoked = 1 WHERE user_id = ?').run(userId);
    db.prepare('UPDATE users SET token_version = token_version + 1 WHERE id = ?').run(userId);
    db.prepare('DELETE FROM game_sessions WHERE user_id = ?').run(userId);
  });
}

export function sendError(reply: FastifyReply, e: unknown) {
  if (e instanceof ApiError) return reply.code(e.status).send({ ok: false, error: e.message, code: e.code });
  reply.log.error(e);
  return reply.code(500).send({ ok: false, error: 'Внутренняя ошибка сервера', code: 'internal' });
}
