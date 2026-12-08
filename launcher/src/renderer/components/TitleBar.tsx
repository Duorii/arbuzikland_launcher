import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { IconClose, IconMin, Watermelon } from './Icons';

export function TitleBar({ demo }: { demo: boolean }) {
  const { t } = useI18n();
  return (
    <header className="titlebar" onDoubleClick={() => bridge().app.toggleMaximize()}>
      <div className="titlebar__brand">
        <Watermelon />
        Arbuzik Land Client
      </div>
      {demo && <span className="titlebar__badge">{t('common.demo')}</span>}
      <div className="titlebar__spacer" />
      <button className="winbtn" aria-label="Свернуть" onClick={() => bridge().app.minimize()}>
        <IconMin />
      </button>
      <button className="winbtn winbtn--close" aria-label="Закрыть" onClick={() => bridge().app.close()}>
        <IconClose />
      </button>
    </header>
  );
}
