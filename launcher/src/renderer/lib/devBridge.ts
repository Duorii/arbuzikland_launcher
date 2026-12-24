import type { Account, ArbuzikApi, NewsItem, PlayState, Settings, UpdateState, WipeInfo } from '../../shared/ipc';

/** Мок моста для разработки интерфейса в браузере (без Electron). В прод-сборку не попадает. */
export function createDevBridge(): ArbuzikApi {
  const wait = (ms = 250) => new Promise((r) => setTimeout(r, ms));
  const days = (n: number) => new Date(Date.now() + n * 86400000).toISOString();
  let licence = false;
  let settings: Settings = { memoryMb: 4096, width: 1280, height: 720, fullscreen: false, animatedBackground: true, motion: true, lang: 'ru', closeOnLaunch: false, closeToTray: true };
  let play: PlayState = { phase: 'idle' };
  const listeners = new Set<(s: PlayState) => void>();
  const setPlay = (s: PlayState) => {
    play = s;
    listeners.forEach((l) => l(s));
    return s;
  };
  const early = new URLSearchParams(location.search).get('season') === 'early';
  let wipe: WipeInfo = {
    nextWipeAt: days(early ? 25 : 14),
    seasonStartAt: days(early ? -5 : -16),
    votingOpensAt: days(early ? 10 : -1),
    votes: { m1: 6, plan: 41, w1: 23, w2: 12, w3: 7 },
    myVote: null,
    votingOpen: !early,
  };
  const news: NewsItem[] = [
    { id: 'n1', kind: 'event', art: 'winter', title: 'Зимний ивент: снежные бои и подарки под ёлкой', date: days(-1), body: '**Зимний ивент стартовал!** На спавне выросла ёлка, а под ней — подарки за ежедневные задания.\n\n- снежные бои на арене каждый вечер в 20:00\n- новый квест «Морозный арбуз»\n- шапки и шарфы в магазине за арбузики' },
    { id: 'n2', kind: 'update', art: 'update', title: 'Обновление 1.21.11 и новые арбузные грядки', date: days(-4), body: 'Сервер переехал на **Minecraft 1.21.11**. Грядки теперь растут быстрее рядом с фонарями.\n\n> Лаунчер обновит клиент сам — ничего делать не нужно.' },
    { id: 'n3', kind: 'news', art: 'vote', title: 'Голосование за дату вайпа открыто', date: days(-7), body: 'Выберите в профиле: вайп по плану или перенос на 1–3 недели.' },
    { id: 'n4', kind: 'news', title: 'Кастомная рыбалка: 40 новых рыб', date: days(-12), body: 'Ловите редкую **ледяную форель** в замёрзших озёрах.' },
  ];
  const ok = <T,>(data: T) => ({ ok: true, data });
  const demo: Account = { name: 'Arbuzik', uuid: '0f5e2b6c7d8e4f00a1b2c3d4e5f60718', rank: 'Арбузный лорд', rankColor: '#ff5a6e' };
  // ?auth=0 — никто не вошёл; ?accounts=1 — один аккаунт в списке, иначе несколько (у последнего вход устарел).
  const q = new URLSearchParams(location.search);
  let saved: (Account & { expired: boolean })[] =
    q.get('auth') === '0' ? [] : [demo, { ...demo, name: 'Morozny_Fermer', rank: 'Рыцарь', rankColor: '#9ad7ff' }, { ...demo, name: 'Vika', rank: 'Крестьянин', rankColor: '#5fd08a', expired: true }].slice(0, q.get('accounts') === '1' ? 1 : 3).map((a) => ({ expired: false, ...a }));
  let active: string | undefined = saved[0]?.name;
  const current = () => saved.find((a) => a.name === active) ?? null;
  const enter = (name: string) => {
    saved = [...saved.filter((a) => a.name !== name), { ...demo, name, expired: false }];
    active = name;
    return { ok: true, account: current()! };
  };
  const remove = (name: string | undefined) => {
    saved = saved.filter((a) => a.name !== name);
    if (active === name) active = undefined;
  };
  let fs = false;
  // ?update=downloading | ready — посмотреть окно обновления.
  const upd = new URLSearchParams(location.search).get('update');
  const update: UpdateState = upd === 'ready' ? { status: 'ready', version: '1.2.99' } : upd === 'downloading' ? { status: 'downloading', version: '1.2.99', percent: 64 } : { status: 'idle' };
  const winL = new Set<(s: { maximized: boolean; fullscreen: boolean }) => void>();

  return {
    app: {
      info: async () => ({ version: '1.0.0', platform: 'win32', arch: 'x64', demoMode: true, totalMemoryMb: 16384, gameDir: 'C:\\Users\\player\\AppData\\Roaming\\.arbuzikland', instance: 1 }),
      minimize: () => undefined,
      toggleMaximize: () => undefined,
      toggleFullscreen: () => {
        fs = !fs;
        winL.forEach((l) => l({ maximized: false, fullscreen: fs }));
      },
      windowState: async () => ({ maximized: false, fullscreen: fs }),
      onWindowState: (cb) => (winL.add(cb), () => winL.delete(cb)),
      close: () => undefined,
      openExternal: async (u) => (console.info('open', u), true),
      copyText: async (t) => console.info('copy', t),
    },
    auth: {
      current: async () => current(),
      accounts: async () => saved.map((a) => ({ ...a, active: a.name === active })),
      switchTo: async (n) => {
        await wait(300);
        const a = saved.find((x) => x.name === n);
        if (!a || a.expired) return { ok: false, error: 'Вход устарел — введите пароль ещё раз', expired: true };
        active = n;
        return { ok: true, account: a };
      },
      remove: async (n) => remove(n),
      nickFree: async (n) => (await wait(200), n.toLowerCase() !== 'arbuzik'),
      login: async (n) => (await wait(400), enter(n)),
      register: async (n) => (await wait(400), enter(n)),
      loginMicrosoft: async () => (await wait(400), enter(demo.name)),
      linkMicrosoft: async () => (await wait(400), (licence = true), ok(null)),
      unlinkMicrosoft: async () => ((licence = false), ok(null)),
      logout: async () => remove(active),
      logoutAll: async () => (remove(active), ok(null)),
      sessions: async () => ok([
        { id: 's1', device: 'Windows 11 · Arbuzik Land Client', ip: '91.***.***.12', lastSeen: days(0), current: true },
        { id: 's2', device: 'Сайт · Chrome', ip: '91.***.***.12', lastSeen: days(-1), current: false },
      ]),
      revokeSession: async () => ok(null),
      changePassword: async () => (await wait(300), ok(null)),
    },
    data: {
      status: async () => (await wait(), ok({ online: true, players: 42, max: 150, version: '1.21.11' })),
      news: async () => (await wait(), ok(news)),
      wipe: async () => ok(wipe),
      voteWipe: async (o) => {
        const v = { ...wipe.votes };
        if (wipe.myVote) v[wipe.myVote]--;
        v[o]++;
        wipe = { ...wipe, votes: v, myVote: o };
        return ok(wipe);
      },
      profile: async () => (await wait(300), ok({
        name: active ?? '', licence, createdAt: '2023-06-14T12:00:00Z',
        game: {
          name: active ?? '', uuid: demo.uuid, online: true, updatedAt: Date.now(), rank: 'Чародей', rankColor: '#ffd38a', rankIcon: 'rune', coins: 18450, slices: 1280, claims: 3,
          stats: { playtime: 22464000, distance: 48210000, jumps: 81200, deaths: 42, mobKills: 3120, playerKills: 17, mined: 128400, crafted: 9100, damageDealt: 482000, damageTaken: 96000, fish: 1204, trades: 310 },
        },
        links: [{ id: 'telegram', title: 'Telegram', linked: true, handle: '@arbuzik' }, { id: 'discord', title: 'Discord', linked: false }, { id: 'email', title: 'E-mail', linked: true, handle: 'a***@mail.ru' }],
      })),
      redeemPromo: async (c) => (c.toUpperCase() === 'WINTER2026' ? ok({ message: 'Промокод активирован: +150 арбузиков!' }) : { ok: false, error: 'Промокод не найден или уже использован' }),
      changelog: async () => ok([{ version: '1.0.0', date: '2026-12-01', changes: ['Первый релиз Arbuzik Land Client', 'Проверка файлов по подписанному манифесту', 'Вход через аккаунт сайта'] }]),
    },
    game: {
      state: async () => play,
      check: async () => {
        for (let i = 0; i <= 10; i++) (setPlay({ phase: 'checking', progress: i / 10 }), await wait(60));
        return setPlay({ phase: 'ready' });
      },
      play: async () => {
        for (let i = 0; i <= 10; i++) (setPlay({ phase: 'checking', progress: i / 10, filesDone: i * 42, filesTotal: 420 }), await wait(50));
        for (let i = 0; i <= 40; i++) (setPlay({ phase: 'downloading', progress: i / 40, bytesDone: i * 1e7, bytesTotal: 4e8, filesDone: i * 10, filesTotal: 400, speedBps: 1.8e7 }), await wait(90));
        setPlay({ phase: 'launching', message: 'play.arbuzikland.fun:25565' });
        await wait(900);
        setPlay({ phase: 'running', message: 'play.arbuzikland.fun:25565' });
        setTimeout(() => setPlay({ phase: 'ready' }), 6000);
        return play;
      },
      repair: async () => setPlay({ phase: 'ready' }),
      openFolder: async () => undefined,
      readLog: async () => '[INFO] demo log',
      onState: (cb) => (listeners.add(cb), () => listeners.delete(cb)),
    },
    settings: {
      get: async () => settings,
      set: async (p) => (settings = { ...settings, ...p }),
    },
    updater: {
      state: async () => update,
      install: () => undefined,
      check: () => undefined,
      onState: () => () => undefined,
    },
  };
}
