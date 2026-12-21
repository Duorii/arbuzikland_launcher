import type { Account, Profile, UpdateState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n, type TKey } from '../lib/i18n';
import { IconChat, IconCrown, IconGear, IconHeart, IconHome, IconNews, IconStar, IconUser, Watermelon } from './Icons';
import { PlayerFace } from './PlayerFace';

export type Tab = 'home' | 'news' | 'features' | 'profile' | 'community' | 'settings' | 'admin';
export const TABS: { id: Tab; label: TKey; Icon: typeof IconHome }[] = [
  { id: 'home', label: 'nav.home', Icon: IconHome },
  { id: 'news', label: 'nav.news', Icon: IconNews },
  { id: 'features', label: 'nav.features', Icon: IconStar },
  { id: 'profile', label: 'nav.profile', Icon: IconUser },
  { id: 'community', label: 'nav.community', Icon: IconChat },
  { id: 'settings', label: 'nav.settings', Icon: IconGear },
];
/** Вкладка админки видна только тем, кому бэкенд выдал admin: true. */
const ADMIN_TAB = { id: 'admin' as Tab, label: 'nav.admin' as TKey, Icon: IconCrown };

interface Props {
  tab: Tab;
  onTab: (t: Tab) => void;
  account: Account | null;
  profile: Profile | null;
  onLogin: () => void;
  update: UpdateState;
}

/** Карточка обновления лаунчера: кольцо прогресса с арбузом внутри, затем — «перезапустить». */
function UpdateCard({ update }: { update: UpdateState }) {
  const { t } = useI18n();
  if (update.status !== 'downloading' && update.status !== 'ready') return null;
  const ready = update.status === 'ready';
  const p = ready ? 100 : Math.max(0, Math.min(100, update.percent));
  const R = 19;
  const C = 2 * Math.PI * R;
  return (
    <div className={`upd${ready ? ' upd--ready' : ''}`} role="status" aria-live="polite">
      <div className="upd__ring">
        <svg viewBox="0 0 48 48" aria-hidden="true">
          <circle className="upd__track" cx="24" cy="24" r={R} />
          <circle className="upd__bar" cx="24" cy="24" r={R} strokeDasharray={C} strokeDashoffset={C * (1 - p / 100)} />
        </svg>
        <Watermelon className="upd__melon" />
      </div>
      <div className="upd__text">
        <b>{ready ? t('update.ready', { v: update.version }) : t('update.downloading', { p })}</b>
        <span>{ready ? t('update.readyHint') : update.version ? `v${update.version}` : '…'}</span>
      </div>
      {ready && (
        <button className="btn btn--rind btn--sm btn--block upd__btn" onClick={() => bridge().updater.install()}>
          {t('update.restart')}
        </button>
      )}
    </div>
  );
}

export function Sidebar({ tab, onTab, account, profile, onLogin, update }: Props) {
  const { t } = useI18n();
  const game = profile?.game;
  const rankColor = game?.rank ? game.rankColor : account?.rankColor;
  const tabs = account?.admin ? [...TABS, ADMIN_TAB] : TABS;
  const idx = Math.max(0, tabs.findIndex((x) => x.id === tab));
  return (
    <aside className="sidebar">
      <nav className="nav" aria-label="Разделы">
        <div className="nav__pill" style={{ transform: `translateY(${8 + idx * 52}px)` }} />
        {tabs.map(({ id, label, Icon }) => (
          <button key={id} className={`nav__item${id === 'admin' ? ' nav__item--admin' : ''}`} aria-current={tab === id ? 'page' : undefined} onClick={() => onTab(id)}>
            <Icon />
            {t(label)}
          </button>
        ))}
      </nav>

      <div className="sidebar__foot">
        <UpdateCard update={update} />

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
