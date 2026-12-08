import crypto from 'node:crypto';
import { HttpError } from './http';
import type { Backend, LoginResponse } from './backend';
import type { NewsItem, SessionInfo, WipeInfo, WipeVote } from '../../shared/ipc';
import { NAME_RE, PASSWORD_MIN } from '../../shared/ipc';

/** Мок-режим (CONFIG.demoMode / ARBUZIK_DEMO=1): данные для разработки интерфейса без бэкенда. */
const delay = (ms = 250) => new Promise((r) => setTimeout(r, ms));
const days = (n: number) => new Date(Date.now() + n * 86400000).toISOString();

let user = { name: 'Arbuzik', rank: 'Арбузный лорд', rankColor: '#ff5a6e' };
let myVote: WipeVote | null = null;
const votes = { plan: 41, w1: 23, w2: 12, w3: 7 };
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
    refreshToken: 'demo-refresh',
    account: { name, uuid: crypto.createHash('md5').update(name).digest('hex'), rank: user.rank, rankColor: user.rankColor },
  };
}

const news: NewsItem[] = [
  {
    id: 'n1',
    kind: 'event',
    title: 'Зимний ивент: снежные бои и подарки под ёлкой',
    date: days(-1),
    body: '**Зимний ивент стартовал!** На спавне выросла ёлка, а под ней — подарки за ежедневные задания.\n\n- снежные бои на арене каждый вечер в 20:00\n- новый квест «Морозный арбуз»\n- шапки и шарфы в магазине за арбузики',
  },
  {
    id: 'n2',
    kind: 'update',
    title: 'Обновление 1.21.11 и новые арбузные грядки',
    date: days(-4),
    body: 'Сервер переехал на **Minecraft 1.21.11**. Грядки теперь растут быстрее рядом с фонарями, а урожай можно продать на рынке.\n\n> Лаунчер обновит клиент сам — ничего делать не нужно.',
  },
  {
    id: 'n3',
    kind: 'news',
    title: 'Голосование за дату вайпа открыто',
    date: days(-7),
    body: 'Выберите в профиле: вайп по плану или перенос на 1–3 недели. Голос можно изменить до закрытия голосования.',
  },
  {
    id: 'n4',
    kind: 'news',
    title: 'Кастомная рыбалка: 40 новых рыб',
    date: days(-12),
    body: 'Ловите редкую **ледяную форель** в замёрзших озёрах — лунку можно пробить киркой.',
  },
];

function wipeInfo(): WipeInfo {
  return { nextWipeAt: days(17.4), votes: { ...votes }, myVote, votingOpen: true };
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
  async refresh() {
    await delay();
    return login(user.name);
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
        { label: 'Наиграно', value: '312 ч' },
        { label: 'Арбузов собрано', value: '18 450' },
        { label: 'Рыб поймано', value: '1 204' },
        { label: 'Квестов', value: '64' },
        { label: 'Место в арбузном топе', value: '#7' },
        { label: 'Приватов', value: '3' },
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
      { version: '1.0.0', date: '2026-12-01', changes: ['Первый релиз Arbuzik Land Client', 'Проверка файлов по подписанному манифесту', 'Вход через аккаунт сайта'] },
    ];
  },
  async gameSession() {
    return { accessToken: 'demo', uuid: crypto.createHash('md5').update(user.name).digest('hex'), name: user.name, guardKey: 'demo' };
  },
};
