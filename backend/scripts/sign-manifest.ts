/**
 * Подпись manifest.json приватным ключом Ed25519 (MANIFEST_PRIVATE_KEY из .env).
 *
 *   npm run client:sign                 — подписать client-work/manifest.unsigned.json
 *   npm run client:sign -- --rehash     — пересчитать хеши файлов из CLIENT_DIR (если вы поменяли конфиг/мод руками)
 *
 * Версия манифеста = опубликованная + 1 (лаунчер не принимает манифест с меньшей версией).
 * Перед подписью проверяется, что каждый файл, раздаваемый с вашего сервера, реально лежит
 * в CLIENT_DIR и совпадает по SHA-256.
 */
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const OUT = path.resolve(process.env.CLIENT_DIR ?? './client-dist');
const SRC = path.resolve(process.argv.find((a) => a.endsWith('.json')) ?? 'client-work/manifest.unsigned.json');

function privateKey(): crypto.KeyObject {
  const b64 = process.env.MANIFEST_PRIVATE_KEY;
  if (!b64) throw new Error('MANIFEST_PRIVATE_KEY не задан (npm run keygen)');
  return crypto.createPrivateKey({ key: Buffer.from(b64, 'base64'), format: 'der', type: 'pkcs8' });
}

export function signManifest(manifest: object, key: crypto.KeyObject) {
  const payload = Buffer.from(JSON.stringify(manifest), 'utf8');
  const signature = crypto.sign(null, payload, key);
  return { format: 'arbuzik-manifest-v1', payload: payload.toString('base64'), signature: signature.toString('base64') };
}

function publishedVersion(): number {
  try {
    const env = JSON.parse(fs.readFileSync(path.join(OUT, 'manifest.json'), 'utf8'));
    return JSON.parse(Buffer.from(env.payload, 'base64').toString('utf8')).version ?? 0;
  } catch {
    return 0;
  }
}

function main() {
  const key = privateKey();
  const m = JSON.parse(fs.readFileSync(SRC, 'utf8'));
  const rehash = process.argv.includes('--rehash');

  let problems = 0;
  for (const f of m.files as { path: string; size: number; sha256: string; url?: string }[]) {
    if (f.url) continue; // внешний CDN — хеш уже проверен при сборке
    const abs = path.join(OUT, ...f.path.split('/'));
    if (!fs.existsSync(abs)) {
      console.error(`✖ нет файла ${f.path} в ${OUT}`);
      problems++;
      continue;
    }
    const b = fs.readFileSync(abs);
    const h = crypto.createHash('sha256').update(b).digest('hex');
    if (h !== f.sha256 || b.length !== f.size) {
      if (rehash) {
        f.sha256 = h;
        f.size = b.length;
        console.log(`↻ ${f.path}`);
      } else {
        console.error(`✖ ${f.path} изменён после сборки (запустите с --rehash, если так и задумано)`);
        problems++;
      }
    }
  }
  if (problems) throw new Error(`Проблем: ${problems}. Манифест не подписан.`);

  m.version = publishedVersion() + 1;
  m.createdAt = new Date().toISOString();
  const signed = signManifest(m, key);

  // Самопроверка публичным ключом из .env (тем же, что вшит в лаунчер).
  const pubB64 = process.env.MANIFEST_PUBLIC_KEY;
  if (pubB64) {
    const pub = crypto.createPublicKey({ key: Buffer.from(pubB64, 'base64'), format: 'der', type: 'spki' });
    if (!crypto.verify(null, Buffer.from(signed.payload, 'base64'), pub, Buffer.from(signed.signature, 'base64'))) {
      throw new Error('MANIFEST_PUBLIC_KEY не соответствует MANIFEST_PRIVATE_KEY');
    }
  }

  fs.mkdirSync(OUT, { recursive: true });
  const tmp = path.join(OUT, 'manifest.json.tmp');
  fs.writeFileSync(tmp, JSON.stringify(signed));
  fs.renameSync(tmp, path.join(OUT, 'manifest.json'));
  console.log(`✔ manifest.json v${m.version} подписан: ${m.files.length} файлов → ${path.join(OUT, 'manifest.json')}`);
  console.log('  Загрузите содержимое CLIENT_DIR на https://api.arbuzikland.fun/client/ (manifest.json — последним).');
}

if (process.argv[1]?.includes('sign-manifest')) {
  try {
    main();
  } catch (e) {
    console.error('✖', (e as Error).message);
    process.exit(1);
  }
}
