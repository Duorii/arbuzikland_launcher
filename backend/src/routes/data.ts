import type { FastifyInstance } from 'fastify';
import { db, tx } from '../db.js';
import { env } from '../env.js';
import { ApiError, authenticate } from '../lib/auth.js';
import { findAccount } from '../accounts/store.js';
import { ping, type Ping } from '../lib/slp.js';

export type Vote = 'm1' | 'plan' | 'w1' | 'w2' | 'w3';
/** m1 — вайп на неделю раньше, plan — по плану, w1..w3 — продлить сезон на 1–3 недели. */
const VOTES: Vote[] = ['m1', 'plan', 'w1', 'w2', 'w3'];

let statusCache: { at: number; value: Ping } | null = null;

interface WipeRow {
  next_wipe_at: string;
  season_start_at: string | null;
  voting_open: number;
}

/**
 * Голосование открыто, только если: админ его не закрыл, с начала сезона прошло WIPE_VOTE_AFTER_DAYS дней
 * (по умолчанию 15 — половина сезона) и вайп ещё не наступил. Проверяется здесь, а не в лаунчере.
 */
function wipeState(now = Date.now()) {
  const w = db.prepare('SELECT next_wipe_at, season_start_at, voting_open FROM wipe WHERE id = 1').get() as unknown as WipeRow;
  const next = Date.parse(w.next_wipe_at);
  const start = w.season_start_at ? Date.parse(w.season_start_at) : next - 30 * 86400000;
  const opensAt = start + env.wipeVoteAfterDays * 86400000;
  const open = !!w.voting_open && now >= opensAt && now < next;
  return { w, start, opensAt, open };
}

export function wipeInfo(userId: number | null) {
  const { w, start, opensAt, open } = wipeState();
  const counts: Record<Vote, number> = { m1: 0, plan: 0, w1: 0, w2: 0, w3: 0 };
  for (const r of db.prepare('SELECT option, COUNT(*) AS n FROM wipe_votes GROUP BY option').all() as { option: Vote; n: number }[]) {
    counts[r.option] = r.n;
  }
  const mine = userId ? (db.prepare('SELECT option FROM wipe_votes WHERE user_id = ?').get(userId) as { option: Vote } | undefined) : undefined;
  return {
    nextWipeAt: w.next_wipe_at,
    seasonStartAt: new Date(start).toISOString(),
    votingOpensAt: new Date(opensAt).toISOString(),
    votes: counts,
    myVote: mine?.option ?? null,
    votingOpen: open,
  };
}

export function voteWipe(userId: number, option: Vote): void {
  if (!VOTES.includes(option)) throw new ApiError(400, 'Некорректный вариант');
  const st = wipeState();
  if (!st.open) {
    if (Date.now() < st.opensAt) {
      const d = Math.ceil((st.opensAt - Date.now()) / 86400000);
      throw new ApiError(403, `Голосование откроется через ${d} дн. — после середины сезона`, 'voting_closed');
    }
    throw new ApiError(403, 'Голосование закрыто', 'voting_closed');
  }
  db.prepare('INSERT INTO wipe_votes (user_id, option) VALUES (?, ?) ON CONFLICT(user_id) DO UPDATE SET option = excluded.option').run(userId, option);
}

/** Онлайн сервера: SLP-пинг, кеш 20 секунд. */
export async function serverStatus() {
  if (!statusCache || Date.now() - statusCache.at > 20_000) {
    statusCache = { at: Date.now(), value: await ping(env.mcHost, env.mcPort) };
  }
  return statusCache.value;
}

/** Плагин обновляет снимок раз в минуту. Дольше тишина — игрок вышел или сервер упал. */
const ONLINE_MS = 150_000;

/** Статистика, ранг, деньги, скин и вещи игрока с сервера; null — на сервере он ещё не был. */
function gameProfile(name: string) {
  const row = db.prepare('SELECT updated_at, data FROM player_profiles WHERE name = ?').get(name) as { updated_at: number; data: string } | undefined;
  if (!row) return null;
  const game = JSON.parse(row.data) as { online?: boolean };
  return { ...game, updatedAt: row.updated_at, online: !!game.online && Date.now() - row.updated_at < ONLINE_MS };
}

export async function dataRoutes(app: FastifyInstance) {
  app.get('/server/status', async () => ({ ok: true, status: await serverStatus() }));

  app.get('/news', async (req) => {
    const q = req.query as { limit?: string; kind?: string };
    const limit = Math.min(100, Math.max(1, Number(q.limit) || 20));
    const kind = ['news', 'update', 'event'].includes(q.kind ?? '') ? q.kind : null;
    const rows = (
      kind
        ? db.prepare('SELECT * FROM news WHERE kind = ? ORDER BY date DESC LIMIT ?').all(kind, limit)
        : db.prepare('SELECT * FROM news ORDER BY date DESC LIMIT ?').all(limit)
    ) as { id: number; kind: string; title: string; date: string; cover: string | null; art: string | null; body: string }[];
    return { ok: true, items: rows.map((r) => ({ ...r, id: String(r.id), cover: r.cover ?? undefined, art: r.art ?? undefined })) };
  });

  /** Вайп: доступен без входа, но с токеном возвращает и голос игрока. */
  app.get('/wipe', async (req) => {
    let uid: number | null = null;
    if (req.headers.authorization) uid = (await authenticate(req).catch(() => null))?.user.id ?? null;
    return { ok: true, wipe: wipeInfo(uid) };
  });

  app.post('/wipe/vote', { config: { rateLimit: { max: 20, timeWindow: '1 minute' } } }, async (req) => {
    const { user } = await authenticate(req);
    voteWipe(user.id, (req.body as any)?.option);
    return { ok: true, wipe: wipeInfo(user.id) };
  });

  app.get('/profile/me', async (req) => {
    const { user } = await authenticate(req);
    const account = await findAccount(user.name);
    const linked = new Map(
      (db.prepare('SELECT provider, handle FROM user_links WHERE user_id = ?').all(user.id) as { provider: string; handle: string }[]).map((l) => [l.provider, l.handle]),
    );
    const links = [
      { id: 'telegram', title: 'Telegram' },
      { id: 'discord', title: 'Discord' },
      { id: 'email', title: 'E-mail' },
    ].map((l) => {
      const handle = l.id === 'email' ? account?.email?.replace(/^(.).*(@.*)$/, '$1***$2') : linked.get(l.id);
      return { ...l, linked: !!handle, handle };
    });
    return {
      ok: true,
      profile: {
        name: user.name,
        createdAt: account?.registeredAt ? new Date(account.registeredAt).toISOString() : user.created_at,
        licence: !!user.licence_uuid,
        game: gameProfile(user.name),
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
