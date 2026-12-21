import { useEffect, useRef, useState } from 'react';

/**
 * Иконки статистики с анимацией при наведении на карточку (.stat:hover):
 * часы крутят стрелки, рыба виляет хвостом, меч рубит, изумруд вращается…
 */
export type StatKind = 'playtime' | 'distance' | 'jumps' | 'deaths' | 'kills' | 'pvp' | 'blocks' | 'crafted' | 'dealt' | 'taken' | 'fish' | 'trades';

export const STAT_COLOR: Record<StatKind, string> = {
  playtime: '#9ad7ff',
  distance: '#7fe3a5',
  jumps: '#c9a7ff',
  deaths: '#9a8ca4',
  kills: '#ff8b99',
  pvp: '#ffd38a',
  blocks: '#c9bccf',
  crafted: '#e0a878',
  dealt: '#ff5a6e',
  taken: '#9ad7ff',
  fish: '#ffb45a',
  trades: '#5fd08a',
};

export function StatIcon({ kind }: { kind: StatKind }) {
  const common = { viewBox: '0 0 32 32', className: `si si--${kind}`, 'aria-hidden': true as const };
  switch (kind) {
    case 'playtime':
      return (
        <svg {...common}>
          <circle cx="16" cy="16" r="12" fill="none" stroke="currentColor" strokeWidth="2.5" />
          <path d="M16 5.5 v3 M16 23.5 v3 M5.5 16 h3 M23.5 16 h3" stroke="currentColor" strokeWidth="2" />
          <rect className="si-hour" x="15" y="10" width="2.4" height="7" rx="1" fill="currentColor" />
          <rect className="si-min" x="15.2" y="7" width="1.6" height="10" rx="0.8" fill="#fff6ec" />
          <circle cx="16" cy="16" r="1.8" fill="#fff6ec" />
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
            <path d="M5.5 19.5 l9 7 -1.8 2.3 -9 -7z" fill="#c9a03a" />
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
    case 'pvp':
      return (
        <svg {...common}>
          <g className="si-slash">
            <path d="M8 24 L22 6 l3 1 -1 3 L10 26z" fill="#e6f0ff" />
            <path d="M5.5 19.5 l9 7 -1.8 2.3 -9 -7z" fill="#c9a03a" />
          </g>
          <path d="M24 24 L10 6 l-3 1 1 3 L22 26z" fill="currentColor" />
          <path d="M26.5 19.5 l-9 7 1.8 2.3 9 -7z" fill="#c9a03a" />
        </svg>
      );
    case 'jumps':
      return (
        <svg {...common}>
          <g className="si-bounce">
            <path d="M9 4 h8 v11 h8 v7 H9z" fill="currentColor" />
            <rect x="9" y="19" width="16" height="3" fill="#fff6ec" opacity="0.75" />
          </g>
          <path d="M6 28 h20" stroke="currentColor" strokeWidth="2.5" opacity="0.5" />
        </svg>
      );
    case 'deaths':
      return (
        <svg {...common}>
          <g className="si-bounce">
            <path d="M6 6 h20 v14 h-4 v6 H10 v-6 H6z" fill="#e9e2f0" />
            <path d="M9 12 h5 v5 H9z M18 12 h5 v5 h-5z M13 22 h2 v4 h-2z M17 22 h2 v4 h-2z" fill="#241a2e" />
          </g>
        </svg>
      );
    case 'crafted':
      return (
        <svg {...common}>
          <g className="si-bounce">
            <rect x="5" y="6" width="22" height="20" fill="#8a5a34" />
            <rect x="5" y="6" width="22" height="7" fill="currentColor" />
            <path d="M12 6 v7 M20 6 v7 M5 9.5 h22" stroke="#6a4226" strokeWidth="1.5" />
            <rect x="9" y="17" width="5" height="6" fill="#5a3820" />
            <rect x="18" y="17" width="5" height="6" fill="#5a3820" />
          </g>
        </svg>
      );
    case 'dealt':
      return (
        <svg {...common}>
          <path className="si-bounce" d="M4 8 h4 V5 h6 v3 h4 V5 h6 v3 h4 v8 h-3 v3 h-3 v3 h-3 v3 h-3 v3 h-2 v-3 h-3 v-3 h-3 v-3 H7 v-3 H4z" fill="currentColor" />
          <path d="M18 8 l-5 7 h4 l-3 7" fill="none" stroke="#fff6ec" strokeWidth="2.2" />
        </svg>
      );
    case 'taken':
      return (
        <svg {...common}>
          <g className="si-bounce">
            <path d="M6 5 h20 v13 h-3 v4 h-4 v4 h-6 v-4 H9 v-4 H6z" fill="currentColor" />
            <path d="M9 8 h7 v14 h-3 v-3 H9z" fill="#fff6ec" opacity="0.4" />
          </g>
        </svg>
      );
    case 'trades':
      return (
        <svg {...common}>
          <g className="si-spin">
            <path d="M16 3 L25 9 V22 L16 29 L7 22 V9Z" fill="currentColor" />
            <path d="M16 3 L20 9 V22 L16 29 L12 22 V9Z" fill="#b8ffd8" opacity="0.55" />
          </g>
          <rect className="si-pop" x="26" y="3" width="3" height="3" fill="#b8ffd8" />
        </svg>
      );
  }
}

/** Число в строке («18 450», «12,5 км», «1 д 2 ч») плавно набегает от нуля при появлении. */
export function CountUp({ value, animate }: { value: string; animate: boolean }) {
  const m = value.match(/^(\D*)(\d(?:[\d\s]*\d)?)(.*)$/);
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
