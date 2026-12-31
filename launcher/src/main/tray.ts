import { Menu, Tray, app, nativeImage, type BrowserWindow, type NativeImage } from 'electron';
import fs from 'node:fs';
import path from 'node:path';
import { CONFIG } from '../shared/config';
import { gameService } from './game/service';
import { clearTrayMark, instanceSlot, setTrayMark, sharedDataDir } from './instance';
import { log } from './log';
import { getSettings, onSettingsChanged } from './settings';
import icon16 from './assets/tray-16.png';
import icon20 from './assets/tray-20.png';
import icon24 from './assets/tray-24.png';
import icon32 from './assets/tray-32.png';
import icon48 from './assets/tray-48.png';

/**
 * Значок лаунчера в трее (возле часов). Крестик прячет окно сюда, если включена настройка closeToTray;
 * совсем выйти можно через меню значка. У каждого окна лаунчера свой значок.
 */
const TEXT = {
  ru: {
    open: 'Открыть лаунчер',
    quit: 'Выйти',
    window: (n: number) => `окно ${n}`,
    playing: 'игра запущена',
    hint: 'Лаунчер остался здесь, возле часов. Щёлкните по дольке, чтобы открыть его, а выйти можно правой кнопкой.',
  },
  en: {
    open: 'Open launcher',
    quit: 'Quit',
    window: (n: number) => `window ${n}`,
    playing: 'game is running',
    hint: 'The launcher is still here, next to the clock. Click the slice to open it, right-click to quit.',
  },
};

let tray: Tray | null = null;
let win: BrowserWindow | null = null;
let quitting = false;
/** Окно спрятал сам игрок (крестиком), а не настройка «Скрывать лаунчер при запуске игры». */
let closedToTray = false;

const text = () => TEXT[getSettings().lang];

function trayIcon(): NativeImage {
  const img = nativeImage.createEmpty();
  // Масштабы Windows: 100, 125, 150, 200 и 300 %.
  const sizes: [number, string][] = [[1, icon16], [1.25, icon20], [1.5, icon24], [2, icon32], [3, icon48]];
  for (const [scaleFactor, dataURL] of sizes) img.addRepresentation({ scaleFactor, dataURL });
  return img;
}

export function showWindow(): void {
  if (!win || win.isDestroyed()) return;
  if (win.isMinimized()) win.restore();
  win.show();
  win.focus();
}

/** Игра закрылась: возвращаем окно, если игрок не убирал его в трей сам. */
export function showAfterGame(): void {
  if (closedToTray) updateMark();
  else showWindow();
}

/** Метка для повторного запуска с ярлыка: показать спрятанное окно, а не открывать «Окно 2». */
function updateMark(): void {
  if (closedToTray && !gameService.isRunning()) setTrayMark();
  else clearTrayMark();
}

function refresh(): void {
  if (!tray) return;
  const t = text();
  const parts: string[] = [CONFIG.demoMode ? CONFIG.clientName : CONFIG.projectName];
  if (instanceSlot() > 1) parts.push(t.window(instanceSlot()));
  if (gameService.isRunning()) parts.push(t.playing);
  tray.setToolTip(parts.join(' · '));
  tray.setContextMenu(
    Menu.buildFromTemplate([
      { label: t.open, click: showWindow },
      { type: 'separator' },
      { label: t.quit, click: quitFromTray },
    ]),
  );
}

/** Закрываем окно, а не вызываем app.quit(): если игра запущена, лаунчер дождётся её (window-all-closed). */
function quitFromTray(): void {
  quitting = true;
  win?.close();
}

/** Один раз подсказываем, куда делось окно. */
function hintOnce(): void {
  if (process.platform !== 'win32') return;
  const seen = path.join(sharedDataDir(), 'tray-hint-shown');
  if (fs.existsSync(seen)) return;
  tray?.displayBalloon({ iconType: 'none', title: 'Arbuzik Land', content: text().hint });
  try {
    fs.writeFileSync(seen, '');
  } catch (e) {
    log.warn('Не удалось запомнить подсказку трея', e);
  }
}

export function initTray(w: BrowserWindow): void {
  win = w;
  try {
    tray = new Tray(trayIcon());
  } catch (e) {
    // Без значка крестик просто закрывает лаунчер, как раньше.
    log.error('Не удалось создать значок в трее', e);
    return;
  }
  tray.on('click', showWindow);
  refresh();
  onSettingsChanged(refresh);
  gameService.subscribe(() => {
    refresh();
    updateMark();
  });

  // Выход из системы, установка обновления и app.quit() закрывают окно по-настоящему.
  app.on('before-quit', () => (quitting = true));
  app.on('activate', showWindow);
  // Лаунчер запустили ещё раз, а это окно лежит в трее.
  app.on('second-instance', () => {
    if (closedToTray && !gameService.isRunning()) showWindow();
  });

  w.on('close', (e) => {
    if (quitting || !getSettings().closeToTray) return;
    e.preventDefault();
    closedToTray = true;
    // Из полного экрана: иначе на macOS остаётся чёрный экран.
    if (w.isFullScreen()) w.setFullScreen(false);
    w.hide();
    updateMark();
    hintOnce();
  });
  w.on('show', () => {
    closedToTray = false;
    updateMark();
  });
  w.on('closed', () => {
    tray?.destroy();
    tray = null;
  });
}
