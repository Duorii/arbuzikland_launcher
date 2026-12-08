# Arbuzik Land Client — структура и план

## Структура репозитория

```
arbuzik-land-client/
├── launcher/                  Electron + TypeScript + React (Vite)
│   ├── src/shared/config.ts   ← ЕДИНЫЙ конфиг (ссылки, соцсети, API, сервер, ключ манифеста) — аналог js/config.js сайта
│   ├── src/shared/ipc.ts      типы и белый список IPC-каналов
│   ├── src/main/              главный процесс (Node)
│   │   ├── main.ts            точка входа, single-instance, жизненный цикл
│   │   ├── window.ts          безрамочное окно, CSP, запрет навигации/попапов
│   │   ├── ipc.ts             обработчики IPC (только каналы из белого списка)
│   │   ├── auth/              API-клиент, хранение токенов через safeStorage, мок-режим
│   │   ├── game/              манифест (Ed25519), проверка/докачка файлов, запуск Java
│   │   ├── settings.ts        настройки игрока
│   │   └── updater.ts         electron-updater (generic provider)
│   ├── src/preload/preload.ts contextBridge → window.arbuzik (белый список)
│   └── src/renderer/          React UI: вкладки, 3D-фон (three.js), skinview3d
├── backend/                   пример бэкенда (Node + Fastify + SQLite)
│   ├── src/routes/            auth, профиль, новости, онлайн, вайп, промокоды, game-session
│   ├── src/yggdrasil/         Yggdrasil-сервер для authlib-injector
│   ├── src/internal/          эндпоинты для плагина (секрет сервера)
│   └── scripts/               keygen, сборка клиента, подпись manifest.json
├── guard-mod/                 Fabric-мод arbuzik-guard (клиент)
└── server-plugin/             Paper-плагин ArbuzikGuard (сервер)
```

## Цепочка доверия

1. **Лаунчер** ← electron-updater, установщик подписан Authenticode, `publisherName` проверяется.
2. **Файлы игры** ← `manifest.json` подписан Ed25519 (приватный ключ только в `.env` сборочной машины),
   публичный ключ вшит в `config.ts`. Каждый файл — путь/размер/SHA-256. Ассеты Mojang проверяются
   по SHA-1 из asset index, который сам лежит в манифесте.
3. **Вход** ← логин/пароль → access (15 мин, JWT) + refresh (30 дней, хранится через safeStorage).
   Перед запуском лаунчер получает **игровую сессию** (Yggdrasil accessToken + guardKey). Сервер
   работает с authlib-injector и `online-mode=true`: без сессии из лаунчера `hasJoined` не пройдёт.
   `authserver/authenticate` (вход по паролю из чужих лаунчеров) намеренно отключён.
4. **arbuzik-guard** ← сервер присылает nonce, мод отвечает списком модов с SHA-256, подписанным
   HMAC ключом сессии (guardKey выдан бэкендом этому запуску). Плагин берёт guardKey и эталон
   модов у бэкенда, сверяет, кикает при несовпадении/таймауте.
5. **Сервер** ← античит (Grim) и логи всё равно обязательны: клиент в руках игрока.

## Порядок работы

1. План и структура (этот файл).
2. Лаунчер: конфиг → main (окно, безопасность, IPC, токены, API/мок) → игра (манифест, загрузчик, Java, запуск) → автообновление → preload → UI.
3. Бэкенд: БД, auth, Yggdrasil, данные лаунчера, internal API, скрипты ключей/сборки/подписи.
4. Мод arbuzik-guard и плагин.
5. README: установка, сборка exe, конфиг, выпуск обновлений, ограничения защиты.
