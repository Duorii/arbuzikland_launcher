import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import { db } from '../db.js';
import { env } from '../env.js';
import { ApiError, authenticate, isAdmin } from '../lib/auth.js';

/** Встроенные анимированные обложки новостей (рисует лаунчер). */
export const NEWS_ARTS = ['winter', 'update', 'wipe', 'vote', 'fishing', 'farm', 'event', 'news', 'build'];

/**
 * Админка через API. Пускает двумя способами:
 *  • заголовок X-Admin-Token (скрипты, панель сайта);
 *  • access-токен игрока, чей ник есть в ADMIN_NAMES (админ-режим лаунчера).
 * Решение принимает только сервер: подделанный лаунчер без нужного ника получит 403.
 */
export async function adminRoutes(app: FastifyInstance) {
  app.addHook('onRequest', async (req) => {
    if (req.headers.authorization) {
      const { user } = await authenticate(req);
      if (!isAdmin(user)) throw new ApiError(403, 'Нет прав администратора');
      req.log.info({ admin: user.name, url: req.url }, 'admin action');
      return;
    }
    const got = String(req.headers['x-admin-token'] ?? '');
    if (!env.adminToken || env.adminToken.length < 24) throw new ApiError(503, 'ADMIN_TOKEN не настроен');
    const a = crypto.createHash('sha256').update(got).digest();
    const b = crypto.createHash('sha256').update(env.adminToken).digest();
    if (!crypto.timingSafeEqual(a, b)) throw new ApiError(403, 'forbidden');
  });

  app.post('/admin/news', async (req) => {
    const b = (req.body ?? {}) as Record<string, string>;
    if (!['news', 'update', 'event'].includes(b.kind) || !b.title || !b.body) throw new ApiError(400, 'kind, title, body обязательны');
    // Обложка: картинка (png/jpg/webp/gif — анимированные тоже) или видео mp4/webm, только https.
    if (b.cover && !b.cover.startsWith('https://')) throw new ApiError(400, 'cover — только https');
    if (b.art && !NEWS_ARTS.includes(b.art)) throw new ApiError(400, `art — одно из: ${NEWS_ARTS.join(', ')}`);
    const r = db
      .prepare('INSERT INTO news (kind, title, date, cover, art, body) VALUES (?, ?, ?, ?, ?, ?)')
      .run(b.kind, b.title.slice(0, 200), b.date ?? new Date().toISOString(), b.cover || null, b.art || null, b.body.slice(0, 20000));
    return { ok: true, id: String(r.lastInsertRowid) };
  });

  app.delete('/admin/news/:id', async (req) => {
    db.prepare('DELETE FROM news WHERE id = ?').run(Number((req.params as any).id));
    return { ok: true };
  });

  /** Установить дату вайпа / открыть-закрыть голосование / сбросить голоса после вайпа. */
  app.post('/admin/wipe', async (req) => {
    const b = (req.body ?? {}) as { nextWipeAt?: string; seasonStartAt?: string; votingOpen?: boolean; resetVotes?: boolean };
    if (b.seasonStartAt) {
      if (Number.isNaN(Date.parse(b.seasonStartAt))) throw new ApiError(400, 'seasonStartAt — ISO-дата');
      db.prepare('UPDATE wipe SET season_start_at = ? WHERE id = 1').run(new Date(b.seasonStartAt).toISOString());
    }
    if (b.nextWipeAt) {
      if (Number.isNaN(Date.parse(b.nextWipeAt))) throw new ApiError(400, 'nextWipeAt — ISO-дата');
      db.prepare('UPDATE wipe SET next_wipe_at = ? WHERE id = 1').run(new Date(b.nextWipeAt).toISOString());
    }
    if (typeof b.votingOpen === 'boolean') db.prepare('UPDATE wipe SET voting_open = ? WHERE id = 1').run(b.votingOpen ? 1 : 0);
    if (b.resetVotes) db.exec('DELETE FROM wipe_votes');
    return { ok: true };
  });

  app.post('/admin/promo', async (req) => {
    const b = (req.body ?? {}) as { code?: string; reward?: number; maxUses?: number; expiresAt?: string };
    if (!b.code || !/^[A-Za-z0-9_-]{3,64}$/.test(b.code) || !Number.isInteger(b.reward)) throw new ApiError(400, 'code, reward обязательны');
    db.prepare('INSERT OR REPLACE INTO promo_codes (code, reward, max_uses, expires_at) VALUES (?, ?, ?, ?)').run(b.code, b.reward!, b.maxUses ?? 1, b.expiresAt ?? null);
    return { ok: true };
  });

  app.post('/admin/changelog', async (req) => {
    const b = (req.body ?? {}) as { version?: string; date?: string; changes?: string[] };
    if (!b.version || !Array.isArray(b.changes)) throw new ApiError(400, 'version, changes обязательны');
    db.prepare('INSERT OR REPLACE INTO launcher_changelog (version, date, changes) VALUES (?, ?, ?)').run(
      b.version,
      b.date ?? new Date().toISOString().slice(0, 10),
      JSON.stringify(b.changes.map(String)),
    );
    return { ok: true };
  });

  app.get('/admin/guard-log', async () => ({
    ok: true,
    items: db.prepare('SELECT * FROM guard_log ORDER BY id DESC LIMIT 200').all(),
  }));
}
