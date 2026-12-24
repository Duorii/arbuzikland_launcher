import { useEffect, useRef, useState } from 'react';

/**
 * Живые иконки статистики, при наведении на карточку (.stat:hover) двигаются в полную силу:
 * часы крутят стрелки, рыба виляет хвостом, меч рубит, изумруд вращается…
 * В покое то же движение, но еле заметное: размах задаёт --k в app.css.
 */
export type StatKind = 'playtime' | 'distance' | 'jumps' | 'deaths' | 'kills' | 'pvp' | 'blocks' | 'crafted' | 'dealt' | 'taken' | 'fish' | 'trades';

export const STAT_COLOR: Record<StatKind, string> = {
  playtime: '#9ad7ff',
  distance: '#7fe3a5',
  jumps: '#c9a7ff',
  deaths: '#e6d9c2',
  kills: '#ff8b99',
  pvp: '#ffd38a',
  blocks: '#ff7a88',
  crafted: '#e0a878',
  dealt: '#ff5a6e',
  taken: '#6fb0ff',
  fish: '#ffb45a',
  trades: '#5fd08a',
};

/** Слой иконки: пиксельная картинка из public/media/stats (нарезает client-mod/tools/gen_stat_icons.py). */
function Layer({ src, className }: { src: string; className?: string }) {
  return <image className={className} href={`./media/stats/${src}.png`} width="32" height="32" />;
}

/** Часы: при наведении на карточку стрелки ускоряются с того места, где были, без прыжка. */
function speedUpOnHover(svg: SVGSVGElement | null) {
  const card = svg?.closest('.stat, .chip--timer');
  if (!svg || !card) return;
  const rate = (r: number) => () => svg.getAnimations({ subtree: true }).forEach((a) => a.updatePlaybackRate(r));
  const fast = rate(10);
  const slow = rate(1);
  card.addEventListener('mouseenter', fast);
  card.addEventListener('mouseleave', slow);
  return () => {
    card.removeEventListener('mouseenter', fast);
    card.removeEventListener('mouseleave', slow);
  };
}

/** Цельные иконки: какая анимация двигает картинку. */
const MOTION: Record<Exclude<StatKind, 'playtime' | 'distance' | 'jumps' | 'fish'>, string> = {
  deaths: 'si-laugh',
  kills: 'si-slash',
  pvp: 'si-clash',
  blocks: 'si-dig',
  crafted: 'si-craft',
  dealt: 'si-beat',
  taken: 'si-block',
  trades: 'si-spin',
};

export function StatIcon({ kind }: { kind: StatKind }) {
  const common = { viewBox: '0 0 32 32', className: `si si--${kind}`, 'aria-hidden': true as const };
  switch (kind) {
    case 'playtime':
      return (
        <svg {...common} ref={speedUpOnHover}>
          <Layer src="playtime-face" />
          <Layer src="playtime-hour" className="si-hour" />
          <Layer src="playtime-min" className="si-min" />
        </svg>
      );
    case 'distance':
      return (
        <svg {...common}>
          <Layer src="distance-face" />
          <Layer src="distance-needle" className="si-needle" />
        </svg>
      );
    case 'jumps':
      return (
        <svg {...common}>
          <Layer src="jumps-trail" className="si-trail" />
          <Layer src="jumps-boot" className="si-hop" />
        </svg>
      );
    case 'fish':
      return (
        <svg {...common}>
          <g className="si-swim">
            <Layer src="fish-tail" className="si-tail" />
            <Layer src="fish-body" />
          </g>
          <circle className="si-bubble" cx="3" cy="8" r="1.6" fill="none" stroke="#9ad7ff" strokeWidth="1" />
          <circle className="si-bubble" cx="6" cy="4" r="1.1" fill="none" stroke="#9ad7ff" strokeWidth="1" style={{ animationDelay: '0.3s' }} />
        </svg>
      );
    default:
      return (
        <svg {...common}>
          <Layer src={kind} className={MOTION[kind]} />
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
