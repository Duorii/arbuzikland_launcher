import { useEffect, useRef, useState } from 'react';

/** Файлы лежат в src/renderer/public/media/ и копируются в сборку как есть. */
const VIDEO_URL = './media/background.mp4';
const POSTER_URL = './media/background-poster.jpg';

/**
 * Фон лаунчера — зацикленное видео зимней деревни (59 с, 1080p60, стык склеен плавным переходом).
 * animated=false или prefers-reduced-motion → стоит первый кадр (постер), видео не декодируется.
 * Пока окно скрыто или идёт игра — видео на паузе, чтобы не отнимать ресурсы у Minecraft.
 * Если видео не загрузилось — остаётся постер, под ним градиент.
 */
export function Background({ animated, paused, deep }: { animated: boolean; paused: boolean; deep: boolean }) {
  const ref = useRef<HTMLVideoElement>(null);
  const [ready, setReady] = useState(false);

  useEffect(() => {
    const v = ref.current;
    if (!v) return;
    const reduce = window.matchMedia('(prefers-reduced-motion: reduce)');
    const apply = () => {
      if (animated && !paused && !reduce.matches && !document.hidden) {
        v.play().catch(() => {
          /* автозапуск заблокирован или файл недоступен — остаётся постер */
        });
      } else {
        v.pause();
      }
    };
    apply();
    document.addEventListener('visibilitychange', apply);
    reduce.addEventListener('change', apply);
    return () => {
      document.removeEventListener('visibilitychange', apply);
      reduce.removeEventListener('change', apply);
    };
  }, [animated, paused]);

  return (
    <div className="bg" aria-hidden="true">
      <div className="bg__static" />
      <img className="bg__poster" src={POSTER_URL} alt="" decoding="async" />
      <video
        ref={ref}
        className={`bg__video${ready ? ' bg__video--ready' : ''}`}
        src={VIDEO_URL}
        muted
        loop
        playsInline
        preload="auto"
        disablePictureInPicture
        disableRemotePlayback
        tabIndex={-1}
        onCanPlay={() => setReady(true)}
      />
      <div className={`bg__shade${deep ? ' bg__shade--deep' : ''}`} />
    </div>
  );
}
