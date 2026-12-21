/**
 * Один аккаунт на сайт, лаунчер и сервер: всё проверяется на настоящей таблице AuthMe.
 * По умолчанию — SQLite во временной папке; с AUTHME_TEST_DB=mysql://… те же тесты идут на MariaDB.
 * Сеть не нужна: ответы Mojang и Microsoft подменены.
 */
import { test, after } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'arbuzik-accounts-'));
const SITE = 'https://arbuzikland.fun';
Object.assign(process.env, {
  DB_FILE: path.join(tmp, 'test.db'),
  AUTHME_DB: process.env.AUTHME_TEST_DB ?? `sqlite:${path.join(tmp, 'authme.db')}`,
  CLIENT_DIR: tmp,
  JWT_SECRET: crypto.randomBytes(48).toString('base64url'),
  SERVER_API_SECRET: 'test-server-secret-0123456789',
  LOG_LEVEL: 'silent',
  MAX_REG_PER_IP: '3',
  MS_CLIENT_ID: 'client',
  MS_CLIENT_SECRET: 'secret',
});

const { buildApp } = await import('../src/server.js');
const store = await import('../src/accounts/store.js');
const { hashPassword } = await import('../src/lib/crypto.js');
const app = await buildApp();
after(async () => {
  await app.close();
  await store.closeAccounts();
});

const uniq = crypto.randomBytes(3).toString('hex');
const nick = (s: string) => `${s}_${uniq}`;
let ipN = 1;
const nextIp = () => `10.0.${ipN >> 8}.${ipN++ & 255}`;

const call = async (method: string, url: string, body?: unknown, headers: Record<string, string> = {}, ip = nextIp()) => {
  const r = await app.inject({ method: method as any, url, payload: body as any, headers, remoteAddress: ip });
  return { status: r.statusCode, body: r.body ? JSON.parse(r.body) : null, cookie: String(r.headers['set-cookie'] ?? '').split(';')[0], headers: r.headers };
};
const site = (method: string, url: string, body?: unknown, cookie = '', ip?: string) =>
  call(method, `/api/site${url}`, body, { ...(method === 'GET' ? {} : { origin: SITE }), ...(cookie ? { cookie } : {}) }, ip);

/** Mojang/Microsoft без сети: licence — кого «подтвердит» Mojang. */
let licence: { id: string; name: string } | null = null;
const realFetch = globalThis.fetch;
globalThis.fetch = (async (input: any) => {
  const url = String(input);
  const reply = (body: unknown, status = 200) => new Response(body === null ? null : JSON.stringify(body), { status });
  if (url.startsWith('https://sessionserver.mojang.com/')) return licence ? reply(licence) : reply(null, 204);
  if (url.includes('/oauth2/v2.0/token')) return reply({ access_token: 'ms' });
  if (url.includes('user.auth.xboxlive.com')) return reply({ Token: 'xbl' });
  if (url.includes('xsts.auth.xboxlive.com')) return reply({ Token: 'xsts', DisplayClaims: { xui: [{ uhs: 'u' }] } });
  if (url.includes('login_with_xbox')) return reply({ access_token: 'mc' });
  if (url.includes('/minecraft/profile')) return licence ? reply(licence) : reply({ error: 'NOT_FOUND' }, 404);
  throw new Error(`Неожиданный запрос ${url} (${typeof realFetch})`);
}) as typeof fetch;
const UUID_A = '11111111-2222-4333-8444-555555555555';
const as = (name: string, uuid = UUID_A) => (licence = { name, id: uuid.replace(/-/g, '') });

test('ник занимается один раз на всех трёх площадках', async () => {
  const a = nick('Melon');
  assert.deepEqual((await site('GET', `/nick/${a}`)).body, { ok: true, valid: true, available: true });
  assert.equal((await site('POST', '/register', { nick: a, password: 'correct-horse' })).status, 200);
  assert.equal((await site('GET', `/nick/${a.toUpperCase()}`)).body.available, false);
  assert.equal((await call('POST', '/api/auth/register', { name: a.toLowerCase(), password: 'correct-horse' })).status, 409, 'лаунчер');
  assert.equal((await call('POST', '/api/auth/login', { name: a, password: 'correct-horse' })).status, 200, 'пароль сайта подходит в лаунчере');

  // «/register» в игре: AuthMe пишет строку сам
  const g = nick('Game');
  assert.equal(await store.createAccount({ name: g, password: await hashPassword('ingame-pass'), email: null, ip: nextIp() }), true);
  assert.equal((await site('POST', '/register', { nick: g, password: 'correct-horse' })).status, 409);
  assert.equal((await site('POST', '/login', { nick: g, password: 'ingame-pass' })).status, 200);
});

test('одновременная регистрация: ник достаётся одному', async () => {
  const n = nick('Race');
  const r = await Promise.all([0, 1, 2, 3].map((i) => site('POST', '/register', { nick: i % 2 ? n : n.toLowerCase(), password: `password-${i}` })));
  assert.deepEqual(r.map((x) => x.status).sort(), [200, 409, 409, 409]);
});

test('правила ника и пароля, лимит аккаунтов с одного адреса, перебор', async () => {
  for (const [n, p] of [['ab', 'correct-horse'], [nick('bad-'), 'correct-horse'], [nick('Ok'), 'short'], [nick('Ok'), 'пароль-пароль'], [nick('Ok'), nick('ok')], [nick('Ok'), 'x'.repeat(65)]]) {
    assert.equal((await site('POST', '/register', { nick: n, password: p })).status, 400, `${n} / ${p}`);
  }
  const ip = nextIp();
  for (let i = 0; i < 3; i++) assert.equal((await site('POST', '/register', { nick: nick(`Ip${i}`), password: 'correct-horse' }, '', ip)).status, 200);
  assert.equal((await site('POST', '/register', { nick: nick('Ip4'), password: 'correct-horse' }, '', ip)).body.code, 'too_many_accounts');

  const from = nextIp();
  for (let i = 0; i < 8; i++) assert.equal((await site('POST', '/login', { nick: nick('Ip0'), password: 'guess-guess' }, '', from)).status, 401);
  assert.equal((await site('POST', '/login', { nick: nick('Ip0'), password: 'correct-horse' }, '', from)).body.code, 'too_many_attempts');
  assert.equal((await site('POST', '/login', { nick: nick('Ip0'), password: 'correct-horse' })).status, 200, 'владельца с другого адреса это не блокирует');
});

test('кабинет: cookie, чужие сайты, смена пароля', async () => {
  const n = nick('Cab');
  const reg = await call('POST', '/api/site/register', { nick: n, password: 'correct-horse' }, { origin: SITE });
  assert.match(String(reg.headers['set-cookie']), /HttpOnly; Secure; SameSite=Strict/);
  assert.equal(reg.headers['access-control-allow-origin'], SITE);
  assert.equal((await site('GET', '/me', undefined, reg.cookie)).body.nick, n);
  assert.equal((await site('GET', '/me')).status, 401);
  const evil = await call('POST', '/api/site/logout-all', {}, { origin: 'https://evil.example', cookie: reg.cookie });
  assert.equal(evil.status, 403);
  assert.equal(evil.headers['access-control-allow-origin'], undefined);
  assert.equal((await call('POST', '/api/site/logout-all', {}, { cookie: reg.cookie })).status, 403, 'без Origin менять ничего нельзя');

  const launcher = await call('POST', '/api/auth/login', { name: n, password: 'correct-horse' });
  assert.equal((await site('POST', '/change-password', { oldPassword: 'nope-nope', newPassword: 'better-horse' }, reg.cookie)).status, 403);
  assert.equal((await site('POST', '/change-password', { oldPassword: 'correct-horse', newPassword: 'better-horse' }, reg.cookie)).status, 200);
  assert.equal((await site('GET', '/me', undefined, reg.cookie)).status, 200, 'эта сессия остаётся');
  assert.equal((await call('POST', '/api/auth/refresh', { refreshToken: launcher.body.refreshToken })).status, 401, 'остальные завершены');

  // /changepassword в игре тоже завершает входы
  await store.setAccountPassword(n, await hashPassword('ingame-change'));
  assert.equal((await site('GET', '/me', undefined, reg.cookie)).status, 401);
  assert.equal((await site('POST', '/login', { nick: n, password: 'ingame-change' })).status, 200);
});

const challenge = async () => (await call('POST', '/api/auth/licence/challenge', {})).body.serverId as string;

test('лицензия: регистрация без пароля, привязка, игра без лицензии', async () => {
  // свободный ник: лицензия регистрирует его сразу
  const free = nick('Lic');
  as(free);
  const l = await call('POST', '/api/auth/licence/login', { serverId: await challenge(), name: free });
  assert.equal(l.status, 200, JSON.stringify(l.body));
  assert.equal((await store.findAccount(free))!.premiumUuid, UUID_A);

  // код одноразовый, а отказ Mojang — это отказ
  const once = await challenge();
  assert.equal((await call('POST', '/api/auth/licence/login', { serverId: once, name: free })).status, 200);
  assert.equal((await call('POST', '/api/auth/licence/login', { serverId: once, name: free })).body.code, 'challenge_expired');
  licence = null;
  assert.equal((await call('POST', '/api/auth/licence/login', { serverId: await challenge(), name: free })).body.code, 'licence_rejected');

  // ник занят по паролю: лицензия его не отбирает, но владелец может привязать
  const own = nick('Own');
  const reg = await call('POST', '/api/auth/register', { name: own, password: 'correct-horse' });
  const auth = { authorization: `Bearer ${reg.body.accessToken}` };
  as(own);
  assert.equal((await call('POST', '/api/auth/licence/login', { serverId: await challenge(), name: own })).body.code, 'licence_not_linked');
  as(own.toLowerCase());
  assert.equal((await call('POST', '/api/auth/licence/link', { serverId: await challenge(), name: own }, auth)).body.code, 'licence_name_mismatch');
  as(own);
  assert.equal((await call('POST', '/api/auth/licence/link', { serverId: await challenge(), name: own }, auth)).status, 200);
  assert.equal((await store.findAccount(own))!.premiumUuid, UUID_A);

  // вход по паролю остаётся: на время запуска без лицензии отметка снимается, после входа возвращается
  assert.equal((await call('POST', '/api/auth/login', { name: own, password: 'correct-horse' })).status, 200);
  const gs = await call('POST', '/api/launcher/game-session', { licensed: false }, auth);
  assert.equal((await store.findAccount(own))!.premiumUuid, null);
  const payload = JSON.stringify({ v: 1, nonce: 'n', uuid: gs.body.uuid, name: own, ts: Date.now(), launcher: '1', manifest: 1, jars: [], modIds: [] });
  const mac = crypto.createHmac('sha256', Buffer.from(gs.body.guardKey, 'hex')).update(payload).digest('hex');
  const v = await call('POST', '/api/internal/guard/verify', { uuid: gs.body.uuid, nonce: 'n', payload, mac }, { 'x-server-secret': 'test-server-secret-0123456789' });
  assert.equal(v.body.identity, true);
  assert.equal((await store.findAccount(own))!.premiumUuid, UUID_A);

  assert.equal((await call('DELETE', '/api/auth/licence', undefined, auth)).status, 200);
  assert.equal((await store.findAccount(own))!.premiumUuid, null);
});

test('сайт: вход через Microsoft', async () => {
  const n = nick('Ms');
  const start = async (mode: string, cookie = '') => {
    const r = await app.inject({ method: 'GET', url: `/api/site/microsoft/start?mode=${mode}`, headers: cookie ? { cookie } : {}, remoteAddress: nextIp() });
    return { state: new URL(String(r.headers.location)).searchParams.get('state'), cookie: String(r.headers['set-cookie']).split(';')[0] };
  };
  const callback = async (state: string | null, cookie: string) => {
    const r = await app.inject({ method: 'GET', url: `/api/site/microsoft/callback?code=c&state=${state}`, headers: { cookie }, remoteAddress: nextIp() });
    return { result: decodeURIComponent(String(r.headers.location).split('#ms=')[1]), cookie: String(r.headers['set-cookie'] ?? '').split(';')[0] };
  };
  as(n);
  const s = await start('login');
  assert.match((await callback(s.state, 'al_ms=other')).result, /^cancelled$/, 'чужая ссылка не сработает');
  const s2 = await start('login');
  const done = await callback(s2.state, s2.cookie);
  assert.equal(done.result, 'ok');
  assert.equal((await site('GET', '/me', undefined, done.cookie)).body.licence, true);
  assert.match((await callback(s2.state, s2.cookie)).result, /^cancelled$/, 'state одноразовый');

  licence = null;
  const s3 = await start('login');
  assert.match((await callback(s3.state, s3.cookie)).result, /^no_licence$/);

  const linkNick = nick('Lnk');
  const reg = await site('POST', '/register', { nick: linkNick, password: 'correct-horse' });
  as(linkNick, '99999999-2222-4333-8444-555555555555');
  const s4 = await start('link', reg.cookie);
  assert.equal((await callback(s4.state, s4.cookie)).result, 'linked');
  assert.equal((await site('POST', '/licence/unlink', {}, reg.cookie)).status, 200);
  assert.equal((await site('GET', '/me', undefined, reg.cookie)).body.licence, false);
});
