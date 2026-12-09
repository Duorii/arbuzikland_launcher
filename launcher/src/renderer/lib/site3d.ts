/**
 * Загрузка 3D-сцен с сайта (public/site/*.js): three.js, воксельный движок, витрина фишек, 3D-скин.
 * Это обычные скрипты (не модули) — подключаем их тегами <script> один раз и по порядку.
 * CSP: script-src 'self' — файлы локальные, eval не нужен.
 */

export interface ShowcaseHandle {
  select(i: number): void;
  count: number;
}
export interface SkinHandle {
  setItem(name: string): void;
  pause(): void;
  resume(): void;
  destroy(): void;
}
export interface SkinOptions {
  nick: string;
  slim?: boolean;
  item?: string;
  /** data:image/png — скин, который main-процесс скачал с сайта. */
  skinUrl?: string | null;
}

declare global {
  interface Window {
    AL?: { el: typeof el; prefersReduced: () => boolean };
    AL_mountShowcase?: (root: HTMLElement) => ShowcaseHandle | null;
    SKIN3D?: { mount(host: HTMLElement, o: SkinOptions): SkinHandle };
    THREE?: unknown;
    VOX?: unknown;
  }
}

/** Тот же помощник, что window.AL.el на сайте: элемент с атрибутами, без innerHTML. */
function el(tag: string, attrs?: Record<string, unknown> | null, children?: (Node | null | undefined)[]): HTMLElement {
  const n = document.createElement(tag);
  if (attrs)
    for (const [k, v] of Object.entries(attrs)) {
      if (v === null || v === undefined || v === false) continue;
      if (k === 'text') n.textContent = String(v);
      else if (k === 'class') n.className = String(v);
      else if (k === 'dataset') Object.assign(n.dataset, v);
      else n.setAttribute(k, v === true ? '' : String(v));
    }
  if (children) for (const c of children) if (c) n.append(c);
  return n;
}

let reduced = false;
/** Настройка «Анимации интерфейса» лаунчера — её читают и сцены с сайта. */
export function setReducedMotion(v: boolean): void {
  reduced = v;
}
window.AL = { el, prefersReduced: () => reduced };

const loaded = new Map<string, Promise<void>>();
function script(src: string): Promise<void> {
  let p = loaded.get(src);
  if (!p) {
    p = new Promise<void>((res, rej) => {
      const s = document.createElement('script');
      s.src = src;
      s.async = false;
      s.onload = () => res();
      s.onerror = () => rej(new Error(`Не загрузился ${src}`));
      document.head.append(s);
    });
    loaded.set(src, p);
  }
  return p;
}

const base = () => script('./site/three.min.js').then(() => script('./site/voxel.js'));
export const loadShowcase = () => base().then(() => script('./site/features.js'));
export const loadSkin3d = () => base().then(() => script('./site/skin3d.js'));

/** Есть ли WebGL (на очень старых видеокартах — нет, тогда показываем запасной вариант). */
export function hasWebGL(): boolean {
  try {
    const c = document.createElement('canvas');
    return !!(c.getContext('webgl2') || c.getContext('webgl'));
  } catch {
    return false;
  }
}
