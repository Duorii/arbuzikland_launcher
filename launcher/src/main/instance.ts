import { app } from 'electron';
import fs from 'node:fs';
import path from 'node:path';

/**
 * Несколько окон лаунчера одновременно — по одному на аккаунт.
 *
 * Каждая копия лаунчера занимает свой «слот» (1, 2, 3, 4). Слот 1 — обычная папка данных лаунчера
 * (как раньше, поэтому вход и настройки после обновления не теряются), слот N — userData/instances/N.
 * В папке слота лежат СВОИ сессия (зашифрованный refresh-токен), профиль Chromium и логи лаунчера:
 * аккаунты не смешиваются, и одна копия не может прочитать или затереть токен другой.
 *
 * Занятость слота определяет штатная блокировка Electron (requestSingleInstanceLock), она привязана
 * к папке userData и снимается системой, даже если лаунчер упал. Папка игры (.arbuzikland) общая —
 * второй раз игру не качаем.
 */
export const MAX_INSTANCES = 4;

let slot = 1;
let baseDataDir = '';

/** Занимает первый свободный слот. false — все слоты заняты (открыто уже MAX_INSTANCES окон). */
export function claimInstanceSlot(): boolean {
  baseDataDir = app.getPath('userData');
  for (let n = 1; n <= MAX_INSTANCES; n++) {
    if (n > 1) {
      const dir = path.join(baseDataDir, 'instances', String(n));
      fs.mkdirSync(dir, { recursive: true });
      app.setPath('userData', dir);
      app.setPath('sessionData', dir);
    }
    if (app.requestSingleInstanceLock()) {
      slot = n;
      return true;
    }
  }
  return false;
}

/** Номер окна лаунчера: 1 — основное. */
export function instanceSlot(): number {
  return slot;
}

/** Общая для всех окон папка данных лаунчера (настройки). */
export function sharedDataDir(): string {
  return baseDataDir || app.getPath('userData');
}
