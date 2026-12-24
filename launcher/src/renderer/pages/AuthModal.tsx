import { useEffect, useState, type FormEvent } from 'react';
import type { Account } from '../../shared/ipc';
import { NAME_RE, PASSWORD_MIN } from '../../shared/ipc';
import { CONFIG } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { Modal } from '../components/Modal';
import { MicrosoftLogo, Watermelon } from '../components/Icons';

export function AuthModal({ nick = '', onClose, onDone }: { /** Ник, для которого нужен только пароль. */ nick?: string; onClose: () => void; onDone: (a: Account) => void }) {
  const { t } = useI18n();
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [name, setName] = useState(nick);
  const [password, setPassword] = useState('');
  const [password2, setPassword2] = useState('');
  const [email, setEmail] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [viaMicrosoft, setViaMicrosoft] = useState(false);

  const [free, setFree] = useState<boolean | null>(null);

  const nameOk = NAME_RE.test(name);
  const pwOk = password.length >= PASSWORD_MIN;

  // Занят ли ник — узнаём, пока игрок печатает. Последнее слово всё равно за сервером.
  useEffect(() => {
    setFree(null);
    if (mode !== 'register' || !nameOk) return;
    let alive = true;
    const timer = setTimeout(async () => {
      const r = await bridge().auth.nickFree(name);
      if (alive) setFree(r);
    }, 350);
    return () => {
      alive = false;
      clearTimeout(timer);
    };
  }, [mode, name, nameOk]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!nameOk) return setError(t('auth.hint.name'));
    if (!pwOk) return setError(t('auth.hint.password'));
    if (mode === 'register' && password !== password2) return setError(t('auth.mismatch'));
    setBusy(true);
    const r = mode === 'login' ? await bridge().auth.login(name, password) : await bridge().auth.register(name, password, email || undefined);
    setBusy(false);
    setPassword('');
    setPassword2('');
    if (r.ok && r.account) onDone(r.account);
    else setError(r.error ?? t('common.error'));
  };

  const microsoft = async () => {
    setError(null);
    setBusy(true);
    setViaMicrosoft(true);
    const r = await bridge().auth.loginMicrosoft();
    setBusy(false);
    setViaMicrosoft(false);
    if (r.ok && r.account) onDone(r.account);
    else setError(r.error ?? t('common.error'));
  };

  return (
    <Modal size="sm" onClose={onClose}>
      <form className="stack" onSubmit={submit} noValidate>
        <div className="auth__logo">
          <Watermelon />
          <div>
            <h2>Arbuzik Land</h2>
            <div className="muted small">{t('auth.shared')}</div>
          </div>
        </div>
        <div className="tabs2" role="tablist">
          <div className="tabs2__pill" style={{ transform: `translateX(${mode === 'login' ? 0 : 100}%)` }} />
          <button type="button" role="tab" aria-selected={mode === 'login'} onClick={() => setMode('login')}>
            {t('auth.login')}
          </button>
          <button type="button" role="tab" aria-selected={mode === 'register'} onClick={() => setMode('register')}>
            {t('auth.register')}
          </button>
        </div>
        <div className="field">
          <label htmlFor="name">{t('auth.name')}</label>
          <input id="name" className="input" autoFocus={!nick} autoComplete="username" maxLength={16} value={name} aria-invalid={name.length > 0 && !nameOk} onChange={(e) => setName(e.target.value.trim())} />
          {mode === 'register' && (
            <span className={`hint${free === null ? '' : free ? ' hint--ok' : ' hint--no'}`} role="status">
              {t(free === null ? 'auth.hint.name' : free ? 'auth.nick.free' : 'auth.nick.taken')}
            </span>
          )}
        </div>
        <div className="field">
          <label htmlFor="pw">{t('auth.password')}</label>
          <input id="pw" className="input" type="password" autoFocus={!!nick} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} maxLength={128} value={password} onChange={(e) => setPassword(e.target.value)} />
          {mode === 'register' && <span className="hint">{t('auth.hint.password')}</span>}
        </div>
        {mode === 'register' && (
          <>
            <div className="field">
              <label htmlFor="pw2">{t('auth.password2')}</label>
              <input id="pw2" className="input" type="password" autoComplete="new-password" maxLength={128} value={password2} aria-invalid={password2.length > 0 && password2 !== password} onChange={(e) => setPassword2(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="email">{t('auth.email')}</label>
              <input id="email" className="input" type="email" autoComplete="email" maxLength={120} value={email} onChange={(e) => setEmail(e.target.value.trim())} />
            </div>
          </>
        )}
        {error && <div className="form-error">{error}</div>}
        <button className="btn btn--primary btn--block" style={{ height: 50 }} disabled={busy}>
          {busy && !viaMicrosoft ? t('common.loading') : mode === 'login' ? t('auth.submit.login') : t('auth.submit.register')}
        </button>
        {CONFIG.microsoftClientId && (
          <>
            <div className="auth__or">{t('auth.or')}</div>
            <button type="button" className="btn btn--block" disabled={busy} onClick={microsoft}>
              <MicrosoftLogo />
              {viaMicrosoft ? t('auth.microsoft.wait') : t('auth.microsoft')}
            </button>
            <span className="hint">{t('auth.microsoft.hint')}</span>
          </>
        )}
        {mode === 'login' && (
          <button type="button" className="btn btn--ghost btn--sm" onClick={() => bridge().app.openExternal(CONFIG.supportUrl)}>
            {t('auth.forgot')}
          </button>
        )}
      </form>
    </Modal>
  );
}
