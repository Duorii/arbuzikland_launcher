import Fastify from 'fastify';
import rateLimit from '@fastify/rate-limit';
import { env } from './env.js';
import { ApiError, sendError } from './lib/auth.js';
import { authRoutes } from './routes/auth.js';
import { dataRoutes } from './routes/data.js';
import { adminRoutes } from './routes/admin.js';
import { gameSessionRoute } from './routes/game.js';
import { siteRoutes } from './routes/site.js';
import { checkAccounts } from './accounts/store.js';
import { guardRoutes } from './internal/guard.js';

export async function buildApp() {
  const app = Fastify({
    logger: { level: process.env.LOG_LEVEL ?? 'info', redact: ['req.headers.authorization', 'req.headers["x-server-secret"]', 'req.headers["x-admin-token"]'] },
    trustProxy: '127.0.0.1', // за nginx на той же машине: req.ip берётся из X-Forwarded-For только от него
    bodyLimit: 512 * 1024,
  });

  // Проверяем секреты сразу при старте, а не при первом запросе.
  void env.jwtSecret;
  void env.serverApiSecret;
  await checkAccounts();

  await app.register(rateLimit, { global: true, max: 300, timeWindow: '1 minute' });

  app.setErrorHandler((err, _req, reply) => {
    if (err instanceof ApiError) return sendError(reply, err);
    const e = err as { statusCode?: number; message?: string };
    if (e.statusCode === 429) return reply.code(429).send({ ok: false, error: 'Слишком много запросов, подождите минуту', code: 'rate_limited' });
    if (e.statusCode && e.statusCode < 500) return reply.code(e.statusCode).send({ ok: false, error: e.message, code: 'bad_request' });
    return sendError(reply, err);
  });

  app.addHook('onSend', async (_req, reply) => {
    reply.header('Cache-Control', 'no-store');
    reply.header('X-Content-Type-Options', 'nosniff');
  });

  // Всё API сайта/лаунчера — под /api; кабинет сайта — /api/site (accountApi в config.js сайта).
  await app.register(
    async (api) => {
      await api.register(authRoutes);
      await api.register(dataRoutes);
      await api.register(gameSessionRoute);
      await api.register(guardRoutes);
      await api.register(adminRoutes);
      await api.register(siteRoutes, { prefix: '/site' });
    },
    { prefix: '/api' },
  );

  app.get('/healthz', async () => ({ ok: true }));
  return app;
}

if (import.meta.url === `file://${process.argv[1]}` || process.argv[1]?.endsWith('server.ts')) {
  const app = await buildApp();
  await app.listen({ port: env.port, host: env.host });
}
