import type { PlayState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { formatBytes, useI18n } from '../lib/i18n';
import { IconCheck, IconDownload, IconPlay, IconRefresh } from './Icons';

interface Props {
  state: PlayState;
  loggedIn: boolean;
  onPlay: () => void;
}

/** Огромная кнопка «ИГРАТЬ» со всеми состояниями. Прогресс — через transform: scaleX. */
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
      label = t('play.checking');
      cls = 'play__btn--busy';
      icon = <IconRefresh />;
      disabled = true;
      fill = true;
      break;
    case 'downloading':
      label = t('play.downloading', { p: pct });
      cls = 'play__btn--busy';
      icon = <IconDownload />;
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
      cls = 'play__btn--busy';
      disabled = true;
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
        {state.filesDone}/{state.filesTotal}
      </span>
    );
  } else if (state.phase === 'needs-update' && state.bytesTotal) {
    sub = <span>{t('play.toDownload', { size: formatBytes(state.bytesTotal) })}</span>;
  } else if (state.phase === 'ready') {
    sub = <span>{t(CONFIG.gameMode === 'vanilla' ? 'play.mode.vanilla' : 'play.verified')}</span>;
  } else if (state.phase === 'error') {
    sub = <span className="play__err">{state.message}</span>;
  }

  return (
    <div className="play">
      <button className={`play__btn ${cls}`} disabled={disabled} onClick={onPlay} aria-live="polite">
        {fill && <span className="play__fill" style={{ ['--p' as string]: String(state.progress ?? 0) }} />}
        {icon}
        <span className="play__label">{label}</span>
      </button>
      <div className="play__sub">{sub}</div>
    </div>
  );
}
