import crypto from 'node:crypto';
import type { FastifyReply, FastifyRequest } from 'fastify';
import { SignJWT, jwtVerify } from 'jose';
import { db, tx, userById, type UserRow } from '../db.js';
import { env } from '../env.js';
import { randomToken, sha256 } from './crypto.js';
import { ApiError } from './errors.js';
import { credOf, siteUser, type Login } from '../accounts/service.js';
import { findAccount, type GameAccount } from '../accounts/store.js';

export { ApiError };

export const ACCESS_TTL_SEC = 15 * 60;
export const REFRESH_TTL_MS = 30 * 86400_000;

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
  cred: string;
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

/** Запись о входе с устройства: в БД только хеш токена и отпечаток пароля. */
function insertSession({ account, user }: Login, device: string, client: string, ip: string, ttlMs: number) {
  const sid = crypto.randomUUID();
  const token = randomToken();
  const now = Date.now();
  db.prepare(
    `INSERT INTO sessions (id, user_id, token_hash, device, client, ip, created_at, last_seen, expires_at, cred)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`,
  ).run(sid, user.id, sha256(token), device.slice(0, 80), client.slice(0, 20), ip, now, now, now + ttlMs, credOf(account));
  return { sid, token };
}

/** Жив ли аккаунт сессии: не удалён, не перерегистрирован, пароль с момента входа не менялся (в игре — тоже). */
async function liveAccount(s: SessionRow): Promise<Login | null> {
  const u = userById(s.user_id);
  const account = u && (await findAccount(u.name));
  if (!account || credOf(account) !== s.cred) {
    db.prepare('UPDATE sessions SET revoked = 1 WHERE id = ?').run(s.id);
    db.prepare('DELETE FROM game_sessions WHERE session_id = ?').run(s.id);
    return null;
  }
  return { account, user: siteUser(account) };
}

/** Сессия лаунчера: access (15 мин) + refresh (30 дней). */
export async function createSession(l: Login, device: string, client: string, ip: string) {
  const { sid, token } = insertSession(l, device, client, ip, REFRESH_TTL_MS);
  return { accessToken: await accessToken(l.user, sid), expiresIn: ACCESS_TTL_SEC, refreshToken: token, account: accountOf(l.user) };
}

/**
 * Ротация refresh-токена. Если предъявлен уже использованный (prev_hash) токен — это признак
 * кражи: сессия отзывается целиком.
 */
export async function rotateSession(refresh: string, ip: string) {
  const h = sha256(refresh);
  const expired = () => new ApiError(401, 'Сессия истекла, войдите снова', 'session_expired');
  const s = db.prepare('SELECT * FROM sessions WHERE token_hash = ?').get(h) as SessionRow | undefined;
  if (!s) {
    db.prepare('UPDATE sessions SET revoked = 1 WHERE prev_hash = ?').run(h);
    throw expired();
  }
  if (s.revoked || s.expires_at < Date.now()) throw expired();
  const live = await liveAccount(s);
  if (!live) throw expired();
  const next = randomToken();
  const now = Date.now();
  // Условие по token_hash: из двух одновременных обновлений пройдёт только одно.
  const r = db
    .prepare('UPDATE sessions SET prev_hash = token_hash, token_hash = ?, last_seen = ?, ip = ?, expires_at = ? WHERE id = ? AND token_hash = ? AND revoked = 0')
    .run(sha256(next), now, ip, now + REFRESH_TTL_MS, s.id, h);
  if (!r.changes) throw expired();
  return { accessToken: await accessToken(live.user, s.id), expiresIn: ACCESS_TTL_SEC, refreshToken: next, account: accountOf(live.user) };
}

/** Сессия сайта: один токен в cookie HttpOnly, проверяется в базе при каждом запросе. */
export function createSiteSession(l: Login, device: string, ip: string, remember: boolean): { token: string; maxAgeSec: number | null } {
  const { token } = insertSession(l, device, 'site', ip, remember ? REFRESH_TTL_MS : 86400_000);
  return { token, maxAgeSec: remember ? REFRESH_TTL_MS / 1000 : null };
}

export async function siteSession(token: string | undefined): Promise<(Login & { sid: string }) | null> {
  if (!token) return null;
  const s = db.prepare(`SELECT * FROM sessions WHERE token_hash = ? AND client = 'site'`).get(sha256(token)) as SessionRow | undefined;
  if (!s || s.revoked || s.expires_at < Date.now()) return null;
  const live = await liveAccount(s);
  if (!live) return null;
  db.prepare('UPDATE sessions SET last_seen = ? WHERE id = ?').run(Date.now(), s.id);
  return { ...live, sid: s.id };
}

/** Пароль сменили из этой сессии: она остаётся, остальные завершаются. */
export function keepOnlySession(userId: number, sid: string, account: GameAccount): void {
  db.prepare('UPDATE sessions SET cred = ? WHERE id = ?').run(credOf(account), sid);
  revokeOthers(userId, sid);
}

export function revokeOthers(userId: number, sid: string): void {
  db.prepare('UPDATE sessions SET revoked = 1 WHERE user_id = ? AND id != ?').run(userId, sid);
  db.prepare('DELETE FROM game_sessions WHERE user_id = ? AND session_id != ?').run(userId, sid);
}

export function activeSessions(userId: number): SessionRow[] {
  return db
    .prepare('SELECT * FROM sessions WHERE user_id = ? AND revoked = 0 AND expires_at > ? ORDER BY last_seen DESC LIMIT 50')
    .all(userId, Date.now()) as unknown as SessionRow[];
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
