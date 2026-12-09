import { useEffect, useRef, useState } from 'react';
import { hasWebGL, loadShowcase } from '../lib/site3d';
import type { Lang } from '../../shared/ipc';
import { useI18n } from '../lib/i18n';
import {
  IconCheck,
  IconCoins,
  IconFish,
  IconGem,
  IconMap,
  IconShield,
  IconSnow,
  IconSprout,
  IconTrophy,
  IconUsers,
} from '../components/Icons';

type L = Record<Lang, string>;
interface Feature {
  id: string;
  Icon: typeof IconSnow;
  color: string;
  bg: string;
  title: L;
  text: L;
  points: Record<Lang, string[]>;
}

/** Те же фишки, что на сайте. Тексты можно править здесь. */
const FEATURES: Feature[] = [
  {
    id: 'melons', Icon: IconSprout, color: '#ff5a6e', bg: 'linear-gradient(135deg,#3a2a5c,#7a2f4a 60%,#ff5a6e)',
    title: { ru: 'Арбузные грядки', en: 'Watermelon farms' },
    text: { ru: 'Фирменная фишка сервера: свои сорта арбузов, удобрения и урожай, который продаётся на рынке за арбузики.', en: 'Our signature feature: custom melon varieties, fertilisers and harvests you can sell for watermelons.' },
    points: { ru: ['Редкие сорта с особыми свойствами', 'Рост быстрее рядом с фонарями', 'Продажа урожая на рынке'], en: ['Rare varieties with perks', 'Faster growth near lanterns', 'Sell your harvest on the market'] },
  },
  {
    id: 'fishing', Icon: IconFish, color: '#9ad7ff', bg: 'linear-gradient(135deg,#1f2a4a,#2d5a7a 60%,#9ad7ff)',
    title: { ru: 'Кастомная рыбалка', en: 'Custom fishing' },
    text: { ru: 'Десятки новых рыб с редкостью и весом, зимняя рыбалка в лунках и рыбацкие турниры.', en: 'Dozens of new fish with rarity and weight, ice fishing and tournaments.' },
    points: { ru: ['40+ видов рыб', 'Подлёдная рыбалка', 'Еженедельные турниры'], en: ['40+ fish species', 'Ice fishing', 'Weekly tournaments'] },
  },
  {
    id: 'winter', Icon: IconSnow, color: '#ffd38a', bg: 'linear-gradient(135deg,#2a2050,#5b3c74 55%,#ffb45a)',
    title: { ru: 'Зимний ивент', en: 'Winter event' },
    text: { ru: 'Ёлка на спавне, снежные бои, подарки за задания и зимние косметические предметы.', en: 'A tree at spawn, snowball fights, gifts for quests and winter cosmetics.' },
    points: { ru: ['Ежедневные подарки', 'Снежная арена', 'Уникальные шапки и шарфы'], en: ['Daily gifts', 'Snowball arena', 'Unique hats and scarves'] },
  },
  {
    id: 'claims', Icon: IconGem, color: '#5fd08a', bg: 'linear-gradient(135deg,#17302a,#2e6b4c 60%,#5fd08a)',
    title: { ru: 'Приват изумрудной рудой', en: 'Emerald ore claims' },
    text: { ru: 'Поставьте блок изумрудной руды — и территория 12×12 на всю высоту мира станет вашей. Без команд и регионов.', en: 'Place an emerald ore block and a 12×12 area, full world height, becomes yours. No commands needed.' },
    points: { ru: ['Зона 12×12 от бедрока до неба', 'Доступ друзьям в один клик', 'Защита от гриферов'], en: ['12×12 from bedrock to sky', 'One-click friend access', 'Griefing protection'] },
  },
  {
    id: 'economy', Icon: IconCoins, color: '#ffb45a', bg: 'linear-gradient(135deg,#3a2a1c,#7a5228 60%,#ffb45a)',
    title: { ru: 'Честная экономика', en: 'Fair economy' },
    text: { ru: 'Цены формирует спрос игроков, а не админ. Донат не продаёт ресурсы и преимущество в PvP.', en: 'Players set prices, not admins. Donations never sell resources or PvP advantage.' },
    points: { ru: ['Рынок игроков', 'Без pay-to-win', 'Валюта — арбузики'], en: ['Player market', 'No pay-to-win', 'Currency: watermelons'] },
  },
  {
    id: 'quests', Icon: IconMap, color: '#c9a7ff', bg: 'linear-gradient(135deg,#261c40,#4c3a7a 60%,#c9a7ff)',
    title: { ru: 'Сезонные квесты', en: 'Seasonal quests' },
    text: { ru: 'Каждый сезон — новая цепочка заданий с наградами и историей мира Arbuzik Land.', en: 'Every season brings a new quest line with rewards and lore.' },
    points: { ru: ['Сюжетные цепочки', 'Награды за сезон', 'Задания для команд'], en: ['Story chains', 'Season rewards', 'Team quests'] },
  },
  {
    id: 'top', Icon: IconTrophy, color: '#ffd38a', bg: 'linear-gradient(135deg,#3a2a1c,#8a6a2a 60%,#ffd38a)',
    title: { ru: 'Арбузный топ', en: 'Watermelon leaderboard' },
    text: { ru: 'Рейтинг лучших фермеров, рыбаков и строителей сезона с призами в конце.', en: 'A leaderboard of the best farmers, fishers and builders with prizes.' },
    points: { ru: ['Несколько категорий', 'Призы за сезон', 'Видно в профиле'], en: ['Several categories', 'Season prizes', 'Shown in your profile'] },
  },
  {
    id: 'launcher', Icon: IconShield, color: '#9ad7ff', bg: 'linear-gradient(135deg,#1c2440,#2a4a7a 60%,#9ad7ff)',
    title: { ru: 'Вход только через лаунчер', en: 'Launcher-only access' },
    text: { ru: 'На сервер пускают только из этого лаунчера: собственная авторизация, проверка файлов и модов. Читерам здесь неуютно.', en: 'You can only join from this launcher: our own auth plus file and mod verification.' },
    points: { ru: ['Свой сервер авторизации', 'Проверка подписи клиента', 'Античит на сервере'], en: ['Own auth server', 'Signed client files', 'Server-side anticheat'] },
  },
  {
    id: 'community', Icon: IconUsers, color: '#ff8b99', bg: 'linear-gradient(135deg,#3a1c2a,#7a2f4a 60%,#ff8b99)',
    title: { ru: 'Живое сообщество', en: 'Friendly community' },
    text: { ru: 'Сервер живёт с 2023 года: ивенты от игроков, стройки всем миром и админ, который всегда на связи.', en: 'Alive since 2023: player-run events, community builds and an admin who is always around.' },
    points: { ru: ['Ивенты от игроков', 'Telegram и Discord', 'Админ на связи'], en: ['Player-run events', 'Telegram and Discord', 'Admin is reachable'] },
  },
];

/**
 * Витрина фишек — те же живые воксельные диорамы, что на сайте (public/site/features.js + three.js):
 * арбузы растут, поплавок дёргается, грифер отскакивает от привата… Сцены листаются сами каждые 9 секунд.
 * Создаётся один раз; когда вкладка скрыта — рендер останавливается (IntersectionObserver внутри сцены).
 * Без WebGL (очень старая видеокарта) — прежний список с иконками.
 */
export function Features({ active }: { active: boolean }) {
  const { t } = useI18n();
  const root = useRef<HTMLDivElement>(null);
  const [mode, setMode] = useState<'loading' | '3d' | 'flat'>(() => (hasWebGL() ? 'loading' : 'flat'));

  useEffect(() => {
    if (mode !== 'loading') return;
    let alive = true;
    loadShowcase()
      .then(() => {
        if (!alive || !root.current) return;
        const h = window.AL_mountShowcase?.(root.current);
        setMode(h ? '3d' : 'flat');
      })
      .catch(() => alive && setMode('flat'));
    return () => {
      alive = false;
    };
    // монтируем один раз
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <div className={`page page--features${active ? '' : ' page--hidden'}`} aria-hidden={!active}>
      <div className="page-head">
        <div>
          <h1>{t('features.title')}</h1>
          <p>{t('features.subtitle')}</p>
        </div>
      </div>
      {mode === 'flat' ? (
        <FeaturesFlat />
      ) : (
        <div className={`showcase${mode === 'loading' ? ' showcase--loading' : ''}`} id="showcase" ref={root}>
          <div className="sc-list" role="tablist" aria-label={t('features.title')} aria-orientation="vertical" />
          <div className="sc-stage glass" id="sc-stage" role="tabpanel">
            <canvas className="sc-canvas" aria-hidden="true" />
            <div className="sc-cap">
              <span className="tag tag--lamp" />
              <h3 />
              <p />
            </div>
            <div className="sc-progress" aria-hidden="true">
              <i />
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

/** Запасной вариант без WebGL. */
function FeaturesFlat() {
  const { lang } = useI18n();
  const [sel, setSel] = useState(FEATURES[0].id);
  const f = FEATURES.find((x) => x.id === sel)!;

  return (
    <>
      <div className="features">
        <div className="feature-list glass" role="tablist" aria-orientation="vertical">
          {FEATURES.map(({ id, Icon, color, title }) => (
            <button key={id} role="tab" aria-selected={sel === id} className="feature-item" onClick={() => setSel(id)}>
              <span className="feature-item__ico" style={{ background: `${color}22`, color }}>
                <Icon />
              </span>
              {title[lang]}
            </button>
          ))}
        </div>
        <article className="feature-preview glass" role="tabpanel">
          <div className="feature-preview__art" style={{ background: f.bg }}>
            <f.Icon className="art" stroke="#fff6ec" strokeWidth={1.4} key={f.id} />
          </div>
          <div className="feature-preview__body" key={f.id}>
            <h2>{f.title[lang]}</h2>
            <p className="muted" style={{ margin: 0, fontSize: 16 }}>
              {f.text[lang]}
            </p>
            <div className="feature-points">
              {f.points[lang].map((p) => (
                <div key={p} className="feature-point">
                  <IconCheck />
                  {p}
                </div>
              ))}
            </div>
          </div>
        </article>
      </div>
    </>
  );
}
