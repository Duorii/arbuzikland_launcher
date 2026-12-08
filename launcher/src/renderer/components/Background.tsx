import { useEffect, useRef } from 'react';
import { createWorld, type World } from '../world/world';

/**
 * Фон главного экрана. animated=false или prefers-reduced-motion → один статичный кадр
 * (ноль нагрузки на GPU). Пока окно скрыто или идёт игра — анимация на паузе.
 */
export function Background({ animated, paused, deep }: { animated: boolean; paused: boolean; deep: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);
  const world = useRef<World | null>(null);
  const failed = useRef(false);

  useEffect(() => {
    if (!ref.current) return;
    try {
      world.current = createWorld(ref.current);
    } catch (e) {
      console.warn('WebGL недоступен, статичный фон', e);
      failed.current = true;
    }
    return () => {
      world.current?.dispose();
      world.current = null;
    };
  }, []);

  useEffect(() => {
    const w = world.current;
    if (!w) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    const apply = () => {
      if (animated && !paused && !reduce.matches && !document.hidden) w.start();
      else {
        w.stop();
        w.renderOnce();
      }
    };
    apply();
    document.addEventListener('visibilitychange', apply);
    reduce.addEventListener('change', apply);
    return () => {
      document.removeEventListener('visibilitychange', apply);
      reduce.removeEventListener('change', apply);
      w.stop();
    };
  }, [animated, paused]);

  return (
    <div className="bg" aria-hidden="true">
      <div className="bg__static" />
      <canvas ref={ref} />
      <div className={`bg__shade${deep ? ' bg__shade--deep' : ''}`} />
    </div>
  );
}
