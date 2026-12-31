// Тестовая сборка «Arbuzik Land Test»: игра на localhost, ставится рядом с лаунчером игроков.
import { execSync } from 'node:child_process';
const env = { ...process.env, ARBUZIK_DEMO: '1' };
// Откуда лаунчер берёт обновления: ARBUZIK_UPDATES_REPO=владелец/репозиторий. Без неё — репозиторий из
// electron-builder.demo.yml. Отдельный репозиторий только с установщиками позволяет закрыть код.
const updates = process.env.ARBUZIK_UPDATES_REPO?.trim();
if (updates && !/^[\w.-]+\/[\w.-]+$/.test(updates)) throw new Error(`ARBUZIK_UPDATES_REPO: ожидал «владелец/репозиторий», а не «${updates}»`);
const feed = updates ? ` -c.publish.url=https://github.com/${updates}/releases/download/test/` : '';
const run = (cmd) => execSync(cmd, { stdio: 'inherit', env });
run('npx tsc -p tsconfig.json --noEmit');
run('node scripts/build-main.mjs');
run('npx vite build');
run(`npx electron-builder ${process.argv[2] ?? '--win nsis'} -c electron-builder.demo.yml${feed} --publish never`);
