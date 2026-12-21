import fs from 'node:fs';
import zlib from 'node:zlib';

/** Чтение отдельных файлов из jar (zip) без распаковки: текстуры и модели лежат в jar самой игры. */
export class ZipReader {
  private constructor(
    private readonly file: string,
    private readonly entries: Map<string, { offset: number; packed: number; size: number; method: number }>,
  ) {}

  static open(file: string): ZipReader {
    const fd = fs.openSync(file, 'r');
    try {
      const total = fs.fstatSync(fd).size;
      const tail = readAt(fd, Math.max(0, total - 65_557), Math.min(total, 65_557));
      const end = tail.lastIndexOf(Buffer.from([0x50, 0x4b, 0x05, 0x06]));
      if (end < 0) throw new Error(`Это не zip: ${file}`);
      const count = tail.readUInt16LE(end + 10);
      const dir = readAt(fd, tail.readUInt32LE(end + 16), tail.readUInt32LE(end + 12));
      const entries = new Map<string, { offset: number; packed: number; size: number; method: number }>();
      for (let i = 0, p = 0; i < count; i++) {
        const nameLen = dir.readUInt16LE(p + 28);
        entries.set(dir.toString('utf8', p + 46, p + 46 + nameLen), {
          method: dir.readUInt16LE(p + 10),
          packed: dir.readUInt32LE(p + 20),
          size: dir.readUInt32LE(p + 24),
          offset: dir.readUInt32LE(p + 42),
        });
        p += 46 + nameLen + dir.readUInt16LE(p + 30) + dir.readUInt16LE(p + 32);
      }
      return new ZipReader(file, entries);
    } finally {
      fs.closeSync(fd);
    }
  }

  read(name: string, maxSize = 4 * 1024 * 1024): Buffer | undefined {
    const e = this.entries.get(name);
    if (!e || e.size > maxSize) return undefined;
    const fd = fs.openSync(this.file, 'r');
    try {
      const head = readAt(fd, e.offset, 30);
      const data = readAt(fd, e.offset + 30 + head.readUInt16LE(26) + head.readUInt16LE(28), e.packed);
      return e.method === 0 ? data : zlib.inflateRawSync(data, { maxOutputLength: maxSize });
    } finally {
      fs.closeSync(fd);
    }
  }
}

function readAt(fd: number, position: number, length: number): Buffer {
  const buf = Buffer.alloc(length);
  if (fs.readSync(fd, buf, 0, length, position) !== length) throw new Error('Файл обрывается');
  return buf;
}
