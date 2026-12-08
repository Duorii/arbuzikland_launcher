import type { Account, UpdateState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n, type TKey } from '../lib/i18n';
import { IconChat, IconGear, IconHeart, IconHome, IconNews, IconStar, IconUser } from './Icons';

export type Tab = 'home' | 'news' | 'features' | 'profile' | 'community' | 'settings';
export const TABS: { id: Tab; label: TKey; Icon: typeof IconHome }[] = [
  { id: 'home', label: 'nav.home', Icon: IconHome },
  { id: 'news', label: 'nav.news', Icon: IconNews },
  { id: 'features', label: 'nav.features', Icon: IconStar },
  { id: 'profile', label: 'nav.profile', Icon: IconUser },
  { id: 'community', label: 'nav.community', Icon: IconChat },
  { id: 'settings', label: 'nav.settings', Icon: IconGear },
];

interface Props {
  tab: Tab;
  onTab: (t: Tab) => void;
  account: Account | null;
  onLogin: () => void;
  update: UpdateState;
}

export function Sidebar({ tab, onTab, account, onLogin, update }: Props) {
  const { t } = useI18n();
  const idx = TABS.findIndex((x) => x.id === tab);
  return (
    <aside className="sidebar">
      <nav className="nav" aria-label="Разделы">
        <div className="nav__pill" style={{ transform: `translateY(${8 + idx * 52}px)` }} />
        {TABS.map(({ id, label, Icon }) => (
          <button key={id} className="nav__item" aria-current={tab === id ? 'page' : undefined} onClick={() => onTab(id)}>
            <Icon />
            {t(label)}
          </button>
        ))}
      </nav>

      <div className="sidebar__foot">
        {update.status === 'ready' && (
          <div className="update-banner">
            {t('update.ready', { v: update.version })}
            <button className="btn btn--rind btn--sm" onClick={() => bridge().updater.install()}>
              {t('update.restart')}
            </button>
          </div>
        )}
        {update.status === 'downloading' && <div className="hint">{t('update.downloading', { p: update.percent })}</div>}

        <button className="btn btn--lantern btn--block" onClick={() => bridge().app.openExternal(CONFIG.donateUrl)}>
          <IconHeart />
          {t('nav.donate')}
        </button>

        {account ? (
          <button className="mini-profile" onClick={() => onTab('profile')}>
            <div className="mini-profile__avatar">{account.name[0]?.toUpperCase()}</div>
            <div className="grow">
              <div className="mini-profile__name">{account.name}</div>
              <div className="mini-profile__rank" style={account.rankColor ? { color: account.rankColor } : undefined}>
                {account.rank}
              </div>
            </div>
          </button>
        ) : (
          <button className="btn btn--primary btn--block" onClick={onLogin}>
            <IconUser />
            {t('nav.login')}
          </button>
        )}
      </div>
    </aside>
  );
}
