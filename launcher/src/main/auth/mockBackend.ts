import crypto from 'node:crypto';
import { HttpError } from './http';
import type { Backend, LoginResponse } from './backend';
import type { NewsItem, SessionInfo, WipeInfo, WipeVote } from '../../shared/ipc';
import { NAME_RE, PASSWORD_MIN } from '../../shared/ipc';

/** Мок-режим (CONFIG.demoMode / ARBUZIK_DEMO=1): данные для разработки интерфейса без бэкенда. */
const delay = (ms = 250) => new Promise((r) => setTimeout(r, ms));
const days = (n: number) => new Date(Date.now() + n * 86400000).toISOString();

let user = { name: 'Arbuzik', rank: 'Арбузный лорд', rankColor: '#ff5a6e' };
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
const sessions: SessionInfo[] = [
  { id: 's1', device: 'Windows · Arbuzik Land Client', ip: '91.***.***.12', lastSeen: days(0), current: true },
  { id: 's2', device: 'Сайт · Chrome', ip: '91.***.***.12', lastSeen: days(-1), current: false },
  { id: 's3', device: 'Сайт · Safari (iPhone)', ip: '185.***.***.4', lastSeen: days(-6), current: false },
];

function login(name: string): LoginResponse {
  user = { ...user, name };
  return {
    accessToken: 'demo.' + crypto.randomBytes(8).toString('hex'),
    expiresIn: 900,
    refreshToken: `demo-refresh:${name}`, // ник внутри, чтобы после перезапуска окно вошло в тот же аккаунт
    account: { name, uuid: crypto.createHash('md5').update(name).digest('hex'), rank: user.rank, rankColor: user.rankColor, admin: isAdmin(name) },
  };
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

export const mockBackend: Backend = {
  async login(name, password) {
    await delay(500);
    if (!NAME_RE.test(name)) throw new HttpError(400, 'Ник: 3–16 символов, латиница, цифры и _');
    if (password.length < PASSWORD_MIN) throw new HttpError(401, 'Неверный ник или пароль');
    return login(name);
  },
  async register(name, password) {
    await delay(600);
    if (!NAME_RE.test(name)) throw new HttpError(400, 'Ник: 3–16 символов, латиница, цифры и _');
    if (password.length < PASSWORD_MIN) throw new HttpError(400, `Пароль — от ${PASSWORD_MIN} символов`);
    return login(name);
  },
  async licenceChallenge() {
    throw new HttpError(0, 'В тестовой сборке вход через Microsoft недоступен');
  },
  async licenceLogin() {
    throw new HttpError(0, 'В тестовой сборке вход через Microsoft недоступен');
  },
  async linkLicence() {},
  async unlinkLicence() {},
  async refresh(refreshToken) {
    await delay();
    const name = refreshToken.startsWith('demo-refresh:') ? refreshToken.slice('demo-refresh:'.length) : '';
    return login(NAME_RE.test(name) ? name : user.name);
  },
  async logout() {},
  async logoutAll() {
    sessions.splice(1);
  },
  async sessions() {
    await delay();
    return sessions;
  },
  async revokeSession(_t, id) {
    const i = sessions.findIndex((s) => s.id === id && !s.current);
    if (i >= 0) sessions.splice(i, 1);
  },
  async changePassword(_t, _o, n) {
    await delay(400);
    if (n.length < PASSWORD_MIN) throw new HttpError(400, `Пароль — от ${PASSWORD_MIN} символов`);
  },
  async status() {
    await delay();
    return { online: true, players: 37 + Math.floor(Math.random() * 6), max: 150, version: '1.21.11' };
  },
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
  async profile() {
    await delay(300);
    return {
      name: user.name,
      uuid: crypto.createHash('md5').update(user.name).digest('hex'),
      rank: user.rank,
      rankColor: user.rankColor,
      balance: 1280,
      createdAt: '2023-06-14T12:00:00Z',
      stats: [
        { key: 'playtime', label: 'Наиграно', value: '312 ч' },
        { key: 'melons', label: 'Арбузов собрано', value: '18 450' },
        { key: 'fish', label: 'Рыб поймано', value: '1 204' },
        { key: 'quests', label: 'Квестов', value: '64' },
        { key: 'top', label: 'Место в арбузном топе', value: '#7' },
        { key: 'claims', label: 'Приватов', value: '3' },
      ],
      links: [
        { id: 'telegram', title: 'Telegram', linked: true, handle: '@arbuzik' },
        { id: 'discord', title: 'Discord', linked: false },
        { id: 'email', title: 'E-mail', linked: true, handle: 'a***@mail.ru' },
      ],
    };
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
    if (!isAdmin(user.name)) throw new HttpError(403, 'Нет прав администратора');
    news.unshift({ id: 'a' + Date.now(), kind: n.kind, title: n.title, body: n.body, art: n.art, cover: n.cover, date: new Date().toISOString() });
  },
  async adminWipe(_t, w) {
    await delay(300);
    if (!isAdmin(user.name)) throw new HttpError(403, 'Нет прав администратора');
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
    if (!isAdmin(user.name)) throw new HttpError(403, 'Нет прав администратора');
    if (!/^[A-Za-z0-9_-]{3,64}$/.test(p.code)) throw new HttpError(400, 'Некорректный код');
  },
  async gameSession() {
    return { accessToken: 'demo', uuid: crypto.createHash('md5').update(user.name).digest('hex'), name: user.name, guardKey: 'demo' };
  },
};
