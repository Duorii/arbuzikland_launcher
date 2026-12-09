import type { PlayState } from '../../shared/ipc';
import { formatBytes, useI18n } from '../lib/i18n';
import { IconCheck, IconDownload, IconPlay, IconRefresh, Watermelon } from './Icons';

interface Props {
  state: PlayState;
  loggedIn: boolean;
  onPlay: () => void;
}

const STEPS = ['checking', 'downloading', 'launching'] as const;

/**
 * Огромная кнопка «ИГРАТЬ» со всеми состояниями.
 * Во время проверки и загрузки кнопка превращается в «арбузную» полосу: мякоть заполняется
 * (transform: scaleX), по ней бегут блики и косые полоски, сбоку крутится арбуз, ниже — шаги
 * «Проверка → Загрузка → Запуск» и скорость. Всё на transform/opacity — без рывков.
 */
export function PlayButton({ state, loggedIn, onPlay }: Props) {
  const { t } = useI18n();
  const pct = Math.round((state.progress ?? 0) * 100);

  let label: string;
  let cls = '';
  let icon = <IconPlay />;
  let disabled = false;
  let fill = false;

  switch (state.phase) {
    case 'checking':
      label = state.message === 'final' ? t('play.verifying') : t('play.checking');
      cls = 'play__btn--busy';
      icon = <Watermelon className="play__melon" />;
      disabled = true;
      fill = true;
      break;
    case 'downloading':
      label = t('play.step.downloading');
      cls = 'play__btn--busy';
      icon = <Watermelon className="play__melon" />;
      disabled = true;
      fill = true;
      break;
    case 'needs-update':
      label = t('play.update');
      cls = 'play__btn--update';
      icon = <IconDownload />;
      break;
    case 'launching':
      label = t('play.launching');
      cls = 'play__btn--busy play__btn--launching';
      icon = <Watermelon className="play__melon" />;
      disabled = true;
      fill = true;
      break;
    case 'running':
      label = t('play.running');
      cls = 'play__btn--running';
      icon = <IconCheck />;
      disabled = true;
      break;
    case 'error':
      label = t('play.retry');
      cls = 'play__btn--error';
      icon = <IconRefresh />;
      break;
    default:
      label = loggedIn ? t('play.play') : t('play.login');
  }

  const busy = state.phase === 'checking' || state.phase === 'downloading' || state.phase === 'launching';
  const stepIdx = STEPS.indexOf(state.phase as (typeof STEPS)[number]);
  const progress = state.phase === 'launching' ? 1 : (state.progress ?? 0);

  let sub: React.ReactNode = null;
  if (state.phase === 'downloading' && state.bytesTotal) {
    sub = (
      <>
        <span>{t('play.speed', { speed: formatBytes(state.speedBps ?? 0), done: formatBytes(state.bytesDone ?? 0), total: formatBytes(state.bytesTotal) })}</span>
        <span>
          {state.filesDone}/{state.filesTotal}
        </span>
      </>
    );
  } else if (state.phase === 'checking' && state.filesTotal) {
    sub = (
      <span>
        {t('play.files')} {state.filesDone}/{state.filesTotal}
      </span>
    );
  } else if ((state.phase === 'launching' || state.phase === 'running') && state.message) {
    sub = <span>{t('play.server', { s: state.message })}</span>;
  } else if (state.phase === 'needs-update' && state.bytesTotal) {
    sub = <span>{t('play.toDownload', { size: formatBytes(state.bytesTotal) })}</span>;
  } else if (state.phase === 'ready') {
    sub = <span>{t('play.verified')}</span>;
  } else if (state.phase === 'error') {
    sub = <span className="play__err">{state.message}</span>;
  }

  return (
    <div className={`play${busy ? ' play--busy' : ''}`}>
      <button className={`play__btn ${cls}`} disabled={disabled} onClick={onPlay} aria-live="polite">
        {fill && (
          <span className="play__fill" style={{ ['--p' as string]: String(progress) }}>
            <span className="play__stripes" />
          </span>
        )}
        {icon}
        <span className="play__label">{label}</span>
        {(state.phase === 'downloading' || state.phase === 'checking') && <span className="play__pct">{pct}%</span>}
      </button>
      {busy && (
        <ol className="play__steps" aria-hidden="true">
          {STEPS.map((s, i) => (
            <li key={s} className={i < stepIdx ? 'done' : i === stepIdx ? 'now' : ''}>
              <span className="play__dot">{i < stepIdx ? <IconCheck /> : i + 1}</span>
              {t(`play.step.${s}`)}
            </li>
          ))}
        </ol>
      )}
      <div className="play__sub">{sub}</div>
    </div>
  );
}
