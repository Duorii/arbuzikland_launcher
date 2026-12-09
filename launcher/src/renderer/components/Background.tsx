import { useEffect, useRef, useState } from 'react';

/** Файлы лежат в src/renderer/public/media/ и копируются в сборку как есть. */
const VIDEO_URL = './media/background.mp4';
const POSTER_URL = './media/background-poster.jpg';

/**
 * Фон лаунчера — зацикленное видео зимней деревни (59 с, 1080p60, стык склеен плавным переходом).
 * Видео крутится всегда. Остановить его можно только переключателем «Анимированный фон» в настройках
 * лаунчера — тогда остаётся первый кадр. Системная настройка Windows «Показывать анимацию»
 * на фон специально не влияет: многие отключают её ради скорости и потом видят лишь картинку.
 * Пока окно свёрнуто или идёт игра — видео на паузе, чтобы не отнимать ресурсы у Minecraft.
 * Если видео не загрузилось — остаётся постер, под ним градиент.
 */
export function Background({ animated, paused, deep }: { animated: boolean; paused: boolean; deep: boolean }) {
  const ref = useRef<HTMLVideoElement>(null);
  const [ready, setReady] = useState(false);
  const shouldPlay = useRef(false);

  useEffect(() => {
    const v = ref.current;
    if (!v) return;
    const apply = () => {
      shouldPlay.current = animated && !paused && !document.hidden;
      if (shouldPlay.current) {
        v.loop = true;
        v.muted = true;
        v.play().catch((e) => console.warn('Видео-фон не запустился', e));
      } else {
        v.pause();
      }
    };
    apply();
    document.addEventListener('visibilitychange', apply);
    return () => document.removeEventListener('visibilitychange', apply);
  }, [animated, paused]);

  // Подстраховка: если play() вызвали до загрузки или поток где-то встал — запускаем снова.
  const resume = () => {
    const v = ref.current;
    if (v && shouldPlay.current && v.paused) v.play().catch(() => {});
  };

  return (
    <div className="bg" aria-hidden="true">
      <div className="bg__static" />
      <img className="bg__poster" src={POSTER_URL} alt="" decoding="async" />
      <video
        ref={ref}
        className={`bg__video${ready ? ' bg__video--ready' : ''}`}
        src={VIDEO_URL}
        autoPlay
        muted
        loop
        playsInline
        preload="auto"
        disablePictureInPicture
        disableRemotePlayback
        tabIndex={-1}
        onCanPlay={() => {
          setReady(true);
          resume();
        }}
        onEnded={resume}
        onStalled={resume}
      />
      <div className={`bg__shade${deep ? ' bg__shade--deep' : ''}`} />
    </div>
  );
}
