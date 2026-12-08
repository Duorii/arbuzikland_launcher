import { app } from 'electron';
import path from 'node:path';

/** Папка игры: %APPDATA%/.arbuzikland (Windows), ~/.config/.arbuzikland (Linux), ~/Library/Application Support/.arbuzikland (macOS). */
export function gameDir(): string {
  return path.join(app.getPath('appData'), '.arbuzikland');
}

export function launcherDataDir(): string {
  return app.getPath('userData');
}

export function launcherLogFile(): string {
  return path.join(launcherDataDir(), 'logs', 'launcher.log');
}

export function gameLogFile(): string {
  return path.join(gameDir(), 'logs', 'launcher-game.log');
}

/** Ключ платформы, как в manifest.json. */
export function platformKey(): string {
  const os = process.platform === 'win32' ? 'win' : process.platform === 'darwin' ? 'mac' : 'linux';
  const arch = process.arch === 'arm64' ? 'arm64' : 'x64';
  return `${os}-${arch}`;
}

/**
 * Безопасно соединяет путь из манифеста с корнем игры. Бросает исключение, если путь
 * пытается выйти за пределы корня (../, абсолютные пути, диски Windows).
 */
export function safeJoin(root: string, rel: string): string {
  if (typeof rel !== 'string' || rel.length === 0 || rel.length > 512) throw new Error(`bad path: ${rel}`);
  if (rel.includes('\0') || rel.includes('\\') || path.posix.isAbsolute(rel) || /^[A-Za-z]:/.test(rel)) {
    throw new Error(`bad path: ${rel}`);
  }
  const norm = path.posix.normalize(rel);
  if (norm.startsWith('../') || norm === '..' || norm.startsWith('/')) throw new Error(`bad path: ${rel}`);
  const full = path.resolve(root, ...norm.split('/'));
  const rootResolved = path.resolve(root) + path.sep;
  if (!full.startsWith(rootResolved)) throw new Error(`bad path: ${rel}`);
  return full;
}
