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
  manifestPublicKey: process.env.MANIFEST_PUBLIC_KEY ?? '',
  mcHost: process.env.MC_HOST ?? '127.0.0.1',
  mcPort: Number(process.env.MC_PORT ?? 25565),
  skinUrlTemplate: process.env.SKIN_URL_TEMPLATE ?? 'https://api.arbuzikland.fun/skins/{name}.png',
  clientDir: process.env.CLIENT_DIR ?? './client-dist',
  /** offline — UUID как у offline-mode сервера (прогресс старых игроков сохраняется), random — случайный. */
  uuidMode: (process.env.UUID_MODE === 'random' ? 'random' : 'offline') as 'offline' | 'random',
};
