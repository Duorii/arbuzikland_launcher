import net from 'node:net';

/** Minecraft Server List Ping (протокол 1.7+): онлайн и максимум игроков. */
function varint(n: number): Buffer {
  const out: number[] = [];
  do {
    let b = n & 0x7f;
    n >>>= 7;
    if (n) b |= 0x80;
    out.push(b);
  } while (n);
  return Buffer.from(out);
}

function readVarint(buf: Buffer, off: number): [number, number] | null {
  let v = 0;
  for (let i = 0; i < 5; i++) {
    if (off + i >= buf.length) return null;
    const b = buf[off + i];
    v |= (b & 0x7f) << (7 * i);
    if (!(b & 0x80)) return [v, i + 1];
  }
  throw new Error('varint too long');
}

function packet(id: number, payload: Buffer): Buffer {
  const body = Buffer.concat([varint(id), payload]);
  return Buffer.concat([varint(body.length), body]);
}

export interface Ping {
  online: boolean;
  players: number;
  max: number;
  version?: string;
}

export function ping(host: string, port: number, timeoutMs = 4000): Promise<Ping> {
  return new Promise((resolve) => {
    const sock = net.connect({ host, port });
    let buf = Buffer.alloc(0);
    const done = (p: Ping) => {
      sock.destroy();
      resolve(p);
    };
    sock.setTimeout(timeoutMs, () => done({ online: false, players: 0, max: 0 }));
    sock.on('error', () => done({ online: false, players: 0, max: 0 }));
    sock.on('connect', () => {
      const hostBuf = Buffer.from(host, 'utf8');
      const portBuf = Buffer.alloc(2);
      portBuf.writeUInt16BE(port);
      sock.write(packet(0x00, Buffer.concat([varint(767), varint(hostBuf.length), hostBuf, portBuf, varint(1)])));
      sock.write(packet(0x00, Buffer.alloc(0)));
    });
    sock.on('data', (chunk) => {
      buf = Buffer.concat([buf, chunk]);
      if (buf.length > 1 << 20) return done({ online: false, players: 0, max: 0 });
      try {
        const len = readVarint(buf, 0);
        if (!len || buf.length < len[0] + len[1]) return;
        let off = len[1];
        const id = readVarint(buf, off)!;
        off += id[1];
        const strLen = readVarint(buf, off)!;
        off += strLen[1];
        const json = JSON.parse(buf.subarray(off, off + strLen[0]).toString('utf8'));
        done({ online: true, players: json.players?.online ?? 0, max: json.players?.max ?? 0, version: json.version?.name });
      } catch {
        done({ online: false, players: 0, max: 0 });
      }
    });
  });
}
