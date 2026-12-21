import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import type { UpdateState } from '../../shared/ipc';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { Watermelon } from './Icons';

/**
 * Обязательное обновление лаунчера: окно по центру без крестика, пока новая версия качается и ждёт
 * перезапуска. Если загрузка сорвалась (status: 'error'), окно исчезает — без сети лаунчер не блокируется.
 */
export function UpdateModal({ update, gameRunning }: { update: UpdateState; gameRunning: boolean }) {
  const { t } = useI18n();
  const box = useRef<HTMLDivElement>(null);
  const [installing, setInstalling] = useState(false);
  const open = update.status === 'downloading' || update.status === 'ready';

  // Всё под окном недоступно и с клавиатуры. Кнопки самого окна (титлбар) продолжают работать.
  useEffect(() => {
    if (!open) return;
    const below = document.querySelectorAll<HTMLElement>('.app__body, .modal-root:not(.modal-root--update)');
    below.forEach((el) => (el.inert = true));
    box.current?.focus();
    return () => below.forEach((el) => (el.inert = false));
  }, [open]);

  // Установщик не запустился — кнопку можно нажать ещё раз.
  useEffect(() => {
    if (!installing) return;
    const id = setTimeout(() => setInstalling(false), 15_000);
    return () => clearTimeout(id);
  }, [installing]);

  if (update.status !== 'downloading' && update.status !== 'ready') return null;
  const ready = update.status === 'ready';
  const p = ready ? 100 : Math.max(0, Math.min(100, update.percent));
  const R = 22;
  const C = 2 * Math.PI * R;
  const text = !ready ? t('update.loadingText') : gameRunning ? t('update.gameRunning') : t('update.readyText');

  return createPortal(
    <div className="modal-root modal-root--update" role="dialog" aria-modal="true" aria-labelledby="upd-title">
      <div className="modal-backdrop" />
      <div className={`upd glass${ready ? ' upd--ready' : ''}`} ref={box} tabIndex={-1}>
        <div className="upd__ring" role="progressbar" aria-valuenow={p} aria-valuemin={0} aria-valuemax={100} aria-labelledby="upd-title">
          <svg viewBox="0 0 48 48" aria-hidden="true">
            <circle className="upd__track" cx="24" cy="24" r={R} />
            <circle className="upd__bar" cx="24" cy="24" r={R} strokeDasharray={C} strokeDashoffset={C * (1 - p / 100)} />
          </svg>
          <Watermelon className="upd__melon" />
        </div>
        <h2 id="upd-title">{t('update.title')}</h2>
        <span className="upd__version">
          {update.version && `v${update.version}`}
          {!ready && ` · ${p}%`}
        </span>
        <p>{text}</p>
        {ready && (
          <button
            className="btn btn--rind btn--block"
            disabled={gameRunning || installing}
            onClick={() => {
              setInstalling(true);
              bridge().updater.install();
            }}
          >
            {installing ? t('update.installing') : t('update.restart')}
          </button>
        )}
      </div>
    </div>,
    document.body,
  );
}
