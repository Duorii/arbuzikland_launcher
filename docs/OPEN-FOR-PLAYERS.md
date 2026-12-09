# Как открыть вход через лаунчер для всех игроков

Код лаунчера и бэкенда уже умеет всё нужное: игрок скачивает лаунчер, регистрируется прямо в нём
(ник + пароль), жмёт «Играть», и сервер пускает его по нашему Yggdrasil. Чтобы это заработало не
только в демо-режиме, а у любого игрока, нужно один раз поднять бэкенд и собрать «полный» лаунчер.

```
Игрок ── Arbuzik Land Client ──▶ https://api.arbuzikland.fun   (VPS: backend + nginx)
                                     /api       вход, регистрация, профиль, новости
                                     /api/yggdrasil   авторизация для игры и сервера
                                     /client    файлы игры + manifest.json
                                     /launcher  обновления лаунчера
       └── Minecraft ──────────▶ play.arbuzikland.fun   (Paper + authlib-injector)
Сайт arbuzikland.fun остаётся на Vercel и ничего из этого не обслуживает.
```

## Что понадобится

- **VPS на Linux** (Ubuntu 22.04/24.04) с публичным IP: 1 ГБ ОЗУ хватит для бэкенда. Можно тот же сервер,
  где стоит Minecraft.
- Доступ к **DNS домена** arbuzikland.fun.
- Minecraft-сервер, где можно поменять **параметры запуска Java** (нужен `-javaagent`). На хостингах
  «в один клик» без доступа к строке запуска authlib-injector не поставить — уточните у хостинга.

## 1. DNS

Сайт остаётся на Vercel: записи для самого `arbuzikland.fun` и `www` **не трогайте**, их выставил Vercel.
Нужна только **одна новая запись** для поддомена `api`, и она указывает **не на Vercel, а на IP вашего VPS**:

| Тип | Имя | Значение |
| --- | --- | --- |
| A | `api` | IP вашего VPS (например `203.0.113.10`) |

Где её добавить, зависит от того, кто обслуживает DNS домена:
- если у домена NS-серверы Vercel (`ns1.vercel-dns.com`) — Vercel → Domains → arbuzikland.fun → DNS Records → Add;
- иначе — в панели регистратора, где куплен домен (там же, где сейчас стоят записи для Vercel).

Не добавляйте `api.arbuzikland.fun` как домен в проект Vercel: тогда запросы уйдут на Vercel, а не на ваш сервер.
`play` должен указывать на Minecraft-сервер (уже так, если сервер работает).

Проверка: `nslookup api.arbuzikland.fun` возвращает IP VPS, а https://arbuzikland.fun по-прежнему открывает сайт.

## 2. Бэкенд на VPS

```bash
sudo apt install -y nginx certbot python3-certbot-nginx git
# Node.js 22: https://nodejs.org/en/download (через nvm или пакет NodeSource)
sudo useradd -r -m -d /srv/arbuzik arbuzik
sudo -u arbuzik git clone https://github.com/Duorii/arbuzikland_launcher.git /srv/arbuzik
cd /srv/arbuzik/backend
sudo -u arbuzik npm ci && sudo -u arbuzik npm run build
sudo -u arbuzik cp .env.example .env
sudo -u arbuzik npm run keygen -- --write      # все ключи → .env
sudo -u arbuzik npm run seed                   # по желанию: демо-новости
sudo mkdir -p /srv/arbuzik/client-dist /srv/arbuzik/launcher /srv/arbuzik/skins

sudo cp ../deploy/systemd/arbuzik-backend.service /etc/systemd/system/
sudo systemctl enable --now arbuzik-backend

sudo certbot certonly --nginx -d api.arbuzikland.fun
sudo cp ../deploy/nginx/arbuzikland.conf /etc/nginx/sites-available/
sudo ln -s ../sites-available/arbuzikland.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

В `.env` проверьте `MC_HOST`/`MC_PORT` (адрес Minecraft-сервера для онлайна) и `UUID_MODE`:

- `offline` (по умолчанию) — UUID игрока такой же, какой давал сервер без лицензии. Если сервер раньше
  пускал всех в offline-mode, игрок, зарегистрировавший **тот же ник с тем же регистром букв**, сохранит
  инвентарь, дома, приваты и права LuckPerms. Минус: прогресс получит тот, кто первым займёт ник, поэтому
  сразу зарегистрируйте ники администрации и попросите игроков не тянуть с регистрацией.
- `random` — случайный UUID, если старого мира нет или прогресс переносить не нужно.

Проверка: `curl https://api.arbuzikland.fun/api/yggdrasil` отдаёт JSON с `"serverName":"Arbuzik Land"`.

Сохраните из `.env` значения **`MANIFEST_PUBLIC_KEY`** (для лаунчера) и **`SERVER_API_SECRET`** (для плагина).
`MANIFEST_PRIVATE_KEY` никому не показывайте.

## 3. Мод и плагин

GitHub → Actions → **«Сборка сервера»** → Run workflow. Когда закончится, внизу страницы запуска
в блоке Artifacts будут `arbuzik-guard-mod` и `ArbuzikGuard-plugin`.

- jar мода положите в `backend/client-overrides/mods/` на машине, где собираете клиент (шаг 4);
- jar плагина — в `plugins/` Minecraft-сервера (шаг 5).

## 4. Клиент игры

На VPS (или на своём ПК, если перенесёте туда `.env`):

```bash
cd /srv/arbuzik/backend
sudo -u arbuzik npm run client:prepare     # качает Minecraft, Fabric, моды, Java, authlib-injector
sudo -u arbuzik npm run client:sign        # подписывает manifest.json
```

`CLIENT_DIR` в `.env` по умолчанию `./client-dist`, а nginx раздаёт `/srv/arbuzik/client-dist/` —
поставьте `CLIENT_DIR=/srv/arbuzik/client-dist` или скопируйте туда (`manifest.json` последним).

Проверка: `curl -I https://api.arbuzikland.fun/client/manifest.json` → `200`.

## 5. Minecraft-сервер

1. Paper **1.21.11**, рядом `authlib-injector.jar` ([authlib-injector.yushi.moe](https://authlib-injector.yushi.moe/)).
2. Запуск как в `deploy/minecraft/start.sh` — главное:
   `-javaagent:authlib-injector.jar=https://api.arbuzikland.fun/api/yggdrasil`
3. `server.properties`: `online-mode=true`, `enforce-secure-profile=false`.
4. `plugins/ArbuzikGuard/config.yml`: `api-secret` = `SERVER_API_SECRET`; `api-url` —
   `http://127.0.0.1:8080/api`, если бэкенд на той же машине, иначе `https://api.arbuzikland.fun/api`
   и в nginx в блоке `/api/internal/` добавьте `allow <IP Minecraft-сервера>;`.
5. Поставьте **Grim** (античит) — серверная защита, которую не обойти правкой клиента.

После этого зайти на сервер можно **только** из Arbuzik Land Client: у TLauncher и других нет нашего
игрового токена.

## 6. Лаунчер для игроков

1. GitHub → Settings → Secrets and variables → Actions → вкладка **Variables** → New repository variable:
   `MANIFEST_PUBLIC_KEY` = значение из `.env`. Это публичный ключ, его можно не прятать.
2. Actions → **«Сборка лаунчера (Windows)»** → Run workflow → `full`. Без переменной из п. 1 сборка
   остановится с понятной ошибкой: лаунчер с ключом-заглушкой не запустит игру ни у кого.
3. Для релиза: поднимите `version` в `launcher/package.json`, `git tag v1.0.1 && git push origin v1.0.1` —
   exe появится в Releases. Дайте игрокам ссылку на него (и на сайте — кнопку «Скачать лаунчер»).
4. Для автообновления загрузите `*.exe`, `*.blockmap` и последним `latest.yml` в `/srv/arbuzik/launcher/`.
   Без сертификата подписи кода exe работает, но Windows SmartScreen предупредит игрока, а автообновление
   не установится — тогда новые версии игроки качают вручную.

## Проверка всей цепочки

1. Установите полный лаунчер → «Регистрация» → ник и пароль → вход.
2. «Играть»: лаунчер скачает клиент, проверит подпись и запустит игру сразу на `play.arbuzikland.fun`.
3. В логе сервера — `<ник>: клиент проверен` от ArbuzikGuard.
4. Тот же ник из TLauncher или другого лаунчера — сервер не пускает.

Если что-то не так: логи бэкенда `journalctl -u arbuzik-backend -f`, лог лаунчера — в настройках
лаунчера, раздел «Логи», журнал проверок мода — `GET /api/admin/guard-log` с `X-Admin-Token`.
