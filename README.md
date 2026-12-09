# Arbuzik Land Client

Официальный лаунчер сервера **Arbuzik Land**: классическое выживание, Minecraft Java **1.21.11**,
сайт [arbuzikland.fun](https://arbuzikland.fun), автор **_ontopia_**, проект с 2023 года.

Electron + TypeScript + React (Vite), Fabric + Sodium/Iris, Java 21 (Temurin) в комплекте,
свой Yggdrasil-сервер авторизации, подписанный манифест файлов, мод-проверка `arbuzik-guard`.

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
11. [Вход через Microsoft и запуск обычного Minecraft (режим vanilla)](#вход-через-microsoft-и-запуск-обычного-minecraft-режим-vanilla)
12. [Minecraft-сервер: Paper + authlib-injector + ArbuzikGuard](#minecraft-сервер-paper--authlib-injector--arbuzikguard)
13. [API: что нужно от бэкенда сайта](#api-что-нужно-от-бэкенда-сайта)
14. [Дизайн и фон](#дизайн-и-фон)
15. [Что проверено, а что нет](#что-проверено-а-что-нет)

---

## Состав репозитория

```
launcher/        Лаунчер (Electron + React + Vite, electron-builder)
  src/shared/config.ts   ← ЕДИНЫЙ конфиг: ссылки, соцсети, API, адрес сервера, ключ манифеста
  src/main/              main-процесс: окно, IPC, токены (safeStorage), проверка/загрузка файлов, запуск Java, автообновление
  src/preload/           мост window.arbuzik — только методы из белого списка
  src/renderer/          интерфейс: 6 вкладок, видео-фон, скин (skinview3d)
backend/         Пример бэкенда (Node 22 + Fastify + SQLite)
  src/routes/            аккаунты, профиль, новости, онлайн, вайп, промокоды, админка
  src/yggdrasil/         Yggdrasil API для authlib-injector + выдача игровой сессии лаунчеру
  src/internal/          проверка отчётов arbuzik-guard (для плагина)
  scripts/               keygen, сборка клиента (prepare-client), подпись manifest.json (sign-manifest)
  client.config.json     состав клиента: версия игры, Fabric, моды с Modrinth, Java
  client-overrides/      ваши файлы в клиент (мод arbuzik-guard, зафиксированные конфиги)
  test/e2e.test.ts       сквозной тест всей цепочки
guard-mod/       Fabric-мод arbuzik-guard (клиент)
server-plugin/   Paper-плагин ArbuzikGuard (сервер)
deploy/          nginx, systemd, скрипт запуска Paper с authlib-injector
docs/PLAN.md     структура и план
```

## Как устроена защита

```
  Лаунчер ──логин/пароль──▶ /api/auth/login ──▶ access (15 мин, JWT) + refresh (30 дней)
     │                                            refresh хранится через Electron safeStorage,
     │                                            пароль не сохраняется никогда
     ├─▶ manifest.json (Ed25519) ─▶ проверка подписи публичным ключом из config.ts
     │      └─ SHA-256 каждого файла: недостающие/изменённые перекачать, лишние .jar удалить
     ├─▶ /api/launcher/game-session ─▶ Yggdrasil accessToken + guardKey (одна сессия на аккаунт)
     └─▶ java -javaagent:authlib-injector.jar=https://arbuzikland.fun/api/yggdrasil …
             │
  Minecraft-клиент ──join──▶ /api/yggdrasil/sessionserver/…/join
  Paper (online-mode=true + authlib-injector) ──hasJoined──▶ /api/yggdrasil/…/hasJoined
             │   без сессии из лаунчера вход невозможен: другого способа получить токен нет,
             │   authserver/authenticate (вход по паролю из чужих лаунчеров) отключён
             ▼
  ArbuzikGuard (плагин) ──nonce──▶ arbuzik-guard (мод) ──отчёт + HMAC(guardKey)──▶ плагин
             └──▶ /api/internal/guard/verify: подпись, nonce, время, моды == эталон из manifest.json
                  иначе kick; пока проверка не пройдена — игрок «заморожен»
```

**Цепочки доверия**

| Что | Чем защищено |
| --- | --- |
| Установщик/обновление лаунчера | подпись кода (Authenticode), electron-updater сверяет `publisherName` |
| Файлы игры | `manifest.json` подписан Ed25519, приватный ключ только в `.env` на сборочной машине |
| Ассеты Mojang | SHA-1 из asset index, который сам защищён манифестом |
| Вход на сервер | наш Yggdrasil + `online-mode=true`; токен выдаётся только лаунчеру по access-токену |
| Список модов | отчёт arbuzik-guard, HMAC-ключ сессии, эталон из подписанного манифеста |
| Electron | `contextIsolation`, `sandbox`, `nodeIntegration: false`, строгий CSP, IPC-белый список, запрет навигации/попапов/разрешений, только HTTPS и белый список хостов, fuses (`runAsNode` off, ASAR integrity) |

**Что игрок может менять сам** (не проверяется и не перезаписывается):
`resourcepacks/`, `shaderpacks/`, `options.txt`, `config/sodium-options.json`, `config/iris.properties`,
`screenshots/`, `logs/`. Всё остальное, что есть в манифесте (`mods/`, остальные `config/`, `versions/`,
`libraries/`, `runtime/`, authlib-injector), приводится к эталону перед **каждым** запуском. В `mods/`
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

1. **Свой Yggdrasil + `online-mode=true`** — войти под чужим ником или без аккаунта нельзя. Это настоящая
   серверная проверка, её не обойти правкой клиента.
2. **Серверный античит** — обязательно поставьте [Grim](https://github.com/GrimAnticheat/Grim) (или аналог):
   он ловит fly/speed/killaura/reach по поведению, независимо от того, что прислал клиент.
3. **Логи и модерация** — CoreProtect для блоков, логи входов (`guard_log` в БД бэкенда, `/api/admin/guard-log`),
   логи античита. X-ray ловится только анализом поведения (например, Orebfuscator/anti-xray Paper —
   включите `anti-xray` в `paper-world-defaults.yml`).

arbuzik-guard поднимает планку (случайные читеры, «скачал чит-клиент» отсекаются), но не заменяет пункты 1–3.

## Быстрый старт для разработки

Требования: **Node.js 22.13+**, для мода и плагина — **JDK 21**.

```bash
# Лаунчер в демо-режиме (мок-данные, запуск игры имитируется)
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
npm test                    # сквозной тест: вход, ротация токенов, Yggdrasil, проверка отчёта мода
```

Чтобы лаунчер в dev ходил в локальный бэкенд, временно поменяйте `apiBase`/`yggdrasilUrl` в `config.ts`
(требуется HTTPS — удобнее всего поднять бэкенд за nginx/caddy с сертификатом или использовать тестовый поддомен).

## Единый конфиг: ссылки, соцсети, сервер

Всё, что видит игрок и куда ходит лаунчер, — в **одном файле** `launcher/src/shared/config.ts`
(как `js/config.js` на сайте):

| Поле | Что это |
| --- | --- |
| `site`, `donateUrl`, `registerUrl`, `supportUrl` | ссылки сайта; донат открывается в браузере, в лаунчере платежей нет |
| `apiBase` | API сайта (`https://arbuzikland.fun/api`), только HTTPS |
| `server.host`, `server.port` | адрес Minecraft-сервера (quick play при запуске). Тот же адрес — в `guard-mod/.../ArbuzikGuard.java` (`SERVER_ADDRESS`) |
| `yggdrasilUrl` | Yggdrasil для authlib-injector |
| `gameUpdatesBase` | где лежит `manifest.json` клиента |
| `manifestPublicKey` | публичный Ed25519-ключ (вывод `npm run keygen`) |
| `downloadHosts` | хосты, с которых можно качать файлы игры |
| `externalHosts` | хосты, которые можно открывать в браузере |
| `socials` | соцсети. **Пустой `url` → карточка «скоро»**. `kind: 'copy'` — копирование ника (Discord `duorii`) |
| `memory` | границы ползунка ОЗУ |

Тексты вкладки «Фишки сервера» — в `launcher/src/renderer/pages/Features.tsx`, переводы интерфейса RU/EN —
в `launcher/src/renderer/lib/i18n.tsx`. Адрес обновлений лаунчера — `publish.url` в `launcher/electron-builder.yml`.

## Ключи и секреты

```bash
cd backend && npm run keygen -- --write
```

| Переменная `.env` | Назначение | Где ещё нужна |
| --- | --- | --- |
| `JWT_SECRET` | подпись access-токенов | — |
| `MANIFEST_PRIVATE_KEY` | подпись `manifest.json` | **только** на машине, где собирается клиент |
| `MANIFEST_PUBLIC_KEY` | проверка манифеста на бэкенде | значение → `manifestPublicKey` в `config.ts` |
| `YGG_PRIVATE_KEY` | RSA-подпись текстур Yggdrasil | — |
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

**Подпись кода (Windows).** Без неё SmartScreen пугает игроков, а автообновление **не установится**:
`electron-updater` сверяет подпись установщика с `win.signtoolOptions.publisherName` из `electron-builder.yml`.

1. Купите сертификат подписи кода (OV или EV) у CA (Sectigo, DigiCert, Certum…).
2. Впишите **точный CN** сертификата в `publisherName` в `electron-builder.yml`.
3. Сборка с файлом сертификата: `set CSC_LINK=C:\path\cert.pfx` и `set CSC_KEY_PASSWORD=…`, затем `npm run dist:win`.
   Для EV-токена/облачного HSM используйте `signtoolOptions.sign` (свой скрипт) или Azure Trusted Signing (`azureSignOptions`).

**Демо-установщик для показа** (мок-данные зашиты, без подписи и автообновления): `npm run dist:win:demo`
→ `release/ArbuzikLandClient-Demo-Setup-<версия>.exe`. На Linux для сборки exe нужен wine (`wine64` + `wine32:i386`).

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
sudo cp ../deploy/nginx/arbuzikland.conf /etc/nginx/sites-available/ && sudo nginx -t && sudo systemctl reload nginx
```

В nginx закройте `/api/internal/` от внешнего мира (в примере уже), отдавайте `manifest.json` и `latest.yml`
с `Cache-Control: no-store`. Админ-операции:

```bash
curl -X POST https://arbuzikland.fun/api/admin/news -H "X-Admin-Token: $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"kind":"update","title":"Новый сезон","body":"**Markdown** текст","cover":"https://arbuzikland.fun/img/s5.jpg"}'
curl -X POST https://arbuzikland.fun/api/admin/wipe -H "X-Admin-Token: $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"nextWipeAt":"2027-01-15T12:00:00Z","votingOpen":true}'
```

## Сборка клиента игры и выпуск его обновления

Клиент (моды, конфиги, Java) обновляется через `manifest.json` — без переустановки лаунчера.

1. **Соберите мод** `arbuzik-guard` (см. ниже) и положите jar в `backend/client-overrides/mods/`.
   Свои фиксированные конфиги модов — в `backend/client-overrides/config/`.
2. **Состав клиента** — `backend/client.config.json`. Моды указываются слагами Modrinth; скрипт берёт
   последний релиз под `minecraft` + Fabric. Чтобы закрепить версию — добавьте `"version": "<id или номер>"`.
   Обязательный набор: Fabric API, Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, Iris, Mod Menu.
3. **Сборка и подпись** (на машине с `MANIFEST_PRIVATE_KEY`):
   ```bash
   cd backend
   npm run client:prepare   # качает Mojang/Fabric/Modrinth/Temurin/authlib-injector, сверяет хеши источников
   npm run client:sign      # проверяет файлы, ставит version = опубликованная + 1, подписывает
   ```
   Итоговые версии модов — в `client-work/mods.lock.json`.
4. **Загрузка** содержимого `CLIENT_DIR` (`client-dist/`) в `https://arbuzikland.fun/client/`:
   сначала все файлы, **последним** — `manifest.json`. Например:
   `rsync -a --exclude manifest.json client-dist/ srv:/srv/arbuzik/client-dist/ && rsync client-dist/manifest.json srv:/srv/arbuzik/client-dist/`
5. Лаунчеры игроков увидят новый манифест при следующей проверке (кнопка станет «Обновить»).

Подробности:
- Файлы Mojang, Fabric и моды **не перезаливаются**: в манифесте ссылка на официальный CDN
  (piston-data.mojang.com, libraries.minecraft.net, maven.fabricmc.net, cdn.modrinth.com) и наш SHA-256.
  Со своего сервера раздаются только Java (Temurin, GPLv2+CE — разрешено), authlib-injector и ваши файлы.
- **Откат**: лаунчер не принимает манифест с версией меньше уже виденной. Чтобы откатиться, соберите старый
  состав и подпишите заново — версия всё равно увеличится.
- Поменяли конфиг в `client-dist/` руками? `npm run client:sign -- --rehash`.
- Эталон для проверки модов на сервере (`mods/*.jar` + все id модов, включая вложенные) берётся бэкендом из того же
  подписанного `manifest.json` — отдельно настраивать ничего не нужно. После публикации нового манифеста игрокам
  со старым клиентом нужно перезапустить игру из лаунчера.

## Выпуск обновления лаунчера

1. Поднимите `version` в `launcher/package.json` (semver: 1.0.0 → 1.0.1).
2. `npm run dist:win` (подписанная сборка, см. выше).
3. Загрузите из `launcher/release/` в `https://arbuzikland.fun/launcher/`:
   `ArbuzikLandClient-Setup-<версия>.exe`, `ArbuzikLandClient-Setup-<версия>.exe.blockmap` и **последним** `latest.yml`.
4. Лаунчеры проверяют обновления при запуске и каждые 30 минут, качают тихо и показывают
   «Доступно обновление — Перезапустить». Если игра запущена, обновление установится при выходе.
5. Опишите изменения: `POST /api/admin/changelog {"version":"1.0.1","changes":["…"]}` — они появятся во вкладке «Новости».

## Вход через Microsoft и запуск обычного Minecraft (режим vanilla)

Сейчас лаунчер работает в режиме `gameMode: 'vanilla'` (`launcher/src/shared/config.ts`):

- кнопка «Играть» скачивает Minecraft 1.21.11, Java, Fabric и моды (`vanillaMods`) напрямую с серверов
  Mojang, Fabric и Modrinth и сверяет каждый файл с их SHA-1; ваш сервер для этого не нужен;
- перед запуском игрок один раз входит Microsoft-аккаунтом («вход по коду» на microsoft.com/link).
  Лаунчер проверяет, что на аккаунте есть Minecraft: Java Edition, и запускает игру в главное меню;
- свои моды ставить нельзя: всё лишнее в `mods/` удаляется перед запуском. Ресурспаки, шейдеры, миры,
  скриншоты и настройки игрок меняет свободно;
- если файлы уже скачаны, игра запускается и без интернета к Mojang (метаданные хранятся в `.launcher/meta`),
  но вход Microsoft раз в сутки всё равно обновляется по сети.

Когда бэкенд и сервер будут готовы, поставьте `gameMode: 'server'` — включится подписанный манифест и
подключение к play.arbuzikland.fun.

### Как получить Client ID (один раз)

1. Откройте https://portal.azure.com, найдите **Microsoft Entra ID** → **App registrations** → **New registration**.
2. Название — например, `Arbuzik Land Client`. Тип аккаунтов — **Accounts in any organizational directory and
   personal Microsoft accounts**. Redirect URI не нужен. Нажмите **Register**.
3. В приложении откройте **Authentication** → внизу **Allow public client flows** → **Yes** → **Save**
   (без этого не работает вход по коду).
4. На странице **Overview** скопируйте **Application (client) ID** и **Directory (tenant) ID**.
5. Подайте заявку Microsoft на доступ к Minecraft API: https://aka.ms/mce-reviewappid (нужны оба ID).
   Пока заявку не одобрят, вход будет заканчиваться ошибкой «Microsoft пока не одобрил это приложение».
   После одобрения изменения вступают в силу в течение суток.
6. Впишите Client ID в `launcher/src/shared/config.ts` → `microsoft: { clientId: '…' }` и соберите лаунчер.
   Client ID — не секрет, он виден в любом лаунчере.

Игрокам с Xbox Game Pass нужно один раз войти в официальный лаунчер Minecraft — до этого у них нет
профиля Java, и лаунчер сообщит, что игра не куплена.

## Minecraft-сервер: Paper + authlib-injector + ArbuzikGuard

1. Paper 1.21.11, рядом `authlib-injector.jar` ([authlib-injector.yushi.moe](https://authlib-injector.yushi.moe/)).
2. Запуск — `deploy/minecraft/start.sh` (ключевое: `-javaagent:authlib-injector.jar=https://arbuzikland.fun/api/yggdrasil`).
3. `server.properties`: `online-mode=true`, `enforce-secure-profile=false` (подпись чата Mojang у нас не используется).
   Если сервер за Velocity/BungeeCord — authlib-injector и `online-mode` ставятся на прокси, ArbuzikGuard — на бэкенд-серверы,
   а forwarding должен быть modern (Velocity) с секретом.
4. Плагины: **ArbuzikGuard** (этот репозиторий), **Grim** (античит), по желанию CoreProtect.
5. `plugins/ArbuzikGuard/config.yml`: `api-url` (бэкенд, лучше напрямую `http://127.0.0.1:8080/api`), `api-secret` = `SERVER_API_SECRET`.

Сборка плагина и мода (нужен JDK 21 и доступ к maven.fabricmc.net / repo.papermc.io):

```bash
cd server-plugin && ./gradlew build     # → build/libs/ArbuzikGuard-1.0.0.jar
cd guard-mod && ./gradlew build         # → build/libs/arbuzik-guard-1.0.0.jar → в backend/client-overrides/mods/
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
| GET | `/profile/me` | Bearer | `profile: {name, uuid, rank, rankColor, balance, skinUrl, slimModel, createdAt, stats[], links[]}` |
| POST | `/promo/redeem` `{code}` | Bearer | `message` |
| GET | `/launcher/changelog` | — | `entries: [{version, date, changes[]}]` |
| POST | `/launcher/game-session` | Bearer | `accessToken` (Yggdrasil), `uuid`, `name`, `guardKey` |
| * | `/yggdrasil/…` | — | Yggdrasil API для authlib-injector |
| POST | `/internal/guard/verify` | X-Server-Secret | проверка отчёта мода (для плагина) |
| * | `/admin/…` | X-Admin-Token | новости, вайп, промокоды, changelog, лог проверок |

Статистика профиля (`user_stats`) и привязки (`user_links`) заполняются вашим игровым плагином/сайтом —
бэкенд только отдаёт их лаунчеру. Скины: `SKIN_URL_TEMPLATE` (по умолчанию `https://arbuzikland.fun/skins/{name}.png`).

## Дизайн и фон

- Палитра, шрифты (Unbounded + Nunito, подключены локально через `@fontsource`), стеклянные панели,
  скругления 28/20/14 — в `launcher/src/renderer/styles/app.css` (переменные в `:root`).
- Анимации только через `transform`/`opacity`; `prefers-reduced-motion` отключает их, а фон рисует один статичный кадр.
- Фон — зацикленное видео зимней деревни: `src/renderer/public/media/background.mp4` (H.264, 1080p60, 59 с,
  стык склеен плавным переходом в 1 с) и первый кадр `background-poster.jpg`. Видео ставится на паузу, когда окно
  скрыто или идёт игра. Видео крутится всегда (системная настройка анимаций Windows на него не влияет); остановить его можно переключателем «Анимированный фон» в настройках лаунчера — тогда остаётся постер.
- Заменить видео: положите новый файл с тем же именем. Держите его в пределах 20–40 МБ — он входит в установщик.
  Сжать и склеить стык: `ffmpeg -ss 1 -i src.mp4 -t 1 -i src.mp4 -filter_complex "[0:v]setpts=PTS-STARTPTS[a];[1:v]setpts=PTS-STARTPTS[b];[a][b]xfade=transition=fade:duration=1:offset=<длина-2>,format=yuv420p[v]" -map "[v]" -an -c:v libx264 -crf 27 -maxrate 4500k -bufsize 9M -movflags +faststart background.mp4`,
  постер: `ffmpeg -i background.mp4 -frames:v 1 -q:v 4 background-poster.jpg`.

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
  сессия, Yggdrasil `join`/`hasJoined` с проверкой RSA-подписи текстур, одноразовый `serverId`, отказ
  `authserver/authenticate`, проверка отчёта мода (подпись, nonce, лишний/недостающий jar, чужой mod id),
  выход со всех устройств.

Не проверено (нет Windows/сети/игрового сервера в среде сборки) — проверьте у себя:
- **NSIS-установщик exe** и подпись кода — собирайте на Windows (`npm run dist:win`);
- **`client:prepare`** против живых API Mojang / Fabric Meta / Modrinth / Adoptium (хосты были недоступны),
  поэтому актуальные версии модов здесь не зафиксированы — скрипт определит их сам при первом запуске;
- **компиляция мода и плагина** (нет доступа к maven.fabricmc.net и repo.papermc.io): код написан под
  Yarn-маппинги и Paper API 1.21.x, но версии в `gradle.properties` нужно сверить, а мелкие несовпадения имён
  (если Yarn что-то переименовал в 1.21.11) — поправить по ошибкам компилятора;
- реальная загрузка клиента и запуск Java, полный цикл «лаунчер → игра → сервер» на Paper с authlib-injector.

> Отладка: fuses отключают `--inspect`, поэтому Playwright `_electron.launch` к собранному приложению не
> подключится — используйте `--remote-debugging-port` или `npm run dev`. В Linux-контейнере под root Chromium
> откажется запускаться с песочницей — запускайте от обычного пользователя.
