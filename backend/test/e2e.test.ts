/**
 * Сквозной тест бэкенда: регистрация в базе AuthMe → refresh с ротацией → игровая сессия
 * → проверка отчёта arbuzik-guard по подписанному манифесту → выход со всех устройств.
 * Запуск: npm test (поднимает приложение в памяти, сеть не нужна).
 */
import { test } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'arbuzik-test-'));
const ed = crypto.generateKeyPairSync('ed25519');
Object.assign(process.env, {
  DB_FILE: path.join(tmp, 'test.db'),
  CLIENT_DIR: tmp,
  JWT_SECRET: crypto.randomBytes(48).toString('base64url'),
  AUTHME_DB: `sqlite:${path.join(tmp, 'authme.db')}`,
  MAX_REG_PER_IP: '0',
  MANIFEST_PUBLIC_KEY: ed.publicKey.export({ type: 'spki', format: 'der' }).toString('base64'),
  SERVER_API_SECRET: 'test-server-secret-0123456789',
  LOG_LEVEL: 'silent',
  ADMIN_NAMES: 'Boss_Melon, other',
});

const modA = crypto.randomBytes(64);
const modB = crypto.randomBytes(64);
const h = (b: Buffer) => crypto.createHash('sha256').update(b).digest('hex');
const { signManifest } = await import('../scripts/sign-manifest.js');
fs.writeFileSync(
  path.join(tmp, 'manifest.json'),
  JSON.stringify(
    signManifest(
      {
        format: 1,
        version: 7,
        files: [
          { path: 'mods/sodium.jar', size: 64, sha256: h(modA) },
          { path: 'mods/arbuzik-guard.jar', size: 64, sha256: h(modB) },
          { path: 'config/x.json', size: 1, sha256: '0'.repeat(64) },
        ],
        guard: { modIds: ['sodium', 'arbuzik-guard', 'fabric-api'] },
      },
      ed.privateKey,
    ),
  ),
);

const { buildApp } = await import('../src/server.js');
const app = await buildApp();

const json = async (method: string, url: string, body?: unknown, headers: Record<string, string> = {}) => {
  const r = await app.inject({ method: method as any, url, payload: body as any, headers });
  return { status: r.statusCode, body: r.body ? JSON.parse(r.body) : null };
};

test('полный сценарий входа и защиты', async () => {
  const reg = await json('POST', '/api/auth/register', { name: 'Arbuzik_1', password: 'correct-horse', device: 'test', client: 'launcher' });
  assert.equal(reg.status, 200, JSON.stringify(reg.body));
  assert.ok(reg.body.accessToken && reg.body.refreshToken);

  assert.equal((await json('POST', '/api/auth/register', { name: 'arbuzik_1', password: 'correct-horse' })).status, 409, 'ник регистронезависим');
  assert.equal((await json('POST', '/api/auth/register', { name: 'ab', password: 'correct-horse' })).status, 400);
  assert.equal((await json('POST', '/api/auth/register', { name: 'Valid_Name', password: 'short' })).status, 400);
  assert.equal((await json('POST', '/api/auth/login', { name: 'Arbuzik_1', password: 'wrong-pass' })).status, 401);

  // ротация refresh: старый токен после использования недействителен, повторное использование отзывает сессию
  const r1 = await json('POST', '/api/auth/refresh', { refreshToken: reg.body.refreshToken });
  assert.equal(r1.status, 200);
  const reuse = await json('POST', '/api/auth/refresh', { refreshToken: reg.body.refreshToken });
  assert.equal(reuse.status, 401);
  assert.equal((await json('POST', '/api/auth/refresh', { refreshToken: r1.body.refreshToken })).status, 401, 'сессия отозвана после повторного использования');

  const login = await json('POST', '/api/auth/login', { name: 'arbuzik_1', password: 'correct-horse', device: 'pc', client: 'launcher' });
  assert.equal(login.status, 200);
  const auth = { authorization: `Bearer ${login.body.accessToken}` };

  const prof = await json('GET', '/api/profile/me', undefined, auth);
  assert.equal(prof.body.profile.name, 'Arbuzik_1');

  const gs = await json('POST', '/api/launcher/game-session', {}, auth);
  assert.equal(gs.status, 200);
  const { uuid, guardKey } = gs.body;
  // Тот же UUID, что даёт нику сервер в offline-mode (прогресс игроков не теряется).
  const { offlineUuid } = await import('../src/lib/crypto.js');
  assert.equal(offlineUuid('Notch'), 'b50ad385829d3141a2167e7d7539ba7f');
  assert.equal(uuid, offlineUuid('Arbuzik_1'));

  // отчёт arbuzik-guard
  const sec = { 'x-server-secret': 'test-server-secret-0123456789' };
  const report = (jars: Buffer[], modIds: string[], nonce = 'n-1') =>
    JSON.stringify({ v: 1, nonce, uuid, name: 'Arbuzik_1', ts: Date.now(), launcher: '1.0.0', manifest: 7, jars: jars.map((b, i) => ({ file: `m${i}.jar`, sha256: h(b) })), modIds });
  const mac = (p: string, key = guardKey) => crypto.createHmac('sha256', Buffer.from(key, 'hex')).update(p).digest('hex');
  const verify = (payload: string, m = mac(payload), nonce = 'n-1') => json('POST', '/api/internal/guard/verify', { uuid, nonce, payload, mac: m }, sec);

  const good = report([modA, modB], ['minecraft', 'fabricloader', 'java', 'sodium', 'arbuzik-guard', 'fabric-api']);
  assert.equal((await verify(good)).body.valid, true);
  assert.equal((await verify(good)).body.identity, true);
  const forged = await verify(good, mac(good, '00'.repeat(32)));
  assert.equal(forged.body.reason, 'bad_signature');
  assert.equal(forged.body.identity, false, 'чужой ключ не даёт войти за игрока');
  assert.equal((await verify(good, undefined, 'other')).body.reason, 'bad_nonce');
  const extraJar = report([modA, modB, crypto.randomBytes(8)], ['sodium']);
  assert.equal((await verify(extraJar)).body.reason, 'unknown_mod_jar');
  const missing = report([modA], ['sodium']);
  assert.equal((await verify(missing)).body.reason, 'missing_mod_jar');
  assert.equal((await verify(missing)).body.identity, true, 'другой набор модов — но это всё ещё владелец аккаунта');
  const cheat = report([modA, modB], ['sodium', 'arbuzik-guard', 'meteor-client']);
  assert.match((await verify(cheat)).body.reason, /unknown_mod_id:meteor-client/);
  assert.equal((await json('POST', '/api/internal/guard/verify', {}, { 'x-server-secret': 'wrong' })).status, 403);

  // выход со всех устройств убивает и access-, и игровые токены
  assert.equal((await json('POST', '/api/auth/logout-all', {}, auth)).status, 200);
  assert.equal((await json('GET', '/api/profile/me', undefined, auth)).status, 401);
  assert.equal((await verify(good)).body.reason, 'no_game_session');

});

test('профиль игрока приходит с Minecraft-сервера', async () => {
  const reg = await json('POST', '/api/auth/register', { name: 'Stat_Melon', password: 'correct-horse', device: 'test', client: 'launcher' });
  const auth = { authorization: `Bearer ${reg.body.accessToken}` };
  const game = async () => (await json('GET', '/api/profile/me', undefined, auth)).body.profile.game;
  assert.equal(await game(), null, 'на сервере ещё не был');

  const sec = { 'x-server-secret': 'test-server-secret-0123456789' };
  const snapshot = { name: 'stat_melon', online: true, rank: 'Воин', coins: 1250, stats: { playtime: 24000, deaths: 3 } };
  assert.equal((await json('POST', '/api/internal/profile', snapshot)).status, 403, 'только с секретом сервера');
  assert.equal((await json('POST', '/api/internal/profile', { ...snapshot, name: '../x' }, sec)).status, 400);
  assert.equal((await json('POST', '/api/internal/profile', { name: 'Stat_Melon' }, sec)).status, 400);
  assert.equal((await json('POST', '/api/internal/profile', { ...snapshot, junk: 'x'.repeat(70_000) }, sec)).status, 413);
  assert.equal((await json('POST', '/api/internal/profile', snapshot, sec)).status, 200);
  const g = await game();
  assert.equal(g.stats.deaths, 3);
  assert.equal(g.coins, 1250);
  assert.equal(g.online, true);

  // сервер замолчал — игрок больше не «в сети», но цифры остаются
  const { db } = await import('../src/db.js');
  db.prepare('UPDATE player_profiles SET updated_at = updated_at - 200000').run();
  assert.equal((await game()).online, false);
  await json('POST', '/api/internal/profile', { ...snapshot, online: false, stats: { deaths: 4 } }, sec);
  const last = await game();
  assert.equal(last.online, false);
  assert.equal(last.stats.deaths, 4);
});

test('админ-режим по нику и правила голосования за вайп', async () => {
  const boss = await json('POST', '/api/auth/register', { name: 'boss_melon', password: 'correct-horse', device: 'test', client: 'launcher' });
  const user = await json('POST', '/api/auth/register', { name: 'Simple_1', password: 'correct-horse', device: 'test', client: 'launcher' });
  assert.equal(boss.body.account.admin, true, 'ник из ADMIN_NAMES (без учёта регистра) — админ');
  assert.equal(user.body.account.admin, false);
  const bossAuth = { authorization: `Bearer ${boss.body.accessToken}` };
  const userAuth = { authorization: `Bearer ${user.body.accessToken}` };

  // обычный игрок не может ничего в админке, даже если лаунчер подделан
  assert.equal((await json('POST', '/api/admin/wipe', { votingOpen: true }, userAuth)).status, 403);
  assert.equal((await json('POST', '/api/admin/news', { kind: 'event', title: 't', body: 'b' }, userAuth)).status, 403);

  // сезон начался 5 дней назад — голосовать рано
  const day = 86400000;
  const r1 = await json('POST', '/api/admin/wipe', { seasonStartAt: new Date(Date.now() - 5 * day).toISOString(), nextWipeAt: new Date(Date.now() + 25 * day).toISOString(), votingOpen: true, resetVotes: true }, bossAuth);
  assert.equal(r1.status, 200, JSON.stringify(r1.body));
  const early = await json('GET', '/api/wipe', undefined, userAuth);
  assert.equal(early.body.wipe.votingOpen, false);
  assert.ok(early.body.wipe.votingOpensAt);
  const denied = await json('POST', '/api/wipe/vote', { option: 'w1' }, userAuth);
  assert.equal(denied.status, 403);
  assert.match(denied.body.error, /откроется через 10 дн/);

  // прошло 16 дней — голосование открыто, работает и «−1 неделя»
  await json('POST', '/api/admin/wipe', { seasonStartAt: new Date(Date.now() - 16 * day).toISOString() }, bossAuth);
  const v = await json('POST', '/api/wipe/vote', { option: 'm1' }, userAuth);
  assert.equal(v.status, 200, JSON.stringify(v.body));
  assert.equal(v.body.wipe.votes.m1, 1);
  assert.equal(v.body.wipe.myVote, 'm1');
  assert.equal((await json('POST', '/api/wipe/vote', { option: 'w9' }, userAuth)).status, 400);

  // новость с анимированной обложкой от админа из лаунчера
  const n = await json('POST', '/api/admin/news', { kind: 'event', art: 'winter', title: 'Зима', body: 'Снег!' }, bossAuth);
  assert.equal(n.status, 200, JSON.stringify(n.body));
  assert.equal((await json('POST', '/api/admin/news', { kind: 'event', art: 'lava', title: 'x', body: 'y' }, bossAuth)).status, 400);
  const list = await json('GET', '/api/news');
  assert.equal(list.body.items[0].art, 'winter');

  await app.close();
});
