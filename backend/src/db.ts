import { DatabaseSync } from 'node:sqlite';
import fs from 'node:fs';
import path from 'node:path';
import { env } from './env.js';

/** SQLite из коробки Node 22 (node:sqlite). Для продакшена схема легко переносится в PostgreSQL. */
fs.mkdirSync(path.dirname(path.resolve(env.dbFile)), { recursive: true });
export const db = new DatabaseSync(env.dbFile);
db.exec('PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON;');

db.exec(`
CREATE TABLE IF NOT EXISTS users (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE COLLATE NOCASE,
  uuid TEXT NOT NULL UNIQUE,
  pass TEXT NOT NULL,
  email TEXT,
  rank TEXT NOT NULL DEFAULT 'Игрок',
  rank_color TEXT,
  balance INTEGER NOT NULL DEFAULT 0,
  slim INTEGER NOT NULL DEFAULT 0,
  token_version INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

-- Ники и пароли — в базе AuthMe (accounts/store.ts). Здесь только данные сайта и лаунчера; pass больше не используется.
-- Сессия = одно устройство. Refresh-токен хранится только как SHA-256 и ротируется.
CREATE TABLE IF NOT EXISTS sessions (
  id TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL UNIQUE,
  prev_hash TEXT,
  device TEXT NOT NULL,
  client TEXT NOT NULL,
  ip TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  last_seen INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  revoked INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS sessions_user ON sessions(user_id);

-- Игровая сессия: guardKey, которым лаунчер подтверждает серверу, чей это вход.
CREATE TABLE IF NOT EXISTS game_sessions (
  token_hash TEXT PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  session_id TEXT NOT NULL REFERENCES sessions(id) ON DELETE CASCADE,
  guard_key TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  server_id TEXT,
  join_ip TEXT,
  joined_at INTEGER
);
CREATE INDEX IF NOT EXISTS game_sessions_user ON game_sessions(user_id);

CREATE TABLE IF NOT EXISTS news (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  kind TEXT NOT NULL CHECK (kind IN ('news','update','event')),
  title TEXT NOT NULL,
  date TEXT NOT NULL,
  cover TEXT,
  art TEXT,
  body TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS wipe (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  next_wipe_at TEXT NOT NULL,
  season_start_at TEXT,
  voting_open INTEGER NOT NULL DEFAULT 1
);
CREATE TABLE IF NOT EXISTS wipe_votes (
  user_id INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  option TEXT NOT NULL CHECK (option IN ('m1','plan','w1','w2','w3'))
);

CREATE TABLE IF NOT EXISTS promo_codes (
  code TEXT PRIMARY KEY COLLATE NOCASE,
  reward INTEGER NOT NULL,
  max_uses INTEGER NOT NULL DEFAULT 1,
  uses INTEGER NOT NULL DEFAULT 0,
  expires_at TEXT
);
CREATE TABLE IF NOT EXISTS promo_uses (
  code TEXT NOT NULL COLLATE NOCASE,
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  PRIMARY KEY (code, user_id)
);

-- Игрок глазами Minecraft-сервера: последний снимок от плагина ArbuzikGuard (POST /internal/profile).
CREATE TABLE IF NOT EXISTS player_profiles (
  name TEXT PRIMARY KEY COLLATE NOCASE,
  updated_at INTEGER NOT NULL,
  data TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS user_links (
  user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  provider TEXT NOT NULL,
  handle TEXT NOT NULL,
  PRIMARY KEY (user_id, provider)
);

CREATE TABLE IF NOT EXISTS launcher_changelog (
  version TEXT PRIMARY KEY,
  date TEXT NOT NULL,
  changes TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS guard_log (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  at INTEGER NOT NULL,
  uuid TEXT NOT NULL,
  name TEXT,
  ok INTEGER NOT NULL,
  reason TEXT
);
`);

// ---- миграции старых баз (таблицы уже были созданы прошлой версией) ----
const hasColumn = (table: string, col: string) =>
  (db.prepare(`PRAGMA table_info(${table})`).all() as { name: string }[]).some((c) => c.name === col);
if (!hasColumn('news', 'art')) db.exec('ALTER TABLE news ADD COLUMN art TEXT');
if (!hasColumn('wipe', 'season_start_at')) db.exec('ALTER TABLE wipe ADD COLUMN season_start_at TEXT');
// Лицензия, привязанная к аккаунту, и дата регистрации в AuthMe: сменилась дата — ник занял уже другой человек.
if (!hasColumn('users', 'licence_uuid')) db.exec('ALTER TABLE users ADD COLUMN licence_uuid TEXT');
if (!hasColumn('users', 'registered_at')) db.exec('ALTER TABLE users ADD COLUMN registered_at INTEGER');
// Отпечаток пароля на момент входа: сменили пароль (в том числе в игре) — старые сессии больше не работают.
if (!hasColumn('sessions', 'cred')) db.exec(`ALTER TABLE sessions ADD COLUMN cred TEXT NOT NULL DEFAULT ''`);
// Вариант «−1 неделя» (m1): в SQLite CHECK не меняется — пересоздаём таблицу голосов, сохраняя голоса.
const votesSql = (db.prepare(`SELECT sql FROM sqlite_master WHERE name = 'wipe_votes'`).get() as { sql: string } | undefined)?.sql ?? '';
if (!votesSql.includes("'m1'")) {
  db.exec(`
    BEGIN;
    ALTER TABLE wipe_votes RENAME TO wipe_votes_old;
    CREATE TABLE wipe_votes (
      user_id INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
      option TEXT NOT NULL CHECK (option IN ('m1','plan','w1','w2','w3'))
    );
    INSERT INTO wipe_votes SELECT user_id, option FROM wipe_votes_old;
    DROP TABLE wipe_votes_old;
    COMMIT;
  `);
}

// Новый сезон по умолчанию: начался сейчас, вайп через 30 дней.
db.prepare(`INSERT OR IGNORE INTO wipe (id, next_wipe_at, season_start_at) VALUES (1, ?, ?)`).run(
  new Date(Date.now() + 30 * 86400000).toISOString(),
  new Date().toISOString(),
);
db.prepare(`UPDATE wipe SET season_start_at = ? WHERE id = 1 AND season_start_at IS NULL`).run(
  new Date(Date.parse((db.prepare('SELECT next_wipe_at FROM wipe WHERE id = 1').get() as { next_wipe_at: string }).next_wipe_at) - 30 * 86400000).toISOString(),
);

export interface UserRow {
  id: number;
  name: string;
  uuid: string;
  rank: string;
  rank_color: string | null;
  balance: number;
  slim: number;
  token_version: number;
  created_at: string;
  licence_uuid: string | null;
  registered_at: number | null;
}

export function userById(id: number): UserRow | undefined {
  return db.prepare('SELECT * FROM users WHERE id = ?').get(id) as UserRow | undefined;
}
export function userByName(name: string): UserRow | undefined {
  return db.prepare('SELECT * FROM users WHERE name = ?').get(name) as UserRow | undefined;
}
export function userByUuid(uuid: string): UserRow | undefined {
  return db.prepare('SELECT * FROM users WHERE uuid = ?').get(uuid.replace(/-/g, '').toLowerCase()) as UserRow | undefined;
}

/** Транзакция для node:sqlite. */
export function tx<T>(fn: () => T): T {
  db.exec('BEGIN IMMEDIATE');
  try {
    const r = fn();
    db.exec('COMMIT');
    return r;
  } catch (e) {
    db.exec('ROLLBACK');
    throw e;
  }
}
