// Тестовая сборка: демо-данные аккаунта, настоящий запуск игры на localhost.
// ARBUZIK_PUBLISH=1 (+ GH_TOKEN) — выложить релиз на GitHub, откуда лаунчеры обновятся сами.
import { execSync } from 'node:child_process';
const env = { ...process.env, ARBUZIK_DEMO_BUILD: '1', ARBUZIK_DEMO: '1' };
// Откуда лаунчер берёт обновления: ARBUZIK_UPDATES_REPO=владелец/репозиторий. Без неё — репозиторий из
// electron-builder.demo.yml. Отдельный репозиторий только с установщиками позволяет закрыть код.
const updates = process.env.ARBUZIK_UPDATES_REPO?.trim();
if (updates && !/^[\w.-]+\/[\w.-]+$/.test(updates)) throw new Error(`ARBUZIK_UPDATES_REPO: ожидал «владелец/репозиторий», а не «${updates}»`);
const [owner, repo] = updates ? updates.split('/') : [];
const feed = updates ? ` -c.publish.provider=github -c.publish.owner=${owner} -c.publish.repo=${repo} -c.publish.releaseType=release` : '';
const run = (cmd) => execSync(cmd, { stdio: 'inherit', env });
run('npx tsc -p tsconfig.json --noEmit');
run('node scripts/build-main.mjs');
run('npx vite build');
run(`npx electron-builder ${process.argv[2] ?? '--win nsis'} -c electron-builder.demo.yml${feed} --publish ${process.env.ARBUZIK_PUBLISH === '1' ? 'always' : 'never'}`);
