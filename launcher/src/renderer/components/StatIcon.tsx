import { useEffect, useRef, useState } from 'react';

/**
 * Иконки статистики с анимацией при наведении на карточку (.stat:hover):
 * часы крутят стрелки, арбуз подпрыгивает, рыба виляет хвостом, кубок блестит, изумруд вращается…
 */
export type StatKind = 'playtime' | 'melons' | 'fish' | 'quests' | 'top' | 'claims' | 'blocks' | 'kills' | 'deaths' | 'distance' | 'other';

const GUESS: [RegExp, StatKind][] = [
  [/наигр|время|час|playtime|time/i, 'playtime'],
  [/арбуз|урож|melon|harvest/i, 'melons'],
  [/рыб|fish/i, 'fish'],
  [/квест|задан|quest/i, 'quests'],
  [/топ|место|рейтинг|top|rank/i, 'top'],
  [/приват|регион|claim/i, 'claims'],
  [/блок|стро|block|build/i, 'blocks'],
  [/убий|побед|kill|pvp/i, 'kills'],
  [/смерт|death/i, 'deaths'],
  [/пройд|км|расст|distance/i, 'distance'],
];

export function statKind(key: string | undefined, label: string): StatKind {
  const known: StatKind[] = ['playtime', 'melons', 'fish', 'quests', 'top', 'claims', 'blocks', 'kills', 'deaths', 'distance'];
  if (key && (known as string[]).includes(key)) return key as StatKind;
  for (const [re, k] of GUESS) if (re.test(`${key ?? ''} ${label}`)) return k;
  return 'other';
}

export const STAT_COLOR: Record<StatKind, string> = {
  playtime: '#9ad7ff',
  melons: '#ff5a6e',
  fish: '#ffb45a',
  quests: '#c9a7ff',
  top: '#ffd38a',
  claims: '#5fd08a',
  blocks: '#c9bccf',
  kills: '#ff8b99',
  deaths: '#9a8ca4',
  distance: '#7fe3a5',
  other: '#ffd38a',
};

export function StatIcon({ kind }: { kind: StatKind }) {
  const common = { viewBox: '0 0 32 32', className: `si si--${kind}`, 'aria-hidden': true as const };
  switch (kind) {
    case 'playtime':
      return (
        <svg {...common}>
          <circle cx="16" cy="16" r="12" fill="none" stroke="currentColor" strokeWidth="2.5" />
          {[0, 90, 180, 270].map((a) => (
            <rect key={a} x="15" y="5.5" width="2" height="3" fill="currentColor" transform={`rotate(${a} 16 16)`} />
          ))}
          <rect className="si-hour" x="15" y="10" width="2.4" height="7" rx="1" fill="currentColor" />
          <rect className="si-min" x="15.2" y="7" width="1.6" height="10" rx="0.8" fill="#fff6ec" />
          <circle cx="16" cy="16" r="1.8" fill="#fff6ec" />
        </svg>
      );
    case 'melons':
      return (
        <svg {...common}>
          <g className="si-bounce">
            <path d="M3 13 A13 13 0 0 0 29 13 Z" fill="#2f9e5e" />
            <path d="M6 13 A10 10 0 0 0 26 13 Z" fill="#ff5a6e" />
            <rect x="11" y="16" width="2" height="3" fill="#241a2e" />
            <rect x="19" y="16" width="2" height="3" fill="#241a2e" />
            <rect x="15" y="20" width="2" height="3" fill="#241a2e" />
          </g>
          <rect className="si-pop" x="25" y="4" width="3" height="3" fill="#7fe3a5" />
          <rect className="si-pop" x="4" y="5" width="2" height="2" fill="#ffd38a" style={{ animationDelay: '0.15s' }} />
        </svg>
      );
    case 'fish':
      return (
        <svg {...common}>
          <g className="si-swim">
            <path d="M4 16 q9 -9 18 0 q-9 9 -18 0z" fill="currentColor" />
            <path className="si-tail" d="M21 16 l7 -6 v12z" fill="#ff9a3a" />
            <rect x="8" y="13.5" width="2.5" height="2.5" fill="#241a2e" />
          </g>
          <circle className="si-bubble" cx="6" cy="8" r="1.6" fill="none" stroke="#9ad7ff" strokeWidth="1" />
          <circle className="si-bubble" cx="10" cy="5" r="1.1" fill="none" stroke="#9ad7ff" strokeWidth="1" style={{ animationDelay: '0.3s' }} />
        </svg>
      );
    case 'quests':
      return (
        <svg {...common}>
          <rect x="6" y="5" width="20" height="22" rx="2" fill="none" stroke="currentColor" strokeWidth="2.5" />
          <rect x="10" y="11" width="12" height="2" fill="currentColor" opacity="0.6" />
          <rect x="10" y="16" width="8" height="2" fill="currentColor" opacity="0.6" />
          <path className="si-check" d="M18 21 l3 3 6 -7" fill="none" stroke="#5fd08a" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      );
    case 'top':
      return (
        <svg {...common}>
          <g className="si-jump">
            <path d="M9 5 h14 v6 a7 7 0 0 1 -14 0z" fill="currentColor" />
            <path d="M9 7 h-4 a4 4 0 0 0 4 5 M23 7 h4 a4 4 0 0 1 -4 5" fill="none" stroke="currentColor" strokeWidth="2" />
            <rect x="15" y="17" width="2" height="5" fill="currentColor" />
            <rect x="10" y="22" width="12" height="4" rx="1" fill="currentColor" />
            <rect className="si-shine" x="11" y="6" width="3" height="9" fill="#fff6ec" opacity="0.7" />
          </g>
        </svg>
      );
    case 'claims':
      return (
        <svg {...common}>
          <g className="si-spin">
            <path d="M16 3 L27 12 L16 29 L5 12Z" fill="currentColor" />
            <path d="M16 3 L21 12 L16 29 L11 12Z" fill="#b8ffd8" opacity="0.55" />
            <path d="M5 12 H27" stroke="#0e4a2a" strokeWidth="1.5" />
          </g>
          <rect className="si-pop" x="26" y="3" width="3" height="3" fill="#b8ffd8" />
        </svg>
      );
    case 'blocks':
      return (
        <svg {...common}>
          <g className="si-stack">
            <rect x="6" y="17" width="10" height="10" fill="#8a7a94" />
            <rect x="16" y="17" width="10" height="10" fill="#6a5a74" />
          </g>
          <rect className="si-drop" x="11" y="7" width="10" height="10" fill="#ff5a6e" />
        </svg>
      );
    case 'kills':
      return (
        <svg {...common}>
          <g className="si-slash">
            <path d="M8 24 L22 6 l3 1 -1 3 L10 26z" fill="#e6f0ff" />
            <rect x="5" y="22" width="8" height="3" fill="#c9a03a" transform="rotate(-50 9 23.5)" />
          </g>
        </svg>
      );
    case 'distance':
      return (
        <svg {...common}>
          <circle cx="16" cy="16" r="12" fill="none" stroke="currentColor" strokeWidth="2.5" />
          <path className="si-needle" d="M16 6 l3 10 h-6z" fill="#ff5a6e" />
          <path className="si-needle" d="M16 26 l3 -10 h-6z" fill="#fff6ec" />
        </svg>
      );
    default:
      return (
        <svg {...common}>
          <path className="si-twinkle" d="M16 3 l3.5 8.5 9 1 -7 6 2.2 9 -7.7 -4.8 -7.7 4.8 2.2 -9 -7 -6 9 -1z" fill="currentColor" />
        </svg>
      );
  }
}

/** Число в строке («18 450», «#7», «312 ч») плавно набегает от нуля при появлении. */
export function CountUp({ value, animate }: { value: string; animate: boolean }) {
  const m = value.match(/^(\D*)([\d\s ]+)(.*)$/);
  const target = m ? Number(m[2].replace(/[\s ]/g, '')) : NaN;
  const [shown, setShown] = useState(animate && Number.isFinite(target) ? 0 : target);
  const raf = useRef(0);
  useEffect(() => {
    if (!animate || !Number.isFinite(target)) return setShown(target);
    const t0 = performance.now();
    const dur = 900;
    const tick = (now: number) => {
      const k = Math.min(1, (now - t0) / dur);
      setShown(Math.round(target * (1 - Math.pow(1 - k, 3))));
      if (k < 1) raf.current = requestAnimationFrame(tick);
    };
    raf.current = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf.current);
  }, [target, animate]);
  if (!m || !Number.isFinite(target)) return <>{value}</>;
  return (
    <>
      {m[1]}
      {shown.toLocaleString('ru-RU')}
      {m[3]}
    </>
  );
}
