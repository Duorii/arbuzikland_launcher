import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { env } from '../env.js';

/** Эталон для arbuzik-guard: список модов и их SHA-256 из ПОДПИСАННОГО manifest.json. */
export interface GuardReference {
  manifestVersion: number;
  mods: { path: string; sha256: string }[];
  modIds: string[];
}

let cache: { mtime: number; ref: GuardReference } | null = null;

export function loadGuardReference(): GuardReference {
  const file = path.join(env.clientDir, 'manifest.json');
  const st = fs.statSync(file);
  if (cache && cache.mtime === st.mtimeMs) return cache.ref;

  const envl = JSON.parse(fs.readFileSync(file, 'utf8'));
  const payload = Buffer.from(envl.payload, 'base64');
  const key = crypto.createPublicKey({ key: Buffer.from(env.manifestPublicKey, 'base64'), format: 'der', type: 'spki' });
  if (!crypto.verify(null, payload, key, Buffer.from(envl.signature, 'base64'))) {
    throw new Error('manifest.json: подпись недействительна');
  }
  const m = JSON.parse(payload.toString('utf8'));
  const ref: GuardReference = {
    manifestVersion: m.version,
    mods: (m.files as { path: string; sha256: string }[])
      .filter((f) => /^mods\/[^/]+\.jar$/.test(f.path))
      .map((f) => ({ path: f.path, sha256: f.sha256 })),
    modIds: m.guard?.modIds ?? [],
  };
  cache = { mtime: st.mtimeMs, ref };
  return ref;
}
