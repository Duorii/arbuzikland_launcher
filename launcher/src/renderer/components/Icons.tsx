import type { ReactNode, SVGProps } from 'react';

type P = SVGProps<SVGSVGElement>;
const I = (children: ReactNode, vb = '0 0 24 24') =>
  function Icon(p: P) {
    return (
      <svg viewBox={vb} fill="none" stroke="currentColor" strokeWidth={2} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" {...p}>
        {children}
      </svg>
    );
  };

export const IconHome = I(<><path d="M3 10.5 12 3l9 7.5" /><path d="M5 9.5V20a1 1 0 0 0 1 1h4v-6h4v6h4a1 1 0 0 0 1-1V9.5" /></>);
export const IconNews = I(<><rect x="3" y="4" width="18" height="16" rx="3" /><path d="M7 8h10M7 12h10M7 16h6" /></>);
export const IconStar = I(<path d="m12 3 2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z" />);
export const IconUser = I(<><circle cx="12" cy="8" r="4" /><path d="M4 21c0-4 3.6-7 8-7s8 3 8 7" /></>);
export const IconChat = I(<><path d="M21 12a8 8 0 0 1-11.8 7L4 20.5l1.5-4.6A8 8 0 1 1 21 12Z" /><path d="M8.5 11.5h.01M12 11.5h.01M15.5 11.5h.01" /></>);
export const IconGear = I(<><circle cx="12" cy="12" r="3" /><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1Z" /></>);
export const IconHeart = I(<path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1L12 21l7.8-7.6 1-1a5.5 5.5 0 0 0 0-7.8Z" />);
export const IconMin = I(<path d="M5 12h14" />);
export const IconClose = I(<path d="M6 6l12 12M18 6 6 18" />);
export const IconPlay = I(<path d="M7 4.5v15a1 1 0 0 0 1.5.9l12-7.5a1 1 0 0 0 0-1.8l-12-7.5A1 1 0 0 0 7 4.5Z" fill="currentColor" stroke="none" />);
export const IconRefresh = I(<><path d="M21 12a9 9 0 1 1-2.6-6.4L21 8" /><path d="M21 3v5h-5" /></>);
export const IconDownload = I(<><path d="M12 3v12M7 10l5 5 5-5" /><path d="M5 21h14" /></>);
export const IconCheck = I(<path d="m5 12.5 4.5 4.5L19 7.5" />);
export const IconClock = I(<><circle cx="12" cy="12" r="9" /><path d="M12 7v5l3 2" /></>);
export const IconFolder = I(<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z" />);
export const IconShield = I(<><path d="M12 3 4 6v6c0 4.5 3.4 8.3 8 9 4.6-.7 8-4.5 8-9V6Z" /><path d="m9 12 2 2 4-4" /></>);
export const IconLogout = I(<><path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3" /><path d="M10 17l-5-5 5-5M5 12h11" /></>);
export const IconCopy = I(<><rect x="9" y="9" width="12" height="12" rx="2" /><path d="M5 15V5a2 2 0 0 1 2-2h10" /></>);
export const IconExternal = I(<><path d="M14 4h6v6M20 4l-9 9" /><path d="M19 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h5" /></>);
export const IconGift = I(<><rect x="3" y="8" width="18" height="13" rx="2" /><path d="M3 12h18M12 8v13M12 8S10.5 3 7.5 4 9 8 12 8Zm0 0s1.5-5 4.5-4S15 8 12 8Z" /></>);
export const IconLink = I(<><path d="M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3L12 6.3" /><path d="M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1" /></>);
export const IconLife = I(<><circle cx="12" cy="12" r="9" /><circle cx="12" cy="12" r="4" /><path d="m5.6 5.6 3.6 3.6M14.8 14.8l3.6 3.6M18.4 5.6l-3.6 3.6M9.2 14.8l-3.6 3.6" /></>);
export const IconLock = I(<><rect x="4" y="10" width="16" height="11" rx="2" /><path d="M8 10V7a4 4 0 0 1 8 0v3" /></>);
export const IconVote = I(<><path d="M4 20h16" /><rect x="6" y="11" width="3" height="6" rx="1" /><rect x="11" y="6" width="3" height="11" rx="1" /><rect x="16" y="9" width="3" height="8" rx="1" /></>);
export const IconChart = I(<><path d="M4 19V5M4 19h16" /><path d="m7 14 4-4 3 3 5-6" /></>);
export const IconDoc = I(<><path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8Z" /><path d="M14 3v5h5M9 13h6M9 17h6" /></>);
export const IconMonitor = I(<><rect x="3" y="4" width="18" height="12" rx="2" /><path d="M8 20h8M12 16v4" /></>);
export const IconChip = I(<><rect x="6" y="6" width="12" height="12" rx="2" /><path d="M9 2v4M15 2v4M9 18v4M15 18v4M2 9h4M2 15h4M18 9h4M18 15h4" /></>);
export const IconGlobe = I(<><circle cx="12" cy="12" r="9" /><path d="M3 12h18M12 3c2.5 2.7 3.8 5.7 3.8 9s-1.3 6.3-3.8 9c-2.5-2.7-3.8-5.7-3.8-9S9.5 5.7 12 3Z" /></>);
export const IconSparkle = I(<path d="M12 3v4M12 17v4M3 12h4M17 12h4M6 6l2.5 2.5M15.5 15.5 18 18M6 18l2.5-2.5M15.5 8.5 18 6" />);
export const IconFish = I(<><path d="M3 12c3-4.5 8-6 12-4.5 2 .8 3.5 2.4 4.5 4.5-1 2.1-2.5 3.7-4.5 4.5C11 18 6 16.5 3 12Z" /><path d="M3 12 1 9v6Z" /><circle cx="15.5" cy="11" r=".6" fill="currentColor" /></>);
export const IconSnow = I(<><path d="M12 2v20M4.9 6l14.2 12M19.1 6 4.9 18" /><path d="m9 4 3 2 3-2M9 20l3-2 3 2" /></>);
export const IconGem = I(<><path d="M6 3h12l3 6-9 12L3 9Z" /><path d="M3 9h18M9 3l3 18M15 3l-3 18" /></>);
export const IconCoins = I(<><ellipse cx="9" cy="7" rx="6" ry="3" /><path d="M3 7v5c0 1.7 2.7 3 6 3s6-1.3 6-3V7" /><path d="M9 15v2c0 1.7 2.7 3 6 3s6-1.3 6-3v-5c0-1.7-2.7-3-6-3" /></>);
export const IconMap = I(<><path d="M9 4 3 6v14l6-2 6 2 6-2V4l-6 2Z" /><path d="M9 4v14M15 6v14" /></>);
export const IconTrophy = I(<><path d="M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0Z" /><path d="M7 6H4a3 3 0 0 0 3 4M17 6h3a3 3 0 0 1-3 4" /></>);
export const IconKey = I(<><circle cx="8" cy="15" r="4" /><path d="m11 12 9-9M16 7l3 3" /></>);
export const IconUsers = I(<><circle cx="9" cy="8" r="3.5" /><path d="M2 20c0-3.5 3-6 7-6s7 2.5 7 6" /><path d="M16 4.5a3.5 3.5 0 0 1 0 7M18 14c2.4.6 4 2.8 4 6" /></>);
export const IconSprout = I(<><path d="M12 21v-9" /><path d="M12 12C12 7 8 5 4 5c0 4 2.5 7 8 7ZM12 14c0-4 3-6.5 8-6.5 0 4-3 6.5-8 6.5Z" /></>);

/* бренды (упрощённые формы) */
export const IconTelegram = I(<path d="M21.5 4.2 2.9 11.4c-1 .4-1 1.8.1 2.1l4.6 1.4 1.8 5.6c.3.8 1.3 1 1.8.4l2.6-2.7 4.8 3.5c.7.5 1.7.1 1.9-.7l3.3-15.4c.2-1-.8-1.8-1.8-1.4ZM9 14.6l8.6-6.9" />);
export const IconVK = I(<path d="M3 7h3.2c.3 4 2 6 3.6 6.5V7h3v3.6c1.6-.2 3.2-2 3.8-3.6h3c-.5 2.4-2.3 4.3-3.6 5 1.3.6 3.4 2.3 4.1 5h-3.3c-.6-1.7-2-3-4-3.2V17h-.4C6.8 17 3.2 13.5 3 7Z" fill="currentColor" stroke="none" />);
export const IconYouTube = I(<><rect x="2.5" y="5.5" width="19" height="13" rx="4" /><path d="m10 9 5 3-5 3Z" fill="currentColor" /></>);
export const IconTikTok = I(<path d="M14 3v11.5a3.5 3.5 0 1 1-3.5-3.5M14 3c.4 2.6 2.2 4.4 5 4.6" />);
export const IconDiscord = I(<><path d="M8 6.5C6.5 6.8 5 7.4 4 8.2 2.6 10.5 2 13 2.2 16c1.4 1.1 3 1.9 4.6 2.3l1-1.7M16 6.5c1.5.3 3 .9 4 1.7 1.4 2.3 2 4.8 1.8 7.8-1.4 1.1-3 1.9-4.6 2.3l-1-1.7" /><path d="M7 16.2c3.3 1.4 6.7 1.4 10 0M8.5 6.4C10.8 5.9 13.2 5.9 15.5 6.4" /><circle cx="9" cy="12.5" r="1.2" fill="currentColor" /><circle cx="15" cy="12.5" r="1.2" fill="currentColor" /></>);

/** Логотип: долька арбуза с семечками. */
export function Watermelon(p: P) {
  return (
    <svg viewBox="0 0 64 64" aria-hidden="true" {...p}>
      <defs>
        <linearGradient id="wm-flesh" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#ff8a96" />
          <stop offset="1" stopColor="#ff5a6e" />
        </linearGradient>
        <linearGradient id="wm-rind" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#7fe3a5" />
          <stop offset="1" stopColor="#2f9e5e" />
        </linearGradient>
      </defs>
      <path d="M4 22h56a28 28 0 0 1-56 0Z" fill="url(#wm-rind)" />
      <path d="M8 22h48a24 24 0 0 1-48 0Z" fill="#fff6ec" opacity=".9" />
      <path d="M10.5 22h43a21.5 21.5 0 0 1-43 0Z" fill="url(#wm-flesh)" />
      {[
        [20, 28],
        [32, 30],
        [44, 28],
        [26, 36],
        [38, 36],
        [32, 42],
      ].map(([x, y]) => (
        <ellipse key={`${x}-${y}`} cx={x} cy={y} rx="1.8" ry="2.8" fill="#2a1a2e" transform={`rotate(${(x - 32) * 1.5} ${x} ${y})`} />
      ))}
      <path d="M14 22c2-6 6-10 18-10s16 4 18 10" stroke="#ffd38a" strokeWidth="2" strokeLinecap="round" fill="none" opacity=".75" />
      <circle cx="32" cy="10" r="3" fill="#ffd38a" />
    </svg>
  );
}

// ---- 1.2: админка, окно, статистика ----
export const IconCrown = I(<><path d="M3 8l4.5 4L12 5l4.5 7L21 8l-2 11H5Z" /><path d="M5 19h14" /></>);
export const IconExpand = I(<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5" />);
export const IconShrink = I(<path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5" />);
export const IconMaximize = I(<rect x="5" y="5" width="14" height="14" rx="2" />);
export const IconRestore = I(<><rect x="5" y="8" width="11" height="11" rx="2" /><path d="M8 8V6a1 1 0 0 1 1-1h9a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1h-2" /></>);
export const IconServer = I(<><rect x="3" y="4" width="18" height="7" rx="2" /><rect x="3" y="13" width="18" height="7" rx="2" /><path d="M7 7.5h.01M7 16.5h.01" /></>);
export const IconMegaphone = I(<><path d="M3 11v2a2 2 0 0 0 2 2h2l5 4V5L7 9H5a2 2 0 0 0-2 2Z" /><path d="M16 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12" /></>);
export const IconCalendar = I(<><rect x="3" y="5" width="18" height="16" rx="2" /><path d="M3 10h18M8 3v4M16 3v4" /></>);
export const IconSword = I(<><path d="M14.5 17.5 3 6V3h3l11.5 11.5" /><path d="m13 19 6-6M16 16l4 4M19 21l2-2" /></>);
export const IconPickaxe = I(<><path d="M3 21l9-9" /><path d="M14.5 3.5c3 .5 5.5 3 6 6-2.5-1.5-5-2-7.5-1.5M14.5 3.5C13.5 6 14 8.5 15.5 11" /></>);
export const IconCompass = I(<><circle cx="12" cy="12" r="9" /><path d="m15.5 8.5-2 5-5 2 2-5Z" /></>);

/** Знак Microsoft: цвета заданы правилами бренда. */
export const MicrosoftLogo = () => (
  <svg width="18" height="18" viewBox="0 0 21 21" aria-hidden="true">
    <path fill="#f25022" d="M0 0h10v10H0z" />
    <path fill="#7fba00" d="M11 0h10v10H11z" />
    <path fill="#00a4ef" d="M0 11h10v10H0z" />
    <path fill="#ffb900" d="M11 11h10v10H11z" />
  </svg>
);
