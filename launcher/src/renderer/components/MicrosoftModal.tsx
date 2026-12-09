import { useEffect, useState } from 'react';
import type { MsState } from '../../shared/ipc';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { Modal } from './Modal';

/**
 * Вход в Minecraft через Microsoft («вход по коду»): лаунчер показывает короткий код,
 * игрок вводит его на microsoft.com/link и входит там. Пароль лаунчер не видит.
 */
export function MicrosoftModal({ state, onClose, onLinked }: { state: MsState; onClose: () => void; onLinked: () => void }) {
  const { t } = useI18n();
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (state.status !== 'linked') return;
    const id = setTimeout(onLinked, 900);
    return () => clearTimeout(id);
  }, [state.status, onLinked]);

  const close = () => {
    if (state.status === 'waiting') void bridge().ms.cancel();
    onClose();
  };

  const openPage = async (uri: string, code: string) => {
    await bridge().app.copyText(code);
    setCopied(true);
    await bridge().app.openExternal(uri);
  };

  return (
    <Modal size="sm" onClose={close}>
      <div className="stack ms">
        <div className="ms__logo" aria-hidden="true">
          <i style={{ background: '#f25022' }} />
          <i style={{ background: '#7fba00' }} />
          <i style={{ background: '#00a4ef' }} />
          <i style={{ background: '#ffb900' }} />
        </div>
        <h2>{t('ms.title')}</h2>

        {(state.status === 'none' || state.status === 'error') && (
          <>
            <p className="muted">{t('ms.why')}</p>
            {state.status === 'error' && <div className="form-error">{state.message}</div>}
            <button className="btn btn--primary btn--block" style={{ height: 50 }} onClick={() => void bridge().ms.login()}>
              {t('ms.start')}
            </button>
          </>
        )}

        {state.status === 'waiting' && (
          <>
            <p className="muted">{t('ms.step')}</p>
            <div className="ms__code" aria-label={t('ms.code')}>
              {state.userCode}
            </div>
            <button className="btn btn--primary btn--block" style={{ height: 50 }} onClick={() => void openPage(state.verificationUri, state.userCode)}>
              {copied ? t('ms.openAgain') : t('ms.open')}
            </button>
            <div className="ms__wait muted small">
              <span className="ms__spinner" aria-hidden="true" />
              {t('ms.waiting')}
            </div>
            <button className="btn btn--ghost btn--sm" onClick={close}>
              {t('common.cancel')}
            </button>
          </>
        )}

        {state.status === 'linking' && (
          <div className="ms__wait muted">
            <span className="ms__spinner" aria-hidden="true" />
            {t('ms.checking')}
          </div>
        )}

        {state.status === 'linked' && <p className="ms__done">{t('ms.done', { name: state.name })}</p>}
      </div>
    </Modal>
  );
}
