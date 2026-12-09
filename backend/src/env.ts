/** Конфигурация из окружения (.env). Без обязательных секретов сервер не стартует. */
function req(name: string): string {
  const v = process.env[name];
  if (!v) throw new Error(`Не задана переменная окружения ${name} (см. .env.example)`);
  return v;
}
const pem = (v: string) => v.replace(/\\n/g, '\n');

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
  get yggPrivateKey() {
    return pem(req('YGG_PRIVATE_KEY'));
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
  /** offline — UUID как у offline-mode сервера (прогресс старых игроков сохраняется), random — случайный. */
  uuidMode: (process.env.UUID_MODE === 'random' ? 'random' : 'offline') as 'offline' | 'random',
};
