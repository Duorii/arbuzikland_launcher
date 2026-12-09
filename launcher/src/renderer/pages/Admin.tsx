import { useEffect, useState } from 'react';
import type { NewsArt, NewsItem, NewsKind, Settings, WipeInfo } from '../../shared/ipc';
import { NEWS_ARTS, SERVER_ADDRESS_RE } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useApi } from '../lib/useApi';
import { useToast } from '../components/Toast';
import { NewsCover } from '../components/NewsArt';
import { IconCalendar, IconCrown, IconGift, IconMegaphone, IconServer } from '../components/Icons';

/**
 * Админ-режим. Вкладку видят только игроки, которым бэкенд вернул admin: true (ник в ADMIN_NAMES).
 * Каждое действие уходит на сервер с токеном игрока, и сервер снова проверяет права —
 * подправленный лаунчер без нужного ника получит «Нет прав администратора».
 * Тексты только на русском: админка — для команды проекта.
 */

const MAIN = `${CONFIG.server.host}:${CONFIG.server.port}`;
const LOCAL = 'localhost:25565';

const ART_LABEL: Record<NewsArt, string> = {
  winter: '❄️ Зима и праздники',
  update: '⚙️ Обновление',
  wipe: '⏳ Вайп и сезон',
  vote: '🗳️ Голосование',
  fishing: '🎣 Рыбалка',
  farm: '🍉 Арбузная ферма',
  event: '🎆 Ивент',
  build: '🧱 Стройка',
  news: '📰 Просто новость',
};

/** ISO → значение для <input type="datetime-local"> в местном времени. */
const toLocal = (iso?: string) => {
  if (!iso) return '';
  const d = new Date(iso);
  const off = d.getTimezoneOffset() * 60000;
  return new Date(d.getTime() - off).toISOString().slice(0, 16);
};
const fromLocal = (v: string) => (v ? new Date(v).toISOString() : undefined);

function ServerCard({ settings, onChange }: { settings: Settings; onChange: (p: Partial<Settings>) => void }) {
  const current = settings.serverAddress || '';
  const mode = !current ? 'main' : current === LOCAL || current === 'localhost' ? 'local' : 'custom';
  const [custom, setCustom] = useState(mode === 'custom' ? current : '');
  const valid = SERVER_ADDRESS_RE.test(custom.trim());

  return (
    <section className="glass card admin-card">
      <div className="card__title">
        <IconServer />
        Куда подключаться по кнопке «Играть»
      </div>
      <div className="radio-list">
        <label className="radio">
          <input type="radio" name="srv" checked={mode === 'main'} onChange={() => onChange({ serverAddress: '' })} />
          <span>
            <b>Основной сервер</b>
            <small>{MAIN} — как у всех игроков</small>
          </span>
        </label>
        <label className="radio">
          <input type="radio" name="srv" checked={mode === 'local'} onChange={() => onChange({ serverAddress: LOCAL })} />
          <span>
            <b>Мой компьютер (localhost)</b>
            <small>{LOCAL} — тестовый сервер, запущенный у вас</small>
          </span>
        </label>
        <label className="radio">
          <input type="radio" name="srv" checked={mode === 'custom'} onChange={() => valid && onChange({ serverAddress: custom.trim() })} />
          <span className="grow">
            <b>Свой адрес</b>
            <span className="row" style={{ marginTop: 6 }}>
              <input className="input grow" placeholder="test.arbuzikland.fun:25566" value={custom} aria-invalid={!!custom && !valid} onChange={(e) => setCustom(e.target.value)} />
              <button className="btn btn--sm" disabled={!valid} onClick={() => onChange({ serverAddress: custom.trim() })}>
                Сохранить
              </button>
            </span>
          </span>
        </label>
      </div>
      <p className="hint" style={{ marginTop: 10 }}>
        Сейчас: <b>{current || MAIN}</b>. Свой адрес работает только у админов — обычные игроки всегда идут на основной сервер.
        Для localhost на тестовом Paper выставьте <code>online-mode=false</code> или запустите его с тем же authlib-injector, что и основной.
      </p>
    </section>
  );
}

function NewsCard() {
  const toast = useToast();
  const [kind, setKind] = useState<NewsKind>('event');
  const [art, setArt] = useState<NewsArt>('winter');
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [cover, setCover] = useState('');
  const [busy, setBusy] = useState(false);
  const preview: NewsItem = { id: 'preview', kind, art, title: title || 'Заголовок новости', body, date: new Date().toISOString(), cover: cover.startsWith('https://') ? cover : undefined };

  const publish = async () => {
    setBusy(true);
    const r = await bridge().admin.news({ kind, art, title: title.trim(), body: body.trim(), cover: cover.trim() || undefined });
    setBusy(false);
    if (r.ok) {
      toast('Новость опубликована 🍉');
      setTitle('');
      setBody('');
      setCover('');
    } else toast(r.error ?? 'Ошибка');
  };

  return (
    <section className="glass card admin-card">
      <div className="card__title">
        <IconMegaphone />
        Новость с живой картинкой
      </div>
      <div className="admin-news">
        <div className="stack">
          <div className="row">
            <select className="select" value={kind} onChange={(e) => setKind(e.target.value as NewsKind)}>
              <option value="news">Новость</option>
              <option value="update">Обновление</option>
              <option value="event">Ивент</option>
            </select>
            <select className="select grow" value={art} onChange={(e) => setArt(e.target.value as NewsArt)}>
              {NEWS_ARTS.map((a) => (
                <option key={a} value={a}>
                  {ART_LABEL[a]}
                </option>
              ))}
            </select>
          </div>
          <input className="input" placeholder="Заголовок" maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} />
          <textarea className="input textarea" placeholder="Текст (Markdown: **жирный**, списки через «- »)" rows={5} value={body} onChange={(e) => setBody(e.target.value)} />
          <input className="input" placeholder="Своя обложка (необязательно): https://…/cover.webp или .mp4" value={cover} onChange={(e) => setCover(e.target.value)} />
          <span className="hint">Своя обложка — только с arbuzikland.fun и его поддоменов (https). Без неё — анимированная сценка по теме.</span>
          <button className="btn btn--primary" disabled={busy || !title.trim() || !body.trim()} onClick={publish}>
            <IconMegaphone />
            Опубликовать
          </button>
        </div>
        <div className="admin-news__preview news-tile glass" aria-label="Предпросмотр">
          <div className="news-tile__cover">
            <NewsCover item={preview} />
          </div>
          <div className="news-tile__body">
            <div className="news-tile__title">{preview.title}</div>
          </div>
        </div>
      </div>
    </section>
  );
}

function WipeCard() {
  const toast = useToast();
  const wipe = useApi(() => bridge().data.wipe(), []);
  const [start, setStart] = useState('');
  const [next, setNext] = useState('');
  const [open, setOpen] = useState(true);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!wipe.data) return;
    setStart(toLocal(wipe.data.seasonStartAt));
    setNext(toLocal(wipe.data.nextWipeAt));
  }, [wipe.data]);

  const save = async (extra: { resetVotes?: boolean; newSeason?: boolean } = {}) => {
    setBusy(true);
    const now = new Date();
    const r = await bridge().admin.wipe(
      extra.newSeason
        ? { seasonStartAt: now.toISOString(), nextWipeAt: new Date(now.getTime() + 30 * 86400000).toISOString(), votingOpen: true, resetVotes: true }
        : { seasonStartAt: fromLocal(start), nextWipeAt: fromLocal(next), votingOpen: open, resetVotes: extra.resetVotes },
    );
    setBusy(false);
    if (r.ok && r.data) {
      wipe.setData(r.data as WipeInfo);
      toast('Сохранено');
    } else toast(r.error ?? 'Ошибка');
  };

  const total = wipe.data ? Object.values(wipe.data.votes).reduce((a, b) => a + b, 0) : 0;

  return (
    <section className="glass card admin-card">
      <div className="card__title">
        <IconCalendar />
        Сезон и вайп
      </div>
      <div className="grid-2">
        <label className="field">
          <span>Начало сезона</span>
          <input className="input" type="datetime-local" value={start} onChange={(e) => setStart(e.target.value)} />
        </label>
        <label className="field">
          <span>Вайп</span>
          <input className="input" type="datetime-local" value={next} onChange={(e) => setNext(e.target.value)} />
        </label>
      </div>
      <label className="setting" style={{ marginTop: 6 }}>
        <span className="setting__label">Голосование разрешено (откроется само через 15 дней от начала)</span>
        <button className="toggle" role="switch" aria-checked={open} onClick={() => setOpen(!open)} />
      </label>
      <p className="hint">
        Голосов: <b>{total}</b>
        {wipe.data?.votingOpensAt && <> · голосование с {new Date(wipe.data.votingOpensAt).toLocaleString('ru-RU', { day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' })}</>}
        {wipe.data && <> · сейчас {wipe.data.votingOpen ? 'открыто' : 'закрыто'}</>}
      </p>
      <div className="row row--wrap">
        <button className="btn btn--primary" disabled={busy} onClick={() => save()}>
          Сохранить
        </button>
        <button className="btn" disabled={busy} onClick={() => save({ resetVotes: true })}>
          Сбросить голоса
        </button>
        <button className="btn btn--rind" disabled={busy} onClick={() => save({ newSeason: true })}>
          Новый сезон с сегодня (30 дней)
        </button>
      </div>
    </section>
  );
}

function PromoCard() {
  const toast = useToast();
  const [code, setCode] = useState('');
  const [reward, setReward] = useState(100);
  const [uses, setUses] = useState(50);
  const [busy, setBusy] = useState(false);
  const create = async () => {
    setBusy(true);
    const r = await bridge().admin.promo({ code: code.trim(), reward, maxUses: uses });
    setBusy(false);
    if (r.ok) {
      toast(`Промокод ${code} создан`);
      setCode('');
    } else toast(r.error ?? 'Ошибка');
  };
  return (
    <section className="glass card admin-card">
      <div className="card__title">
        <IconGift />
        Промокод
      </div>
      <div className="row row--wrap">
        <input className="input grow" style={{ minWidth: 150 }} placeholder="SNOW2027" value={code} maxLength={64} onChange={(e) => setCode(e.target.value.replace(/\s/g, ''))} />
        <label className="field field--inline">
          <span>🍉</span>
          <input className="input" type="number" min={1} max={1000000} value={reward} onChange={(e) => setReward(Number(e.target.value))} style={{ width: 110 }} />
        </label>
        <label className="field field--inline">
          <span>раз</span>
          <input className="input" type="number" min={1} max={100000} value={uses} onChange={(e) => setUses(Number(e.target.value))} style={{ width: 100 }} />
        </label>
        <button className="btn btn--rind" disabled={busy || code.length < 3} onClick={create}>
          Создать
        </button>
      </div>
    </section>
  );
}

export function Admin({ settings, onChange }: { settings: Settings; onChange: (p: Partial<Settings>) => void }) {
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1 className="row">
            <IconCrown className="admin-crown" />
            Админ-режим
          </h1>
          <p>Видно только администраторам. Права проверяет сервер при каждом действии.</p>
        </div>
      </div>
      <div className="admin-grid">
        <ServerCard settings={settings} onChange={onChange} />
        <WipeCard />
        <NewsCard />
        <PromoCard />
      </div>
    </div>
  );
}
