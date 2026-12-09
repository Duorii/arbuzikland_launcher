/**
 * ЕДИНЫЙ КОНФИГ ЛАУНЧЕРА — аналог js/config.js на сайте.
 * Все ссылки, соцсети, адреса API и сервера меняются только здесь.
 * Секретов здесь быть не должно: файл попадает в сборку и виден любому.
 */
export const CONFIG = {
  projectName: 'Arbuzik Land',
  clientName: 'Arbuzik Land Client',
  author: '_ontopia_',
  since: 2023,
  minecraftVersion: '1.21.11',

  /** Мок-режим: новости, профиль, вайп и онлайн — встроенные демо-данные (запуск игры настоящий в режиме vanilla). */
  demoMode: process.env.ARBUZIK_DEMO === '1',

  /**
   * Как запускается игра:
   *  - 'vanilla' — сейчас: Minecraft, Fabric и моды качаются напрямую с серверов Mojang, Fabric и Modrinth,
   *    вход через Microsoft-аккаунт (проверка покупки игры), запуск в главное меню без подключения к серверу;
   *  - 'server'  — потом: подписанный manifest.json с вашего сервера, вход через ваш сервер авторизации,
   *    сразу подключение к play.arbuzikland.fun (нужен развёрнутый backend, см. README).
   */
  gameMode: 'vanilla' as 'vanilla' | 'server',

  /**
   * Вход через Microsoft. Client ID приложения Azure — как получить, см. README → «Вход через Microsoft».
   * Это не секрет: он есть у любого лаунчера в открытом виде.
   */
  microsoft: { clientId: '' },

  /** Моды для режима vanilla — последние релизы с Modrinth под minecraftVersion и Fabric. */
  vanillaMods: ['fabric-api', 'sodium', 'lithium', 'ferrite-core', 'immediatelyfast', 'entityculling', 'iris', 'modmenu'],

  site: 'https://arbuzikland.fun',
  /** Тот же API, что у сайта. Только HTTPS. */
  apiBase: 'https://arbuzikland.fun/api',
  /** Страница доната открывается в браузере — в лаунчере платежи не принимаются. */
  donateUrl: 'https://arbuzikland.fun/donate',
  registerUrl: 'https://arbuzikland.fun/#register',
  supportUrl: 'https://t.me/vsbyte',

  /** Адрес Minecraft-сервера, вшит в лаунчер (quick play + список серверов в моде). */
  server: { host: 'play.arbuzikland.fun', port: 25565 },

  /** Yggdrasil API для authlib-injector (наш сервер авторизации). */
  yggdrasilUrl: 'https://arbuzikland.fun/api/yggdrasil',

  /** Сервер обновлений клиента игры. Внутри: manifest.json и файлы. */
  gameUpdatesBase: 'https://arbuzikland.fun/client/',
  /** Сервер обновлений самого лаунчера (electron-updater, generic provider) — см. electron-builder.yml. */
  launcherUpdatesBase: 'https://arbuzikland.fun/launcher/',

  /**
   * Публичный ключ Ed25519 для проверки подписи manifest.json (SPKI, base64 DER).
   * Генерируется командой `npm run keygen` в backend/. Приватная часть — только в backend/.env.
   */
  manifestPublicKey: 'MCowBQYDK2VwAyEAREPLACE_WITH_OUTPUT_OF_npm_run_keygen_______=',

  /** Хосты, с которых лаунчеру разрешено качать файлы игры (всё — только по HTTPS). */
  downloadHosts: [
    'arbuzikland.fun',
    'cdn.modrinth.com',
    'api.modrinth.com',
    'piston-meta.mojang.com',
    'piston-data.mojang.com',
    'launchermeta.mojang.com',
    'meta.fabricmc.net',
    'libraries.minecraft.net',
    'resources.download.minecraft.net',
    'maven.fabricmc.net',
  ],

  /** Хосты, которые можно открывать во внешнем браузере. */
  externalHosts: [
    'arbuzikland.fun',
    't.me',
    'vk.com',
    'www.youtube.com',
    'youtube.com',
    'www.tiktok.com',
    'tiktok.com',
    'discord.com',
    'microsoft.com',
    'login.live.com',
    'minecraft.net',
    'xbox.com',
  ],

  /** Соцсети — как CONFIG.socials на сайте. Пустая ссылка → карточка «скоро». */
  socials: [
    { id: 'telegram', title: 'Telegram-канал', handle: '@arbuzikland', url: '', kind: 'link' },
    { id: 'vk', title: 'ВКонтакте', handle: 'arbuzikland', url: '', kind: 'link' },
    { id: 'youtube', title: 'YouTube', handle: 'Arbuzik Land', url: '', kind: 'link' },
    { id: 'tiktok', title: 'TikTok', handle: '@arbuzikland', url: '', kind: 'link' },
    { id: 'admin-telegram', title: 'Админ в Telegram', handle: '@vsbyte', url: 'https://t.me/vsbyte', kind: 'link' },
    { id: 'admin-discord', title: 'Админ в Discord', handle: 'duorii', url: '', kind: 'copy' },
  ] as const,

  /** Рекомендации по ОЗУ (МБ). */
  memory: { min: 2048, recommended: 4096, maxCap: 16384 },
} as const;

export type SocialLink = (typeof CONFIG.socials)[number];
