import type { ArbuzikApi } from '../../shared/ipc';

declare global {
  interface Window {
    arbuzik?: ArbuzikApi;
  }
}

let api: ArbuzikApi | null = window.arbuzik ?? null;

/** Мост к main-процессу. В обычном браузере (npm run dev:web) подставляется мок — только в dev-сборке. */
export async function initBridge(): Promise<ArbuzikApi> {
  if (api) return api;
  if (import.meta.env.DEV) {
    const { createDevBridge } = await import('./devBridge');
    api = createDevBridge();
    return api;
  }
  throw new Error('preload bridge is missing');
}

export function bridge(): ArbuzikApi {
  if (!api) throw new Error('bridge not initialised');
  return api;
}
