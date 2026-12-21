/** Лицо со скина: голова и второй слой поверх. Пока скина нет — первая буква ника. */
export function PlayerFace({ nick, skin, size }: { nick: string; skin?: string; size: number }) {
  if (!skin) return <>{nick[0]?.toUpperCase()}</>;
  return (
    <span
      className="player-face"
      style={{
        width: size,
        height: size,
        backgroundImage: `url(${skin}), url(${skin})`,
        backgroundSize: `${size * 8}px auto`,
        backgroundPosition: `${-size * 5}px ${-size}px, ${-size}px ${-size}px`,
      }}
    />
  );
}
