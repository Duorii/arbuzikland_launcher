import fs from 'node:fs';
import { app } from 'electron';
import type { ChildProcess } from 'node:child_process';
import type { PlayState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { accessToken, backend } from '../auth/account';
import { getSettings } from '../settings';
import { gameDir, platformKey, safeJoin } from '../paths';
import { log } from '../log';
import { fetchManifest, type Manifest } from './manifest';
import { assetDownloads, buildPlan, removeExtras } from './integrity';
import { downloadAll } from './downloader';
import { launchGame } from './launch';
import { applyLinks, assetTasks, planVanilla, type VanillaBuild } from './vanilla';
import { minecraftSession } from '../auth/microsoft';

const vanilla = CONFIG.gameMode === 'vanilla';
/** Мок запуска — только для демо-сборки в режиме server (в режиме vanilla игра запускается по-настоящему). */
const fakeGame = CONFIG.demoMode && !vanilla;

type Listener = (s: PlayState) => void;

/**
 * Оркестратор кнопки «ИГРАТЬ»: проверка → загрузка → получение игровой сессии → запуск.
 * Игра запускается ТОЛЬКО после успешной проверки подписи манифеста и всех хешей.
 */
class GameService {
  private state: PlayState = { phase: 'idle' };
  private listeners = new Set<Listener>();
  private busy = false;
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

  /** Только проверка (без загрузки): итог — «Играть» или «Обновить». */
  async check(): Promise<PlayState> {
    if (this.busy || this.child) return this.state;
    this.busy = true;
    try {
      if (fakeGame) return await this.demoCheck();
      if (vanilla) {
        this.set({ phase: 'checking', progress: 0 });
        const plan = await planVanilla(gameDir(), false, (d, t) => this.set({ phase: 'checking', progress: d / t, filesDone: d, filesTotal: t }));
        const need = plan.downloads.length > 0 || plan.extras.length > 0;
        return this.set({ phase: need ? 'needs-update' : 'ready', bytesTotal: plan.downloads.reduce((s, d) => s + d.size, 0) });
      }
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

  /** Режим vanilla: скачать недостающее с Mojang/Fabric/Modrinth, удалить чужие моды, перепроверить. */
  private async syncVanilla(full: boolean): Promise<VanillaBuild> {
    const root = gameDir();
    fs.mkdirSync(root, { recursive: true });
    const progress = (d: number, t: number) => this.set({ phase: 'checking', progress: d / t, filesDone: d, filesTotal: t });
    this.set({ phase: 'checking', progress: 0 });
    const plan = await planVanilla(root, full, progress);
    removeExtras(plan.extras);
    const dl = async (tasks: typeof plan.downloads) => {
      if (!tasks.length) return;
      await downloadAll(tasks, (p) => this.set({ phase: 'downloading', progress: p.bytesTotal ? p.bytesDone / p.bytesTotal : 1, ...p }));
    };
    await dl(plan.downloads);
    if (plan.downloads.length) await dl(await assetTasks(root, plan.build, false)); // ассеты после свежего индекса
    applyLinks(root, plan.build);

    this.set({ phase: 'checking', progress: 1, message: 'final' });
    const verify = await planVanilla(root, false, () => undefined);
    if (verify.downloads.length || verify.extras.length) {
      throw new Error('Файлы игры не прошли проверку после загрузки. Нажмите «Проверить и восстановить файлы».');
    }
    return verify.build;
  }

  private async playVanilla(full: boolean): Promise<PlayState> {
    // Сначала вход: без купленного Minecraft нет смысла качать гигабайты.
    this.set({ phase: 'launching', message: 'auth' });
    const mc = await minecraftSession();
    const b = await this.syncVanilla(full);
    this.set({ phase: 'launching' });
    const root = gameDir();
    const logCfg = b.files.find((f) => f.rel.startsWith('assets/log_configs/'));
    this.child = await launchGame({
      root,
      java: safeJoin(root, b.launch.java),
      classpath: b.launch.classpath.map((p) => safeJoin(root, p)),
      mainClass: b.launch.mainClass,
      versionName: b.launch.versionName,
      assetsId: b.assets.id,
      jvmArgs: b.launch.jvmArgs,
      gameArgs: b.launch.gameArgs,
      extraVars: logCfg ? { log_config_path: safeJoin(root, logCfg.rel) } : {},
      auth: { name: mc.name, uuid: mc.uuid, accessToken: mc.accessToken, xuid: mc.xuid, userType: 'msa' },
      settings: getSettings(),
      onExit: (code) => this.exited(code),
    });
    this.onLaunched?.();
    return this.set({ phase: 'running' });
  }

  private exited(code: number | null): void {
    this.child = null;
    this.set(code === 0 || code === null ? { phase: 'ready' } : { phase: 'error', message: `Игра завершилась с ошибкой (код ${code}). Подробности — в логах.` });
    this.onExited?.();
  }

  private async loadManifest(): Promise<Manifest> {
    this.set({ phase: 'checking', progress: 0 });
    this.manifest = await fetchManifest();
    return this.manifest;
  }

  async play(full = false): Promise<PlayState> {
    if (this.busy || this.child) return this.state;
    this.busy = true;
    try {
      if (fakeGame) return await this.demoPlay();
      if (vanilla) return await this.playVanilla(full);
      const token = await accessToken();
      if (!token) return this.set({ phase: 'error', message: 'Войдите в аккаунт' });

      const m = await this.sync(full);
      this.set({ phase: 'launching' });
      const session = await backend.gameSession(token);
      const root = gameDir();
      const plat = m.launch.platforms[platformKey()];
      if (!plat) throw new Error(`Платформа ${platformKey()} не поддерживается этой сборкой клиента`);
      this.child = await launchGame({
        root,
        java: safeJoin(root, plat.java),
        classpath: plat.classpath.map((p) => safeJoin(root, p)),
        mainClass: m.launch.mainClass,
        versionName: m.launch.versionName,
        assetsId: m.assets.id,
        jvmArgs: [...(plat.jvmArgs ?? []), ...m.launch.jvmArgs],
        gameArgs: m.launch.gameArgs,
        auth: { name: session.name, uuid: session.uuid, accessToken: session.accessToken, xuid: '0', userType: 'mojang' },
        authlibAgent: safeJoin(root, m.launch.authlibInjector),
        quickPlay: CONFIG.server,
        // Ключ отчёта arbuzik-guard передаётся через окружение, а не через аргументы (не виден в списке процессов).
        env: { ARBUZIK_GUARD_KEY: session.guardKey, ARBUZIK_MANIFEST_VERSION: String(m.version), ARBUZIK_LAUNCHER_VERSION: app.getVersion() },
        settings: getSettings(),
        onExit: (code) => this.exited(code),
      });
      this.onLaunched?.();
      return this.set({ phase: 'running' });
    } catch (e: any) {
      log.error('Запуск игры', e);
      return this.set({ phase: 'error', message: e?.message ?? String(e) });
    } finally {
      this.busy = false;
    }
  }

  repair(): Promise<PlayState> {
    return this.play(true);
  }

  // ---------- мок-режим ----------
  private sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

  private async demoCheck(): Promise<PlayState> {
    for (let i = 0; i <= 20; i++) {
      this.set({ phase: 'checking', progress: i / 20, filesDone: i * 21, filesTotal: 420 });
      await this.sleep(40);
    }
    return this.set({ phase: 'needs-update', bytesTotal: 412_000_000 });
  }

  private async demoPlay(): Promise<PlayState> {
    if (this.state.phase !== 'ready') {
      const total = 412_000_000;
      for (let i = 0; i <= 50; i++) {
        this.set({ phase: 'downloading', progress: i / 50, bytesDone: (total * i) / 50, bytesTotal: total, filesDone: i * 8, filesTotal: 400, speedBps: 18_400_000 });
        await this.sleep(70);
      }
    }
    this.set({ phase: 'launching' });
    await this.sleep(800);
    this.set({ phase: 'running' });
    setTimeout(() => this.set({ phase: 'ready' }), 8000);
    return this.state;
  }
}

export const gameService = new GameService();
