import crypto from 'node:crypto';
import { createAccount, findAccount, registeredFromIp, setAccountPassword, setPremium, type GameAccount } from './store.js';
import { db, userByName, type UserRow } from '../db.js';
import { env } from '../env.js';
import { ApiError } from '../lib/errors.js';
import { dummyVerify, hashPassword, offlineUuid, randomToken, verifyPassword } from '../lib/crypto.js';
import type { LicenceProfile } from '../lib/microsoft.js';

/** Те же правила, что в config.yml AuthMe: пароль, принятый на сайте, обязан подойти в игре, и наоборот. */
export const NAME_RE = /^[A-Za-z0-9_]{3,16}$/;
export const PASSWORD_MIN = 8;
export const PASSWORD_MAX = 64;
const EMAIL_RE = /^[^\s@]{1,64}@[^\s@]{1,190}\.[^\s@]{2,}$/;

const BAD_NAME = 'Ник: 3–16 символов — латиница, цифры и _';

function checkPassword(pw: string, name: string): void {
  if (pw.length < PASSWORD_MIN) throw new ApiError(400, `Пароль — от ${PASSWORD_MIN} символов`, 'weak_password');
  if (pw.length > PASSWORD_MAX) throw new ApiError(400, `Пароль — до ${PASSWORD_MAX} символов`, 'weak_password');
  if (!/^[!-~]+$/.test(pw)) throw new ApiError(400, 'В пароле только латинские буквы, цифры и символы, без пробелов', 'weak_password');
  if (pw.toLowerCase() === name.toLowerCase()) throw new ApiError(400, 'Пароль не должен совпадать с ником', 'weak_password');
}

/** Строка сайта для аккаунта AuthMe: роль, голос, привязанная лицензия. Создаётся при первом входе. */
export function siteUser(acc: GameAccount): UserRow {
  const uuid = offlineUuid(acc.name);
  const u = userByName(acc.name);
  if (!u) {
    db.prepare(`INSERT INTO users (name, uuid, pass, licence_uuid, registered_at) VALUES (?, ?, '', ?, ?)`).run(acc.name, uuid, acc.premiumUuid, acc.registeredAt);
  } else if (u.registered_at !== acc.registeredAt) {
    // Аккаунт удалили и зарегистрировали заново: прошлый владелец ника теряет лицензию и все входы.
    db.prepare('UPDATE users SET name = ?, uuid = ?, licence_uuid = ?, registered_at = ?, token_version = token_version + 1 WHERE id = ?').run(
      acc.name,
      uuid,
      acc.premiumUuid,
      acc.registeredAt,
      u.id,
    );
    db.prepare('UPDATE sessions SET revoked = 1 WHERE user_id = ?').run(u.id);
    db.prepare('DELETE FROM game_sessions WHERE user_id = ?').run(u.id);
    db.prepare('DELETE FROM player_profiles WHERE name = ? AND updated_at < ?').run(acc.name, acc.registeredAt ?? 0);
  } else if (acc.premiumUuid && acc.premiumUuid !== u.licence_uuid) {
    db.prepare('UPDATE users SET licence_uuid = ? WHERE id = ?').run(acc.premiumUuid, u.id); // включил /premium в игре
  }
  return userByName(acc.name)!;
}

export interface Login {
  account: GameAccount;
  user: UserRow;
}

async function load(name: string): Promise<Login> {
  const account = await findAccount(name);
  if (!account) throw new Error(`Аккаунт ${name} исчез сразу после записи`);
  return { account, user: siteUser(account) };
}

export async function nickStatus(name: string): Promise<{ valid: boolean; available: boolean }> {
  if (!NAME_RE.test(name)) return { valid: false, available: false };
  return { valid: true, available: !(await findAccount(name)) };
}

async function checkIpLimit(ip: string): Promise<void> {
  if (env.maxRegPerIp && (await registeredFromIp(ip)) >= env.maxRegPerIp) {
    throw new ApiError(429, 'С этого адреса уже создано максимум аккаунтов. Если это ошибка, напиши в поддержку.', 'too_many_accounts');
  }
}

export async function register(name: string, password: string, email: string | null, ip: string): Promise<Login> {
  if (!NAME_RE.test(name)) throw new ApiError(400, BAD_NAME, 'bad_name');
  checkPassword(password, name);
  if (email && !EMAIL_RE.test(email)) throw new ApiError(400, 'Некорректный e-mail', 'bad_email');
  const taken = () => new ApiError(409, 'Этот ник уже занят', 'name_taken');
  if (await findAccount(name)) throw taken();
  await checkIpLimit(ip);
  if (!(await createAccount({ name, password: await hashPassword(password), email, ip }))) throw taken();
  return load(name);
}

// ---------- перебор паролей ----------
const FAIL_WINDOW_MS = 15 * 60_000;
const FAIL_LIMIT = 8;
const fails = new Map<string, number[]>();

function recentFails(key: string): number[] {
  const list = (fails.get(key) ?? []).filter((t) => t > Date.now() - FAIL_WINDOW_MS);
  if (list.length) fails.set(key, list);
  else fails.delete(key);
  return list;
}
setInterval(() => [...fails.keys()].forEach(recentFails), FAIL_WINDOW_MS).unref();

export async function login(name: string, password: string, ip: string): Promise<Login> {
  const key = `${ip}|${name.toLowerCase()}`;
  const list = recentFails(key);
  if (list.length >= FAIL_LIMIT) {
    const minutes = Math.max(1, Math.ceil((list[0] + FAIL_WINDOW_MS - Date.now()) / 60_000));
    throw new ApiError(429, `Слишком много попыток. Попробуй через ${minutes} мин.`, 'too_many_attempts');
  }
  const account = NAME_RE.test(name) ? await findAccount(name) : undefined;
  if (!account) await dummyVerify(password);
  if (!account || !(await verifyPassword(password, account.password))) {
    fails.set(key, [...recentFails(key), Date.now()]);
    throw new ApiError(401, 'Неверный ник или пароль', 'bad_credentials');
  }
  fails.delete(key);
  return { account, user: siteUser(account) };
}

export async function changePassword(user: UserRow, oldPassword: string, newPassword: string): Promise<GameAccount> {
  checkPassword(newPassword, user.name);
  await login(user.name, oldPassword, `password:${user.id}`).catch((e) => {
    throw e instanceof ApiError && e.code === 'bad_credentials' ? new ApiError(403, 'Текущий пароль неверен', 'bad_credentials') : e;
  });
  await setAccountPassword(user.name, await hashPassword(newPassword));
  return (await load(user.name)).account;
}

// ---------- лицензия Minecraft ----------

/**
 * Вход владельца лицензии. profile уже подтверждён Mojang.
 * Свободный ник регистрируется сразу, без пароля; ник, занятый по паролю, лицензия не отбирает.
 */
export async function licenceLogin(p: LicenceProfile, ip: string): Promise<Login> {
  if (!NAME_RE.test(p.name)) throw new ApiError(400, BAD_NAME, 'bad_name');
  const account = await findAccount(p.name);
  if (!account) {
    await checkIpLimit(ip);
    // Случайный пароль: войти можно только через Microsoft, пока игрок сам не задаст свой.
    const password = await hashPassword(randomToken(24));
    if (!(await createAccount({ name: p.name, password, email: null, ip, premiumUuid: p.uuid }))) return licenceLogin(p, ip);
    return load(p.name);
  }
  const user = siteUser(account);
  if (user.licence_uuid !== p.uuid) {
    throw new ApiError(409, `Ник ${account.name} уже зарегистрирован с паролем. Войди по паролю и привяжи лицензию в профиле.`, 'licence_not_linked');
  }
  if (account.premiumUuid !== p.uuid) await setPremium(account.name, p.uuid);
  return load(p.name);
}

export async function linkLicence(user: UserRow, p: LicenceProfile): Promise<void> {
  // UUID в игре зависит от регистра ника, поэтому нужен точно тот же ник.
  if (p.name !== user.name) {
    throw new ApiError(409, `Лицензия куплена на ник ${p.name}, а твой аккаунт — ${user.name}. Привязать можно только лицензию с тем же ником.`, 'licence_name_mismatch');
  }
  db.prepare('UPDATE users SET licence_uuid = ? WHERE id = ?').run(p.uuid, user.id);
  await setPremium(user.name, p.uuid);
}

export async function unlinkLicence(user: UserRow): Promise<void> {
  db.prepare('UPDATE users SET licence_uuid = NULL WHERE id = ?').run(user.id);
  await setPremium(user.name, null);
}

/**
 * Пока premiumUUID записан, AuthMe требует от игры настоящую сессию Mojang, и клиент без лицензии
 * не войдёт вообще. Поэтому на вход по паролю из лаунчера убираем отметку, а сразу после входа возвращаем.
 */
export async function allowPasswordClient(user: UserRow): Promise<void> {
  if (user.licence_uuid) await setPremium(user.name, null);
}
export async function restoreLicence(user: UserRow): Promise<void> {
  if (user.licence_uuid) await setPremium(user.name, user.licence_uuid);
}

/** Отпечаток пароля: лежит в сессии и меняется вместе с паролем, где бы его ни сменили. */
export const credOf = (a: GameAccount) => crypto.createHash('sha256').update(`${a.password}|${a.registeredAt}`).digest('hex').slice(0, 32);
