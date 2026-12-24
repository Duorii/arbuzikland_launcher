import { useEffect, useRef, useState } from 'react';
import type { Account, Profile, SavedAccountInfo } from '../../shared/ipc';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { IconCheck, IconChevrons, IconClose, IconPlus, IconUser } from './Icons';
import { PlayerFace } from './PlayerFace';
import { useToast } from './Toast';

interface Props {
  account: Account | null;
  profile: Profile | null;
  saved: SavedAccountInfo[];
  open: boolean;
  onOpen: () => void;
  onClose: () => void;
  onEnter: (a: Account) => void;
  /** Открыть окно входа; пустой ник — новый аккаунт. */
  onSignIn: (nick: string) => void;
  onRemoved: (name: string) => void;
}

/** Карточка аккаунта внизу панели и меню над ней: переключить, добавить, убрать. */
export function AccountMenu({ account, profile, saved, open, onOpen, onClose, onEnter, onSignIn, onRemoved }: Props) {
  const { t } = useI18n();
  const toast = useToast();
  const root = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const [busy, setBusy] = useState<string | null>(null);
  const [asking, setAsking] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const close = useRef(onClose);
  close.current = onClose;
  useEffect(() => {
    if (!open) return;
    setAsking(null);
    setError(null);
    const away = (e: PointerEvent) => !root.current?.contains(e.target as Node) && close.current();
    const esc = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return;
      close.current();
      trigger.current?.focus();
    };
    // click кнопки «Играть» сам открывает меню, поэтому закрываем по нажатию, а не по отпусканию.
    window.addEventListener('pointerdown', away);
    window.addEventListener('keydown', esc);
    return () => {
      window.removeEventListener('pointerdown', away);
      window.removeEventListener('keydown', esc);
    };
  }, [open]);

  const pick = async (a: SavedAccountInfo) => {
    if (a.name === account?.name) return onClose();
    if (a.expired) return onSignIn(a.name);
    setError(null);
    setBusy(a.name);
    const r = await bridge().auth.switchTo(a.name);
    setBusy(null);
    if (r.ok && r.account) {
      onEnter(r.account);
      toast(t('acc.switched', { name: r.account.name }));
    } else if (r.expired) onSignIn(a.name);
    else setError(r.error ?? t('common.error'));
  };

  const remove = async (name: string) => {
    setBusy(name);
    await bridge().auth.remove(name);
    setBusy(null);
    setAsking(null);
    onRemoved(name);
    if (saved.length === 1) onClose();
  };

  if (!account && !saved.length) {
    return (
      <button className="btn btn--primary btn--block" onClick={() => onSignIn('')}>
        <IconUser />
        {t('nav.login')}
      </button>
    );
  }

  const game = profile?.game;
  const rankColor = game?.rank ? game.rankColor : account?.rankColor;
  const skinOf = (name: string) => (name === account?.name && profile?.character?.skin) || saved.find((s) => s.name === name)?.skin;

  return (
    <div className="accounts" ref={root}>
      {open && (
        <div className="accounts__menu" role="group" aria-label={t('acc.title')}>
          <div className="accounts__title">{t('acc.title')}</div>
          <div className="accounts__list">
            {saved.map((a) =>
              asking === a.name ? (
                <div key={a.name} className="accounts__ask">
                  <b>{t('acc.remove.ask', { name: a.name })}</b>
                  <span className="muted">{t('acc.remove.hint')}</span>
                  <div className="row">
                    <button className="btn btn--sm btn--danger" disabled={busy !== null} onClick={() => remove(a.name)}>
                      {t('acc.remove.yes')}
                    </button>
                    <button className="btn btn--sm" autoFocus onClick={() => setAsking(null)}>
                      {t('acc.remove.no')}
                    </button>
                  </div>
                </div>
              ) : (
                <div key={a.name} className={`accounts__row${busy === a.name ? ' accounts__row--busy' : ''}`}>
                  <button className="accounts__pick" aria-current={a.name === account?.name || undefined} disabled={busy !== null} onClick={() => pick(a)}>
                    <div className="mini-profile__avatar">
                      <PlayerFace nick={a.name} skin={skinOf(a.name)} size={36} />
                    </div>
                    <div className="grow">
                      <div className="mini-profile__name">{a.name}</div>
                      <div className="mini-profile__rank" style={!a.expired && a.rankColor ? { color: a.rankColor } : undefined}>
                        {a.expired ? t('acc.expired') : a.rank}
                      </div>
                    </div>
                    {a.name === account?.name && <IconCheck />}
                  </button>
                  <button className="accounts__remove" aria-label={t('acc.remove', { name: a.name })} title={t('acc.remove', { name: a.name })} disabled={busy !== null} onClick={() => setAsking(a.name)}>
                    <IconClose />
                  </button>
                </div>
              ),
            )}
          </div>
          {error && <div className="form-error">{error}</div>}
          <button className="accounts__add" disabled={busy !== null} onClick={() => onSignIn('')}>
            <span>
              <IconPlus />
            </span>
            {t('acc.add')}
          </button>
        </div>
      )}
      <button ref={trigger} className="mini-profile" aria-expanded={open} onClick={open ? onClose : onOpen}>
        <div className="mini-profile__avatar">
          {account ? <PlayerFace nick={account.name} skin={skinOf(account.name)} size={36} /> : <IconUser width={20} />}
        </div>
        <div className="grow">
          <div className="mini-profile__name">{account?.name ?? t('acc.choose')}</div>
          {account && (
            <div className="mini-profile__rank" style={rankColor ? { color: rankColor } : undefined}>
              {game?.rank ?? account.rank}
            </div>
          )}
        </div>
        <IconChevrons />
      </button>
    </div>
  );
}
