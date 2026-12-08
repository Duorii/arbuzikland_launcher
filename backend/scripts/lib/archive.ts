import zlib from 'node:zlib';

/** Минимальные читатели ZIP и TAR(.gz) без внешних зависимостей — для JAR, JRE и fabric.mod.json. */

export interface ArchiveEntry {
  name: string;
  data: Buffer;
  executable: boolean;
}

export function readZip(buf: Buffer): ArchiveEntry[] {
  let eocd = -1;
  for (let i = buf.length - 22; i >= Math.max(0, buf.length - 65557); i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) throw new Error('ZIP: не найден конец центрального каталога');
  const count = buf.readUInt16LE(eocd + 10);
  let off = buf.readUInt32LE(eocd + 16);
  const out: ArchiveEntry[] = [];
  for (let i = 0; i < count; i++) {
    if (buf.readUInt32LE(off) !== 0x02014b50) throw new Error('ZIP: битый центральный каталог');
    const method = buf.readUInt16LE(off + 10);
    const csize = buf.readUInt32LE(off + 20);
    const nameLen = buf.readUInt16LE(off + 28);
    const extraLen = buf.readUInt16LE(off + 30);
    const commentLen = buf.readUInt16LE(off + 32);
    const extAttr = buf.readUInt32LE(off + 38);
    const local = buf.readUInt32LE(off + 42);
    const name = buf.subarray(off + 46, off + 46 + nameLen).toString('utf8');
    off += 46 + nameLen + extraLen + commentLen;
    if (name.endsWith('/')) continue;
    const lNameLen = buf.readUInt16LE(local + 26);
    const lExtraLen = buf.readUInt16LE(local + 28);
    const start = local + 30 + lNameLen + lExtraLen;
    const raw = buf.subarray(start, start + csize);
    const data = method === 0 ? Buffer.from(raw) : method === 8 ? zlib.inflateRawSync(raw) : null;
    if (!data) throw new Error(`ZIP: метод сжатия ${method} не поддерживается (${name})`);
    const unixMode = extAttr >>> 16;
    out.push({ name, data, executable: (unixMode & 0o111) !== 0 });
  }
  return out;
}

export function readTarGz(buf: Buffer): ArchiveEntry[] {
  const tar = zlib.gunzipSync(buf);
  const out: ArchiveEntry[] = [];
  let off = 0;
  let longName: string | null = null;
  let paxPath: string | null = null;
  const str = (a: number, b: number) => tar.subarray(a, b).toString('utf8').replace(/\0.*$/s, '');
  while (off + 512 <= tar.length) {
    const h = tar.subarray(off, off + 512);
    if (h.every((b) => b === 0)) break;
    const size = parseInt(str(off + 124, off + 136).trim() || '0', 8);
    const mode = parseInt(str(off + 100, off + 108).trim() || '0', 8);
    const type = String.fromCharCode(h[156] || 48);
    const prefix = str(off + 345, off + 500);
    let name = (prefix ? prefix + '/' : '') + str(off, off + 100);
    const dataStart = off + 512;
    const data = tar.subarray(dataStart, dataStart + size);
    off = dataStart + Math.ceil(size / 512) * 512;

    if (type === 'L') {
      longName = data.toString('utf8').replace(/\0.*$/s, '');
      continue;
    }
    if (type === 'x') {
      const m = /(?:^|\n)\d+ path=([^\n]*)\n/.exec(data.toString('utf8'));
      paxPath = m ? m[1] : null;
      continue;
    }
    if (type === 'g') continue;
    name = paxPath ?? longName ?? name;
    longName = paxPath = null;
    if (type === '0' || type === '\0' || type === '7') out.push({ name, data: Buffer.from(data), executable: (mode & 0o111) !== 0 });
    // симлинки, каталоги и прочее пропускаем
  }
  return out;
}

/** Ищет fabric.mod.json в jar и рекурсивно во вложенных jar (META-INF/jars). */
export function fabricModIds(jar: Buffer, depth = 0): string[] {
  if (depth > 4) return [];
  const entries = readZip(jar);
  const ids: string[] = [];
  const fmj = entries.find((e) => e.name === 'fabric.mod.json');
  if (fmj) {
    try {
      const j = JSON.parse(fmj.data.toString('utf8').replace(/^﻿/, ''));
      if (typeof j.id === 'string') ids.push(j.id);
      for (const p of Object.keys(j.provides ?? {})) ids.push(p);
      if (Array.isArray(j.provides)) ids.push(...j.provides.filter((x: unknown) => typeof x === 'string'));
    } catch {
      /* битый json — пропускаем */
    }
  }
  for (const e of entries) {
    if (e.name.startsWith('META-INF/jars/') && e.name.endsWith('.jar')) ids.push(...fabricModIds(e.data, depth + 1));
  }
  return ids;
}
