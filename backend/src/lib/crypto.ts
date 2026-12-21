import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';

/** Как bCryptLog2Round в config.yml AuthMe. */
const BCRYPT_ROUNDS = 12;

export const randomToken = (bytes = 32) => crypto.randomBytes(bytes).toString('base64url');
export const sha256 = (s: string) => crypto.createHash('sha256').update(s).digest('hex');

/** Пароль в формате AuthMe (passwordHash: BCRYPT). Открытым текстом пароли не хранятся нигде. */
export async function hashPassword(pw: string): Promise<string> {
  // $2a$ и $2b$ — один и тот же алгоритм для паролей до 72 байт; AuthMe сам пишет $2a$.
  return (await bcrypt.hash(pw, BCRYPT_ROUNDS)).replace(/^\$2b\$/, '$2a$');
}

/** BCRYPT (наша настройка) и SHA256 (значение AuthMe по умолчанию — вдруг кто-то успел зарегистрироваться до настройки). */
export async function verifyPassword(pw: string, stored: string): Promise<boolean> {
  if (/^\$2[aby]\$/.test(stored)) return bcrypt.compare(pw, stored);
  const sha = /^\$SHA\$([^$]+)\$([0-9a-f]{64})$/.exec(stored);
  return !!sha && safeEqualHex(sha256(sha256(pw) + sha[1]), sha[2]);
}

/** Фиктивная проверка, чтобы время ответа не выдавало существование ника. */
let dummy: Promise<string> | null = null;
export async function dummyVerify(pw: string): Promise<void> {
  dummy ??= hashPassword('dummy-password');
  await verifyPassword(pw, await dummy);
}

/**
 * UUID, который Minecraft-сервер в offline-mode выдаёт нику (UUID v3 от "OfflinePlayer:<ник>").
 * Зависит от регистра букв. AuthMe оставляет его и лицензионным игрокам, поэтому прогресс
 * один и тот же, как бы игрок ни вошёл.
 */
export function offlineUuid(name: string): string {
  const b = crypto.createHash('md5').update(`OfflinePlayer:${name}`, 'utf8').digest();
  b[6] = (b[6] & 0x0f) | 0x30;
  b[8] = (b[8] & 0x3f) | 0x80;
  return b.toString('hex');
}
export const dashed = (u: string) => `${u.slice(0, 8)}-${u.slice(8, 12)}-${u.slice(12, 16)}-${u.slice(16, 20)}-${u.slice(20)}`;

export function safeEqualHex(a: string, b: string): boolean {
  if (!/^[0-9a-f]+$/i.test(a) || !/^[0-9a-f]+$/i.test(b) || a.length !== b.length) return false;
  return crypto.timingSafeEqual(Buffer.from(a, 'hex'), Buffer.from(b, 'hex'));
}
