/**
 * ЕДИНЫЙ КОНФИГ ЛАУНЧЕРА — аналог js/config.js на сайте.
 * Все ссылки, соцсети, адреса API и сервера меняются только здесь.
 * Секретов здесь быть не должно: файл попадает в сборку и виден любому.
 */
/**
 * Хост бэкенда: API, файлы клиента, обновления лаунчера, скины.
 * Отдельный поддомен, потому что сам сайт arbuzikland.fun живёт на Vercel.
 * DNS: A-запись api.arbuzikland.fun → IP сервера, где запущены backend и nginx (deploy/nginx).
 */
const BACKEND_HOST = 'api.arbuzikland.fun';
const BACKEND = `https://${BACKEND_HOST}`;

/** Тестовая сборка для сервера на этом же ПК — отдельная программа рядом с лаунчером игроков. */
const TEST = process.env.ARBUZIK_DEMO === '1';

export const CONFIG = {
  projectName: 'Arbuzik Land',
  clientName: TEST ? 'Arbuzik Land Test' : 'Arbuzik Land Client',
  /** ID программы в Windows и папка игры: у тестовой сборки свои, чтобы она не мешала лаунчеру игроков. */
  appId: TEST ? 'fun.arbuzikland.client.test' : 'fun.arbuzikland.client',
  gameFolder: TEST ? '.arbuzikland-test' : '.arbuzikland',
  author: '_ontopia_',
  since: 2023,
  minecraftVersion: '1.21.11',

  /**
   * Тестовая сборка: новости и вайп — встроенные демо-данные, аккаунты и профиль ведёт сервер на этом же ПК
   * (localAccounts, см. auth/localBackend.ts), а игра ставится НАПРЯМУЮ
   * с Mojang/Fabric/Modrinth и запускается офлайн с подключением к localhost:25565 (см. game/localGame.ts).
   */
  demoMode: TEST,

  /** Аккаунты тестовой сборки: плагин ArbuzikGuard, local-accounts в его config.yml. */
  localAccounts: 'http://127.0.0.1:25580',

  site: 'https://arbuzikland.fun',
  backendHost: BACKEND_HOST,
  /** API аккаунтов, профиля, новостей. Только HTTPS. */
  apiBase: `${BACKEND}/api`,
  /** Страница доната открывается в браузере — в лаунчере платежи не принимаются. */
  donateUrl: 'https://arbuzikland.fun/donate',
  /** Поддержка: сюда ведёт и «Забыли пароль?» (сброса пароля на сайте пока нет). */
  supportUrl: 'https://t.me/vsbyte',

  /** Адрес Minecraft-сервера, вшит в лаунчер (quick play + список серверов в моде). */
  server: { host: 'play.arbuzikland.fun', port: 25565 },

  /**
   * Вход по лицензии: ID приложения Azure (не секрет). Пусто — кнопки «Войти через Microsoft» нет.
   * В GitHub Actions — переменная репозитория MS_CLIENT_ID. Как получить: docs/OPEN-FOR-PLAYERS.md.
   */
  microsoftClientId: process.env.ARBUZIK_MS_CLIENT_ID || '',

  /** Сервер обновлений клиента игры. Внутри: manifest.json и файлы. */
  gameUpdatesBase: `${BACKEND}/client/`,

  /**
   * Публичный ключ Ed25519 для проверки подписи manifest.json (SPKI, base64 DER).
   * Это MANIFEST_PUBLIC_KEY из backend/.env на боевом сервере, он не секретный. Приватная часть — только там.
   * Сменили ключи на сервере — поменяйте здесь и выпустите лаунчер: старые версии новый манифест не примут.
   * Для проверки с другим бэкендом ключ можно задать переменной окружения ARBUZIK_MANIFEST_PUBLIC_KEY.
   */
  manifestPublicKey: process.env.ARBUZIK_MANIFEST_PUBLIC_KEY || 'MCowBQYDK2VwAyEAmapw+eLXZ8yrifemLOGwEGVdhVfH3Q0/xfEf64p/6As=',

  /** Хосты, с которых лаунчеру разрешено качать файлы игры (всё — только по HTTPS). */
  downloadHosts: [
    BACKEND_HOST,
    'cdn.modrinth.com',
    'piston-meta.mojang.com',
    'piston-data.mojang.com',
    'libraries.minecraft.net',
    'resources.download.minecraft.net',
    'maven.fabricmc.net',
    // Тестовая сборка (ARBUZIK_DEMO=1) ставит игру сама: справочники версий Mojang, Fabric и Modrinth.
    'launchermeta.mojang.com',
    'meta.fabricmc.net',
    'api.modrinth.com',
  ],

  /** Хосты, которые можно открывать во внешнем браузере. */
  externalHosts: [
    'arbuzikland.fun',
    BACKEND_HOST,
    't.me',
    'vk.com',
    'www.youtube.com',
    'youtube.com',
    'www.tiktok.com',
    'tiktok.com',
    'discord.com',
  ],

  /** Соцсети — как CONFIG.socials на сайте. Пустая ссылка → карточка «скоро». */
  socials: [
    { id: 'telegram', title: 'Telegram-канал', handle: '@ARBUZIKLAND_NEWS', url: 'https://t.me/ARBUZIKLAND_NEWS', kind: 'link' },
    // Адреса Discord и ВК меняются на сайте (vercel.json: /discord, /vk) — лаунчер пересобирать не нужно.
    { id: 'discord', title: 'Discord-сервер', handle: 'Arbuzik Land', url: 'https://arbuzikland.fun/discord', kind: 'link' },
    { id: 'youtube', title: 'YouTube', handle: '@duori09', url: 'https://www.youtube.com/@duori09', kind: 'link' },
    { id: 'tiktok', title: 'TikTok', handle: '@arbuzik_land', url: 'https://www.tiktok.com/@arbuzik_land', kind: 'link' },
    { id: 'vk', title: 'ВКонтакте', handle: 'Arbuzik Land', url: 'https://arbuzikland.fun/vk', kind: 'link' },
    { id: 'admin-telegram', title: 'Админ в Telegram', handle: '@vsbyte', url: 'https://t.me/vsbyte', kind: 'link' },
    { id: 'admin-discord', title: 'Админ в Discord', handle: 'duorii', url: '', kind: 'copy' },
  ] as const,

  /** Рекомендации по ОЗУ (МБ). */
  memory: { min: 2048, recommended: 4096, maxCap: 16384 },
} as const;

export type SocialLink = (typeof CONFIG.socials)[number];
