import type { FastifyInstance } from 'fastify';
import { db, userByName } from '../db.js';
import { env } from '../env.js';
import { dummyVerify, hashPassword, newUuid, offlineUuid, sha256, verifyPassword } from '../lib/crypto.js';
import { ApiError, authenticate, createSession, revokeAll, rotateSession, type SessionRow } from '../lib/auth.js';

export const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,}$/;

const str = (v: unknown, max: number) => (typeof v === 'string' && v.length <= max ? v : '');

function maskIp(ip: string): string {
  if (ip.includes(':')) return ip.split(':').slice(0, 2).join(':') + ':…';
  const p = ip.split('.');
  return p.length === 4 ? `${p[0]}.***.***.${p[3]}` : ip;
}

function checkPassword(pw: string): void {
  if (pw.length < 8) throw new ApiError(400, 'Пароль — от 8 символов', 'weak_password');
  if (pw.length > 128) throw new ApiError(400, 'Слишком длинный пароль', 'weak_password');
}

/**
 * Аккаунты — общие для сайта, игры и лаунчера.
 * Ответы: { ok: true, ... } либо { ok: false, error, code }.
 */
export async function authRoutes(app: FastifyInstance) {
  const strict = { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } };

  app.post('/auth/register', strict, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const name = str(b.name, 16);
    const password = str(b.password, 128);
    const email = str(b.email, 254).trim() || null;
    if (!NAME_RE.test(name)) throw new ApiError(400, 'Ник: 3–16 символов — латиница, цифры и _', 'bad_name');
    checkPassword(password);
    if (email && !EMAIL_RE.test(email)) throw new ApiError(400, 'Некорректный e-mail', 'bad_email');
    if (userByName(name)) throw new ApiError(409, 'Этот ник уже занят', 'name_taken');
    const pass = await hashPassword(password);
    try {
      db.prepare('INSERT INTO users (name, uuid, pass, email) VALUES (?, ?, ?, ?)').run(name, env.uuidMode === 'offline' ? offlineUuid(name) : newUuid(), pass, email);
    } catch {
      throw new ApiError(409, 'Этот ник уже занят', 'name_taken');
    }
    const u = userByName(name)!;
    return { ok: true, ...(await createSession(u, str(b.device, 80) || 'Неизвестное устройство', str(b.client, 20) || 'site', req.ip)) };
  });

  app.post('/auth/login', strict, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const name = str(b.name, 16);
    const password = str(b.password, 128);
    const u = NAME_RE.test(name) ? userByName(name) : undefined;
    if (!u) {
      await dummyVerify(password);
      throw new ApiError(401, 'Неверный ник или пароль', 'bad_credentials');
    }
    if (!(await verifyPassword(password, u.pass))) throw new ApiError(401, 'Неверный ник или пароль', 'bad_credentials');
    return { ok: true, ...(await createSession(u, str(b.device, 80) || 'Неизвестное устройство', str(b.client, 20) || 'site', req.ip)) };
  });

  app.post('/auth/refresh', { config: { rateLimit: { max: 30, timeWindow: '1 minute' } } }, async (req) => {
    const token = str((req.body as any)?.refreshToken, 128);
    if (!token) throw new ApiError(401, 'Сессия истекла', 'session_expired');
    return { ok: true, ...(await rotateSession(token, req.ip)) };
  });

  app.post('/auth/logout', async (req) => {
    const token = str((req.body as any)?.refreshToken, 128);
    if (token) {
      db.prepare('UPDATE sessions SET revoked = 1 WHERE token_hash = ?').run(sha256(token));
    }
    return { ok: true };
  });

  app.post('/auth/logout-all', async (req) => {
    const { user } = await authenticate(req);
    revokeAll(user.id);
    return { ok: true };
  });

  app.get('/auth/sessions', async (req) => {
    const { user, sid } = await authenticate(req);
    const rows = db
      .prepare('SELECT * FROM sessions WHERE user_id = ? AND revoked = 0 AND expires_at > ? ORDER BY last_seen DESC LIMIT 50')
      .all(user.id, Date.now()) as unknown as SessionRow[];
    return {
      ok: true,
      sessions: rows.map((s) => ({
        id: s.id,
        device: s.device,
        ip: maskIp(s.ip),
        lastSeen: new Date(s.last_seen).toISOString(),
        current: s.id === sid,
      })),
    };
  });

  app.delete('/auth/sessions/:id', async (req) => {
    const { user, sid } = await authenticate(req);
    const id = str((req.params as any).id, 64);
    if (id === sid) throw new ApiError(400, 'Чтобы завершить текущую сессию, нажмите «Выйти»');
    db.prepare('UPDATE sessions SET revoked = 1 WHERE id = ? AND user_id = ?').run(id, user.id);
    db.prepare('DELETE FROM game_sessions WHERE session_id = ?').run(id);
    return { ok: true };
  });

  app.post('/auth/password', strict, async (req) => {
    const { user, sid } = await authenticate(req);
    const b = (req.body ?? {}) as Record<string, unknown>;
    const oldPw = str(b.oldPassword, 128);
    const newPw = str(b.newPassword, 128);
    checkPassword(newPw);
    if (!(await verifyPassword(oldPw, user.pass))) throw new ApiError(403, 'Текущий пароль неверен', 'bad_credentials');
    db.prepare('UPDATE users SET pass = ? WHERE id = ?').run(await hashPassword(newPw), user.id);
    // Смена пароля завершает все остальные сессии.
    db.prepare('UPDATE sessions SET revoked = 1 WHERE user_id = ? AND id != ?').run(user.id, sid);
    db.prepare('DELETE FROM game_sessions WHERE user_id = ? AND session_id != ?').run(user.id, sid);
    return { ok: true };
  });
}
