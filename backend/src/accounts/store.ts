import fs from 'node:fs';
import path from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import mysql from 'mysql2/promise';
import { env } from '../env.js';

/**
 * Аккаунты живут в таблице плагина AuthMe — одной на сайт, лаунчер и сервер.
 * Регистрация в игре (/register) сразу видна сайту, регистрация на сайте — игре.
 * Уникальность ника держит сама база: username — ник в нижнем регистре с ключом UNIQUE,
 * поэтому занять ник дважды нельзя, даже если нажать «Регистрация» в двух местах одновременно.
 *
 * AUTHME_DB:
 *   mysql://user:pass@127.0.0.1:3306/authme — боевой вариант (MariaDB/MySQL);
 *   sqlite:/путь/plugins/AuthMe/authme.db   — для тестового сервера на этой же машине.
 * В config.yml AuthMe нужно DataSource.caching: false, иначе плагин не увидит изменения с сайта.
 */
export interface GameAccount {
  /** Ник ровно в том регистре, в котором его зарегистрировали (от него зависит UUID). */
  name: string;
  password: string;
  email: string | null;
  registeredAt: number;
  lastLogin: number | null;
  online: boolean;
  /** UUID лицензии Mojang (с дефисами): с ним AuthMe пускает без /login. */
  premiumUuid: string | null;
}

type Param = string | number | null;
interface Driver {
  all(sql: string, params: Param[]): Promise<Record<string, unknown>[]>;
  /** Возвращает число изменённых строк. */
  run(sql: string, params: Param[]): Promise<number>;
  isDuplicate(e: unknown): boolean;
  close(): Promise<void>;
}

/** Схема AuthMe 6.1: нужна, только если бэкенд запустили раньше, чем сервер создал authme.db. */
const SQLITE_SCHEMA = (t: string) => `CREATE TABLE IF NOT EXISTS ${t} (id INTEGER, username VARCHAR(255) NOT NULL UNIQUE,
  realname VARCHAR(255) NOT NULL DEFAULT 'Player', password VARCHAR(255) NOT NULL DEFAULT '', ip VARCHAR(40), lastlogin TIMESTAMP,
  regip VARCHAR(40), regdate TIMESTAMP NOT NULL DEFAULT '0', x DOUBLE NOT NULL DEFAULT '0.0', y DOUBLE NOT NULL DEFAULT '0.0',
  z DOUBLE NOT NULL DEFAULT '0.0', world VARCHAR(255) NOT NULL DEFAULT 'world', yaw FLOAT, pitch FLOAT, email VARCHAR(255),
  isLogged INT NOT NULL DEFAULT '0', hasSession INT NOT NULL DEFAULT '0', totp VARCHAR(32), premiumUUID VARCHAR(36),
  CONSTRAINT table_const_prim PRIMARY KEY (id))`;

function sqliteDriver(file: string, table: string): Driver {
  fs.mkdirSync(path.dirname(path.resolve(file)), { recursive: true });
  const d = new DatabaseSync(file);
  d.exec('PRAGMA busy_timeout = 5000');
  d.exec(SQLITE_SCHEMA(table));
  return {
    all: async (sql, params) => d.prepare(sql).all(...params) as Record<string, unknown>[],
    run: async (sql, params) => Number(d.prepare(sql).run(...params).changes),
    isDuplicate: (e) => /UNIQUE constraint failed/.test(String((e as Error)?.message)),
    close: async () => d.close(),
  };
}

function mysqlDriver(uri: string): Driver {
  const pool = mysql.createPool({ uri, connectionLimit: 8, supportBigNumbers: true, enableKeepAlive: true });
  return {
    all: async (sql, params) => (await pool.execute(sql, params))[0] as Record<string, unknown>[],
    run: async (sql, params) => ((await pool.execute(sql, params))[0] as mysql.ResultSetHeader).affectedRows,
    isDuplicate: (e) => (e as { code?: string })?.code === 'ER_DUP_ENTRY',
    close: () => pool.end(),
  };
}

const table = env.authmeTable;
if (!/^[A-Za-z0-9_]{1,64}$/.test(table)) throw new Error('AUTHME_TABLE: некорректное имя таблицы');
const driver = env.authmeDb.startsWith('sqlite:') ? sqliteDriver(env.authmeDb.slice('sqlite:'.length), table) : mysqlDriver(env.authmeDb);

const COLUMNS = 'realname, password, email, regdate, lastlogin, isLogged, premiumUUID';
const key = (name: string) => name.toLowerCase();

/** Проверка при старте: таблица есть и AuthMe нужной версии. */
export async function checkAccounts(): Promise<void> {
  try {
    await driver.all(`SELECT ${COLUMNS} FROM ${table} LIMIT 1`, []);
  } catch (e) {
    throw new Error(`Таблица аккаунтов AuthMe недоступна: ${(e as Error).message}. Сначала один раз запустите Minecraft-сервер с AuthMe 6.1+ на этой же базе.`);
  }
}
export const closeAccounts = () => driver.close();

export async function findAccount(name: string): Promise<GameAccount | undefined> {
  const [r] = await driver.all(`SELECT ${COLUMNS} FROM ${table} WHERE username = ?`, [key(name)]);
  if (!r) return undefined;
  const real = String(r.realname);
  return {
    // Очень старые записи AuthMe хранят заглушку 'Player' вместо настоящего ника.
    name: key(real) === key(name) ? real : name,
    password: String(r.password),
    email: r.email && r.email !== 'your@email.com' ? String(r.email) : null,
    registeredAt: Number(r.regdate) || 0,
    lastLogin: Number(r.lastlogin) || null,
    online: Number(r.isLogged) === 1,
    premiumUuid: r.premiumUUID ? String(r.premiumUUID) : null,
  };
}

/** false — ник уже занят (решает база, а не предварительная проверка). */
export async function createAccount(a: { name: string; password: string; email: string | null; ip: string; premiumUuid?: string | null }): Promise<boolean> {
  try {
    await driver.run(`INSERT INTO ${table} (username, realname, password, email, regdate, regip, premiumUUID) VALUES (?, ?, ?, ?, ?, ?, ?)`, [
      key(a.name),
      a.name,
      a.password,
      a.email,
      Date.now(),
      a.ip,
      a.premiumUuid ?? null,
    ]);
    return true;
  } catch (e) {
    if (driver.isDuplicate(e)) return false;
    throw e;
  }
}

export async function registeredFromIp(ip: string): Promise<number> {
  const [r] = await driver.all(`SELECT COUNT(*) AS n FROM ${table} WHERE regip = ?`, [ip]);
  return Number(r.n);
}

export async function setAccountPassword(name: string, hash: string): Promise<void> {
  await driver.run(`UPDATE ${table} SET password = ? WHERE username = ?`, [hash, key(name)]);
}

export async function setPremium(name: string, uuid: string | null): Promise<void> {
  await driver.run(`UPDATE ${table} SET premiumUUID = ? WHERE username = ?`, [uuid, key(name)]);
}
