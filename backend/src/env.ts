/** Конфигурация из окружения (.env). Без обязательных секретов сервер не стартует. */
function req(name: string): string {
  const v = process.env[name];
  if (!v) throw new Error(`Не задана переменная окружения ${name} (см. .env.example)`);
  return v;
}

export const env = {
  port: Number(process.env.PORT ?? 8080),
  host: process.env.HOST ?? '127.0.0.1',
  publicUrl: process.env.PUBLIC_URL ?? 'https://arbuzikland.fun',
  dbFile: process.env.DB_FILE ?? './data/arbuzik.db',
  get jwtSecret() {
    const s = req('JWT_SECRET');
    if (s.length < 32) throw new Error('JWT_SECRET слишком короткий');
    return new TextEncoder().encode(s);
  },
  get serverApiSecret() {
    return req('SERVER_API_SECRET');
  },
  adminToken: process.env.ADMIN_TOKEN ?? '',
  /**
   * Ники с доступом к админ-режиму лаунчера (через запятую, регистр не важен).
   * Проверяется ТОЛЬКО здесь, на сервере: лаунчер лишь показывает вкладку тем, кому сервер сказал admin: true.
   */
  adminNames: (process.env.ADMIN_NAMES ?? '')
    .split(',')
    .map((s) => s.trim().toLowerCase())
    .filter(Boolean),
  /** Голосование за перенос вайпа открывается, когда с начала сезона прошло столько дней (по умолчанию — половина месяца). */
  wipeVoteAfterDays: Math.max(0, Number(process.env.WIPE_VOTE_AFTER_DAYS ?? 15) || 0),
  manifestPublicKey: process.env.MANIFEST_PUBLIC_KEY ?? '',
  mcHost: process.env.MC_HOST ?? '127.0.0.1',
  mcPort: Number(process.env.MC_PORT ?? 25565),
  skinUrlTemplate: process.env.SKIN_URL_TEMPLATE ?? 'https://api.arbuzikland.fun/skins/{name}.png',
  clientDir: process.env.CLIENT_DIR ?? './client-dist',

  /** База AuthMe: mysql://… или sqlite:… (см. accounts/store.ts). */
  get authmeDb() {
    const v = req('AUTHME_DB');
    if (!/^(mysql:\/\/|sqlite:)/.test(v)) throw new Error('AUTHME_DB: ожидается mysql://… или sqlite:…');
    return v;
  },
  authmeTable: process.env.AUTHME_TABLE ?? 'authme',
  /** Сколько аккаунтов можно создать с одного IP (0 — без ограничения). Как maxRegPerIp в AuthMe. */
  maxRegPerIp: Math.max(0, Number(process.env.MAX_REG_PER_IP ?? 3) || 0),
  /** Адреса сайта, которым можно обращаться к кабинету (/api/site). */
  siteOrigins: (process.env.SITE_ORIGINS ?? 'https://arbuzikland.fun,https://www.arbuzikland.fun')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean),
  /** Публичный адрес самого бэкенда (адрес возврата после входа через Microsoft). */
  apiPublicUrl: (process.env.API_PUBLIC_URL ?? 'https://api.arbuzikland.fun').replace(/\/$/, ''),
  /** Приложение Azure для входа через Microsoft. Пусто — кнопка на сайте не показывается. */
  msClientId: process.env.MS_CLIENT_ID ?? '',
  msClientSecret: process.env.MS_CLIENT_SECRET ?? '',
};
