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

/** Лежит в папке слота, пока его окно спрятано в трей (см. tray.ts). */
const trayMark = () => path.join(app.getPath('userData'), 'in-tray');

export function setTrayMark(): void {
  fs.writeFileSync(trayMark(), '');
}

export function clearTrayMark(): void {
  fs.rmSync(trayMark(), { force: true });
}

/**
 * Занимает первый свободный слот. false — эту копию надо закрыть: все слоты заняты (открыто уже
 * MAX_INSTANCES окон) или найдено окно в трее — оно покажется само по событию second-instance.
 */
export function claimInstanceSlot(): boolean {
  baseDataDir = app.getPath('userData');
  for (let n = 1; n <= MAX_INSTANCES; n++) {
    if (n > 1) {
      const dir = path.join(baseDataDir, 'instances', String(n));
      fs.mkdirSync(dir, { recursive: true });
      app.setPath('userData', dir);
      app.setPath('sessionData', dir);
    }
    // Читаем до запроса блокировки: владелец слота уберёт метку, как только покажет окно.
    const inTray = fs.existsSync(trayMark());
    if (app.requestSingleInstanceLock()) {
      slot = n;
      clearTrayMark(); // могла остаться после сбоя
      return true;
    }
    if (inTray) return false;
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
