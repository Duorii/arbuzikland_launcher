import fs from 'node:fs';
import path from 'node:path';
import { launcherLogFile } from './paths';

let stream: fs.WriteStream | null = null;

function out(): fs.WriteStream {
  if (!stream) {
    const file = launcherLogFile();
    fs.mkdirSync(path.dirname(file), { recursive: true });
    try {
      if (fs.statSync(file).size > 5 * 1024 * 1024) fs.renameSync(file, file + '.old');
    } catch {
      /* файла ещё нет */
    }
    stream = fs.createWriteStream(file, { flags: 'a' });
  }
  return stream;
}

/** Маскирует то, что похоже на токены, чтобы они не попадали в логи. */
function scrub(s: string): string {
  return s
    .replace(/(Bearer\s+)[\w.-]+/gi, '$1***')
    .replace(/("?(?:accessToken|refreshToken|password|guardKey|token)"?\s*[:=]\s*"?)[^",\s}]+/gi, '$1***');
}

function write(level: string, args: unknown[]): void {
  const line = args
    .map((a) => (a instanceof Error ? `${a.message}\n${a.stack ?? ''}` : typeof a === 'string' ? a : JSON.stringify(a)))
    .join(' ');
  const text = `[${new Date().toISOString()}] [${level}] ${scrub(line)}\n`;
  out().write(text);
  if (process.env.NODE_ENV === 'development') process.stdout.write(text);
}

export const log = {
  info: (...a: unknown[]) => write('INFO', a),
  warn: (...a: unknown[]) => write('WARN', a),
  error: (...a: unknown[]) => write('ERROR', a),
};
