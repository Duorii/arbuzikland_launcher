import type { ReactNode } from 'react';
import type { NewsArt as Art, NewsItem } from '../../shared/ipc';
import { NEWS_ARTS } from '../../shared/ipc';

/**
 * Живые обложки новостей: маленькие анимированные сценки в стиле сайта (блоки, снег, фонари).
 * Чистый SVG + CSS-анимации (transform/opacity) — ничего не качается, 60 кадров/с даже на слабом ПК.
 * Тему задаёт админ (поле art), иначе она подбирается по словам в заголовке и тексте.
 */

const GUESS: [RegExp, Art][] = [
  [/зим|снег|снеж|ёлк|елк|новог|мороз|подар|winter|snow|christmas/i, 'winter'],
  [/вайп|wipe|сезон/i, 'wipe'],
  [/голос|vote|опрос/i, 'vote'],
  [/рыб|fish|удочк|улов/i, 'fishing'],
  [/арбуз|гряд|урожа|ферм|melon|farm/i, 'farm'],
  [/обновл|версия|патч|update|лаунчер|1\.\d+/i, 'update'],
  [/стро|постро|build|конкурс/i, 'build'],
  [/ивент|турнир|праздн|event|фейерв/i, 'event'],
];

export function pickArt(item: Pick<NewsItem, 'art' | 'kind' | 'title' | 'body'>): Art {
  if (item.art && (NEWS_ARTS as readonly string[]).includes(item.art)) return item.art;
  const text = `${item.title} ${item.body.slice(0, 400)}`;
  for (const [re, art] of GUESS) if (re.test(text)) return art;
  return item.kind === 'update' ? 'update' : item.kind === 'event' ? 'event' : 'news';
}

/** Детерминированный «рандом» — снежинки и звёзды стоят одинаково при каждом рендере. */
function rand(seed: number) {
  let s = seed >>> 0;
  return () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 4294967296;
  };
}

function Stars({ n = 14, seed = 7, h = 90 }: { n?: number; seed?: number; h?: number }) {
  const r = rand(seed);
  return (
    <g className="na-stars">
      {Array.from({ length: n }, (_, i) => (
        <rect key={i} x={Math.round(r() * 320)} y={Math.round(r() * h)} width={2} height={2} fill="#fff6ec" style={{ animationDelay: `${(r() * 3).toFixed(2)}s` }} />
      ))}
    </g>
  );
}

function Snow({ n = 26, seed = 3 }: { n?: number; seed?: number }) {
  const r = rand(seed);
  return (
    <g className="na-snow">
      {Array.from({ length: n }, (_, i) => {
        const s = r() < 0.3 ? 3 : 2;
        return (
          <rect
            key={i}
            x={Math.round(r() * 320)}
            y={-10}
            width={s}
            height={s}
            fill="#fff"
            opacity={0.55 + r() * 0.45}
            style={{ animationDuration: `${(4 + r() * 5).toFixed(2)}s`, animationDelay: `${(-r() * 9).toFixed(2)}s` }}
          />
        );
      })}
    </g>
  );
}

/** Блок 16×16 «как в игре» — две грани для объёма. */
function Block({ x, y, s = 20, top, side, dark, className, style }: { x: number; y: number; s?: number; top: string; side: string; dark?: string; className?: string; style?: React.CSSProperties }) {
  return (
    <g className={className} style={style}>
      <rect x={x} y={y} width={s} height={s} fill={side} />
      <rect x={x} y={y} width={s} height={s * 0.28} fill={top} />
      {dark && <rect x={x} y={y + s * 0.6} width={s} height={s * 0.4} fill={dark} opacity={0.5} />}
    </g>
  );
}

function Melon({ x, y, s = 22, className, style }: { x: number; y: number; s?: number; className?: string; style?: React.CSSProperties }) {
  const u = s / 8;
  return (
    <g className={className} style={style}>
      <rect x={x} y={y} width={s} height={s} fill="#3f9a4e" />
      {[0, 2, 4, 6].map((k) => (
        <rect key={k} x={x + k * u} y={y} width={u} height={s} fill="#2c7a3a" />
      ))}
      <rect x={x} y={y} width={s} height={u} fill="#6fcf6a" />
    </g>
  );
}

function Lantern({ x, y }: { x: number; y: number }) {
  return (
    <g>
      <rect x={x + 3} y={y + 14} width={4} height={40} fill="#3a2a1c" />
      <circle className="na-glow" cx={x + 5} cy={y + 8} r={22} fill="url(#na-lamp)" />
      <rect x={x} y={y} width={10} height={14} fill="#ffd38a" />
      <rect x={x} y={y} width={10} height={3} fill="#5a3a24" />
    </g>
  );
}

function Winter() {
  const lights = [
    [160, 62, '#ff5a6e'], [150, 80, '#ffd38a'], [172, 84, '#9ad7ff'], [142, 100, '#5fd08a'],
    [166, 104, '#ff5a6e'], [182, 102, '#ffd38a'], [136, 120, '#9ad7ff'], [158, 124, '#ffd38a'], [186, 122, '#ff5a6e'],
  ] as const;
  return (
    <>
      <rect width="320" height="180" fill="url(#na-night)" />
      <Stars />
      <circle cx="262" cy="34" r="14" fill="#fff6ec" opacity="0.9" />
      <circle cx="268" cy="30" r="13" fill="#2a2050" />
      <path d="M0 140 Q80 122 160 136 T320 132 V180 H0Z" fill="#dfe6f7" />
      <path d="M0 156 Q100 146 200 156 T320 152 V180 H0Z" fill="#c9d2e6" />
      {/* ёлка */}
      <g className="na-sway" style={{ transformOrigin: '160px 140px' }}>
        <rect x="155" y="128" width="10" height="14" fill="#5a3a24" />
        <path d="M160 46 L194 132 H126Z" fill="#1f6a3e" />
        <path d="M160 46 L186 110 H134Z" fill="#2c8a50" />
        <path d="M160 46 L178 88 H142Z" fill="#3aa35f" />
        <path d="M138 96 L182 90 M132 116 L190 108" stroke="#fff6ec" strokeWidth="2" opacity="0.7" />
        {lights.map(([x, y, c], i) => (
          <circle key={i} className="na-blink" cx={x} cy={y} r={3} fill={c} style={{ animationDelay: `${(i * 0.23).toFixed(2)}s` }} />
        ))}
        <path className="na-twinkle" d="M160 36 l3 7 7 1 -5 5 1 7 -6 -3 -6 3 1 -7 -5 -5 7 -1z" fill="#ffd38a" />
      </g>
      {/* подарки */}
      <g className="na-hop">
        <rect x="102" y="132" width="20" height="16" fill="#ff5a6e" />
        <rect x="110" y="132" width="4" height="16" fill="#ffd38a" />
        <rect x="100" y="128" width="24" height="5" fill="#ff7a86" />
      </g>
      <g className="na-hop" style={{ animationDelay: '0.5s' }}>
        <rect x="200" y="134" width="18" height="14" fill="#5fd08a" />
        <rect x="207" y="134" width="4" height="14" fill="#fff6ec" />
        <rect x="198" y="130" width="22" height="5" fill="#7fe3a5" />
      </g>
      {/* снеговик */}
      <g className="na-bob">
        <circle cx="60" cy="140" r="13" fill="#fff" />
        <circle cx="60" cy="118" r="9" fill="#fff" />
        <rect x="54" y="106" width="12" height="4" fill="#241a2e" />
        <rect x="56" y="98" width="8" height="9" fill="#241a2e" />
        <rect x="60" y="118" width="7" height="2" fill="#ffb45a" />
        <rect x="52" y="125" width="16" height="3" fill="#ff5a6e" />
      </g>
      <Snow />
    </>
  );
}

function Update() {
  const gear = (cx: number, cy: number, r: number, teeth: number) => {
    const pts: string[] = [];
    for (let i = 0; i < teeth * 2; i++) {
      const a = (i / (teeth * 2)) * Math.PI * 2;
      const rr = i % 2 ? r : r * 1.22;
      pts.push(`${(cx + Math.cos(a) * rr).toFixed(1)},${(cy + Math.sin(a) * rr).toFixed(1)}`);
    }
    return pts.join(' ');
  };
  return (
    <>
      <rect width="320" height="180" fill="url(#na-dusk)" />
      <Stars n={8} seed={11} h={60} />
      <g className="na-spin" style={{ transformOrigin: '110px 96px' }}>
        <polygon points={gear(110, 96, 38, 10)} fill="#3a2a5c" stroke="#9ad7ff" strokeWidth="2" strokeOpacity="0.5" />
        <circle cx="110" cy="96" r="14" fill="#241a3a" />
      </g>
      <g className="na-spin-rev" style={{ transformOrigin: '170px 62px' }}>
        <polygon points={gear(170, 62, 20, 8)} fill="#4a3570" stroke="#ffd38a" strokeWidth="2" strokeOpacity="0.5" />
        <circle cx="170" cy="62" r="7" fill="#241a3a" />
      </g>
      {/* арбуз-дольки поднимаются по стрелке версии */}
      <g className="na-rise">
        <path d="M228 140 V70" stroke="#5fd08a" strokeWidth="8" strokeLinecap="square" />
        <path d="M212 86 L228 66 L244 86" fill="none" stroke="#5fd08a" strokeWidth="8" strokeLinecap="square" strokeLinejoin="miter" />
      </g>
      <g className="na-bob" style={{ animationDelay: '0.4s' }}>
        <path d="M252 120 A26 26 0 0 0 304 120 Z" fill="#2f9e5e" />
        <path d="M256 120 A22 22 0 0 0 300 120 Z" fill="#ff5a6e" />
        <rect x="270" y="126" width="3" height="4" fill="#241a2e" />
        <rect x="284" y="126" width="3" height="4" fill="#241a2e" />
        <rect x="277" y="133" width="3" height="4" fill="#241a2e" />
      </g>
      {[0, 1, 2, 3, 4].map((i) => (
        <rect key={i} className="na-spark" x={200 + i * 22} y={150} width={4} height={4} fill={i % 2 ? '#ffd38a' : '#9ad7ff'} style={{ animationDelay: `${i * 0.35}s` }} />
      ))}
      <rect x="0" y="158" width="320" height="22" fill="#241a3a" />
    </>
  );
}

function Vote({ wipe }: { wipe?: boolean }) {
  return (
    <>
      <rect width="320" height="180" fill="url(#na-dusk)" />
      <Stars n={10} seed={23} h={70} />
      {/* урна */}
      <rect x="112" y="96" width="96" height="62" rx="4" fill="#3a2a5c" />
      <rect x="112" y="96" width="96" height="12" fill="#4a3570" />
      <rect x="140" y="100" width="40" height="4" fill="#17121f" />
      <path d="M146 130 l8 8 16 -16" stroke="#5fd08a" strokeWidth="6" fill="none" className="na-pop" />
      {/* бюллетени по очереди падают в щель */}
      {[0, 1, 2].map((i) => (
        <g key={i} className="na-ballot" style={{ animationDelay: `${i * 1.1}s` }}>
          <rect x="148" y="40" width="24" height="30" fill="#fff6ec" />
          <rect x="152" y="46" width="16" height="3" fill={['#ff5a6e', '#5fd08a', '#ffb45a'][i]} />
          <rect x="152" y="53" width="12" height="3" fill="#c9bccf" />
        </g>
      ))}
      {wipe ? (
        /* песочные часы сезона */
        <g className="na-flip" style={{ transformOrigin: '262px 108px' }}>
          <path d="M244 72 H280 L262 108 L280 144 H244 L262 108Z" fill="#9ad7ff" fillOpacity="0.18" stroke="#9ad7ff" strokeWidth="3" />
          <path className="na-sand-top" d="M250 78 H274 L262 102Z" fill="#ffd38a" />
          <path className="na-sand-bot" d="M250 140 H274 L262 118Z" fill="#ffd38a" />
          <rect x="240" y="66" width="44" height="6" fill="#5a3a24" />
          <rect x="240" y="144" width="44" height="6" fill="#5a3a24" />
        </g>
      ) : (
        /* календарь: листки улетают */
        <g>
          <rect x="236" y="82" width="56" height="62" fill="#fff6ec" />
          <rect x="236" y="82" width="56" height="16" fill="#ff5a6e" />
          <text x="264" y="132" textAnchor="middle" fontFamily="Unbounded, sans-serif" fontWeight="800" fontSize="26" fill="#241a2e">15</text>
          <g className="na-page">
            <rect x="236" y="98" width="56" height="46" fill="#efe4da" />
            <text x="264" y="132" textAnchor="middle" fontFamily="Unbounded, sans-serif" fontWeight="800" fontSize="26" fill="#8a7a94">14</text>
          </g>
        </g>
      )}
      <Lantern x={40} y={92} />
      <rect x="0" y="158" width="320" height="22" fill="#241a3a" />
    </>
  );
}

function Fishing() {
  return (
    <>
      <rect width="320" height="180" fill="url(#na-night)" />
      <Stars n={12} seed={31} h={70} />
      <circle cx="70" cy="40" r="13" fill="#fff6ec" opacity="0.85" />
      <rect x="0" y="104" width="320" height="76" fill="#1c3a5c" />
      <g className="na-waves">
        {[0, 1, 2].map((row) => (
          <path key={row} d={`M-40 ${112 + row * 20} q20 -6 40 0 t40 0 t40 0 t40 0 t40 0 t40 0 t40 0 t40 0 t40 0 t40 0`} stroke="#9ad7ff" strokeOpacity={0.35 - row * 0.08} strokeWidth="3" fill="none" />
        ))}
      </g>
      <rect x="60" y="106" width="22" height="6" fill="#fff6ec" opacity="0.3" className="na-shimmer" />
      {/* мостик и удочка */}
      <rect x="226" y="96" width="94" height="10" fill="#7a5228" />
      <rect x="236" y="106" width="6" height="40" fill="#5a3a24" />
      <rect x="300" y="106" width="6" height="40" fill="#5a3a24" />
      <path d="M258 96 L196 40" stroke="#c98d62" strokeWidth="4" />
      <path className="na-line" d="M196 40 L172 112" stroke="#fff6ec" strokeOpacity="0.7" strokeWidth="1.5" />
      <g className="na-bobber">
        <rect x="168" y="106" width="8" height="8" fill="#ff5a6e" />
        <rect x="168" y="110" width="8" height="4" fill="#fff6ec" />
      </g>
      {/* рыба выпрыгивает */}
      <g className="na-jump">
        <path d="M0 0 q12 -10 24 0 q-12 10 -24 0z" fill="#ffd38a" />
        <path d="M24 0 l8 -6 v12z" fill="#ffb45a" />
        <rect x="5" y="-3" width="3" height="3" fill="#241a2e" />
      </g>
    </>
  );
}

function Farm() {
  return (
    <>
      <rect width="320" height="180" fill="url(#na-night)" />
      <Stars n={10} seed={41} h={60} />
      <path d="M0 120 H320 V180 H0Z" fill="#5a3a24" />
      <rect x="0" y="116" width="320" height="8" fill="#dfe6f7" />
      {[0, 1, 2, 3].map((i) => (
        <rect key={i} x={30 + i * 70} y={130} width={50} height={8} fill="#3a2414" />
      ))}
      <Lantern x={8} y={62} />
      <Lantern x={300} y={62} />
      {/* арбузы растут по очереди */}
      {[0, 1, 2, 3].map((i) => (
        <Melon key={i} x={44 + i * 70} y={96} s={24} className="na-grow" style={{ animationDelay: `${i * 0.6}s`, transformOrigin: `${56 + i * 70}px 120px` }} />
      ))}
      {[0, 1, 2, 3, 4].map((i) => (
        <g key={i} className="na-sway" style={{ transformOrigin: `${24 + i * 70}px 120px`, animationDelay: `${i * 0.3}s` }}>
          <path d={`M${24 + i * 70} 120 v-12 m0 4 h-6 m6 -2 h6`} stroke="#5fd08a" strokeWidth="3" />
        </g>
      ))}
      {[0, 1, 2, 3, 4, 5].map((i) => (
        <rect key={i} className="na-spark" x={50 + i * 44} y={86} width={3} height={3} fill="#7fe3a5" style={{ animationDelay: `${i * 0.4}s` }} />
      ))}
    </>
  );
}

function Fireworks() {
  const bursts = [
    [80, 56, '#ff5a6e', 0],
    [230, 44, '#ffd38a', 0.9],
    [160, 70, '#9ad7ff', 1.6],
    [270, 86, '#5fd08a', 2.3],
  ] as const;
  return (
    <>
      <rect width="320" height="180" fill="url(#na-night)" />
      <Stars n={16} seed={51} />
      {bursts.map(([x, y, c, d], i) => (
        <g key={i} className="na-burst" style={{ animationDelay: `${d}s`, transformOrigin: `${x}px ${y}px` }}>
          {Array.from({ length: 10 }, (_, k) => {
            const a = (k / 10) * Math.PI * 2;
            return <rect key={k} x={x + Math.cos(a) * 26 - 2} y={y + Math.sin(a) * 26 - 2} width={4} height={4} fill={c} />;
          })}
          <rect x={x - 3} y={y - 3} width={6} height={6} fill="#fff6ec" />
        </g>
      ))}
      {/* домики со светом в окнах */}
      <path d="M0 150 H320 V180 H0Z" fill="#c9d2e6" />
      {[20, 120, 220].map((x, i) => (
        <g key={i}>
          <rect x={x} y={112} width={60} height={40} fill="#3a2a1c" />
          <path d={`M${x - 6} 114 L${x + 30} 90 L${x + 66} 114Z`} fill="#dfe6f7" />
          <rect className="na-blink" x={x + 10} y={124} width={12} height={12} fill="#ffd38a" style={{ animationDelay: `${i * 0.7}s` }} />
          <rect x={x + 36} y={124} width={12} height={12} fill="#ffb45a" />
        </g>
      ))}
      <Snow n={14} seed={9} />
    </>
  );
}

function Build() {
  return (
    <>
      <rect width="320" height="180" fill="url(#na-dusk)" />
      <Stars n={8} seed={61} h={50} />
      <rect x="0" y="150" width="320" height="30" fill="#c9d2e6" />
      {[0, 1, 2, 3, 4, 5, 6, 7].map((i) => {
        const col = i % 4;
        const row = Math.floor(i / 4);
        return (
          <Block
            key={i}
            x={110 + col * 24}
            y={126 - row * 24}
            s={24}
            top={row ? '#dfe6f7' : '#9a8ca4'}
            side={row ? '#8a7a94' : '#6a5a74'}
            className="na-drop"
            style={{ animationDelay: `${i * 0.35}s` }}
          />
        );
      })}
      <Melon x={146} y={54} s={24} className="na-drop" style={{ animationDelay: '2.8s' }} />
      <Lantern x={60} y={96} />
      <Lantern x={250} y={96} />
    </>
  );
}

function NewsDefault() {
  return (
    <>
      <rect width="320" height="180" fill="url(#na-dusk)" />
      <Stars n={14} seed={71} />
      <g className="na-orbit" style={{ transformOrigin: '160px 92px' }}>
        {[0, 1, 2, 3, 4, 5].map((i) => {
          const a = (i / 6) * Math.PI * 2;
          return <rect key={i} x={160 + Math.cos(a) * 58 - 3} y={92 + Math.sin(a) * 30 - 3} width={6} height={6} fill={['#ff5a6e', '#ffd38a', '#5fd08a'][i % 3]} />;
        })}
      </g>
      <g className="na-bob">
        <path d="M118 84 A42 42 0 0 0 202 84 Z" fill="#2f9e5e" />
        <path d="M124 84 A36 36 0 0 0 196 84 Z" fill="#ff5a6e" />
        {[140, 156, 172, 148, 164].map((x, i) => (
          <rect key={i} x={x} y={i < 3 ? 92 : 104} width={4} height={6} fill="#241a2e" />
        ))}
      </g>
      <rect x="0" y="150" width="320" height="30" fill="#241a3a" />
    </>
  );
}

const SCENES: Record<Art, () => ReactNode> = {
  winter: Winter,
  update: Update,
  vote: () => <Vote />,
  wipe: () => <Vote wipe />,
  fishing: Fishing,
  farm: Farm,
  event: Fireworks,
  build: Build,
  news: NewsDefault,
};

const isVideo = (u: string) => /\.(mp4|webm)(\?|#|$)/i.test(u);

/** Обложка новости: видео/картинка от админа или встроенная живая сценка. */
export function NewsCover({ item, className, anchor = 'center' }: { item: NewsItem; className?: string; anchor?: 'center' | 'bottom' }) {
  if (item.cover) {
    return isVideo(item.cover) ? (
      <video className={`na-media ${className ?? ''}`} src={item.cover} muted loop autoPlay playsInline preload="metadata" disablePictureInPicture />
    ) : (
      <img className={`na-media ${className ?? ''}`} src={item.cover} alt="" decoding="async" />
    );
  }
  const art = pickArt(item);
  const Scene = SCENES[art];
  return (
    <svg className={`na na--${art} ${className ?? ''}`} viewBox="0 0 320 180" preserveAspectRatio={anchor === 'bottom' ? 'xMidYMax slice' : 'xMidYMid slice'} shapeRendering="crispEdges" aria-hidden="true">
      <defs>
        <linearGradient id="na-night" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#17122a" />
          <stop offset="0.6" stopColor="#2a2050" />
          <stop offset="1" stopColor="#5b3c74" />
        </linearGradient>
        <linearGradient id="na-dusk" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#241a3a" />
          <stop offset="0.55" stopColor="#5b3c74" />
          <stop offset="1" stopColor="#c56a6a" />
        </linearGradient>
        <radialGradient id="na-lamp">
          <stop offset="0" stopColor="#ffd38a" stopOpacity="0.55" />
          <stop offset="1" stopColor="#ffb45a" stopOpacity="0" />
        </radialGradient>
      </defs>
      <Scene />
    </svg>
  );
}
