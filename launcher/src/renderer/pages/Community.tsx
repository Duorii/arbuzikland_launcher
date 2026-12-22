import { CONFIG, type SocialLink } from '../../shared/config';
import { bridge } from '../lib/bridge';
import { useI18n } from '../lib/i18n';
import { useApi } from '../lib/useApi';
import { useToast } from '../components/Toast';
import { NewsCover } from '../components/NewsArt';
import { IconCopy, IconDiscord, IconExternal, IconTelegram, IconTikTok, IconVK, IconYouTube } from '../components/Icons';

const STYLE: Record<string, { Icon: typeof IconVK; bg: string; glow: string }> = {
  telegram: { Icon: IconTelegram, bg: 'linear-gradient(135deg,#2aa3e0,#1c7fc0)', glow: '#2aa3e0' },
  vk: { Icon: IconVK, bg: 'linear-gradient(135deg,#3f7fe0,#2a5fc0)', glow: '#3f7fe0' },
  discord: { Icon: IconDiscord, bg: 'linear-gradient(135deg,#7d86ff,#5865f2)', glow: '#7d86ff' },
  youtube: { Icon: IconYouTube, bg: 'linear-gradient(135deg,#ff4d5e,#d9213a)', glow: '#ff4d5e' },
  tiktok: { Icon: IconTikTok, bg: 'linear-gradient(135deg,#2b2b38,#111118)', glow: '#25f4ee' },
  'admin-telegram': { Icon: IconTelegram, bg: 'linear-gradient(135deg,#ffb45a,#ff7a5e)', glow: '#ffb45a' },
  'admin-discord': { Icon: IconDiscord, bg: 'linear-gradient(135deg,#7d86ff,#5865f2)', glow: '#7d86ff' },
};

/** Живая сценка для шапки: зимняя деревня с фейерверками — та же графика, что у новостей. */
const HERO = { id: 'community', kind: 'event' as const, art: 'event' as const, title: '', date: '', body: '' };

export function Community() {
  const { t } = useI18n();
  const toast = useToast();
  const status = useApi(() => bridge().data.status(), [], 30_000);
  const online = status.data?.online ? status.data.players : null;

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
      <section className="community-hero glass">
        <NewsCover item={HERO} className="community-hero__art" />
        <div className="community-hero__text">
          <span className="eyebrow">{t('community.eyebrow')}</span>
          <h1>{t('community.title')}</h1>
          <p>{t('community.subtitle')}</p>
          <div className="community-hero__stats">
            <span className="pill-stat">
              <span className="pulse-dot" />
              {online !== null ? t('community.online', { n: online }) : t('home.offline')}
            </span>
            <span className="pill-stat">🍉 {t('community.since', { y: CONFIG.since })}</span>
          </div>
        </div>
      </section>

      <div className="social-grid">
        {CONFIG.socials.map((s, i) => {
          const st = STYLE[s.id] ?? STYLE.telegram;
          const soon = s.kind === 'link' && !s.url;
          return (
            <button
              key={s.id}
              className={`social glass${soon ? ' social--soon' : ''}`}
              disabled={soon}
              onClick={() => act(s)}
              style={{ ['--glow' as string]: st.glow, animationDelay: `${0.1 + i * 0.07}s` }}
            >
              <span className="social__shine" aria-hidden="true" />
              {soon && <span className="tag tag--news social__soon">{t('community.soon')}</span>}
              <div className="social__ico" style={{ background: st.bg }}>
                <st.Icon />
              </div>
              <div>
                <div className="social__title">{s.title}</div>
                <div className="muted">{s.handle}</div>
              </div>
              {!soon && (
                <span className="row small social__cta">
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
