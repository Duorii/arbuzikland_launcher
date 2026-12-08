/**
 * Генерация всех ключей и секретов. Вывод — строки для backend/.env и значение
 * manifestPublicKey для launcher/src/shared/config.ts.
 *
 *   npm run keygen            — печать в консоль
 *   npm run keygen -- --write — дописать в .env (только отсутствующие переменные)
 */
import crypto from 'node:crypto';
import fs from 'node:fs';

const rnd = (n: number) => crypto.randomBytes(n).toString('base64url');

const ed = crypto.generateKeyPairSync('ed25519');
const manifestPriv = ed.privateKey.export({ type: 'pkcs8', format: 'der' }).toString('base64');
const manifestPub = ed.publicKey.export({ type: 'spki', format: 'der' }).toString('base64');

const rsa = crypto.generateKeyPairSync('rsa', { modulusLength: 4096 });
const yggPriv = rsa.privateKey.export({ type: 'pkcs8', format: 'pem' }).toString().trim().replace(/\n/g, '\\n');

const vars: Record<string, string> = {
  JWT_SECRET: rnd(48),
  MANIFEST_PRIVATE_KEY: manifestPriv,
  MANIFEST_PUBLIC_KEY: manifestPub,
  YGG_PRIVATE_KEY: yggPriv,
  SERVER_API_SECRET: rnd(32),
  ADMIN_TOKEN: rnd(32),
};

if (process.argv.includes('--write')) {
  const file = '.env';
  let text = fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : fs.readFileSync('.env.example', 'utf8');
  for (const [k, v] of Object.entries(vars)) {
    const re = new RegExp(`^${k}=(.*)$`, 'm');
    const m = re.exec(text);
    if (m && m[1].trim()) continue; // уже задано — не трогаем
    text = m ? text.replace(re, `${k}=${v}`) : `${text.trimEnd()}\n${k}=${v}\n`;
  }
  fs.writeFileSync(file, text, { mode: 0o600 });
  console.log('Записано в .env (существующие значения не изменены).');
} else {
  for (const [k, v] of Object.entries(vars)) console.log(`${k}=${v}`);
}

console.log('\n────────────────────────────────────────────────────────');
console.log('Вставьте в launcher/src/shared/config.ts → manifestPublicKey:');
console.log(`  manifestPublicKey: '${manifestPub}',`);
console.log('\nSERVER_API_SECRET скопируйте также в plugins/ArbuzikGuard/config.yml (api-secret).');
console.log('MANIFEST_PRIVATE_KEY храните только на машине, где подписывается клиент. Никогда не коммитьте .env.');
