import { useState } from 'react';
import type { Account, GameStat, Profile as ProfileData, WipeInfo, WipeVote } from '../../shared/ipc';
import { WIPE_VOTES } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { formatDate, formatMoment, useI18n, type TKey } from '../lib/i18n';
import { RANK_BADGE } from '../lib/modArt';
import { useApi, type Api } from '../lib/useApi';
import { useCountdown } from '../components/Countdown';
import { useToast } from '../components/Toast';
import { PlayerStage } from '../components/PlayerStage';
import { CountUp, STAT_COLOR, StatIcon, type StatKind } from '../components/StatIcon';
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
} from '../components/Icons';

type StatText = { kind: StatKind; label: TKey; value: string };

/** Те же двенадцать счётчиков и подписи, что в Esc → «Статистика». */
function statTiles(s: Record<GameStat, number> | undefined, t: (k: TKey, v?: Record<string, string | number>) => string): StatText[] {
  const v = (k: GameStat) => s?.[k] ?? 0;
  const num = (n: number) => n.toLocaleString('ru-RU');
  const minutes = Math.floor(v('playtime') / 1200);
  const [d, h, m] = [Math.floor(minutes / 1440), Math.floor(minutes / 60) % 24, minutes % 60];
  const time = d ? t('stat.time.days', { d, h }) : h ? t('stat.time.hours', { h, m }) : t('stat.time.minutes', { m });
  const metres = v('distance') / 100;
  const way = metres >= 1000 ? t('stat.km', { n: (metres / 1000).toLocaleString('ru-RU', { maximumFractionDigits: 1 }) }) : t('stat.m', { n: Math.round(metres) });
  const hearts = (k: GameStat) => t('stat.hearts', { n: num(Math.round(v(k) / 20)) });
  return [
    { kind: 'playtime', label: 'stat.playtime', value: time },
    { kind: 'distance', label: 'stat.distance', value: way },
    { kind: 'jumps', label: 'stat.jumps', value: num(v('jumps')) },
    { kind: 'deaths', label: 'stat.deaths', value: num(v('deaths')) },
    { kind: 'kills', label: 'stat.mobKills', value: num(v('mobKills')) },
    { kind: 'pvp', label: 'stat.playerKills', value: num(v('playerKills')) },
    { kind: 'blocks', label: 'stat.mined', value: num(v('mined')) },
    { kind: 'crafted', label: 'stat.crafted', value: num(v('crafted')) },
    { kind: 'dealt', label: 'stat.damageDealt', value: hearts('damageDealt') },
    { kind: 'taken', label: 'stat.damageTaken', value: hearts('damageTaken') },
    { kind: 'fish', label: 'stat.fish', value: num(v('fish')) },
    { kind: 'trades', label: 'stat.trades', value: num(v('trades')) },
  ];
}

function RankBadge({ rank, color, icon }: { rank: string; color?: string; icon?: string }) {
  const badge = icon && RANK_BADGE[icon];
  if (badge) return <img className="rank-badge pixel" src={badge} alt={rank} title={rank} />;
  return (
    <span className="rank" style={color ? { color, background: `${color}26` } : undefined}>
      {rank}
    </span>
  );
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

export function Profile({ account, profile, onLoggedOut }: { account: Account; profile: Api<ProfileData>; onLoggedOut: () => void }) {
  const { t, lang } = useI18n();
  const toast = useToast();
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
  const game = p?.game;
  const money = (n: number | undefined) => (n === undefined ? '…' : Math.floor(n).toLocaleString('ru-RU'));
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
          <PlayerStage nick={account.name} look={p?.character} ready={!!p || !!profile.error} />
          <div className="skin-card__name">{account.name}</div>
          <RankBadge rank={game?.rank ?? account.rank} color={game ? game.rankColor : account.rankColor} icon={game?.rankIcon} />
          {game && (
            <div className="muted small skin-card__state">
              <span className={`dot${game.online ? ' dot--on' : ''}`} />
              {game.online ? t('profile.online') : game.updatedAt ? t('profile.lastSeen', { date: formatMoment(game.updatedAt, lang) }) : t('profile.neverPlayed')}
            </div>
          )}
          <div className="balance">
            <div className="balance__row">
              <span className="muted small">{t('profile.coins')}</span>
              <b className="balance__value">{money(game?.coins)}</b>
            </div>
            <div className="balance__row">
              <span className="muted small">{t('profile.slices')}</span>
              <b className="balance__value">{money(game?.slices)}</b>
            </div>
            <button className="btn btn--sm btn--lantern btn--block" onClick={() => bridge().app.openExternal(CONFIG.donateUrl)}>
              {t('profile.topup')}
            </button>
          </div>
          {p && (
            <div className="muted small skin-card__foot">
              {game?.claims !== undefined && <div>{t('profile.claims', { n: game.claims })}</div>}
              {t('profile.since', { date: formatDate(p.createdAt, lang) })}
            </div>
          )}
        </aside>

        <div className="stack">
          {profile.error && <div className="form-error">{profile.error}</div>}

          <section className="glass card">
            <div className="card__title">
              <IconChart />
              {t('profile.stats')}
            </div>
            <div className="grid-3">
              {!p && !profile.error
                ? Array.from({ length: 12 }, (_, i) => <div key={i} className="skeleton" style={{ height: 64 }} />)
                : statTiles(game?.stats, t).map((s, i) => (
                    <div key={s.kind} className={`stat stat--${s.kind}`} style={{ ['--c' as string]: STAT_COLOR[s.kind], animationDelay: `${i * 0.04}s` }} tabIndex={0}>
                      <span className="stat__ico">
                        <StatIcon kind={s.kind} />
                      </span>
                      <div>
                        <div className="stat__value">
                          <CountUp value={s.value} animate={motion} />
                        </div>
                        <div className="stat__label">{t(s.label)}</div>
                      </div>
                    </div>
                  ))}
            </div>
            {p && !game?.updatedAt && <div className="hint stats-hint">{t('profile.stats.empty')}</div>}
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

          {!!p?.links.length && (
            <section className="glass card">
              <div className="card__title">
                <IconLink />
                {t('profile.links')}
              </div>
              <div className="grid-3">
                {p.links.map((l) => (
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
          )}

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
