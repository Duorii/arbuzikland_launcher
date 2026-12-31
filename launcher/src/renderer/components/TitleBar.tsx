import { useEffect, useState } from 'react';
import type { WindowState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { IconClose, IconExpand, IconMin, IconShrink, Watermelon } from './Icons';

/**
 * Своя рамка окна: свернуть · полноэкранный режим (F11) · закрыть. Двойной клик по полосе — развернуть.
 * У второго и следующих окон лаунчера рядом с названием — плашка «Окно 2», чтобы не путать аккаунты.
 */
export function TitleBar({ instance = 1 }: { instance?: number }) {
  const { t } = useI18n();
  const [win, setWin] = useState<WindowState>({ maximized: false, fullscreen: false });

  useEffect(() => {
    void bridge().app.windowState().then(setWin);
    return bridge().app.onWindowState(setWin);
  }, []);

  return (
    <header className={`titlebar${win.fullscreen ? ' titlebar--fs' : ''}`} onDoubleClick={() => bridge().app.toggleMaximize()}>
      <div className="titlebar__brand">
        <Watermelon />
        {CONFIG.clientName}
        {instance > 1 && (
          <span className="titlebar__badge" title={t('win.instanceHint')}>
            {t('win.instance', { n: instance })}
          </span>
        )}
      </div>
      <div className="titlebar__spacer" />
      <button className="winbtn" aria-label={t('win.minimize')} title={t('win.minimize')} onClick={() => bridge().app.minimize()}>
        <IconMin />
      </button>
      <button
        className="winbtn winbtn--fs"
        aria-label={win.fullscreen ? t('win.exitFullscreen') : t('win.fullscreen')}
        title={`${win.fullscreen ? t('win.exitFullscreen') : t('win.fullscreen')} (F11)`}
        aria-pressed={win.fullscreen}
        onClick={() => bridge().app.toggleFullscreen()}
        onDoubleClick={(e) => e.stopPropagation()}
      >
        {win.fullscreen ? <IconShrink /> : <IconExpand />}
      </button>
      <button className="winbtn winbtn--close" aria-label={t('win.close')} title={t('win.close')} onClick={() => bridge().app.close()}>
        <IconClose />
      </button>
    </header>
  );
}
