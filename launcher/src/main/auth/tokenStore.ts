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
const microsoftFile = () => path.join(launcherDataDir(), 'microsoft.bin');

let accessToken: string | null = null;
let accessExpiresAt = 0;
let refreshTokenMem: string | null = null;

export function setTokens(access: string, expiresInSec: number, refresh: string): void {
  accessToken = access;
  accessExpiresAt = Date.now() + Math.max(30, expiresInSec - 30) * 1000;
  refreshTokenMem = refresh;
  writeSecret(file(), refresh);
}

export function getAccessToken(): string | null {
  return accessToken && Date.now() < accessExpiresAt ? accessToken : null;
}

export function getRefreshToken(): string | null {
  return (refreshTokenMem ??= readSecret(file()));
}

export function clearTokens(): void {
  accessToken = null;
  accessExpiresAt = 0;
  refreshTokenMem = null;
  fs.rmSync(file(), { force: true });
  clearMicrosoftToken();
}

// ---- лицензия: refresh-токен Microsoft, свой для каждого окна лаунчера, как и сессия ----
let microsoftMem: string | null = null;

export function getMicrosoftToken(): string | null {
  return (microsoftMem ??= readSecret(microsoftFile()));
}
export function setMicrosoftToken(token: string): void {
  microsoftMem = token;
  writeSecret(microsoftFile(), token);
}
export function clearMicrosoftToken(): void {
  microsoftMem = null;
  fs.rmSync(microsoftFile(), { force: true });
}

function readSecret(source: string): string | null {
  try {
    return safeStorage.isEncryptionAvailable() ? safeStorage.decryptString(fs.readFileSync(source)) : null;
  } catch {
    return null;
  }
}

function writeSecret(target: string, token: string): void {
  try {
    if (!safeStorage.isEncryptionAvailable()) {
      log.warn('safeStorage недоступен — токен не будет сохранён на диск');
      return;
    }
    fs.mkdirSync(path.dirname(target), { recursive: true });
    const tmp = target + '.tmp';
    fs.writeFileSync(tmp, safeStorage.encryptString(token), { mode: 0o600 });
    fs.renameSync(tmp, target);
  } catch (e) {
    log.error('Не удалось сохранить сессию', e);
  }
}
