import type { NewsItem, NewsKind } from '../../shared/ipc';
import { formatDate, useI18n, type TKey } from '../lib/i18n';
import { IconNews, IconRefresh, IconSnow } from './Icons';
import { Markdown } from './Markdown';
import { Modal } from './Modal';

const kindKey: Record<NewsKind, TKey> = { news: 'news.news', update: 'news.update', event: 'news.event' };
const KindIcon = ({ kind }: { kind: NewsKind }) => (kind === 'event' ? <IconSnow /> : kind === 'update' ? <IconRefresh /> : <IconNews />);

export function excerpt(md: string, n = 140): string {
  const s = md.replace(/[#>*_`\-[\]()!]/g, '').replace(/\s+/g, ' ').trim();
  return s.length > n ? s.slice(0, n - 1) + '…' : s;
}

export function KindTag({ kind }: { kind: NewsKind }) {
  const { t } = useI18n();
  return <span className={`tag tag--${kind}`}>{t(kindKey[kind])}</span>;
}

export function NewsRow({ item, onOpen }: { item: NewsItem; onOpen: () => void }) {
  const { lang } = useI18n();
  return (
    <button className="news-card glass" onClick={onOpen}>
      <div className="news-card__cover">{item.cover ? <img src={item.cover} alt="" /> : <KindIcon kind={item.kind} />}</div>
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

export function NewsTile({ item, onOpen }: { item: NewsItem; onOpen: () => void }) {
  const { lang } = useI18n();
  return (
    <button className="news-tile glass" onClick={onOpen}>
      <div className="news-tile__cover">{item.cover ? <img src={item.cover} alt="" /> : <KindIcon kind={item.kind} />}</div>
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
      {item.cover && <img src={item.cover} alt="" style={{ width: '100%', borderRadius: 20, marginBottom: 18 }} />}
      <div className="news-meta" style={{ marginBottom: 10 }}>
        <KindTag kind={item.kind} />
        {formatDate(item.date, lang)}
      </div>
      <h2 style={{ fontSize: 24, marginBottom: 16, paddingRight: 40 }}>{item.title}</h2>
      <Markdown text={item.body} />
    </Modal>
  );
}
