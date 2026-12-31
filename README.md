# Arbuzik Land Client

Официальный лаунчер сервера **Arbuzik Land**: классическое выживание, Minecraft Java **1.21.11**,
сайт [arbuzikland.fun](https://arbuzikland.fun), автор **_ontopia_**, проект с 2023 года.

Electron + TypeScript + React (Vite), Fabric + Sodium/Iris, Java 21 (Temurin) в комплекте,
общие с сайтом и сервером аккаунты (AuthMe), подписанный манифест файлов, мод-проверка `arbuzik-guard`.

> **Открыть вход для всех игроков** — пошаговая инструкция: [docs/OPEN-FOR-PLAYERS.md](docs/OPEN-FOR-PLAYERS.md).
>
> **Защита от копирования** — [docs/PROTECTION.md](docs/PROTECTION.md).

---

## Содержание

1. [Состав репозитория](#состав-репозитория)
2. [Как устроена защита](#как-устроена-защита)
3. [Честно об ограничениях](#честно-об-ограничениях)
4. [Быстрый старт для разработки](#быстрый-старт-для-разработки)
5. [Единый конфиг: ссылки, соцсети, сервер](#единый-конфиг-ссылки-соцсети-сервер)
6. [Ключи и секреты](#ключи-и-секреты)
7. [Сборка exe (Windows), Linux, macOS](#сборка-exe-windows-linux-macos)
8. [Деплой бэкенда](#деплой-бэкенда)
9. [Сборка клиента игры и выпуск его обновления](#сборка-клиента-игры-и-выпуск-его-обновления)
10. [Выпуск обновления лаунчера](#выпуск-обновления-лаунчера)
11. [Minecraft-сервер: Paper + AuthMe + ArbuzikGuard](#minecraft-сервер-paper--authme--arbuzikguard)
12. [API: что нужно от бэкенда сайта](#api-что-нужно-от-бэкенда-сайта)
13. [Дизайн и фон](#дизайн-и-фон)
14. [Что проверено, а что нет](#что-проверено-а-что-нет)

---

## Состав репозитория

```
launcher/        Лаунчер (Electron + React + Vite, electron-builder)
  src/shared/config.ts   ← ЕДИНЫЙ конфиг: ссылки, соцсети, API, адрес сервера, ключ манифеста
  src/main/              main-процесс: окно, IPC, токены (safeStorage), проверка/загрузка файлов, запуск Java, автообновление
  src/main/tray.ts       значок возле часов: крестик прячет окно сюда, выход — правой кнопкой (настройка closeToTray)
  src/preload/           мост window.arbuzik — только методы из белого списка
  src/renderer/          интерфейс: 6 вкладок, видео-фон, скин (skinview3d)
backend/         Пример бэкенда (Node 22 + Fastify + SQLite)
  src/routes/            аккаунты, профиль, новости, онлайн, вайп, промокоды, служебные операции
  src/accounts/          общие аккаунты: таблица плагина AuthMe, регистрация, вход, лицензии
  src/internal/          проверка отчётов arbuzik-guard (для плагина)
  scripts/               keygen, сборка клиента (prepare-client), подпись manifest.json (sign-manifest)
  client.config.json     состав клиента: версия игры, Fabric, моды с Modrinth, Java
  client-overrides/      ваши файлы в клиент (мод arbuzik-guard, зафиксированные конфиги)
  test/                  аккаунты и сквозной тест всей цепочки
guard-mod/       Fabric-мод arbuzik-guard (клиент)
client-mod/      Fabric-мод arbuzik-client: интерфейс сервера (арбузное меню паузы) — docs/client-mod.md
server-plugin/   Paper-плагин ArbuzikGuard (сервер)
deploy/          nginx, systemd, запуск Paper и настройки AuthMe
docs/PLAN.md     структура и план
```

## Как устроена защита

```
  Лаунчер ──логин/пароль──▶ /api/auth/login ──▶ access (15 мин, JWT) + refresh (30 дней)
     │                                            refresh хранится через Electron safeStorage,
     │                                            пароль не сохраняется никогда
     ├─▶ manifest.json (Ed25519) ─▶ проверка подписи публичным ключом из config.ts
     │      └─ SHA-256 каждого файла: недостающие/изменённые перекачать, лишние .jar удалить
     └─▶ /api/launcher/game-session ─▶ guardKey (одна сессия на аккаунт) ─▶ запуск игры
             │
  Paper (online-mode=false + AuthMe): из любого лаунчера игрок вводит пароль или заходит по лицензии
             │   аккаунты сайта, лаунчера и сервера — одна таблица AuthMe
             ▼
  ArbuzikGuard (плагин) ──nonce──▶ arbuzik-guard (мод) ──отчёт + HMAC(guardKey)──▶ плагин
             └──▶ /api/internal/guard/verify: подпись, nonce, время, моды == эталон из manifest.json
                  подпись верна → вход в AuthMe без /login; нет → обычный вход по паролю
                  (require-launcher: true — без проверенного лаунчера и модов не пускать)
```

**Цепочки доверия**

| Что | Чем защищено |
| --- | --- |
| Установщик/обновление лаунчера | подпись кода (Authenticode), electron-updater сверяет `publisherName` |
| Файлы игры | `manifest.json` подписан Ed25519, приватный ключ только в `.env` на сборочной машине |
| Ассеты Mojang | SHA-1 из asset index, который сам защищён манифестом |
| Вход на сервер | AuthMe: пароль, лицензия Mojang или подпись лаунчера ключом игровой сессии |
| Список модов | отчёт arbuzik-guard, HMAC-ключ сессии, эталон из подписанного манифеста |
| Electron | `contextIsolation`, `sandbox`, `nodeIntegration: false`, строгий CSP, IPC-белый список, запрет навигации/попапов/разрешений, только HTTPS и белый список хостов, fuses (`runAsNode` off, ASAR integrity) |

**Что игрок может менять сам** (не проверяется и не перезаписывается):
`resourcepacks/`, `shaderpacks/`, `options.txt`, `config/sodium-options.json`, `config/iris.properties`,
`screenshots/`, `logs/`. Всё остальное, что есть в манифесте (`mods/`, остальные `config/`, `versions/`,
`libraries/`, `runtime/`), приводится к эталону перед **каждым** запуском. В `mods/`
удаляется любой лишний файл, в `libraries/ versions/ runtime/ config/` — любой лишний `.jar/.class/.dll/.so/.dylib`.
Переменные `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS`, `JDK_JAVA_OPTIONS`, `CLASSPATH` вычищаются из окружения игры.

## Честно об ограничениях

Клиент находится на компьютере игрока, поэтому **любые клиентские проверки можно обойти**:

- модифицированный клиент может вытащить `guardKey` из памяти/окружения процесса и подписать «чистый» отчёт,
  подменив реальный список модов;
- можно пропатчить сам arbuzik-guard или запускать игру своим скриптом с токеном, полученным от лаунчера;
- проверка файлов в лаунчере защищает от случайной порчи и «закинул чит в mods», но не от того, кто правит
  память JVM или подменяет классы на лету.

Что реально защищает:

1. **AuthMe** — под чужим ником без пароля, лицензии или входа в лаунчере не сыграть. Это настоящая
   серверная проверка, её не обойти правкой клиента.
2. **Серверный античит** — обязательно поставьте [Grim](https://github.com/GrimAnticheat/Grim) (или аналог):
   он ловит fly/speed/killaura/reach по поведению, независимо от того, что прислал клиент.
3. **Логи и модерация** — CoreProtect для блоков, логи входов (`guard_log` в БД бэкенда, `/api/admin/guard-log`),
   логи античита. X-ray ловится только анализом поведения (например, Orebfuscator/anti-xray Paper —
   включите `anti-xray` в `paper-world-defaults.yml`).

arbuzik-guard поднимает планку (случайные читеры, «скачал чит-клиент» отсекаются), но не заменяет пункты 1–3.

## Быстрый старт для разработки

### Аккаунты на тестовом сервере (без бэкенда)

Тестовый лаунчер регистрирует и входит в базу AuthMe сервера, запущенного на том же ПК. Нужно:

1. Paper 1.21.11 с `online-mode=false` и плагинами AuthMe (`caching: false`) и ArbuzikGuard 1.3.0+.
2. В `plugins/ArbuzikGuard/config.yml` — `local-accounts.enabled: true`, затем перезапуск сервера.

Лаунчер спрашивает плагин по адресу `127.0.0.1:25580`; пока сервер выключен, войти и зарегистрироваться нельзя.
Без аккаунта игра не запускается, а с ним сервер впускает без `/register` и `/login`.
На боевом сервере `local-accounts` остаётся выключенным: там аккаунтами занимается бэкенд.

Аккаунтов в одном окне лаунчера может быть несколько: карточка внизу слева переключает, добавляет и убирает их.
Входы лежат зашифрованными в `accounts.bin` в папке данных окна, пароли не сохраняются.

Требования: **Node.js 22.13+**, для мода и плагина — **JDK 21**.

```bash
# Лаунчер в демо-режиме: новости и вайп — демо-данные, аккаунты и профиль — с вашего тестового сервера
cd launcher
npm install
npm run dev            # Vite + Electron, ARBUZIK_DEMO=1 по умолчанию
npm run dev:web        # только интерфейс в браузере (мок моста), http://localhost:5173

# Бэкенд
cd backend
npm install
cp .env.example .env
npm run keygen -- --write   # сгенерирует все ключи прямо в .env
npm run seed                # демо-новости, промокод WINTER2026
npm run dev                 # http://127.0.0.1:8080/api
npm test                    # сквозной тест: аккаунты, ротация токенов, проверка отчёта мода
```

Чтобы лаунчер в dev ходил в локальный бэкенд, временно поменяйте `apiBase` в `config.ts`
(требуется HTTPS — удобнее всего поднять бэкенд за nginx/caddy с сертификатом или использовать тестовый поддомен).

## Единый конфиг: ссылки, соцсети, сервер

Всё, что видит игрок и куда ходит лаунчер, — в **одном файле** `launcher/src/shared/config.ts`
(как `js/config.js` на сайте):

| Поле | Что это |
| --- | --- |
| `site`, `donateUrl`, `supportUrl` | ссылки сайта; донат открывается в браузере, в лаунчере платежей нет. Регистрация — прямо в лаунчере |
| `BACKEND_HOST` | поддомен бэкенда (`api.arbuzikland.fun`): из него собираются `apiBase`, `gameUpdatesBase` |
| `apiBase` | API сайта (`https://api.arbuzikland.fun/api`), только HTTPS |
| `server.host`, `server.port` | адрес Minecraft-сервера (quick play при запуске). Тот же адрес — в `guard-mod/.../ArbuzikGuard.java` (`SERVER_ADDRESS`) |
| `microsoftClientId` | ID приложения Azure для входа по лицензии; берётся из `ARBUZIK_MS_CLIENT_ID`, пусто — кнопки нет |
| `gameUpdatesBase` | где лежит `manifest.json` клиента |
| `manifestPublicKey` | публичный Ed25519-ключ боевого сервера (`MANIFEST_PUBLIC_KEY` из `backend/.env`); переменная `ARBUZIK_MANIFEST_PUBLIC_KEY` при сборке его заменяет |
| `downloadHosts` | хосты, с которых можно качать файлы игры |
| `externalHosts` | хосты, которые можно открывать в браузере |
| `socials` | соцсети. **Пустой `url` → карточка «скоро»**. `kind: 'copy'` — копирование ника (Discord `duorii`) |
| `memory` | границы ползунка ОЗУ |

Тексты вкладки «Фишки сервера» — в `launcher/src/renderer/pages/Features.tsx`, переводы интерфейса RU/EN —
в `launcher/src/renderer/lib/i18n.tsx`. Откуда лаунчер обновляется — `publish` в `launcher/electron-builder.yml`.

## Ключи и секреты

```bash
cd backend && npm run keygen -- --write
```

| Переменная `.env` | Назначение | Где ещё нужна |
| --- | --- | --- |
| `JWT_SECRET` | подпись access-токенов | — |
| `MANIFEST_PRIVATE_KEY` | подпись `manifest.json` | **только** на машине, где собирается клиент |
| `MANIFEST_PUBLIC_KEY` | проверка манифеста на бэкенде | значение → `manifestPublicKey` в `config.ts` |
| `AUTHME_DB` | доступ к базе аккаунтов | те же данные — `plugins/AuthMe/config.yml` |
| `MS_CLIENT_SECRET` | вход через Microsoft на сайте | — |
| `SERVER_API_SECRET` | плагин ↔ бэкенд | `plugins/ArbuzikGuard/config.yml` → `api-secret` |
| `ADMIN_TOKEN` | админ-эндпоинты (новости, вайп, промокоды) | — |

В коде клиента секретов нет: в лаунчер вшит только **публичный** ключ манифеста. `.env` в `.gitignore`.
Сертификат подписи кода — в переменных окружения сборочной машины (`CSC_LINK`, `CSC_KEY_PASSWORD`), не в репозитории.

## Сборка exe (Windows), Linux, macOS

```bash
cd launcher
npm install
npm run dist:win      # → release/ArbuzikLandClient-Setup-<версия>.exe + latest.yml + .blockmap
npm run dist:linux    # → AppImage
npm run dist:mac      # → dmg (arm64 + x64), нужна машина с macOS
```

**Подпись кода (Windows).** Сертификата пока нет: SmartScreen предупреждает игроков, а обновления проверяются только
по SHA-512 из релиза GitHub. С сертификатом `electron-updater` сможет сверять и подпись:

1. Купите сертификат подписи кода (OV или EV) у CA (Sectigo, DigiCert, Certum…).
2. Впишите **точный CN** сертификата в `win.signtoolOptions.publisherName` и поставьте `verifyUpdateCodeSignature: true`
   в `electron-builder.yml`.
3. Сборка с файлом сертификата: `set CSC_LINK=C:\path\cert.pfx` и `set CSC_KEY_PASSWORD=…`, затем `npm run dist:win`.
   Для EV-токена/облачного HSM используйте `signtoolOptions.sign` (свой скрипт) или Azure Trusted Signing (`azureSignOptions`).

**Тестовый установщик** «Arbuzik Land Test» (игра на localhost, новости зашиты): `npm run dist:win:demo`
→ `release/ArbuzikLandTest-Setup.exe`. Это отдельная программа со своей папкой игры `.arbuzikland-test`. На Linux для сборки exe нужен wine (`wine64` + `wine32:i386`).

macOS: нужны Apple Developer ID и нотаризация (`APPLE_ID`, `APPLE_APP_SPECIFIC_PASSWORD`, `APPLE_TEAM_ID`).

## Деплой бэкенда

Готовый бэкенд — пример с тем же контрактом API, что ожидает лаунчер. Если у сайта уже есть свой бэкенд,
перенесите туда эндпоинты из раздела [API](#api-что-нужно-от-бэкенда-сайта) (аккаунты должны быть общими).

```bash
# на сервере
sudo useradd -r -m -d /srv/arbuzik arbuzik
cd /srv/arbuzik && git clone <repo> . && cd backend
npm ci && npm run build
cp .env.example .env && npm run keygen -- --write     # или перенесите .env с машины разработчика
sudo cp ../deploy/systemd/arbuzik-backend.service /etc/systemd/system/
sudo systemctl enable --now arbuzik-backend
sudo certbot certonly --nginx -d api.arbuzikland.fun
sudo cp ../deploy/nginx/arbuzikland.conf /etc/nginx/sites-available/ && sudo ln -s ../sites-available/arbuzikland.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

В nginx закройте `/api/internal/` от внешнего мира (в примере уже), отдавайте `manifest.json` и `latest.yml`
с `Cache-Control: no-store`. Админ-операции:

```bash
curl -X POST https://api.arbuzikland.fun/api/admin/news -H "X-Admin-Token: $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"kind":"update","title":"Новый сезон","body":"**Markdown** текст","cover":"https://arbuzikland.fun/img/s5.jpg"}'
curl -X POST https://api.arbuzikland.fun/api/admin/wipe -H "X-Admin-Token: $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"nextWipeAt":"2027-01-15T12:00:00Z","votingOpen":true}'
```

## Сборка клиента игры и выпуск его обновления

Клиент (моды, конфиги, Java) обновляется через `manifest.json` — без переустановки лаунчера.

1. **Соберите моды** `arbuzik-guard` и `arbuzik-client` (см. ниже) и положите jar в `backend/client-overrides/mods/`.
   Свои фиксированные конфиги модов — в `backend/client-overrides/config/`.
2. **Состав клиента** — `backend/client.config.json`. Моды указываются слагами Modrinth; скрипт берёт
   последний релиз под `minecraft` + Fabric. Чтобы закрепить версию — добавьте `"version": "<id или номер>"`.
   Обязательный набор: Fabric API, Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, Iris, Mod Menu.
3. **Сборка и подпись** (на машине с `MANIFEST_PRIVATE_KEY`):
   ```bash
   cd backend
   npm run client:prepare   # качает Mojang/Fabric/Modrinth/Temurin, сверяет хеши источников
   npm run client:sign      # проверяет файлы, ставит version = опубликованная + 1, подписывает
   ```
   Итоговые версии модов — в `client-work/mods.lock.json`.
4. **Загрузка** содержимого `CLIENT_DIR` (`client-dist/`) в `https://api.arbuzikland.fun/client/`:
   сначала все файлы, **последним** — `manifest.json`. Например:
   `rsync -a --exclude manifest.json client-dist/ srv:/srv/arbuzik/client-dist/ && rsync client-dist/manifest.json srv:/srv/arbuzik/client-dist/`
5. Лаунчеры игроков увидят новый манифест при следующей проверке (кнопка станет «Обновить»).

Подробности:
- Файлы Mojang, Fabric и моды **не перезаливаются**: в манифесте ссылка на официальный CDN
  (piston-data.mojang.com, libraries.minecraft.net, maven.fabricmc.net, cdn.modrinth.com) и наш SHA-256.
  Со своего сервера раздаются только Java (Temurin, GPLv2+CE — разрешено) и ваши файлы.
- **Откат**: лаунчер не принимает манифест с версией меньше уже виденной. Чтобы откатиться, соберите старый
  состав и подпишите заново — версия всё равно увеличится.
- Поменяли конфиг в `client-dist/` руками? `npm run client:sign -- --rehash`.
- Эталон для проверки модов на сервере (`mods/*.jar` + все id модов, включая вложенные) берётся бэкендом из того же
  подписанного `manifest.json` — отдельно настраивать ничего не нужно. После публикации нового манифеста игрокам
  со старым клиентом нужно перезапустить игру из лаунчера.

## Выпуск обновления лаунчера

1. Слейте изменения в `main`: GitHub Actions сам соберёт версию `1.3.<номер сборки>` и выложит два релиза.
   `v1.3.<N>` (последний) — лаунчер игроков, его берут сайт и автообновление. `test` (пре-релиз) — «Arbuzik Land Test».
2. **Изменился мод** (`client-mod/`, `guard-mod/`) — игроки получат его только после обновления клиента на сервере:
   возьмите jar из релиза `v1.3.<N>` и повторите шаги из раздела выше.
3. Лаунчеры проверяют обновления при запуске и каждые 30 минут, качают тихо и показывают
   «Доступно обновление — Перезапустить». Если игра запущена, обновление установится при выходе.
4. Опишите изменения: `POST /api/admin/changelog {"version":"1.0.1","changes":["…"]}` — они появятся во вкладке «Новости».

## Minecraft-сервер: Paper + AuthMe + ArbuzikGuard

1. Paper 1.21.11, `server.properties`: `online-mode=false`, `enforce-secure-profile=false`. Запуск — `deploy/minecraft/start.sh`.
2. Плагины: **AuthMe 6.1+** (сборка Paper), **PacketEvents 2.15+**, **ArbuzikGuard** (этот репозиторий), **Grim** (античит),
   по желанию CoreProtect.
3. `deploy/minecraft/AuthMe/config.yml` → `plugins/AuthMe/config.yml`: та же база, что в `AUTHME_DB` бэкенда, `caching: false`.
4. `plugins/ArbuzikGuard/config.yml`: `api-url` (бэкенд, лучше напрямую `http://127.0.0.1:8080/api`), `api-secret` = `SERVER_API_SECRET`.

Подробно, вместе с базой и Microsoft: [docs/OPEN-FOR-PLAYERS.md](docs/OPEN-FOR-PLAYERS.md).

Сборка плагина и мода (нужен JDK 21 и доступ к maven.fabricmc.net / repo.papermc.io):

```bash
cd server-plugin && ./gradlew build     # → build/libs/ArbuzikGuard-1.3.0.jar
cd guard-mod && ./gradlew build         # → build/libs/arbuzik-guard-1.0.0.jar → в backend/client-overrides/mods/
cd client-mod && ./gradlew build        # → build/libs/arbuzik-client-0.1.0.jar → туда же
```

Перед сборкой мода сверьте версии в `guard-mod/gradle.properties` (`yarn_mappings`, `loader_version`,
`fabric_version`, `loom_version`) с [fabricmc.net/develop](https://fabricmc.net/develop/) для 1.21.11,
а `paper-api` в `server-plugin/build.gradle.kts` — с [papermc.io](https://papermc.io/downloads/paper).

Что делает мод: отвечает на nonce отчётом (jar-файлы `mods/` с SHA-256, все id загруженных модов, версии
лаунчера и манифеста, HMAC-SHA256 ключом сессии), добавляет «Arbuzik Land» в список серверов и прячет
кнопки «Прямое подключение», «Добавить», «Изменить». Протокол канала: строки = VarInt-длина + UTF-8,
`arbuzik:guard_challenge` (nonce) и `arbuzik:guard_report` (payload, mac).

## API: что нужно от бэкенда сайта

Все ответы — JSON `{ "ok": true, ... }` или `{ "ok": false, "error": "текст", "code": "…" }`.
Ник: `^[A-Za-z0-9_]{3,16}$` (без учёта регистра), пароль — от 8 символов.

| Метод | Путь (`/api…`) | Auth | Ответ / назначение |
| --- | --- | --- | --- |
| POST | `/auth/register` `{name,password,email?,device,client}` | — | `accessToken, expiresIn, refreshToken, account` |
| POST | `/auth/login` `{name,password,device,client}` | — | то же |
| POST | `/auth/refresh` `{refreshToken}` | — | то же, refresh **ротируется**; повтор старого → сессия отзывается |
| POST | `/auth/logout` `{refreshToken}` | — | завершает сессию |
| POST | `/auth/logout-all` | Bearer | выход со всех устройств (+ гасит игровые токены) |
| GET / DELETE | `/auth/sessions`, `/auth/sessions/:id` | Bearer | список/завершение сессий |
| POST | `/auth/password` `{oldPassword,newPassword}` | Bearer | смена пароля, остальные сессии завершаются |
| GET | `/server/status` | — | `status: {online, players, max, version}` (SLP-пинг) |
| GET | `/news?limit=` | — | `items: [{id, kind: news/update/event, title, date, cover?, body(Markdown)}]` |
| GET | `/wipe` | опц. | `wipe: {nextWipeAt, votes:{plan,w1,w2,w3}, myVote, votingOpen}` |
| POST | `/wipe/vote` `{option}` | Bearer | голос: `plan` / `w1` / `w2` / `w3` |
| GET | `/profile/me` | Bearer | `profile: {name, createdAt, licence, game, links[]}`; `game` — данные с сервера (`GameProfile` в `launcher/src/shared/ipc.ts`) или `null` |
| POST | `/promo/redeem` `{code}` | Bearer | `message` |
| GET | `/launcher/changelog` | — | `entries: [{version, date, changes[]}]` |
| POST | `/launcher/game-session` | Bearer | `accessToken`, `uuid`, `name`, `guardKey` |
| GET | `/auth/nick/:name` | — | `valid`, `available` — свободен ли ник |
| POST / DELETE | `/auth/licence…` | — / Bearer | вход по лицензии, привязка и отвязка |
| * | `/site/…` | cookie | личный кабинет сайта (`backend/src/routes/site.ts`) |
| POST | `/internal/guard/verify` | X-Server-Secret | проверка отчёта мода (для плагина) |
| POST | `/internal/profile` | X-Server-Secret | снимок игрока от плагина: статистика, ранг, деньги, скин, вещи |
| * | `/admin/…` | X-Admin-Token | новости, вайп, промокоды, changelog, лог проверок |

Статистику, ранг, монеты с ломтиками, скин и вещи игрока собирает плагин ArbuzikGuard (раз в минуту и при выходе).
С `local-accounts` лаунчер берёт их прямо у плагина, на бою плагин присылает их бэкенду. Ранг и ломтики нужны
плагину через ArbuzikLand_Core: без него в профиле будет только ванильная статистика. Картинки скина и плаща лаунчер
качает с `textures.minecraft.net`, а броню, предметы и островок рисует текстурами установленной игры.
Привязки (`user_links`) заполняет сайт.

## Дизайн и фон

- Палитра, шрифты (Unbounded + Nunito, подключены локально через `@fontsource`), стеклянные панели,
  скругления 28/20/14 — в `launcher/src/renderer/styles/app.css` (переменные в `:root`).
- Анимации только через `transform`/`opacity`; `prefers-reduced-motion` отключает их, а фон рисует один статичный кадр.
- Фон — зацикленное видео зимней деревни: `src/renderer/public/media/background.mp4` (H.264, 1080p60, 59 с,
  стык склеен плавным переходом в 1 с) и первый кадр `background-poster.jpg`. Видео ставится на паузу, когда окно
  скрыто или идёт игра. Переключатель «Анимированный фон» в настройках и `prefers-reduced-motion` оставляют постер.
- Заменить видео: положите новый файл с тем же именем. Держите его в пределах 20–40 МБ — он входит в установщик.
  Сжать и склеить стык: `ffmpeg -ss 1 -i src.mp4 -t 1 -i src.mp4 -filter_complex "[0:v]setpts=PTS-STARTPTS[a];[1:v]setpts=PTS-STARTPTS[b];[a][b]xfade=transition=fade:duration=1:offset=<длина-2>,format=yuv420p[v]" -map "[v]" -an -c:v libx264 -crf 27 -maxrate 4500k -bufsize 9M -movflags +faststart background.mp4`,
  постер: `ffmpeg -i background.mp4 -frames:v 1 -q:v 4 background-poster.jpg`.

## Вайп и живые обложки

**Голосование за вайп** открывается через `WIPE_VOTE_AFTER_DAYS` (по умолчанию 15) дней от начала сезона.
Варианты: `m1` (на неделю раньше), `plan`, `w1`–`w3`. Начало сезона — `seasonStartAt` в `POST /api/admin/wipe`.

**Обложки новостей.** Поле `art` (`winter`, `update`, `wipe`, `vote`, `fishing`, `farm`, `event`, `build`, `news`) —
анимированная сценка, которую рисует лаунчер. Или `cover` — своя картинка (в т.ч. анимированная webp/gif) или видео
mp4/webm, только `https://` с `arbuzikland.fun` и его поддоменов. Без обоих полей тема подбирается по тексту.

**Фишки сервера и 3D-скин** — те же сцены, что на сайте: `launcher/src/renderer/public/site/` (см. README там).

**Анимации** включаются настройкой лаунчера «Анимации интерфейса». Системную «уменьшить движение» лаунчер больше
не слушает: в Windows она включается вместе с выключенными «Эффектами анимации», и из-за неё у части игроков
стояли видео-фон и все анимации.

## Что проверено, а что нет

Проверено в этой среде:
- лаунчер: `tsc --noEmit` без ошибок, сборка main/preload (esbuild) и интерфейса (Vite); все вкладки
  отрисованы в Chromium в демо-режиме;
- **собранное Electron-приложение** (`electron-builder --linux dir`, с fuses и ASAR) запущено и прогнано
  автоматически: в странице есть только `window.arbuzik` с белым списком методов, `require`/`process` недоступны,
  `openExternal` на чужой домен отклонён, прямой `fetch` из рендерера заблокирован, мусор в настройках
  санитизируется, вход и кнопка «Играть» (имитация загрузки в демо-режиме) работают; без WebGL включается
  статичный фон;
- совместимость подписи: манифест, подписанный `sign-manifest.ts`, принимается кодом лаунчера; подмена хеша
  и URL на чужой хост — отклоняются;
- бэкенд: `npm test` — регистрация/вход, ротация refresh с обнаружением повторного использования, игровая
  сессия, проверка отчёта мода (подпись, nonce, лишний/недостающий jar, чужой mod id),
  выход со всех устройств;
- общие аккаунты: Paper 1.21.11 + AuthMe + ArbuzikGuard + MariaDB + бэкенд и бот вместо игрока — регистрация на
  сайте и вход в игре, регистрация в игре и вход на сайте, занятый ник, автовход из лаунчера, поддельная подпись.

Не проверено (нет Windows/сети/игрового сервера в среде сборки) — проверьте у себя:
- **NSIS-установщик exe** и подпись кода — собирайте на Windows (`npm run dist:win`);
- **`client:prepare`** против живых API Mojang / Fabric Meta / Modrinth / Adoptium (хосты были недоступны),
  поэтому актуальные версии модов здесь не зафиксированы — скрипт определит их сам при первом запуске;
- **компиляция мода и плагина** (нет доступа к maven.fabricmc.net и repo.papermc.io): код написан под
  Yarn-маппинги и Paper API 1.21.x, но версии в `gradle.properties` нужно сверить, а мелкие несовпадения имён
  (если Yarn что-то переименовал в 1.21.11) — поправить по ошибкам компилятора;
- реальная загрузка клиента и запуск Java, полный цикл «лаунчер → игра → сервер»;
- вход по настоящей лицензии (Microsoft, Mojang): нужны приложение Azure и купленная игра.

> Отладка: fuses отключают `--inspect`, поэтому Playwright `_electron.launch` к собранному приложению не
> подключится — используйте `--remote-debugging-port` или `npm run dev`. В Linux-контейнере под root Chromium
> откажется запускаться с песочницей — запускайте от обычного пользователя.
