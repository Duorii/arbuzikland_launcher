import { useEffect, useRef, useState } from 'react';
import type { Character, GearSlot, ItemModel } from '../../shared/ipc';
import { itemIcon, mountCharacter } from '../lib/character3d';
import { useI18n, type TKey } from '../lib/i18n';
import { EMPTY_SLOT } from '../lib/modArt';
import { hasWebGL, loadVoxels } from '../lib/site3d';
import { PlayerFace } from './PlayerFace';

function GearIcon({ model }: { model: ItemModel }) {
  const [url, setUrl] = useState<string | null>(null);
  useEffect(() => {
    let alive = true;
    itemIcon(model).then(
      (u) => alive && setUrl(u),
      () => alive && setUrl(null),
    );
    return () => {
      alive = false;
    };
  }, [model]);
  return url ? <img src={url} alt="" className="pixel" /> : null;
}

function Gear({ slot, item }: { slot: GearSlot; item?: Character['gear'][GearSlot] }) {
  const { t } = useI18n();
  const label = t(`gear.${slot}` as TKey);
  const worn = item?.durability;
  const title = item ? `${label}: ${item.name}${worn === undefined ? '' : ` · ${t('gear.durability', { p: Math.round(worn * 100) })}`}` : `${label}: ${t('gear.empty')}`;
  return (
    <div className={`gear${item ? ' gear--on' : ''}`} title={title} role="img" aria-label={title}>
      {item?.icon ? <GearIcon model={item.icon} /> : item ? <b>{item.name[0]}</b> : EMPTY_SLOT[slot] && <img src={EMPTY_SLOT[slot]} alt="" className="gear__empty" />}
      {item && item.count > 1 && <span className="gear__count">{item.count}</span>}
      {worn !== undefined && (
        <span className="gear__bar">
          <i style={{ width: `${worn * 100}%`, background: `hsl(${Math.round(worn * 120)} 75% 55%)` }} />
        </span>
      )}
    </div>
  );
}

/**
 * Персонаж, как в меню Esc на сервере: свой скин, броня и вещи в руках, островок и ячейки брони справа.
 * Без WebGL — лицо со скина.
 */
export function PlayerStage({ nick, look, ready }: { nick: string; look?: Character; ready: boolean }) {
  const { t } = useI18n();
  const host = useRef<HTMLDivElement>(null);
  const [failed, setFailed] = useState(() => !hasWebGL());
  const latest = useRef(look);
  latest.current = look;

  // Профиль обновляется каждые полминуты; сцену пересобираем, только если сменилась внешность.
  useEffect(() => {
    if (failed || !ready) return;
    let alive = true;
    let scene: ReturnType<typeof mountCharacter> | undefined;
    loadVoxels()
      .then(() => {
        if (alive && host.current) scene = mountCharacter(host.current, nick, latest.current, document.documentElement.classList.contains('reduce-motion'));
      })
      .catch(() => alive && setFailed(true));
    return () => {
      alive = false;
      scene?.destroy();
    };
  }, [nick, look?.key, ready, failed]);

  const column = (slots: GearSlot[], side: string) => (
    <div className={`gear-column gear-column--${side}`}>
      {slots.map((s) => (
        <Gear key={s} slot={s} item={look?.gear[s]} />
      ))}
    </div>
  );
  return (
    <div className="skin-frame">
      {failed ? (
        <div className="skin-stage skin-stage--flat">
          <PlayerFace nick={nick} skin={look?.skin} size={128} />
        </div>
      ) : (
        <div className="skin-stage" ref={host} title={t('profile.rotate')} />
      )}
      {column(['head', 'chest', 'legs', 'feet'], 'right')}
      {column(['hand', 'offhand'], 'left')}
    </div>
  );
}
