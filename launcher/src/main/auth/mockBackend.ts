import crypto from 'node:crypto';
import { HttpError } from './http';
import type { Backend } from './backend';
import type { Account, NewsItem, WipeInfo, WipeVote } from '../../shared/ipc';

/** Мок-режим (CONFIG.demoMode / ARBUZIK_DEMO=1): данные вместо бэкенда. */
const delay = (ms = 250) => new Promise((r) => setTimeout(r, ms));
const days = (n: number) => new Date(Date.now() + n * 86400000).toISOString();

let user = 'Arbuzik';
/**
 * Демо: у кого есть админ-режим. В настоящей сборке это решает ТОЛЬКО бэкенд (ADMIN_NAMES в .env),
 * здесь — просто чтобы посмотреть интерфейс без сервера.
 */
const DEMO_ADMINS = ['_ontopia_', 'duorii', 'vsbyte', 'arbuzik'];
const isAdmin = (name: string) => DEMO_ADMINS.includes(name.toLowerCase());
let myVote: WipeVote | null = null;
const votes: Record<WipeVote, number> = { m1: 6, plan: 41, w1: 23, w2: 12, w3: 7 };
// Сезон начался 16 дней назад (голосование уже открыто), вайп через 14 дней.
let season = { start: days(-16), next: days(14), votingOpen: true };
/** Аккаунт тестовой сборки. Ранг присылает сервер; пока игрок не заходил, его нет. */
export function demoAccount(name: string, rank = 'Игрок', rankColor?: string): Account {
  user = name;
  return { name, uuid: crypto.createHash('md5').update(name).digest('hex'), rank, rankColor, admin: isAdmin(name) };
}

const news: NewsItem[] = [
  {
    id: 'n1',
    kind: 'event',
    art: 'winter',
    title: 'Зимний ивент: снежные бои и подарки под ёлкой',
    date: days(-1),
    body: '**Зимний ивент стартовал!** На спавне выросла ёлка, а под ней — подарки за ежедневные задания.\n\n- снежные бои на арене каждый вечер в 20:00\n- новый квест «Морозный арбуз»\n- шапки и шарфы в магазине за арбузики',
  },
  {
    id: 'n2',
    kind: 'update',
    art: 'update',
    title: 'Обновление 1.21.11 и новые арбузные грядки',
    date: days(-4),
    body: 'Сервер переехал на **Minecraft 1.21.11**. Грядки теперь растут быстрее рядом с фонарями, а урожай можно продать на рынке.\n\n> Лаунчер обновит клиент сам — ничего делать не нужно.',
  },
  {
    id: 'n3',
    kind: 'news',
    art: 'vote',
    title: 'Голосование за дату вайпа открыто',
    date: days(-7),
    body: 'Половина сезона позади — голосование открыто! Выберите в профиле: вайп на неделю раньше, по плану или перенос на 1–3 недели. Голос можно изменить до самого вайпа.',
  },
  {
    id: 'n4',
    kind: 'news',
    art: 'fishing',
    title: 'Кастомная рыбалка: 40 новых рыб',
    date: days(-12),
    body: 'Ловите редкую **ледяную форель** в замёрзших озёрах — лунку можно пробить киркой.',
  },
];

function wipeInfo(): WipeInfo {
  const opensAt = new Date(Date.parse(season.start) + 15 * 86400000).toISOString();
  const open = season.votingOpen && Date.now() >= Date.parse(opensAt) && Date.now() < Date.parse(season.next);
  return { nextWipeAt: season.next, seasonStartAt: season.start, votingOpensAt: opensAt, votes: { ...votes }, myVote, votingOpen: open };
}

/** Всё, кроме аккаунтов, профиля и онлайна: их в тестовой сборке отдаёт сервер на этом ПК (localBackend.ts). */
type DemoData = Omit<
  Backend,
  'nickFree' | 'login' | 'register' | 'refresh' | 'changePassword' | 'gameSession' | 'profile' | 'status' | 'sessions' | 'revokeSession' | 'logoutAll'
>;

export const mockBackend: DemoData = {
  async licenceChallenge() {
    throw new HttpError(0, 'В тестовой сборке вход через Microsoft недоступен');
  },
  async licenceLogin() {
    throw new HttpError(0, 'В тестовой сборке вход через Microsoft недоступен');
  },
  async linkLicence() {},
  async unlinkLicence() {},
  async logout() {},
  async news() {
    await delay();
    return news;
  },
  async wipe() {
    await delay();
    return wipeInfo();
  },
  async voteWipe(_t, option) {
    await delay();
    if (!wipeInfo().votingOpen) throw new HttpError(403, 'Голосование откроется после середины сезона');
    if (myVote) votes[myVote]--;
    myVote = option;
    votes[option]++;
    return wipeInfo();
  },
  async redeemPromo(_t, code) {
    await delay(400);
    if (code.toUpperCase() === 'WINTER2026') return 'Промокод активирован: +150 арбузиков!';
    throw new HttpError(404, 'Промокод не найден или уже использован');
  },
  async changelog() {
    return [
      {
        version: '1.2.0',
        date: '2026-12-09',
        changes: [
          'Живые анимированные обложки новостей',
          'Фишки сервера — 3D-диорамы, как на сайте',
          '3D-скин в профиле как в Minecraft (64×64, второй слой)',
          'Голосование за вайп со второй половины сезона и вариант «−1 неделя»',
          'Полноэкранный режим (кнопка и F11), починен видео-фон',
          'Админ-режим для администраторов сервера',
        ],
      },
      { version: '1.0.0', date: '2026-12-01', changes: ['Первый релиз Arbuzik Land Client', 'Проверка файлов по подписанному манифесту', 'Вход через аккаунт сайта'] },
    ];
  },
  async adminNews(_t, n) {
    await delay(300);
    if (!isAdmin(user)) throw new HttpError(403, 'Нет прав администратора');
    news.unshift({ id: 'a' + Date.now(), kind: n.kind, title: n.title, body: n.body, art: n.art, cover: n.cover, date: new Date().toISOString() });
  },
  async adminWipe(_t, w) {
    await delay(300);
    if (!isAdmin(user)) throw new HttpError(403, 'Нет прав администратора');
    season = {
      start: w.seasonStartAt ?? season.start,
      next: w.nextWipeAt ?? season.next,
      votingOpen: w.votingOpen ?? season.votingOpen,
    };
    if (w.resetVotes) {
      (Object.keys(votes) as WipeVote[]).forEach((k) => (votes[k] = 0));
      myVote = null;
    }
  },
  async adminPromo(_t, p) {
    await delay(300);
    if (!isAdmin(user)) throw new HttpError(403, 'Нет прав администратора');
    if (!/^[A-Za-z0-9_-]{3,64}$/.test(p.code)) throw new HttpError(400, 'Некорректный код');
  },
};
