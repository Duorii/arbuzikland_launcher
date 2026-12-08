import { safeStorage } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import { launcherDataDir } from '../paths';
import { log } from '../log';

/**
 * Хранилище токенов.
 *  - access-токен (короткий, ~15 мин) живёт ТОЛЬКО в памяти процесса;
 *  - refresh-токен шифруется safeStorage (DPAPI / Keychain / libsecret) и лежит на диске;
 *  - пароль не сохраняется никогда.
 * Если safeStorage недоступен (Linux без keyring), refresh-токен на диск не пишется —
 * игроку придётся входить при каждом запуске. Это осознанный выбор: без шифрования не храним.
 */
const file = () => path.join(launcherDataDir(), 'session.bin');

let accessToken: string | null = null;
let accessExpiresAt = 0;
let refreshTokenMem: string | null = null;

export function setTokens(access: string, expiresInSec: number, refresh: string): void {
  accessToken = access;
  accessExpiresAt = Date.now() + Math.max(30, expiresInSec - 30) * 1000;
  refreshTokenMem = refresh;
  persistRefresh(refresh);
}

export function getAccessToken(): string | null {
  return accessToken && Date.now() < accessExpiresAt ? accessToken : null;
}

export function getRefreshToken(): string | null {
  if (refreshTokenMem) return refreshTokenMem;
  try {
    if (!safeStorage.isEncryptionAvailable()) return null;
    const buf = fs.readFileSync(file());
    refreshTokenMem = safeStorage.decryptString(buf);
    return refreshTokenMem;
  } catch {
    return null;
  }
}

function persistRefresh(token: string): void {
  try {
    if (!safeStorage.isEncryptionAvailable()) {
      log.warn('safeStorage недоступен — refresh-токен не будет сохранён на диск');
      return;
    }
    fs.mkdirSync(path.dirname(file()), { recursive: true });
    const tmp = file() + '.tmp';
    fs.writeFileSync(tmp, safeStorage.encryptString(token), { mode: 0o600 });
    fs.renameSync(tmp, file());
  } catch (e) {
    log.error('Не удалось сохранить сессию', e);
  }
}

export function clearTokens(): void {
  accessToken = null;
  accessExpiresAt = 0;
  refreshTokenMem = null;
  try {
    fs.rmSync(file(), { force: true });
  } catch {
    /* ignore */
  }
}
