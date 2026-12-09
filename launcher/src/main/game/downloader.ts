import fs from 'node:fs';
import path from 'node:path';
import { Readable, Transform } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import crypto from 'node:crypto';
import { net } from 'electron';
import { CONFIG } from '../../shared/config';
import { assertHttps } from '../auth/http';
import { hashFile, pool } from './hash';
import { log } from '../log';

export interface DownloadTask {
  url: string;
  dest: string;
  size: number; // 0 — размер заранее неизвестен
  hash: string; // '' — источник не дал хеш (некоторые библиотеки Fabric): проверяется только HTTPS
  algo: 'sha256' | 'sha1';
  executable?: boolean;
}

export interface DownloadProgress {
  bytesDone: number;
  bytesTotal: number;
  filesDone: number;
  filesTotal: number;
  speedBps: number;
}

const RETRIES = 5;
const CONCURRENCY = 8;
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

/**
 * Многопоточная загрузка с докачкой (.part + Range), повторами с экспоненциальной паузой
 * и проверкой хеша. Файл попадает на место только после совпадения хеша (атомарный rename).
 */
export async function downloadAll(
  tasks: DownloadTask[],
  onProgress: (p: DownloadProgress) => void,
  signal?: AbortSignal,
): Promise<void> {
  const bytesTotal = tasks.reduce((s, t) => s + t.size, 0);
  let bytesDone = 0;
  let filesDone = 0;
  const samples: { t: number; b: number }[] = [];
  let lastEmit = 0;

  const emit = (force = false) => {
    const now = Date.now();
    if (!force && now - lastEmit < 120) return;
    lastEmit = now;
    samples.push({ t: now, b: bytesDone });
    while (samples.length > 2 && now - samples[0].t > 3000) samples.shift();
    const first = samples[0];
    const speedBps = now > first.t ? ((bytesDone - first.b) * 1000) / (now - first.t) : 0;
    onProgress({ bytesDone, bytesTotal, filesDone, filesTotal: tasks.length, speedBps });
  };

  await pool(tasks, CONCURRENCY, async (task) => {
    let counted = 0; // сколько байт этого файла уже учтено в прогрессе
    const add = (n: number) => {
      counted += n;
      bytesDone += n;
      emit();
    };
    for (let attempt = 1; ; attempt++) {
      if (signal?.aborted) throw new Error('Загрузка отменена');
      try {
        await downloadOne(task, add, signal);
        if (task.size > 0 && counted !== task.size) add(task.size - counted); // выравнивание (докачка)
        filesDone++;
        emit();
        return;
      } catch (e: any) {
        bytesDone -= counted;
        counted = 0;
        if (attempt >= RETRIES || signal?.aborted) {
          throw new Error(`Не удалось скачать ${path.basename(task.dest)}: ${e?.message ?? e}`);
        }
        log.warn(`Повтор ${attempt}/${RETRIES} для ${task.url}: ${e?.message ?? e}`);
        await sleep(1000 * 2 ** (attempt - 1));
      }
    }
  });
  emit(true);
}

async function downloadOne(task: DownloadTask, onBytes: (n: number) => void, signal?: AbortSignal): Promise<void> {
  assertHttps(task.url, CONFIG.downloadHosts);
  fs.mkdirSync(path.dirname(task.dest), { recursive: true });
  const part = task.dest + '.part';

  let offset = 0;
  try {
    offset = fs.statSync(part).size;
    if (task.size > 0 && offset > task.size) {
      fs.rmSync(part);
      offset = 0;
    }
  } catch {
    offset = 0;
  }

  if (offset < task.size || task.size === 0) {
    const res = await net.fetch(task.url, {
      headers: offset > 0 ? { Range: `bytes=${offset}-` } : {},
      signal,
      cache: 'no-store',
    });
    assertHttps(res.url || task.url, CONFIG.downloadHosts); // редирект тоже должен остаться на HTTPS и в белом списке
    if (res.status === 200) {
      offset = 0; // сервер не поддержал Range — качаем заново
    } else if (res.status !== 206) {
      throw new Error(`HTTP ${res.status}`);
    }
    if (!res.body) throw new Error('пустой ответ');
    if (offset > 0) onBytes(offset);
    let written = offset;
    const counter = new Transform({
      transform(chunk: Buffer, _enc, cb) {
        written += chunk.length;
        if (task.size > 0 && written > task.size) return cb(new Error('файл больше ожидаемого'));
        onBytes(chunk.length);
        cb(null, chunk);
      },
    });
    await pipeline(Readable.fromWeb(res.body as any), counter, fs.createWriteStream(part, { flags: offset > 0 ? 'a' : 'w' }));
  } else {
    onBytes(offset);
  }

  const actual = task.hash ? await hashFile(part, task.algo) : '';
  if (actual !== task.hash) {
    fs.rmSync(part, { force: true });
    throw new Error('хеш не совпал');
  }
  fs.renameSync(part, task.dest);
  if (task.executable && process.platform !== 'win32') fs.chmodSync(task.dest, 0o755);
}

/** Для тестов: SHA-256 буфера. */
export const sha256 = (b: Buffer) => crypto.createHash('sha256').update(b).digest('hex');
