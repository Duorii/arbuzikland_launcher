import fs from 'node:fs';
import type { ChildProcess } from 'node:child_process';
import type { PlayState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { accessToken, backend, licenceForPlay } from '../auth/account';
import { getSettings } from '../settings';
import { gameDir } from '../paths';
import { log } from '../log';
import { fetchManifest, type Manifest } from './manifest';
import { assetDownloads, buildPlan, removeExtras } from './integrity';
import { downloadAll } from './downloader';
import { launchGame, serverAddress } from './launch';
import { BUSY_FILES_MESSAGE, clearGameRunning, markGameRunning, otherGamesRunning } from './running';
import { finishInstall, launchLocal, loadProfile, missingFiles, readCachedProfile } from './localGame';

type Listener = (s: PlayState) => void;

/**
 * Оркестратор кнопки «ИГРАТЬ»: проверка → загрузка → получение игровой сессии → запуск.
 * Игра запускается ТОЛЬКО после успешной проверки подписи манифеста и всех хешей.
 */
class GameService {
  private state: PlayState = { phase: 'idle' };
  private listeners = new Set<Listener>();
  private busy = false;
  private starting = false;
  private child: ChildProcess | null = null;
  private manifest: Manifest | null = null;
  onLaunched: (() => void) | null = null;
  onExited: (() => void) | null = null;

  getState(): PlayState {
    return this.state;
  }

  subscribe(l: Listener): () => void {
    this.listeners.add(l);
    return () => this.listeners.delete(l);
  }

  private set(s: PlayState): PlayState {
    this.state = s;
    for (const l of this.listeners) l(s);
    return s;
  }

  isRunning(): boolean {
    return this.child !== null;
  }

  /** «Играть» уже нажали, но игра ещё не открылась: менять аккаунт в этот момент нельзя. */
  isStarting(): boolean {
    return this.starting;
  }

  /** Только проверка (без загрузки): итог — «Играть» или «Обновить». */
  async check(): Promise<PlayState> {
    if (this.busy || this.child) return this.state;
    this.busy = true;
    try {
      if (CONFIG.demoMode) return await this.localCheck();
      const m = await this.loadManifest();
      const plan = await buildPlan(gameDir(), m, false, (d, t) =>
        this.set({ phase: 'checking', progress: d / t, filesDone: d, filesTotal: t }),
      );
      const need = plan.downloads.length > 0 || plan.extras.length > 0;
      return this.set({ phase: need ? 'needs-update' : 'ready', bytesTotal: plan.downloads.reduce((s, d) => s + d.size, 0) });
    } catch (e: any) {
      log.error('Проверка файлов', e);
      return this.set({ phase: 'error', message: e?.message ?? String(e) });
    } finally {
      this.busy = false;
    }
  }

  /** Полная синхронизация с манифестом. Возвращает манифест, если всё совпало. */
  private async sync(full: boolean): Promise<Manifest> {
    const root = gameDir();
    fs.mkdirSync(root, { recursive: true });
    const m = await this.loadManifest();
    this.set({ phase: 'checking', progress: 0 });
    const plan = await buildPlan(root, m, full, (d, t) => this.set({ phase: 'checking', progress: d / t, filesDone: d, filesTotal: t }));
    if ((plan.downloads.length || plan.extras.length) && otherGamesRunning() > 0) throw new Error(BUSY_FILES_MESSAGE);
    removeExtras(plan.extras);

    const dl = async (tasks: typeof plan.downloads) => {
      if (!tasks.length) return;
      await downloadAll(tasks, (p) =>
        this.set({ phase: 'downloading', progress: p.bytesTotal ? p.bytesDone / p.bytesTotal : 1, ...p }),
      );
    };
    await dl(plan.downloads);
    if (plan.downloads.length) await dl(await assetDownloads(root, m)); // ассеты после свежего индекса

    // Финальная проверка: запуск только если всё совпадает с подписанным манифестом.
    this.set({ phase: 'checking', progress: 1, message: 'final' });
    const verify = await buildPlan(root, m, false, () => undefined);
    if (verify.downloads.length || verify.extras.length) {
      throw new Error('Файлы игры не прошли проверку после загрузки. Нажмите «Проверить и восстановить файлы».');
    }
    return m;
  }

  private async loadManifest(): Promise<Manifest> {
    this.set({ phase: 'checking', progress: 0 });
    this.manifest = await fetchManifest();
    return this.manifest;
  }

  async play(full = false): Promise<PlayState> {
    if (this.busy || this.child) return this.state;
    this.busy = this.starting = true;
    try {
      if (CONFIG.demoMode) return await this.localPlay(full);
      const token = await accessToken();
      if (!token) return this.set({ phase: 'error', message: 'Войдите в аккаунт' });

      const m = await this.sync(full);
      this.set({ phase: 'launching', message: serverAddress() });
      const licence = await licenceForPlay();
      // Проверка и загрузка файлов могли занять дольше, чем живёт токен.
      const fresh = await accessToken();
      if (!fresh) return this.set({ phase: 'error', message: 'Войдите в аккаунт' });
      const session = await backend.gameSession(fresh, licence !== null);
      this.child = await launchGame({
        root: gameDir(),
        manifest: m,
        session,
        licence,
        settings: getSettings(),
        onExit: (code) => {
          this.child = null;
          clearGameRunning();
          this.set(code === 0 || code === null ? { phase: 'ready' } : { phase: 'error', message: `Игра завершилась с ошибкой (код ${code}). Подробности — в логах.` });
          this.onExited?.();
        },
      });
      markGameRunning(this.child.pid);
      this.onLaunched?.();
      return this.set({ phase: 'running', message: serverAddress() });
    } catch (e: any) {
      log.error('Запуск игры', e);
      return this.set({ phase: 'error', message: e?.message ?? String(e) });
    } finally {
      this.busy = this.starting = false;
    }
  }

  repair(): Promise<PlayState> {
    return this.play(true);
  }

  // ---------- тестовая сборка: настоящая игра без бэкенда ----------
  /** Есть ли уже все файлы (по размеру), без интернета, если игра уже ставилась. */
  private async localCheck(): Promise<PlayState> {
    const root = gameDir();
    this.set({ phase: 'checking', progress: 0 });
    // Свежие версии модов/Fabric с Modrinth и Fabric Meta; без интернета — последняя установленная.
    let p = readCachedProfile(root);
    try {
      p = await loadProfile(root, () => undefined);
    } catch (e) {
      log.warn('Не удалось проверить обновления игры', e);
    }
    if (!p) return this.set({ phase: 'needs-update' }); // игра ещё не ставилась — скачается по «Играть»
    const missing = missingFiles(root, p);
    return this.set(
      missing.length ? { phase: 'needs-update', bytesTotal: missing.reduce((s, d) => s + d.size, 0) } : { phase: 'ready' },
    );
  }

  private async localPlay(full: boolean): Promise<PlayState> {
    const token = await accessToken();
    if (!token) return this.set({ phase: 'error', message: 'Войдите в аккаунт' });
    await backend.gameSession(token, false); // сервер выключен или вход устарел — скажем до загрузки файлов
    const root = gameDir();
    fs.mkdirSync(root, { recursive: true });
    this.set({ phase: 'checking', progress: 0 });
    const p = await loadProfile(root, () => this.set({ phase: 'checking', progress: 0 }));
    const tasks = missingFiles(root, p, full);
    const others = otherGamesRunning() > 0;
    if (tasks.length && others) throw new Error(BUSY_FILES_MESSAGE);
    if (tasks.length) {
      await downloadAll(tasks, (pr) =>
        this.set({ phase: 'downloading', progress: pr.bytesTotal ? pr.bytesDone / pr.bytesTotal : 1, ...pr }),
      );
    }
    try {
      finishInstall(root, p);
    } catch (e) {
      if (!others) throw e;
      log.warn('Установка модов при запущенной второй игре', e);
      throw new Error(BUSY_FILES_MESSAGE);
    }
    const server = serverAddress();
    this.set({ phase: 'launching', message: server });
    const session = await backend.gameSession(token, false);
    this.child = launchLocal({
      root,
      profile: p,
      session,
      server,
      settings: getSettings(),
      onExit: (code) => {
        this.child = null;
        clearGameRunning();
        this.set(code === 0 || code === null ? { phase: 'ready' } : { phase: 'error', message: `Игра завершилась с ошибкой (код ${code}). Подробности — в логах.` });
        this.onExited?.();
      },
    });
    markGameRunning(this.child.pid);
    this.onLaunched?.();
    return this.set({ phase: 'running', message: server });
  }
}

export const gameService = new GameService();
