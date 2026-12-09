import { useEffect, useRef, useState } from 'react';
import { SkinViewer, IdleAnimation } from 'skinview3d';
import type { Account, MsState, WipeVote } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { formatDate, useI18n, type TKey } from '../lib/i18n';
import { useApi } from '../lib/useApi';
import { useCountdown } from '../components/Countdown';
import { useToast } from '../components/Toast';
import {
  IconChart,
  IconGift,
  IconLife,
  IconLink,
  IconLock,
  IconLogout,
  IconShield,
  IconVote,
  Watermelon,
} from '../components/Icons';

/** Стандартный скин (Стив-подобный, нарисованный на canvas) — если у игрока нет своего. */
function fallbackSkin(): string {
  const c = document.createElement('canvas');
  c.width = c.height = 64;
  const g = c.getContext('2d')!;
  const box = (x: number, y: number, w: number, h: number, col: string) => {
    g.fillStyle = col;
    g.fillRect(x, y, w, h);
  };
  const skin = '#d8a47f', hair = '#5a3a2a', shirt = '#ff5a6e', pants = '#3a2a5c', rind = '#5fd08a';
  box(0, 0, 32, 16, hair); // голова: все грани
  box(8, 8, 8, 8, skin); // лицо
  box(8, 8, 8, 2, hair); // чёлка
  box(0, 10, 8, 6, skin), box(16, 10, 8, 6, skin), box(24, 10, 8, 6, hair); // бока и затылок
  box(9, 12, 2, 1, '#fff'), box(13, 12, 2, 1, '#fff'), box(10, 12, 1, 1, pants), box(13, 12, 1, 1, pants);
  box(11, 14, 2, 1, '#a0644e');
  box(16, 16, 24, 16, shirt); // тело
  box(16, 29, 24, 3, rind); // пояс-корка
  box(40, 16, 16, 16, skin), box(40, 16, 16, 9, shirt); // правая рука: рукав + кисть
  box(32, 48, 16, 16, skin), box(32, 48, 16, 9, shirt); // левая рука
  box(0, 16, 16, 16, pants), box(16, 48, 16, 16, pants); // ноги
  box(0, 29, 16, 3, '#2a1a2e'), box(16, 61, 16, 3, '#2a1a2e'); // ботинки
  return c.toDataURL();
}

function Skin({ src, slim }: { src?: string; slim?: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    if (!ref.current) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const v = new SkinViewer({ canvas: ref.current, width: 260, height: 340, skin: src ?? fallbackSkin(), model: slim ? 'slim' : 'default' });
    v.zoom = 0.85;
    v.fov = 40;
    v.autoRotate = !reduce;
    v.autoRotateSpeed = 0.6;
    if (!reduce) v.animation = new IdleAnimation();
    v.controls.enableZoom = false;
    return () => v.dispose();
  }, [src, slim]);
  return <canvas ref={ref} />;
}

const VOTES: { id: WipeVote; key: TKey }[] = [
  { id: 'plan', key: 'profile.wipe.plan' },
  { id: 'w1', key: 'profile.wipe.w1' },
  { id: 'w2', key: 'profile.wipe.w2' },
  { id: 'w3', key: 'profile.wipe.w3' },
];

export function Profile({
  account,
  onLoggedOut,
  ms,
  onMs,
  onMsLogout,
}: {
  account: Account;
  onLoggedOut: () => void;
  ms: MsState | null;
  onMs: () => void;
  onMsLogout: () => void;
}) {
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
  const [busy, setBusy] = useState(false);

  const p = profile.data;
  const totalVotes = wipe.data ? Object.values(wipe.data.votes).reduce((a, b) => a + b, 0) : 0;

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
          <Skin src={p?.skinDataUrl} slim={p?.slimModel} />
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
              {(p?.stats ?? Array.from({ length: 6 }, () => null)).map((s, i) =>
                s ? (
                  <div key={s.label} className="stat">
                    <div className="stat__value">{s.value}</div>
                    <div className="stat__label">{s.label}</div>
                  </div>
                ) : (
                  <div key={i} className="skeleton" style={{ height: 64 }} />
                ),
              )}
            </div>
          </section>

          <div className="grid-2">
            <section className="glass card">
              <div className="card__title">
                <IconVote />
                {t('profile.wipe')}
              </div>
              <p className="muted small" style={{ margin: '-4px 0 12px' }}>
                {t('home.wipe')}: <b>{left}</b>
              </p>
              <div className="vote">
                {VOTES.map((v) => {
                  const n = wipe.data?.votes[v.id] ?? 0;
                  const share = totalVotes ? n / totalVotes : 0;
                  return (
                    <button
                      key={v.id}
                      className="vote__opt"
                      aria-pressed={wipe.data?.myVote === v.id}
                      disabled={!wipe.data?.votingOpen}
                      onClick={() => vote(v.id)}
                    >
                      <div className="vote__bar" style={{ ['--p' as string]: String(share) }} />
                      <span>{t(v.key)}</span>
                      <span className="muted">{Math.round(share * 100)}%</span>
                    </button>
                  );
                })}
                {wipe.data && !wipe.data.votingOpen && <div className="hint">{t('profile.wipe.closed')}</div>}
              </div>
            </section>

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
              {ms && (
                <div className="list-item">
                  <span className={`dot${ms.status === 'linked' ? ' dot--on' : ''}`} />
                  <div className="grow">
                    <b>{t('ms.card')}</b>
                    <div className="muted small">{ms.status === 'linked' ? ms.name : '—'}</div>
                  </div>
                  {ms.status === 'linked' ? (
                    <button className="btn btn--sm btn--ghost" onClick={onMsLogout}>
                      {t('ms.unlink')}
                    </button>
                  ) : (
                    <button className="btn btn--sm btn--ghost" onClick={onMs}>
                      {t('ms.link')}
                    </button>
                  )}
                </div>
              )}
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
