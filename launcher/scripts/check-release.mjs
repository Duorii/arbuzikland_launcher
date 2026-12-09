// Проверка перед полной сборкой: без настоящего ключа манифеста лаунчер не сможет
// проверить файлы игры, и никто из игроков не запустит игру. Демо-сборка эту проверку не делает.
import crypto from 'node:crypto';
import fs from 'node:fs';

function fail(msg) {
  console.error(`\n✖ ${msg}\n`);
  process.exit(1);
}

function validate(key, from) {
  try {
    const k = crypto.createPublicKey({ key: Buffer.from(key, 'base64'), format: 'der', type: 'spki' });
    if (k.asymmetricKeyType !== 'ed25519') fail(`${from}: ключ не Ed25519 (${k.asymmetricKeyType}).`);
  } catch {
    fail(`${from}: это не публичный ключ Ed25519 в base64 (SPKI DER). Возьмите MANIFEST_PUBLIC_KEY из backend/.env.`);
  }
  console.log(`✔ Ключ манифеста задан (${from}).`);
}

const fromEnv = process.env.ARBUZIK_MANIFEST_PUBLIC_KEY?.trim();
if (fromEnv) {
  validate(fromEnv, 'ARBUZIK_MANIFEST_PUBLIC_KEY');
} else {
  const src = fs.readFileSync(new URL('../src/shared/config.ts', import.meta.url), 'utf8');
  const line = src.split('\n').find((l) => l.trim().startsWith('manifestPublicKey:')) ?? '';
  const literal = line.match(/['"`]([A-Za-z0-9+/=]+)['"`]/)?.[1];
  if (!literal || line.includes('MANIFEST_KEY_PLACEHOLDER')) {
    fail(
      'Не задан публичный ключ манифеста.\n' +
        '  1) cd backend && npm run keygen -- --write   (один раз, на своей машине)\n' +
        '  2) возьмите значение MANIFEST_PUBLIC_KEY из backend/.env\n' +
        '  3) соберите так: ARBUZIK_MANIFEST_PUBLIC_KEY=<ключ> npm run dist:win\n' +
        '     или в GitHub: Settings → Secrets and variables → Actions → Variables → MANIFEST_PUBLIC_KEY',
    );
  }
  validate(literal, 'config.ts');
}
