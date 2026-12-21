/** Картинки мода arbuzik-client: в профиле те же плашки рангов и силуэты брони, что в игре. */
const load = (files: Record<string, string>) =>
  Object.fromEntries(Object.entries(files).map(([path, url]) => [path.replace(/^.*\/[a-z]+_|\.png$/g, ''), url]));

/** Плашка ранга по значку, который прислал сервер: sprout, sword, admin… */
export const RANK_BADGE: Record<string, string | undefined> = load(
  import.meta.glob<string>('../../../../client-mod/src/main/resources/assets/arbuzik/textures/font/ranks/badge_*.png', { eager: true, import: 'default', query: '?url' }),
);

const slots = load(
  import.meta.glob<string>('../../../../client-mod/src/main/resources/assets/arbuzik-client/textures/gui/icon/slot_*.png', { eager: true, import: 'default', query: '?url' }),
);
export const EMPTY_SLOT: Partial<Record<string, string>> = { head: slots.helmet, chest: slots.chestplate, legs: slots.leggings, feet: slots.boots };
