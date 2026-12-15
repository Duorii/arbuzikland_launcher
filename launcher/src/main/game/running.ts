import fs from 'node:fs';
import path from 'node:path';
import { gameDir } from '../paths';
import { instanceSlot } from '../instance';
import { log } from '../log';

/**
 * Какие игры сейчас запущены из ЭТОЙ папки игры (окна лаунчера делят одну .arbuzikland).
 * Пока другая игра работает, её файлы (моды, библиотеки, Java) заняты: их нельзя обновлять или удалять,
 * иначе на Windows запуск упадёт, а у работающей игры поедут классы. Метка — .arbuzik-running/<окно>.pid.
 */
const dir = () => path.join(gameDir(), '.arbuzik-running');
const mine = () => path.join(dir(), `${instanceSlot()}.pid`);

function alive(pid: number): boolean {
  try {
    process.kill(pid, 0);
    return true;
  } catch (e: any) {
    return e?.code === 'EPERM'; // процесс есть, но чужой — считаем живым
  }
}

export function markGameRunning(pid: number | undefined): void {
  if (!pid) return;
  try {
    fs.mkdirSync(dir(), { recursive: true });
    fs.writeFileSync(mine(), String(pid));
  } catch (e) {
    log.warn('Не удалось отметить запущенную игру', e);
  }
}

export function clearGameRunning(): void {
  fs.rmSync(mine(), { force: true });
}

/** Сколько игр запущено из других окон лаунчера. Метки упавших лаунчеров убираются. */
export function otherGamesRunning(): number {
  let names: string[] = [];
  try {
    names = fs.readdirSync(dir());
  } catch {
    return 0;
  }
  let n = 0;
  for (const name of names) {
    if (name === `${instanceSlot()}.pid` || !/^\d+\.pid$/.test(name)) continue;
    const file = path.join(dir(), name);
    try {
      const pid = Number.parseInt(fs.readFileSync(file, 'utf8'), 10);
      if (Number.isInteger(pid) && pid > 0 && alive(pid)) n++;
      else fs.rmSync(file, { force: true });
    } catch {
      /* метку как раз убирают — значит, игра закрылась */
    }
  }
  return n;
}

export const BUSY_FILES_MESSAGE =
  'Файлы игры нужно обновить, но они заняты игрой из другого окна лаунчера. Закройте ту игру и нажмите «Играть» ещё раз.';
