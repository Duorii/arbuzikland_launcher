import { useState } from 'react';
import type { NewsItem, NewsKind } from '../../shared/ipc';
import { bridge } from '../lib/bridge';
import { formatDate, useI18n, type TKey } from '../lib/i18n';
import { useApi } from '../lib/useApi';
import { NewsModal, NewsTile } from '../components/News';
import { IconDoc } from '../components/Icons';

type Filter = 'all' | NewsKind;
const FILTERS: { id: Filter; key: TKey }[] = [
  { id: 'all', key: 'news.all' },
  { id: 'news', key: 'news.news' },
  { id: 'update', key: 'news.update' },
  { id: 'event', key: 'news.event' },
];

export function NewsPage() {
  const { t, lang } = useI18n();
  const news = useApi(() => bridge().data.news());
  const changelog = useApi(() => bridge().data.changelog());
  const [filter, setFilter] = useState<Filter>('all');
  const [open, setOpen] = useState<NewsItem | null>(null);
  const idx = FILTERS.findIndex((f) => f.id === filter);
  const items = (news.data ?? []).filter((n) => filter === 'all' || n.kind === filter);

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>{t('news.title')}</h1>
          <p>{t('news.subtitle')}</p>
        </div>
        <div className="segmented" role="group">
          <div className="segmented__pill" style={{ width: `calc((100% - 8px) / ${FILTERS.length})`, transform: `translateX(calc(${idx * 100}% + 4px))` }} />
          {FILTERS.map((f) => (
            <button key={f.id} aria-pressed={filter === f.id} onClick={() => setFilter(f.id)}>
              {t(f.key)}
            </button>
          ))}
        </div>
      </div>

      {news.loading && !news.data && (
        <div className="news-grid">
          {[0, 1, 2, 3].map((i) => (
            <div key={i} className="skeleton" style={{ height: 300 }} />
          ))}
        </div>
      )}
      {news.error && (
        <div className="glass card empty">
          {t('common.error')}{' '}
          <button className="btn btn--sm" onClick={news.reload}>
            {t('common.retry')}
          </button>
        </div>
      )}
      {news.data && items.length === 0 && <div className="glass card empty">{t('news.empty')}</div>}
      <div className="news-grid" key={filter}>
        {items.map((n, i) => (
          <NewsTile key={n.id} item={n} index={i} onOpen={() => setOpen(n)} />
        ))}
      </div>

      {changelog.data && changelog.data.length > 0 && (
        <section className="glass card" style={{ marginTop: 24 }}>
          <div className="card__title">
            <IconDoc />
            {t('news.changelog')}
          </div>
          <div className="stack">
            {changelog.data.map((c) => (
              <div key={c.version}>
                <div className="row">
                  <b>v{c.version}</b>
                  <span className="muted small">{formatDate(c.date, lang)}</span>
                </div>
                <ul className="md" style={{ margin: '6px 0 0', paddingLeft: 20 }}>
                  {c.changes.map((x, i) => (
                    <li key={i}>{x}</li>
                  ))}
                </ul>
              </div>
            ))}
          </div>
        </section>
      )}
      {open && <NewsModal item={open} onClose={() => setOpen(null)} />}
    </div>
  );
}
