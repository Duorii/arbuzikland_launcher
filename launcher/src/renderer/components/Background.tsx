import { useEffect, useRef, useState } from 'react';

/** Файлы лежат в src/renderer/public/media/ и копируются в сборку как есть. */
const VIDEO_URL = './media/background.mp4';
const POSTER_URL = './media/background-poster.jpg';

/**
 * Фон лаунчера — зацикленное видео зимней деревни (59 с, 1080p60, стык склеен плавным переходом).
 *
 * Почему раньше видео «не шло»: фон слушался системной настройки prefers-reduced-motion. В Windows она
 * включается, когда выключены «Эффекты анимации» (Параметры → Специальные возможности → Визуальные эффекты),
 * и тогда видео ставилось на паузу на первом кадре. Теперь видео выключается только переключателем
 * «Анимированный фон» в настройках лаунчера.
 *
 * Пока окно скрыто или идёт игра — видео на паузе, чтобы не отнимать ресурсы у Minecraft.
 * Если декодер споткнулся — пробуем перезапустить (до 3 раз), иначе остаётся постер.
 */
export function Background({ animated, paused, deep }: { animated: boolean; paused: boolean; deep: boolean }) {
  const ref = useRef<HTMLVideoElement>(null);
  const [ready, setReady] = useState(false);
  const retries = useRef(0);

  useEffect(() => {
    const v = ref.current;
    if (!v) return;
    v.muted = true; // автозапуск без звука разрешён всегда — ставим и свойство, а не только атрибут
    v.defaultMuted = true;
    const want = () => animated && !paused && !document.hidden;
    const apply = () => {
      if (want()) {
        const p = v.play();
        p?.catch(() => {
          /* ещё не загрузилось — повторим на canplay */
        });
      } else {
        v.pause();
      }
    };
    const onCanPlay = () => {
      setReady(true);
      apply();
    };
    const onError = () => {
      if (retries.current >= 3) return;
      retries.current += 1;
      setTimeout(() => {
        v.load();
        apply();
      }, 800 * retries.current);
    };
    // Иногда Chromium сам ставит паузу (сон монитора, смена GPU) — возвращаем воспроизведение.
    const onPause = () => {
      if (want()) setTimeout(apply, 300);
    };

    v.addEventListener('canplay', onCanPlay);
    v.addEventListener('error', onError);
    v.addEventListener('stalled', onError);
    v.addEventListener('pause', onPause);
    document.addEventListener('visibilitychange', apply);
    apply();
    return () => {
      v.removeEventListener('canplay', onCanPlay);
      v.removeEventListener('error', onError);
      v.removeEventListener('stalled', onError);
      v.removeEventListener('pause', onPause);
      document.removeEventListener('visibilitychange', apply);
    };
  }, [animated, paused]);

  return (
    <div className="bg" aria-hidden="true">
      <div className="bg__static" />
      <img className="bg__poster" src={POSTER_URL} alt="" decoding="async" />
      <video
        ref={ref}
        className={`bg__video${ready && animated ? ' bg__video--ready' : ''}`}
        src={VIDEO_URL}
        poster={POSTER_URL}
        muted
        autoPlay={animated}
        loop
        playsInline
        preload="auto"
        disablePictureInPicture
        disableRemotePlayback
        tabIndex={-1}
      />
      <div className={`bg__shade${deep ? ' bg__shade--deep' : ''}`} />
    </div>
  );
}
