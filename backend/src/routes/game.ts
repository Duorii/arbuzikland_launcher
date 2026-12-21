import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { db } from '../db.js';
import { ApiError, authenticate } from '../lib/auth.js';
import { findAccount } from '../accounts/store.js';
import { allowPasswordClient, credOf, restoreLicence } from '../accounts/service.js';
import { sha256 } from '../lib/crypto.js';

const GAME_SESSION_TTL_MS = 24 * 3600_000;

/**
 * POST /api/launcher/game-session — перед каждым запуском игры из лаунчера.
 * guardKey уходит в мод arbuzik-guard; им он подписывает ответ серверу, и плагин ArbuzikGuard
 * входит в AuthMe за игрока — пароль в игре вводить не нужно.
 */
export async function gameSessionRoute(app: FastifyInstance) {
  app.post('/launcher/game-session', { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } }, async (req) => {
    const { user, sid } = await authenticate(req);
    const account = await findAccount(user.name);
    const s = db.prepare('SELECT cred FROM sessions WHERE id = ?').get(sid) as { cred: string } | undefined;
    if (!account || !s || credOf(account) !== s.cred) throw new ApiError(401, 'Пароль сменился, войдите снова', 'session_expired');

    // licensed: игра запускается с настоящей сессией Microsoft, и сервер сам проверит её у Mojang.
    if ((req.body as { licensed?: unknown } | null)?.licensed === true) await restoreLicence(user);
    else await allowPasswordClient(user);

    const guardKey = crypto.randomBytes(32).toString('hex');
    const now = Date.now();
    // Одна активная игровая сессия на аккаунт: предыдущий ключ перестаёт работать.
    db.prepare('DELETE FROM game_sessions WHERE user_id = ?').run(user.id);
    db.prepare(
      'INSERT INTO game_sessions (token_hash, user_id, session_id, guard_key, created_at, expires_at) VALUES (?, ?, ?, ?, ?, ?)',
    ).run(sha256(guardKey), user.id, sid, guardKey, now, now + GAME_SESSION_TTL_MS);
    return { ok: true, uuid: user.uuid, name: user.name, guardKey };
  });
}
