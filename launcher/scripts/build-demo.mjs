// Тестовая сборка: демо-данные аккаунта, настоящий запуск игры на localhost.
// ARBUZIK_PUBLISH=1 (+ GH_TOKEN) — выложить релиз на GitHub, откуда лаунчеры обновятся сами.
import { execSync } from 'node:child_process';
const env = { ...process.env, ARBUZIK_DEMO_BUILD: '1', ARBUZIK_DEMO: '1' };
const run = (cmd) => execSync(cmd, { stdio: 'inherit', env });
run('npx tsc -p tsconfig.json --noEmit');
run('node scripts/build-main.mjs');
run('npx vite build');
run(`npx electron-builder ${process.argv[2] ?? '--win nsis'} -c electron-builder.demo.yml --publish ${process.env.ARBUZIK_PUBLISH === '1' ? 'always' : 'never'}`);
