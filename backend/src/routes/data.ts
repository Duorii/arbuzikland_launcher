import type { FastifyInstance } from 'fastify';
import { db, tx } from '../db.js';
import { env } from '../env.js';
import { ApiError, authenticate } from '../lib/auth.js';
import { ping, type Ping } from '../lib/slp.js';

type Vote = 'plan' | 'w1' | 'w2' | 'w3';
const VOTES: Vote[] = ['plan', 'w1', 'w2', 'w3'];

let statusCache: { at: number; value: Ping } | null = null;

function wipeInfo(userId: number | null) {
  const w = db.prepare('SELECT next_wipe_at, voting_open FROM wipe WHERE id = 1').get() as { next_wipe_at: string; voting_open: number };
  const counts = { plan: 0, w1: 0, w2: 0, w3: 0 };
  for (const r of db.prepare('SELECT option, COUNT(*) AS n FROM wipe_votes GROUP BY option').all() as { option: Vote; n: number }[]) {
    counts[r.option] = r.n;
  }
  const mine = userId ? (db.prepare('SELECT option FROM wipe_votes WHERE user_id = ?').get(userId) as { option: Vote } | undefined) : undefined;
  return { nextWipeAt: w.next_wipe_at, votes: counts, myVote: mine?.option ?? null, votingOpen: !!w.voting_open };
}

export async function dataRoutes(app: FastifyInstance) {
  /** Онлайн сервера: SLP-пинг, кеш 20 секунд. */
  app.get('/server/status', async () => {
    if (!statusCache || Date.now() - statusCache.at > 20_000) {
      statusCache = { at: Date.now(), value: await ping(env.mcHost, env.mcPort) };
    }
    return { ok: true, status: statusCache.value };
  });

  app.get('/news', async (req) => {
    const q = req.query as { limit?: string; kind?: string };
    const limit = Math.min(100, Math.max(1, Number(q.limit) || 20));
    const kind = ['news', 'update', 'event'].includes(q.kind ?? '') ? q.kind : null;
    const rows = (
      kind
        ? db.prepare('SELECT * FROM news WHERE kind = ? ORDER BY date DESC LIMIT ?').all(kind, limit)
        : db.prepare('SELECT * FROM news ORDER BY date DESC LIMIT ?').all(limit)
    ) as { id: number; kind: string; title: string; date: string; cover: string | null; body: string }[];
    return { ok: true, items: rows.map((r) => ({ ...r, id: String(r.id), cover: r.cover ?? undefined })) };
  });

  /** Вайп: доступен без входа, но с токеном возвращает и голос игрока. */
  app.get('/wipe', async (req) => {
    let uid: number | null = null;
    if (req.headers.authorization) uid = (await authenticate(req).catch(() => null))?.user.id ?? null;
    return { ok: true, wipe: wipeInfo(uid) };
  });

  app.post('/wipe/vote', { config: { rateLimit: { max: 20, timeWindow: '1 minute' } } }, async (req) => {
    const { user } = await authenticate(req);
    const option = (req.body as any)?.option as Vote;
    if (!VOTES.includes(option)) throw new ApiError(400, 'Некорректный вариант');
    const open = (db.prepare('SELECT voting_open FROM wipe WHERE id = 1').get() as { voting_open: number }).voting_open;
    if (!open) throw new ApiError(403, 'Голосование закрыто');
    db.prepare('INSERT INTO wipe_votes (user_id, option) VALUES (?, ?) ON CONFLICT(user_id) DO UPDATE SET option = excluded.option').run(user.id, option);
    return { ok: true, wipe: wipeInfo(user.id) };
  });

  app.get('/profile/me', async (req) => {
    const { user } = await authenticate(req);
    const stats = db.prepare('SELECT label, value FROM user_stats WHERE user_id = ? ORDER BY sort').all(user.id) as { label: string; value: string }[];
    const linked = new Map(
      (db.prepare('SELECT provider, handle FROM user_links WHERE user_id = ?').all(user.id) as { provider: string; handle: string }[]).map((l) => [l.provider, l.handle]),
    );
    const links = [
      { id: 'telegram', title: 'Telegram' },
      { id: 'discord', title: 'Discord' },
      { id: 'email', title: 'E-mail' },
    ].map((l) => {
      const handle = l.id === 'email' ? (user.email ? user.email.replace(/^(.).*(@.*)$/, '$1***$2') : undefined) : linked.get(l.id);
      return { ...l, linked: !!handle, handle };
    });
    return {
      ok: true,
      profile: {
        name: user.name,
        uuid: user.uuid,
        rank: user.rank,
        rankColor: user.rank_color ?? undefined,
        balance: user.balance,
        skinUrl: env.skinUrlTemplate.replace('{name}', encodeURIComponent(user.name)),
        slimModel: !!user.slim,
        createdAt: user.created_at,
        stats,
        links,
      },
    };
  });

  app.post('/promo/redeem', { config: { rateLimit: { max: 10, timeWindow: '1 minute' } } }, async (req) => {
    const { user } = await authenticate(req);
    const code = String((req.body as any)?.code ?? '').trim();
    if (!/^[A-Za-z0-9_-]{3,64}$/.test(code)) throw new ApiError(400, 'Некорректный промокод');
    const reward = tx(() => {
      const p = db.prepare('SELECT * FROM promo_codes WHERE code = ?').get(code) as
        | { code: string; reward: number; max_uses: number; uses: number; expires_at: string | null }
        | undefined;
      if (!p || p.uses >= p.max_uses || (p.expires_at && new Date(p.expires_at).getTime() < Date.now())) {
        throw new ApiError(404, 'Промокод не найден или уже использован');
      }
      if (db.prepare('SELECT 1 FROM promo_uses WHERE code = ? AND user_id = ?').get(p.code, user.id)) {
        throw new ApiError(409, 'Вы уже активировали этот промокод');
      }
      db.prepare('INSERT INTO promo_uses (code, user_id) VALUES (?, ?)').run(p.code, user.id);
      db.prepare('UPDATE promo_codes SET uses = uses + 1 WHERE code = ?').run(p.code);
      db.prepare('UPDATE users SET balance = balance + ? WHERE id = ?').run(p.reward, user.id);
      return p.reward;
    });
    return { ok: true, message: `Промокод активирован: +${reward} арбузиков!` };
  });

  app.get('/launcher/changelog', async () => {
    const rows = db.prepare('SELECT * FROM launcher_changelog ORDER BY date DESC LIMIT 20').all() as { version: string; date: string; changes: string }[];
    return { ok: true, entries: rows.map((r) => ({ version: r.version, date: r.date, changes: JSON.parse(r.changes) as string[] })) };
  });
}
