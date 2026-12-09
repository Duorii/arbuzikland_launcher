import type { NewsItem, NewsKind } from '../../shared/ipc';
import { formatDate, useI18n, type TKey } from '../lib/i18n';
import { Markdown } from './Markdown';
import { Modal } from './Modal';
import { NewsCover } from './NewsArt';

const kindKey: Record<NewsKind, TKey> = { news: 'news.news', update: 'news.update', event: 'news.event' };

export function excerpt(md: string, n = 140): string {
  const s = md.replace(/[#>*_`\-[\]()!]/g, '').replace(/\s+/g, ' ').trim();
  return s.length > n ? s.slice(0, n - 1) + '…' : s;
}

export function KindTag({ kind }: { kind: NewsKind }) {
  const { t } = useI18n();
  return <span className={`tag tag--${kind}`}>{t(kindKey[kind])}</span>;
}

export function NewsRow({ item, onOpen, index = 0 }: { item: NewsItem; onOpen: () => void; index?: number }) {
  const { lang } = useI18n();
  return (
    <button className="news-card glass" onClick={onOpen} style={{ animationDelay: `${0.08 + index * 0.07}s` }}>
      <div className="news-card__cover">
        <NewsCover item={item} />
      </div>
      <div className="news-card__body">
        <div className="news-meta">
          <KindTag kind={item.kind} />
          {formatDate(item.date, lang)}
        </div>
        <div className="news-card__title">{item.title}</div>
        <div className="news-card__excerpt">{excerpt(item.body, 90)}</div>
      </div>
    </button>
  );
}

export function NewsTile({ item, onOpen, index = 0 }: { item: NewsItem; onOpen: () => void; index?: number }) {
  const { lang } = useI18n();
  return (
    <button className="news-tile glass" onClick={onOpen} style={{ animationDelay: `${Math.min(index, 8) * 0.06}s` }}>
      <div className="news-tile__cover">
        <NewsCover item={item} />
      </div>
      <div className="news-tile__body">
        <div className="news-meta">
          <KindTag kind={item.kind} />
          {formatDate(item.date, lang)}
        </div>
        <div className="news-tile__title">{item.title}</div>
        <div className="news-card__excerpt">{excerpt(item.body)}</div>
      </div>
    </button>
  );
}

export function NewsModal({ item, onClose }: { item: NewsItem; onClose: () => void }) {
  const { lang } = useI18n();
  return (
    <Modal onClose={onClose}>
      <div className="news-modal__cover">
        <NewsCover item={item} />
      </div>
      <div className="news-meta" style={{ marginBottom: 10 }}>
        <KindTag kind={item.kind} />
        {formatDate(item.date, lang)}
      </div>
      <h2 style={{ fontSize: 24, marginBottom: 16, paddingRight: 40 }}>{item.title}</h2>
      <Markdown text={item.body} />
    </Modal>
  );
}
