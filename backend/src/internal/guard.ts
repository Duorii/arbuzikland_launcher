import crypto from 'node:crypto';
import type { FastifyInstance, FastifyRequest } from 'fastify';
import { db, userByUuid } from '../db.js';
import { env } from '../env.js';
import { ApiError } from '../lib/errors.js';
import { NAME_RE, restoreLicence } from '../accounts/service.js';
import { safeEqualHex } from '../lib/crypto.js';
import { loadGuardReference } from '../lib/manifest.js';

/**
 * Внутренний API для плагина ArbuzikGuard на Minecraft-сервере.
 * Доступ только с заголовком X-Server-Secret (SERVER_API_SECRET из .env) — наружу через nginx
 * этот префикс лучше вообще не публиковать (см. README).
 *
 * Плагин присылает отчёт мода как есть; ключ guardKey никогда не покидает бэкенд.
 */

/** Моды, которые Fabric Loader добавляет сам (не из папки mods), и их вторые имена (provides). */
const BUILTIN_IDS = new Set(['minecraft', 'java', 'fabricloader', 'mixinextras', 'com_github_llamalad7_mixinextras']);

export interface GuardReport {
  v: number;
  nonce: string;
  uuid: string;
  name: string;
  ts: number;
  launcher: string;
  manifest: number;
  /** jar-файлы из папки mods: имя и SHA-256 */
  jars: { file: string; sha256: string }[];
  /** все загруженные Fabric-моды (id) — включая вложенные jar-in-jar */
  modIds: string[];
}

function requireServer(req: FastifyRequest): void {
  const got = String(req.headers['x-server-secret'] ?? '');
  const want = env.serverApiSecret;
  const a = crypto.createHash('sha256').update(got).digest();
  const b = crypto.createHash('sha256').update(want).digest();
  if (!got || !crypto.timingSafeEqual(a, b)) throw new ApiError(403, 'forbidden', 'forbidden');
}

export interface GuardResult {
  /** Моды совпадают с эталоном из manifest.json. */
  ok: boolean;
  /** Отчёт подписан ключом игровой сессии этого игрока: за клавиатурой тот, кто вошёл в аккаунт в лаунчере. */
  identity: boolean;
  reason: string;
  name?: string;
}

export function verifyReport(input: { uuid: string; nonce: string; payload: string; mac: string }): GuardResult {
  const u = userByUuid(input.uuid);
  if (!u) return { ok: false, identity: false, reason: 'unknown_player' };
  const g = db
    .prepare('SELECT guard_key, expires_at FROM game_sessions WHERE user_id = ? AND expires_at > ? ORDER BY created_at DESC LIMIT 1')
    .get(u.id, Date.now()) as { guard_key: string; expires_at: number } | undefined;
  if (!g) return { ok: false, identity: false, reason: 'no_game_session', name: u.name };

  const mac = crypto.createHmac('sha256', Buffer.from(g.guard_key, 'hex')).update(input.payload, 'utf8').digest('hex');
  if (!safeEqualHex(mac, String(input.mac).toLowerCase())) return { ok: false, identity: false, reason: 'bad_signature', name: u.name };

  let r: GuardReport;
  try {
    r = JSON.parse(input.payload);
  } catch {
    return { ok: false, identity: false, reason: 'bad_payload', name: u.name };
  }
  if (r.v !== 1) return { ok: false, identity: false, reason: 'bad_version', name: u.name };
  if (r.nonce !== input.nonce) return { ok: false, identity: false, reason: 'bad_nonce', name: u.name };
  if (![u.uuid, u.licence_uuid?.replace(/-/g, '')].includes(String(r.uuid).replace(/-/g, '').toLowerCase())) return { ok: false, identity: false, reason: 'uuid_mismatch', name: u.name };
  if (!Number.isFinite(r.ts) || Math.abs(Date.now() - r.ts) > 120_000) return { ok: false, identity: false, reason: 'stale_report', name: u.name };

  let ref: ReturnType<typeof loadGuardReference>;
  try {
    ref = loadGuardReference();
  } catch {
    return { ok: false, identity: true, reason: 'no_manifest', name: u.name };
  }
  const want = new Map(ref.mods.map((m) => [m.sha256, m.path]));
  const got = new Set((r.jars ?? []).map((j) => String(j.sha256).toLowerCase()));
  if (got.size !== (r.jars ?? []).length) return { ok: false, identity: true, reason: 'duplicate_jars', name: u.name };
  for (const h of got) if (!want.has(h)) return { ok: false, identity: true, reason: 'unknown_mod_jar', name: u.name };
  for (const h of want.keys()) if (!got.has(h)) return { ok: false, identity: true, reason: 'missing_mod_jar', name: u.name };

  if (ref.modIds.length) {
    const allowed = new Set(ref.modIds);
    const extra = (r.modIds ?? []).filter((id) => !allowed.has(id) && !BUILTIN_IDS.has(id));
    if (extra.length) return { ok: false, identity: true, reason: `unknown_mod_id:${extra.slice(0, 5).join(',')}`, name: u.name };
  }
  return { ok: true, identity: true, reason: 'ok', name: u.name };
}

export async function guardRoutes(app: FastifyInstance) {
  app.addHook('onRequest', async (req) => requireServer(req));

  app.post('/internal/guard/verify', async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const input = {
      uuid: String(b.uuid ?? ''),
      nonce: String(b.nonce ?? ''),
      payload: String(b.payload ?? '').slice(0, 256 * 1024),
      mac: String(b.mac ?? ''),
    };
    const res = verifyReport(input);
    db.prepare('INSERT INTO guard_log (at, uuid, name, ok, reason) VALUES (?, ?, ?, ?, ?)').run(Date.now(), input.uuid, res.name ?? null, res.ok ? 1 : 0, res.reason);
    if (!res.ok) req.log.warn({ uuid: input.uuid, reason: res.reason }, 'guard: отчёт отклонён');
    if (res.identity) {
      const u = userByUuid(input.uuid);
      if (u) await restoreLicence(u); // игрок уже на сервере — вход по лицензии снова доступен
    }
    return { ok: true, valid: res.ok, identity: res.identity, reason: res.reason };
  });

  /** Снимок игрока для профиля в лаунчере. Плагин шлёт его, пока игрок на сервере, и при выходе. */
  app.post('/internal/profile', { bodyLimit: 64 * 1024 }, async (req) => {
    const b = (req.body ?? {}) as Record<string, unknown>;
    const name = String(b.name ?? '');
    if (!NAME_RE.test(name) || typeof b.stats !== 'object' || !b.stats) throw new ApiError(400, 'bad_profile', 'bad_profile');
    db.prepare(
      'INSERT INTO player_profiles (name, updated_at, data) VALUES (?, ?, ?) ON CONFLICT(name) DO UPDATE SET updated_at = excluded.updated_at, data = excluded.data',
    ).run(name, Date.now(), JSON.stringify(b));
    return { ok: true };
  });

  app.get('/internal/guard/reference', async () => {
    const ref = loadGuardReference();
    return { ok: true, manifestVersion: ref.manifestVersion, mods: ref.mods };
  });
}
