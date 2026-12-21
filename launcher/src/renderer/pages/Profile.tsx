import { useEffect, useRef, useState } from 'react';
import type { Account, WipeInfo, WipeVote } from '../../shared/ipc';
import { WIPE_VOTES } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { formatDate, useI18n, type TKey } from '../lib/i18n';
import { useApi } from '../lib/useApi';
import { hasWebGL, loadSkin3d, type SkinHandle } from '../lib/site3d';
import { useCountdown } from '../components/Countdown';
import { useToast } from '../components/Toast';
import { CountUp, STAT_COLOR, StatIcon, statKind } from '../components/StatIcon';
import {
  IconChart,
  IconGift,
  IconLife,
  IconLink,
  IconLock,
  IconLogout,
  IconShield,
  IconVote,
  MicrosoftLogo,
  Watermelon,
} from '../components/Icons';

/** Что можно дать персонажу в руку (предметы 16×16 из воксельного движка сайта). */
const HAND_ITEMS = ['slice', 'hoe', 'rod', 'sword', 'pickaxe', 'emerald'] as const;
type HandItem = (typeof HAND_ITEMS)[number];

/** Предмет по умолчанию — по самой сильной стороне игрока, как в кабинете на сайте. */
function defaultItem(stats: { key?: string; label: string }[] | undefined): HandItem {
  const kinds = (stats ?? []).map((s) => statKind(s.key, s.label));
  if (kinds.includes('melons')) return 'slice';
  if (kinds.includes('fish')) return 'rod';
  if (kinds.includes('kills')) return 'sword';
  if (kinds.includes('blocks')) return 'pickaxe';
  return 'slice';
}

/**
 * 3D-скин — та же сцена, что в кабинете на сайте: настоящая модель игрока Minecraft
 * (голова 8×8×8, тело 8×12×4, руки/ноги 4×12×4, второй слой скина), скин 64×64 ложится пиксель-в-пиксель
 * и остаётся чётким (без размытия), тёплый фонарь сверху, снег в луче, голова следит за курсором.
 * Крутится перетаскиванием. Без WebGL — плоский аватар.
 */
function Skin({ nick, src, slim, item }: { nick: string; src?: string; slim?: boolean; item: HandItem }) {
  const host = useRef<HTMLDivElement>(null);
  const h = useRef<SkinHandle | null>(null);
  const [failed, setFailed] = useState(() => !hasWebGL());

  useEffect(() => {
    if (failed) return;
    let alive = true;
    loadSkin3d()
      .then(() => {
        if (!alive || !host.current || !window.SKIN3D) return;
        h.current = window.SKIN3D.mount(host.current, { nick, slim, item, skinUrl: src ?? null });
      })
      .catch(() => alive && setFailed(true));
    return () => {
      alive = false;
      h.current?.destroy();
      h.current = null;
    };
    // предмет меняется отдельно, без пересоздания сцены
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [nick, src, slim, failed]);

  useEffect(() => {
    h.current?.setItem(item);
  }, [item]);

  if (failed)
    return (
      <div className="skin-stage skin-stage--flat">
        <Watermelon />
      </div>
    );
  return <div className="skin-stage" ref={host} title="Покрутите мышкой" />;
}

/** Иконка предмета — пиксель-арт из движка сайта, увеличенный без размытия. */
function ItemIcon({ name }: { name: HandItem }) {
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    let alive = true;
    void loadSkin3d()
      .then(() => {
        const c = (window.SKIN3D as unknown as { itemCanvas?: (n: string, s: number) => HTMLCanvasElement })?.itemCanvas?.(name, 2);
        if (alive && c) setUrl(c.toDataURL());
      })
      .catch(() => undefined);
    return () => {
      alive = false;
    };
  }, [name]);
  return url ? <img src={url} alt="" className="pixel" /> : <span className="item-dot" />;
}

const VOTE_KEY: Record<WipeVote, TKey> = {
  m1: 'profile.wipe.m1',
  plan: 'profile.wipe.plan',
  w1: 'profile.wipe.w1',
  w2: 'profile.wipe.w2',
  w3: 'profile.wipe.w3',
};

/** Сезон: сколько дней прошло и когда откроется голосование (половина сезона, 15 дней). */
function seasonInfo(w: WipeInfo | undefined) {
  if (!w) return null;
  const now = Date.now();
  const end = Date.parse(w.nextWipeAt);
  const start = w.seasonStartAt ? Date.parse(w.seasonStartAt) : end - 30 * 86400000;
  const opens = w.votingOpensAt ? Date.parse(w.votingOpensAt) : start + 15 * 86400000;
  const total = Math.max(1, Math.round((end - start) / 86400000));
  const day = Math.min(total, Math.max(1, Math.floor((now - start) / 86400000) + 1));
  return {
    day,
    total,
    progress: Math.min(1, Math.max(0, (now - start) / (end - start))),
    half: Math.min(1, Math.max(0, (opens - start) / (end - start))),
    daysToOpen: Math.max(0, Math.ceil((opens - now) / 86400000)),
    notYet: now < opens,
  };
}

function WipeVoteCard({ wipe, onVote, left }: { wipe: WipeInfo | undefined; onVote: (v: WipeVote) => void; left: string }) {
  const { t } = useI18n();
  const season = seasonInfo(wipe);
  const total = wipe ? WIPE_VOTES.reduce((a, k) => a + (wipe.votes[k] ?? 0), 0) : 0;
  const lead = wipe && total ? WIPE_VOTES.reduce((a, k) => ((wipe.votes[k] ?? 0) > (wipe.votes[a] ?? 0) ? k : a), 'plan' as WipeVote) : null;
  const locked = !wipe?.votingOpen;

  return (
    <section className="glass card">
      <div className="card__title">
        <IconVote />
        {t('profile.wipe')}
      </div>
      <p className="muted small" style={{ margin: '-4px 0 10px' }}>
        {t('home.wipe')}: <b>{left}</b>
      </p>
      {season && (
        <div className="season" title={t('profile.wipe.day', { d: season.day, n: season.total })}>
          <div className="season__bar">
            <i style={{ transform: `scaleX(${season.progress})` }} />
            <span className="season__half" style={{ left: `${season.half * 100}%` }} />
          </div>
          <div className="season__legend">
            <span>{t('profile.wipe.day', { d: season.day, n: season.total })}</span>
            <span>{season.notYet ? t('profile.wipe.opensIn', { d: season.daysToOpen }) : t('profile.wipe.open')}</span>
          </div>
        </div>
      )}
      <div className={`vote${locked ? ' vote--locked' : ''}`}>
        {WIPE_VOTES.map((id, i) => {
          const n = wipe?.votes[id] ?? 0;
          const share = total ? n / total : 0;
          return (
            <button
              key={id}
              className={`vote__opt vote__opt--${id}${lead === id ? ' vote__opt--lead' : ''}`}
              aria-pressed={wipe?.myVote === id}
              disabled={locked}
              onClick={() => onVote(id)}
              style={{ animationDelay: `${i * 0.05}s` }}
            >
              <div className="vote__bar" style={{ ['--p' as string]: String(share) }} />
              <span>
                {locked && <IconLock width={13} style={{ marginRight: 6, verticalAlign: -1, opacity: 0.7 }} />}
                {t(VOTE_KEY[id])}
              </span>
              <span className="muted">{Math.round(share * 100)}%</span>
            </button>
          );
        })}
        {wipe && locked && (
          <div className="hint">{season?.notYet ? t('profile.wipe.notYet', { d: season.daysToOpen }) : t('profile.wipe.closed')}</div>
        )}
      </div>
    </section>
  );
}

export function Profile({ account, onLoggedOut }: { account: Account; onLoggedOut: () => void }) {
  const { t, lang } = useI18n();
  const toast = useToast();
  const profile = useApi(() => bridge().data.profile(), [account.name]);
  const wipe = useApi(() => bridge().data.wipe(), [account.name]);
  const sessions = useApi(() => bridge().auth.sessions(), [account.name]);
  const left = useCountdown(wipe.data?.nextWipeAt);

  const [promo, setPromo] = useState('');
  const [promoMsg, setPromoMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [oldPw, setOldPw] = useState('');
  const [newPw, setNewPw] = useState('');
  const [pwMsg, setPwMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [licMsg, setLicMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  const p = profile.data;
  const [item, setItem] = useState<HandItem | null>(null);
  const hand = item ?? defaultItem(p?.stats);
  const motion = !document.documentElement.classList.contains('reduce-motion');

  const vote = async (o: WipeVote) => {
    const r = await bridge().data.voteWipe(o);
    if (r.ok && r.data) wipe.setData(r.data);
    else toast(r.error ?? t('common.error'));
  };
  const redeem = async () => {
    setBusy(true);
    const r = await bridge().data.redeemPromo(promo);
    setBusy(false);
    setPromoMsg({ ok: r.ok, text: r.ok ? r.data!.message : (r.error ?? '') });
    if (r.ok) {
      setPromo('');
      void profile.reload();
    }
  };
  const changePw = async () => {
    setBusy(true);
    const r = await bridge().auth.changePassword(oldPw, newPw);
    setBusy(false);
    setPwMsg({ ok: r.ok, text: r.ok ? t('profile.password.saved') : (r.error ?? '') });
    if (r.ok) setOldPw(''), setNewPw('');
  };
  const toggleLicence = async () => {
    const linked = p?.licence === true;
    setBusy(true);
    setLicMsg(null);
    const r = linked ? await bridge().auth.unlinkMicrosoft() : await bridge().auth.linkMicrosoft();
    setBusy(false);
    setLicMsg({ ok: r.ok, text: r.ok ? t(linked ? 'profile.licence.unlinked' : 'profile.licence.linked') : (r.error ?? t('common.error')) });
    if (r.ok) void profile.reload();
  };
  const logoutAll = async () => {
    const r = await bridge().auth.logoutAll();
    if (r.ok) onLoggedOut();
    else toast(r.error ?? t('common.error'));
  };
  const logout = async () => {
    await bridge().auth.logout();
    onLoggedOut();
  };

  return (
    <div className="page">
      <div className="page-head">
        <h1>{t('profile.title')}</h1>
        <button className="btn btn--sm" onClick={logout}>
          <IconLogout />
          {t('profile.logout')}
        </button>
      </div>

      <div className="profile">
        <aside className="skin-card glass">
          <Skin nick={account.name} src={p?.skinDataUrl} slim={p?.slimModel} item={hand} />
          <div className="hand-items" role="group" aria-label={t('profile.hand')}>
            {HAND_ITEMS.map((n) => (
              <button key={n} className="hand-item" aria-pressed={hand === n} title={t(`profile.item.${n}` as TKey)} onClick={() => setItem(n)}>
                <ItemIcon name={n} />
              </button>
            ))}
          </div>
          <div className="skin-card__name">{account.name}</div>
          <span className="rank" style={p?.rankColor ? { color: p.rankColor, background: `${p.rankColor}26` } : undefined}>
            {p?.rank ?? account.rank}
          </span>
          {p && <div className="muted small">{t('profile.since', { date: formatDate(p.createdAt, lang) })}</div>}
          <div className="balance">
            <Watermelon />
            <div className="grow">
              <div className="balance__value">{p ? p.balance.toLocaleString('ru-RU') : '…'}</div>
              <div className="muted small">{t('profile.balance')}</div>
            </div>
            <button className="btn btn--sm btn--lantern" onClick={() => bridge().app.openExternal(CONFIG.donateUrl)}>
              {t('profile.topup')}
            </button>
          </div>
        </aside>

        <div className="stack">
          {profile.error && <div className="form-error">{profile.error}</div>}

          <section className="glass card">
            <div className="card__title">
              <IconChart />
              {t('profile.stats')}
            </div>
            <div className="grid-3">
              {(p?.stats ?? Array.from({ length: 6 }, () => null)).map((s, i) => {
                if (!s) return <div key={i} className="skeleton" style={{ height: 64 }} />;
                const kind = statKind(s.key, s.label);
                return (
                  <div key={s.label} className={`stat stat--${kind}`} style={{ ['--c' as string]: STAT_COLOR[kind], animationDelay: `${i * 0.06}s` }} tabIndex={0}>
                    <span className="stat__ico">
                      <StatIcon kind={kind} />
                    </span>
                    <div>
                      <div className="stat__value">
                        <CountUp value={s.value} animate={motion} />
                      </div>
                      <div className="stat__label">{s.label}</div>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>

          <div className="grid-2">
            <WipeVoteCard wipe={wipe.data ?? undefined} left={left} onVote={vote} />

            <section className="glass card stack">
              <div className="card__title" style={{ marginBottom: 0 }}>
                <IconGift />
                {t('profile.promo')}
              </div>
              <div className="row">
                <input
                  className="input grow"
                  value={promo}
                  maxLength={64}
                  placeholder="WINTER2026"
                  onChange={(e) => setPromo(e.target.value.replace(/\s/g, ''))}
                  onKeyDown={(e) => e.key === 'Enter' && promo && redeem()}
                />
                <button className="btn btn--rind" disabled={!promo || busy} onClick={redeem}>
                  {t('profile.promo.apply')}
                </button>
              </div>
              {promoMsg && <div className={promoMsg.ok ? 'form-ok' : 'form-error'}>{promoMsg.text}</div>}

              <div className="card__title" style={{ margin: '6px 0 0' }}>
                <IconLife />
                {t('profile.support')}
              </div>
              <p className="muted small" style={{ margin: 0 }}>
                {t('profile.support.text')}
              </p>
              <button className="btn btn--sm" onClick={() => bridge().app.openExternal(CONFIG.supportUrl)}>
                {t('profile.support.btn')}
              </button>
            </section>
          </div>

          <section className="glass card">
            <div className="card__title">
              <IconLink />
              {t('profile.links')}
            </div>
            <div className="grid-3">
              {p?.links.map((l) => (
                <div key={l.id} className="list-item">
                  <span className={`dot${l.linked ? ' dot--on' : ''}`} />
                  <div className="grow">
                    <b>{l.title}</b>
                    <div className="muted small">{l.linked ? (l.handle ?? t('profile.linked')) : '—'}</div>
                  </div>
                  {!l.linked && (
                    <button className="btn btn--sm btn--ghost" onClick={() => bridge().app.openExternal(`${CONFIG.site}/cabinet#links`)}>
                      +
                    </button>
                  )}
                </div>
              ))}
            </div>
          </section>

          <section className="glass card">
            <div className="card__title">
              <IconShield />
              {t('profile.security')}
            </div>
            {p && (p.licence || CONFIG.microsoftClientId) && (
              <div className="stack" style={{ marginBottom: 18 }}>
                <div className="list-item">
                  <span className={`dot${p.licence ? ' dot--on' : ''}`} />
                  <div className="grow">
                    <b>{t('profile.licence')}</b>
                    <div className="muted small">{t(p.licence ? 'profile.licence.on' : 'profile.licence.off')}</div>
                  </div>
                  <button className={`btn btn--sm${p.licence ? ' btn--ghost' : ''}`} disabled={busy} onClick={toggleLicence}>
                    {!p.licence && <MicrosoftLogo />}
                    {t(p.licence ? 'profile.licence.unlink' : 'profile.licence.link')}
                  </button>
                </div>
                {licMsg && <div className={licMsg.ok ? 'form-ok' : 'form-error'}>{licMsg.text}</div>}
              </div>
            )}
            <div className="grid-2">
              <div className="stack">
                <b className="row">
                  <IconLock width={16} />
                  {t('profile.password')}
                </b>
                <input className="input" type="password" autoComplete="current-password" placeholder={t('profile.password.old')} value={oldPw} onChange={(e) => setOldPw(e.target.value)} />
                <input className="input" type="password" autoComplete="new-password" placeholder={t('profile.password.new')} value={newPw} aria-invalid={newPw.length > 0 && newPw.length < 8} onChange={(e) => setNewPw(e.target.value)} />
                <span className="hint">{t('auth.hint.password')}</span>
                {pwMsg && <div className={pwMsg.ok ? 'form-ok' : 'form-error'}>{pwMsg.text}</div>}
                <button className="btn btn--primary" disabled={busy || !oldPw || newPw.length < 8} onClick={changePw}>
                  {t('common.save')}
                </button>
              </div>
              <div className="stack">
                <b>{t('profile.sessions')}</b>
                <div className="list">
                  {sessions.data?.map((s) => (
                    <div key={s.id} className="list-item">
                      <span className={`dot${s.current ? ' dot--on' : ''}`} />
                      <div className="grow">
                        <div style={{ fontWeight: 700 }}>{s.device}</div>
                        <div className="muted small">
                          {s.current ? t('profile.session.current') : formatDate(s.lastSeen, lang)} · {s.ip}
                        </div>
                      </div>
                      {!s.current && (
                        <button
                          className="btn btn--sm btn--ghost"
                          onClick={async () => {
                            await bridge().auth.revokeSession(s.id);
                            void sessions.reload();
                          }}
                        >
                          {t('profile.session.end')}
                        </button>
                      )}
                    </div>
                  ))}
                </div>
                <button className="btn btn--danger" onClick={logoutAll}>
                  <IconLogout />
                  {t('profile.logoutAll')}
                </button>
              </div>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
