import { useCallback, useEffect, useRef, useState } from 'react';
import type { ApiResult } from '../../shared/ipc';

export function useApi<T>(fn: () => Promise<ApiResult<T>>, deps: unknown[] = [], refreshMs = 0) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);

  const last = useRef(0);

  const load = useCallback(async () => {
    const id = ++last.current;
    setLoading(true);
    const r = await fn().catch(() => ({ ok: false, error: 'IPC error' }) as ApiResult<T>);
    if (id !== last.current) return; // уже ушёл более новый запрос, например для другого аккаунта
    if (r.ok) {
      setData(r.data ?? null);
      setError(null);
    } else setError(r.error ?? 'error');
    setLoading(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);

  useEffect(() => {
    void load();
    if (!refreshMs) return;
    const id = window.setInterval(load, refreshMs);
    return () => window.clearInterval(id);
  }, [load, refreshMs]);

  return { data, setData, error, loading, reload: load };
}

export type Api<T> = ReturnType<typeof useApi<T>>;
