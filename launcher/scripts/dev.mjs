// Dev: Vite-сервер для интерфейса + Electron. ARBUZIK_DEMO=1 включает мок-данные.
import { spawn } from 'node:child_process';
import { createServer } from 'vite';

const server = await createServer({ configFile: 'vite.config.ts' });
await server.listen();
const url = server.resolvedUrls.local[0];
await import('./build-main.mjs');

const electron = (await import('electron')).default;
const child = spawn(electron, ['.'], {
  stdio: 'inherit',
  env: { ...process.env, VITE_DEV_SERVER_URL: url, NODE_ENV: 'development', ARBUZIK_DEMO: process.env.ARBUZIK_DEMO ?? '1' },
});
child.on('exit', async () => {
  await server.close();
  process.exit(0);
});
