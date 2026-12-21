import type { FastifyInstance } from 'fastify';
import { db } from '../db.js';
import { changePassword, licenceLogin, linkLicence, login, nickStatus, register, unlinkLicence } from '../accounts/service.js';
import { ApiError, activeSessions, authenticate, createSession, keepOnlySession, revokeAll, rotateSession } from '../lib/auth.js';
import { sha256 } from '../lib/crypto.js';
import { newChallenge, verifyChallenge } from '../lib/microsoft.js';

const str = (v: unknown, max: number) => (typeof v === 'string' && v.length <= max ? v : '');

function maskIp(ip: string): string {
  if (ip.includes(':')) return ip.split(':').slice(0, 2).join(':') + ':…';
  const p = ip.split('.');
  return p.length === 4 ? `${p[0]}.***.***.${p[3]}` : ip;
}

/**
 * Вход лаунчера. Аккаунты общие с сайтом и сервером: они лежат в таблице AuthMe (accounts/).
 * Ответы: { ok: true, ... } либо { ok: false, error, code }.
 */
export async function authRoutes(app: FastifyInstance) {
  const strict = { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } };

  const session = (l: Awaited<ReturnType<typeof login>>, b: Record<string, unknown>, ip: string) =>
    createSession(l, str(b.device, 80) || 'Неизвестное устройство', 'launcher', ip);

  app.get('/auth/nick/:name', { config: { rateLimit: { max: 60, timeWindow: '1 minute' } } }, async (req) => ({
    ok: true,
    ...(await nickStatus(str((req.params as { name: string }).name, 64))),
  }));

  app.post('/auth/register', strict, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const l = await register(str(b.name, 16), str(b.password, 128), str(b.email, 254).trim() || null, req.ip);
    return { ok: true, ...(await session(l, b, req.ip)) };
  });

  app.post('/auth/login', strict, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const l = await login(str(b.name, 16), str(b.password, 128), req.ip);
    return { ok: true, ...(await session(l, b, req.ip)) };
  });

  // ---- лицензия: лаунчер подтверждает её у Mojang одноразовым кодом (lib/microsoft.ts) ----
  app.post('/auth/licence/challenge', strict, async () => ({ ok: true, serverId: newChallenge() }));

  app.post('/auth/licence/login', strict, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const l = await licenceLogin(await verifyChallenge(str(b.serverId, 64), str(b.name, 16)), req.ip);
    return { ok: true, ...(await session(l, b, req.ip)) };
  });

  app.post('/auth/licence/link', strict, async (req) => {
    const { user } = await authenticate(req);
    const b = (req.body ?? {}) as Record<string, unknown>;
    await linkLicence(user, await verifyChallenge(str(b.serverId, 64), str(b.name, 16)));
    return { ok: true };
  });

  app.delete('/auth/licence', strict, async (req) => {
    const { user } = await authenticate(req);
    await unlinkLicence(user);
    return { ok: true };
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
    return {
      ok: true,
      sessions: activeSessions(user.id).map((s) => ({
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
    keepOnlySession(user.id, sid, await changePassword(user, str(b.oldPassword, 128), str(b.newPassword, 128)));
    return { ok: true };
  });
}
