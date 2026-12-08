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

  /** Мок-режим: все данные берутся из встроенных демо-данных, запуск игры имитируется. */
  demoMode: process.env.ARBUZIK_DEMO === '1',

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
    'piston-meta.mojang.com',
    'piston-data.mojang.com',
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
