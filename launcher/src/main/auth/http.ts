import { net } from 'electron';
import { CONFIG } from '../../shared/config';

export class HttpError extends Error {
  constructor(
    public status: number,
    message: string,
    public code?: string,
  ) {
    super(message);
  }
}

export function assertHttps(url: string, allowedHosts?: readonly string[]): URL {
  const u = new URL(url);
  if (u.protocol !== 'https:') throw new Error(`Разрешён только HTTPS: ${url}`);
  if (allowedHosts && !allowedHosts.includes(u.hostname)) throw new Error(`Хост не в белом списке: ${u.hostname}`);
  return u;
}

const UA = `ArbuzikLandClient/${process.env.npm_package_version ?? 'app'} (${process.platform})`;

/** JSON-запрос к API сайта. Ответы: { ok: true, ...data } или { ok: false, error, code }. */
export async function apiFetch<T>(
  pathname: string,
  opts: { method?: string; body?: unknown; token?: string | null; timeoutMs?: number } = {},
): Promise<T> {
  const url = CONFIG.apiBase.replace(/\/$/, '') + pathname;
  assertHttps(url);
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), opts.timeoutMs ?? 15000);
  try {
    const res = await net.fetch(url, {
      method: opts.method ?? 'GET',
      headers: {
        Accept: 'application/json',
        'User-Agent': UA,
        ...(opts.body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(opts.token ? { Authorization: `Bearer ${opts.token}` } : {}),
      },
      body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
      signal: ctrl.signal,
      redirect: 'error',
      cache: 'no-store',
    });
    let json: any = null;
    try {
      json = await res.json();
    } catch {
      /* пустой ответ */
    }
    if (!res.ok || (json && json.ok === false)) {
      throw new HttpError(res.status, json?.error ?? `HTTP ${res.status}`, json?.code);
    }
    return json as T;
  } catch (e: any) {
    if (e instanceof HttpError) throw e;
    if (e?.name === 'AbortError') throw new HttpError(0, 'Сервер не отвечает. Проверьте интернет.');
    throw new HttpError(0, 'Нет соединения с сервером.');
  } finally {
    clearTimeout(timer);
  }
}
