import { safeStorage } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import type { Account } from '../../shared/ipc';
import { launcherDataDir } from '../paths';
import { log } from '../log';

/**
 * Сохранённые аккаунты этого окна лаунчера (у каждого окна свой список, см. instance.ts).
 *  - access-токены (короткие, ~15 мин) живут ТОЛЬКО в памяти процесса;
 *  - refresh-токены и токены Microsoft шифруются safeStorage (DPAPI / Keychain / libsecret) и лежат на диске;
 *  - пароли не сохраняются никогда.
 * Если safeStorage недоступен (Linux без keyring), на диск не пишется ничего — игроку придётся входить
 * при каждом запуске. Это осознанный выбор: без шифрования не храним.
 */
export interface SavedAccount {
  /** null — вход до списка аккаунтов (session.bin): ник узнаем, когда сервер обновит токен. */
  account: Account | null;
  /** null — вход устарел, нужен пароль. */
  refresh: string | null;
  /** Refresh-токен Microsoft, если на этом компьютере подключена лицензия. */
  microsoft: string | null;
  /** Скин для лица в списке (data:image/png). */
  skin?: string;
}

const file = () => path.join(launcherDataDir(), 'accounts.bin');
const legacyFiles = () => ['session.bin', 'microsoft.bin'].map((f) => path.join(launcherDataDir(), f));

let state: { list: SavedAccount[]; active: SavedAccount | null } | null = null;
const access = new WeakMap<SavedAccount, { token: string; expiresAt: number }>();

function load(): NonNullable<typeof state> {
  if (state) return state;
  const raw = readSecret(file());
  if (raw) {
    try {
      const { list, active } = JSON.parse(raw) as { list: SavedAccount[]; active: number };
      return (state = { list, active: list[active] ?? null });
    } catch (e) {
      log.error('Список аккаунтов повреждён', e);
    }
  }
  const [refresh, microsoft] = legacyFiles().map(readSecret);
  const old: SavedAccount | null = refresh ? { account: null, refresh, microsoft } : null;
  return (state = { list: old ? [old] : [], active: old });
}

/** Записывает на диск всё, что поменялось в списке. */
export function saveAccounts(): void {
  const { list, active } = load();
  if (writeSecret(file(), JSON.stringify({ list, active: active ? list.indexOf(active) : -1 }))) {
    for (const f of legacyFiles()) fs.rmSync(f, { force: true });
  }
}

export const savedAccounts = (): readonly SavedAccount[] => load().list;
export const activeAccount = (): SavedAccount | null => load().active;

/** Ники на сервере не различают регистр. */
export function findAccount(name: string): SavedAccount | undefined {
  return load().list.find((s) => s.account?.name.toLowerCase() === name.toLowerCase());
}

export function addAccount(s: SavedAccount): void {
  load().list.push(s);
}

export function setActive(s: SavedAccount | null): void {
  load().active = s;
}

export function dropAccount(s: SavedAccount): void {
  const st = load();
  st.list = st.list.filter((x) => x !== s);
  if (st.active === s) st.active = null;
}

export function setAccess(s: SavedAccount, token: string, expiresInSec: number): void {
  access.set(s, { token, expiresAt: Date.now() + Math.max(30, expiresInSec - 30) * 1000 });
}

export function liveAccess(s: SavedAccount): string | null {
  const a = access.get(s);
  return a && Date.now() < a.expiresAt ? a.token : null;
}

function readSecret(source: string): string | null {
  try {
    return safeStorage.isEncryptionAvailable() ? safeStorage.decryptString(fs.readFileSync(source)) : null;
  } catch {
    return null;
  }
}

function writeSecret(target: string, secret: string): boolean {
  try {
    if (!safeStorage.isEncryptionAvailable()) {
      log.warn('safeStorage недоступен — аккаунты не будут сохранены на диск');
      return false;
    }
    fs.mkdirSync(path.dirname(target), { recursive: true });
    const tmp = target + '.tmp';
    fs.writeFileSync(tmp, safeStorage.encryptString(secret), { mode: 0o600 });
    fs.renameSync(tmp, target);
    return true;
  } catch (e) {
    log.error('Не удалось сохранить аккаунты', e);
    return false;
  }
}
