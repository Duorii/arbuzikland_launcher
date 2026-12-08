// Демо-сборка для показа интерфейса: мок-данные зашиты в exe, без подписи и автообновления.
import { execSync } from 'node:child_process';
const env = { ...process.env, ARBUZIK_DEMO_BUILD: '1', ARBUZIK_DEMO: '1' };
const run = (cmd) => execSync(cmd, { stdio: 'inherit', env });
run('npx tsc -p tsconfig.json --noEmit');
run('node scripts/build-main.mjs');
run('npx vite build');
run(`npx electron-builder ${process.argv[2] ?? '--win nsis'} -c electron-builder.demo.yml --publish never`);
