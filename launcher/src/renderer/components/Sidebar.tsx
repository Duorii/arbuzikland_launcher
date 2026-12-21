import type { Account, Profile } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n, type TKey } from '../lib/i18n';
import { IconChat, IconGear, IconHeart, IconHome, IconNews, IconStar, IconUser } from './Icons';
import { PlayerFace } from './PlayerFace';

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
  profile: Profile | null;
  onLogin: () => void;
}

export function Sidebar({ tab, onTab, account, profile, onLogin }: Props) {
  const { t } = useI18n();
  const game = profile?.game;
  const rankColor = game?.rank ? game.rankColor : account?.rankColor;
  const idx = Math.max(0, TABS.findIndex((x) => x.id === tab));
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
        <button className="btn btn--lantern btn--block" onClick={() => bridge().app.openExternal(CONFIG.donateUrl)}>
          <IconHeart />
          {t('nav.donate')}
        </button>

        {account ? (
          <button className="mini-profile" onClick={() => onTab('profile')}>
            <div className="mini-profile__avatar">
              <PlayerFace nick={account.name} skin={profile?.character?.skin} size={36} />
            </div>
            <div className="grow">
              <div className="mini-profile__name">{account.name}</div>
              <div className="mini-profile__rank" style={rankColor ? { color: rankColor } : undefined}>
                {game?.rank ?? account.rank}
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
