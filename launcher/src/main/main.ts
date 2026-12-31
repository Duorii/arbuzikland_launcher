import { app, BrowserWindow, Menu } from 'electron';
import { CONFIG } from '../shared/config';
import { createWindow, hardenSession } from './window';
import { registerIpc } from './ipc';
import { initUpdater } from './updater';
import { gameService } from './game/service';
import { getSettings } from './settings';
import { log } from './log';
import { claimInstanceSlot, instanceSlot } from './instance';
import { initTray, showAfterGame } from './tray';

app.setAppUserModelId(CONFIG.appId);
// Глобальные запреты до создания окон.
app.enableSandbox();
Menu.setApplicationMenu(null);

// Каждая копия лаунчера — отдельное окно со своим аккаунтом (см. instance.ts).
if (!claimInstanceSlot()) {
  app.quit();
} else {
  let win: BrowserWindow | null = null;

  app.on('web-contents-created', (_e, contents) => {
    contents.on('will-attach-webview', (ev) => ev.preventDefault());
    contents.setWindowOpenHandler(() => ({ action: 'deny' }));
  });

  void app.whenReady().then(() => {
    log.info(`${CONFIG.clientName} ${app.getVersion()} (${process.platform}-${process.arch}) старт, окно №${instanceSlot()}`);
    hardenSession();
    win = createWindow();
    registerIpc(win);
    initUpdater(win);
    initTray(win);

    gameService.onLaunched = () => {
      if (getSettings().closeOnLaunch) win?.hide();
      else win?.minimize();
    };
    gameService.onExited = showAfterGame;
  });

  app.on('window-all-closed', () => {
    // Если игра запущена — лаунчер остаётся в фоне до её закрытия, затем выходит.
    if (gameService.isRunning()) {
      gameService.onExited = () => app.quit();
      return;
    }
    app.quit();
  });

  process.on('uncaughtException', (e) => log.error('uncaughtException', e));
  process.on('unhandledRejection', (e) => log.error('unhandledRejection', e));
}
