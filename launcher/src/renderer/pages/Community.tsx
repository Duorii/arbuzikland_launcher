import { CONFIG, type SocialLink } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { useToast } from '../components/Toast';
import { IconCopy, IconDiscord, IconExternal, IconTelegram, IconTikTok, IconVK, IconYouTube } from '../components/Icons';

const STYLE: Record<string, { Icon: typeof IconVK; bg: string }> = {
  telegram: { Icon: IconTelegram, bg: 'linear-gradient(135deg,#2aa3e0,#1c7fc0)' },
  vk: { Icon: IconVK, bg: 'linear-gradient(135deg,#3f7fe0,#2a5fc0)' },
  youtube: { Icon: IconYouTube, bg: 'linear-gradient(135deg,#ff4d5e,#d9213a)' },
  tiktok: { Icon: IconTikTok, bg: 'linear-gradient(135deg,#2b2b38,#111118)' },
  'admin-telegram': { Icon: IconTelegram, bg: 'linear-gradient(135deg,#ffb45a,#ff7a5e)' },
  'admin-discord': { Icon: IconDiscord, bg: 'linear-gradient(135deg,#7d86ff,#5865f2)' },
};

export function Community() {
  const { t } = useI18n();
  const toast = useToast();

  const act = async (s: SocialLink) => {
    if (s.kind === 'copy') {
      await bridge().app.copyText(s.handle);
      toast(`${t('community.copied')}: ${s.handle}`);
    } else if (s.url) {
      await bridge().app.openExternal(s.url);
    }
  };

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <h1>{t('community.title')}</h1>
          <p>{t('community.subtitle')}</p>
        </div>
      </div>
      <div className="social-grid">
        {CONFIG.socials.map((s) => {
          const st = STYLE[s.id] ?? STYLE.telegram;
          const soon = s.kind === 'link' && !s.url;
          return (
            <button key={s.id} className={`social glass${soon ? ' social--soon' : ''}`} disabled={soon} onClick={() => act(s)}>
              {soon && <span className="tag tag--news social__soon">{t('community.soon')}</span>}
              <div className="social__ico" style={{ background: st.bg }}>
                <st.Icon />
              </div>
              <div>
                <div className="social__title">{s.title}</div>
                <div className="muted">{s.handle}</div>
              </div>
              {!soon && (
                <span className="row small muted" style={{ fontWeight: 800 }}>
                  {s.kind === 'copy' ? <IconCopy width={16} /> : <IconExternal width={16} />}
                  {s.kind === 'copy' ? t('community.copy') : t('community.open')}
                </span>
              )}
            </button>
          );
        })}
      </div>
    </div>
  );
}
