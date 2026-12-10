# Мод Arbuzik Land Client (`client-mod/`)

Клиентский Fabric-мод для Minecraft **1.21.11** (Java 21): интерфейс сервера в арбузном стиле сайта и лаунчера.
Только интерфейс — никаких игровых преимуществ, донат на игру не влияет.

## Что уже есть (этап 1 — меню паузы)

- Арбузное меню по Esc вместо ванильного: слева меню, по центру игрок в полный рост с бронёй
  (крутится мышкой), справа «За эту сессию», «Задания дня», награда/голосование и таймер вайпа.
- Шрифты сайта (Unbounded для заголовков, Nunito для текста) и палитра `site/css/style.css`.
- Анимации: появление панелей по очереди (кривая `--ease` сайта), пружинные наведения,
  «дышащая» кнопка «Продолжить» с пробегающим бликом, падающие семечки и снежинки, пульсирующий подиум,
  счётчики статистики «набегают», диалог выхода с пружинкой, плавное закрытие.
  Переключатель «Анимации» в меню (сохраняется в `config/arbuzik-client.json`).
- Диалог выхода: переподключиться / в главное меню / закрыть игру.
- F3+Esc («пауза без меню») остаётся ванильной.

## Откуда данные

| Блок | Источник | Сейчас |
|---|---|---|
| За эту сессию | ванильная статистика игрока (запрос при входе и при открытии меню, показываем разницу) | работает без плагина |
| Пинг, онлайн, время в игре | список игроков и время с момента входа | работает |
| До вайпа, голосование | `GET https://api.arbuzikland.fun/api/wipe` (в фоне, раз в 5 минут) или пакет сервера | заработает, когда поднят бэкенд |
| Задания дня, награда, номер сезона | пакет сервера `arbuzik:menu_state` | ждёт серверный плагин — пока честное «скоро» |

### Пакет `arbuzik:menu_state` (сервер → клиент)

Plugin channel `arbuzik:menu_state`, полезная нагрузка — одна строка: VarInt длина в байтах + UTF-8 JSON
(как у `arbuzik:guard_challenge`). Все поля необязательны, шлите при входе и при изменениях.

```json
{
  "season": 12,
  "wipeAt": 1767225600000,
  "seasonStartAt": 1764633600000,
  "voteOpen": true,
  "voteOpensAt": 1765929600000,
  "quests": [
    { "title": "Собери 32 арбуза", "progress": 21, "goal": 32, "icon": "minecraft:melon_slice" }
  ],
  "reward": { "title": "Ежедневный подарок", "readyAt": 1765400000000, "icon": "minecraft:emerald" },
  "rank": "Фермер",
  "rankColor": "#5FD08A",
  "subscription": "Арбуз+",
  "subscriptionColor": "#FFB45A"
}
```

Время — миллисекунды Unix. `quests` — до 3 штук. `"reward": null` убирает карточку награды
(тогда показывается голосование за сезон).
`rank` / `subscription` — косметика для плашки в меню Esc (ранг слева, ник по центру, подписка справа);
на игру не влияют. Без `rank` показывается «Игрок», без `subscription` (или с пустой строкой) плашки подписки нет.

### Пакет `arbuzik:hud` (сервер → клиент) и `arbuzik:hud_action` (клиент → сервер)

Шлёт плагин ArbuzikLand_Hud, полная спецификация — у плагина (PROTOCOL.md). Формат как у `menu_state`
(VarInt + UTF-8 JSON), поля необязательны: `coins`, `slices` (плашки слева сверху), `today`/`season`
(`kills`, `deaths`), `todayResetAt`, `dangerous` [{name, kills}], `friends` [{name, online, rank, rankColor}],
`friendRequests` [ник], `players` {ник: {rank, rankColor, order, friend}}, а также `rank`, `subscription`,
`wipeAt`, `season_no` (идут и в меню Esc). Клиент → сервер: `{"action":"friend_add|friend_accept|friend_deny|friend_remove","name":"Ник"}`.

### HUD и TAB (этап 3)

- `hud/ArbuzHud` — через Fabric `HudElementRegistry`: плашки монет и ломтиков, координаты с пингом,
  хотбар со скруглёнными ячейками и скользящим выбором, тонкая полоска опыта. Сердца и еда ванильные.
- `hud/TabPanel` — TAB одной панелью: игроки (голова, ник, ранг, пинг) и карточки «Самые опасные»,
  «Твой день», «Друзья онлайн». Макет 500×290 ужимается под окно.

### Что ещё меняет мод (этап 2)

- Esc: без «Игроков онлайн» и без выхода в главное меню (на сервере — «Переподключиться» / «Остаться» / «Закрыть игру»).
- «Статистика» — свой экран `ArbuzStatsScreen`: 12 плиток, топ блоков и мобов, «за эту сессию».
- Все ванильные кнопки и слайдеры — в арбузной коже (`skin/Skin`, миксины `PressableWidgetMixin`, `SliderWidgetMixin`),
  фон меню — `skin/Backdrop`.
- Окна с ячейками — перекрашенные ванильные текстуры (`tools/recolor_gui.py`, кладёт в
  `src/main/resources/assets/minecraft/textures/gui`) + своё скруглённое окно под ними (`HandledScreenMixin`).
  Ресурспаки игрока главнее.

## Сборка и проверка

```bash
cd client-mod
./gradlew build                       # → build/libs/arbuzik-client-<версия>.jar
xvfb-run -a -s "-screen 0 1920x1080x24" ./gradlew runClientGameTest   # скриншоты меню (Linux)
./gradlew runClient                   # обычный запуск игры с модом для разработки
```

Скриншоты и кадры видео — `build/run/clientGameTest/screenshots/`. В CI их делает workflow
«Сборка сервера» (artifact `arbuzik-client-screenshots`).

Текстуры интерфейса и лестница шрифтов генерируются `tools/gen_assets.py`, TTF из шрифтов сайта —
`tools/make_fonts.py`. Шрифты Unbounded и Nunito — SIL Open Font License 1.1.

## Как мод попадает к игрокам

- **Тестовая сборка лаунчера (demo):** workflow «Сборка лаунчера (Windows)» собирает мод и вшивает jar
  в установщик (`launcher/resources/mods`). При каждом «Играть» лаунчер копирует его в `mods/` папки игры
  (`localGame.ts → installBundledMods`) и удаляет старые версии.
- **Боевая сборка (full):** положите jar из artifact `arbuzik-client-mod` в `backend/client-overrides/mods/`
  рядом с arbuzik-guard перед `npm run client:prepare` — он попадёт в подписанный манифест.
