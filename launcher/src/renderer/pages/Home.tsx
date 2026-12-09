import { useState } from 'react';
import type { Account, NewsItem, PlayState } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { useApi } from '../lib/useApi';
import { useCountdown } from '../components/Countdown';
import { Watermelon } from '../components/Icons';
import { StatIcon } from '../components/StatIcon';
import { NewsModal, NewsRow } from '../components/News';
import { PlayButton } from '../components/PlayButton';

interface Props {
  account: Account | null;
  play: PlayState;
  onPlay: () => void;
  onAllNews: () => void;
}

/** Текст с <b>…</b> из словаря → React-элементы (без innerHTML). */
function Rich({ text }: { text: string }) {
  return <>{text.split(/(<b>.*?<\/b>)/g).map((p, i) => (p.startsWith('<b>') ? <b key={i}>{p.slice(3, -4)}</b> : p))}</>;
}

export function Home({ account, play, onPlay, onAllNews }: Props) {
  const { t } = useI18n();
  const status = useApi(() => bridge().data.status(), [], 30_000);
  const wipe = useApi(() => bridge().data.wipe(), [account?.name], 5 * 60_000);
  const news = useApi(() => bridge().data.news(), [], 10 * 60_000);
  const left = useCountdown(wipe.data?.nextWipeAt);
  const [open, setOpen] = useState<NewsItem | null>(null);
  const online = status.data?.online ?? false;

  return (
    <div className="page">
      <div className="home">
        <section className="home__hero">
          <div className="logo">
            <Watermelon />
            <div className="logo__text">
              Arbuzik
              <span>Land</span>
            </div>
          </div>
          <p className="home__tagline">
            <Rich text={t('home.tagline', { mc: CONFIG.minecraftVersion, since: CONFIG.since })} />
          </p>

          <PlayButton state={play} loggedIn={!!account} onPlay={onPlay} />

          <div className="home__meta">
            <div className="chip chip--online" title={online ? `${status.data?.players}/${status.data?.max}` : undefined}>
              <div className={`orb${online ? '' : ' orb--off'}`}>
                <div className="orb__cap" />
                <div className="orb__ball">{online ? status.data?.players : '–'}</div>
              </div>
              <div>
                <div className="chip__value">{online ? `${status.data?.players} / ${status.data?.max}` : '—'}</div>
                <div className="chip__label">{online ? t('home.online') : t('home.offline')}</div>
              </div>
            </div>
            <div className="chip chip--timer stat--playtime" tabIndex={0}>
              <div className="timer-ico">
                <StatIcon kind="playtime" />
              </div>
              <div>
                <div className="chip__value">{left}</div>
                <div className="chip__label">{t('home.wipe')}</div>
              </div>
            </div>
          </div>
        </section>

        <aside className="home__news">
          <div className="home__news-head">
            <span className="eyebrow">{t('home.latest')}</span>
            <button className="btn btn--ghost btn--sm" onClick={onAllNews}>
              {t('home.all')} →
            </button>
          </div>
          {news.loading && !news.data && [0, 1, 2].map((i) => <div key={i} className="skeleton" style={{ height: 114 }} />)}
          {news.error && !news.data && <div className="glass card--md muted">{t('common.error')}</div>}
          {news.data?.slice(0, 3).map((n, i) => <NewsRow key={n.id} item={n} index={i} onOpen={() => setOpen(n)} />)}
        </aside>
      </div>
      {open && <NewsModal item={open} onClose={() => setOpen(null)} />}
    </div>
  );
}
