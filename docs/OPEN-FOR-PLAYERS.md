# Как открыть вход для всех игроков

Аккаунт у игрока один: ник и пароль. Зарегистрироваться и войти можно на сайте, в лаунчере или прямо на
сервере (`/register`, `/login`), занятый ник второй раз не зарегистрировать нигде. Все аккаунты лежат в одной
таблице плагина **AuthMe**, её же читает и пишет бэкенд. Чтобы это заработало, нужно один раз поднять бэкенд,
поставить AuthMe и собрать «полный» лаунчер.

```
Сайт arbuzikland.fun (Vercel) ─┐
Arbuzik Land Client ───────────┼─▶ https://api.arbuzikland.fun   (VPS: backend + nginx)
                               │        │
                               │        ▼
                               │   MariaDB, таблица authme  ◀── здесь все аккаунты
                               │        ▲
Любой лаунчер с модами ────────┴─▶ play.arbuzikland.fun   (Paper + AuthMe, online-mode=false)
```

Как игрок попадает на сервер:

| Откуда | Что нужно |
| --- | --- |
| Arbuzik Land Client | вошёл в лаунчере, на сервере `/login` не нужен (плагин ArbuzikGuard) |
| Любой лаунчер, привязана лицензия | `/login` не нужен (AuthMe сверяет лицензию с Mojang) |
| Любой лаунчер, без лицензии | окно с паролем при входе |

## Что понадобится

- **VPS на Linux** (Ubuntu 22.04/24.04) с публичным IP: 1–2 ГБ ОЗУ хватит для бэкенда и базы. Проще всего тот же
  сервер, где стоит Minecraft: тогда базу не нужно открывать наружу.
- Доступ к **DNS домена** arbuzikland.fun.
- Если нужен вход через Microsoft — бесплатное приложение Azure (шаг 7). Без него работает всё остальное.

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

Если репозиторий закрыт, `git clone` попросит вход: логин GitHub и токен с правом чтения Contents этого репозитория.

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
sudo mkdir -p /srv/arbuzik/client-dist /srv/arbuzik/skins

sudo cp ../deploy/systemd/arbuzik-backend.service /etc/systemd/system/
sudo systemctl enable --now arbuzik-backend

sudo certbot certonly --nginx -d api.arbuzikland.fun
sudo cp ../deploy/nginx/arbuzikland.conf /etc/nginx/sites-available/
sudo ln -s ../sites-available/arbuzikland.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

Общая база аккаунтов:

```bash
sudo apt install -y mariadb-server
sudo mariadb -e "CREATE DATABASE authme CHARACTER SET utf8mb4;
  CREATE USER 'authme'@'127.0.0.1' IDENTIFIED BY 'ДЛИННЫЙ_ПАРОЛЬ';
  GRANT ALL ON authme.* TO 'authme'@'127.0.0.1';"
```

Если Minecraft-сервер на другой машине, создайте такого же пользователя для её IP и откройте порт 3306 **только**
для этого IP.

В `.env` заполните:

- `AUTHME_DB=mysql://authme:ДЛИННЫЙ_ПАРОЛЬ@127.0.0.1:3306/authme`;
- `MC_HOST`/`MC_PORT` — адрес Minecraft-сервера для онлайна.

После правки `.env`: `sudo systemctl restart arbuzik-backend`.

> **Сразу зарегистрируйте ники администрации и модераторов.** Регистрация открыта всем: кто первым
> занял ник, тому на сервере достанутся права, инвентарь, дома и приваты этого ника.

UUID игрока такой же, какой даёт сервер без лицензии, поэтому прогресс со старого мира сохраняется у того же
ника с тем же регистром букв.

Проверка: `curl https://api.arbuzikland.fun/api/site/nick/Steve` отдаёт `{"ok":true,"valid":true,"available":true}`.

Сохраните из `.env` значения **`MANIFEST_PUBLIC_KEY`** (для лаунчера, шаг 6) и **`SERVER_API_SECRET`** (для плагина).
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
sudo -u arbuzik npm run client:prepare     # качает Minecraft, Fabric, моды, Java
sudo -u arbuzik npm run client:sign        # подписывает manifest.json
```

`CLIENT_DIR` в `.env` по умолчанию `./client-dist`, а nginx раздаёт `/srv/arbuzik/client-dist/` —
поставьте `CLIENT_DIR=/srv/arbuzik/client-dist` или скопируйте туда (`manifest.json` последним).

Проверка: `curl -I https://api.arbuzikland.fun/client/manifest.json` → `200`.

## 5. Minecraft-сервер

1. Paper или Purpur **1.21.11**, в `server.properties`: `online-mode=false`, `enforce-secure-profile=false`.
2. В `plugins/` положите:
   - [AuthMe 6.1+](https://modrinth.com/plugin/authmereloaded), сборка **Paper**;
   - [PacketEvents 2.15+](https://modrinth.com/plugin/packetevents), нужен AuthMe для входа по лицензии;
   - **ArbuzikGuard** из шага 3.
3. Содержимое `deploy/minecraft/AuthMe/` (настройки и сообщения) скопируйте в `plugins/AuthMe/` **до первого запуска** и впишите
   пароль базы. `caching: false` не меняйте: иначе сервер не увидит регистрацию и смену пароля на сайте.
4. `plugins/ArbuzikGuard/config.yml`: `api-secret` = `SERVER_API_SECRET`; `api-url` — `http://127.0.0.1:8080/api`,
   если бэкенд на той же машине, иначе `https://api.arbuzikland.fun/api`, а в nginx в блоке `/api/internal/`
   добавьте `allow <IP Minecraft-сервера>;`.
5. Если права выдаёт LuckPerms, проверьте, что у группы `default` не отобраны `authme.player.*`.
6. Поставьте **Grim** (античит): серверную защиту не обойти правкой клиента.

FastLogin, ProtocolLib и authlib-injector не нужны. За Velocity/BungeeCord эта схема не проверялась.

## 6. Лаунчер для игроков

Каждое слияние в `main` само выпускает две программы:

| Программа | Релиз на GitHub | Куда подключается |
| --- | --- | --- |
| **Arbuzik Land Client** | `v1.3.<N>`, последний | play.arbuzikland.fun, аккаунты и файлы игры с api.arbuzikland.fun |
| **Arbuzik Land Test** | `test`, пре-релиз | localhost:25565, для проверки плагинов на своём ПК |

- Сайт и автообновление берут последний релиз, поэтому игроки видят только первую. Старые тестовые лаунчеры
  (`Demo`, 1.2.x) обновятся до неё сами.
- Обе ставятся рядом: у тестовой свой ярлык, настройки и папка игры `.arbuzikland-test`.
- Публичный ключ манифеста лежит в `launcher/src/shared/config.ts` → `manifestPublicKey` и должен совпадать
  с `MANIFEST_PUBLIC_KEY` на сервере. Перевыпустили ключи — поменяйте его и выпустите лаунчер.
- Проверить до выпуска: у pull request внизу страницы сборки (Actions → «Сборка лаунчера (Windows)» → Artifacts)
  лежат оба установщика.
- Моды лаунчер игроков берёт с сервера. Изменился `client-mod/` или `guard-mod/` — скачайте jar из релиза
  в `backend/client-overrides/mods/` и повторите шаг 4, иначе игроки останутся со старым модом.
- Без сертификата подписи кода Windows SmartScreen предупредит при первой установке: «Подробнее» → «Выполнить в любом случае».

## 7. Вход через Microsoft (по желанию)

1. [portal.azure.com](https://portal.azure.com) → **App registrations** → **New registration**. Тип аккаунтов —
   **Personal Microsoft accounts only**.
2. **Authentication** → Add a platform:
   - **Web**: `https://api.arbuzikland.fun/api/site/microsoft/callback` (для сайта);
   - **Mobile and desktop applications**: `http://localhost` (для лаунчера). Там же включите
     **Allow public client flows**.
3. **Certificates & secrets** → New client secret. Секрет нужен только бэкенду.
4. В `.env` бэкенда: `MS_CLIENT_ID` (Application ID) и `MS_CLIENT_SECRET`, перезапустите бэкенд. На сайте появится
   кнопка «Войти через Microsoft».
5. GitHub → Variables → `MS_CLIENT_ID` с тем же Application ID и новая сборка лаунчера: кнопка появится и там.
6. Новым приложениям Mojang открывает доступ к Minecraft по заявке: [aka.ms/mce-reviewappid](https://aka.ms/mce-reviewappid).
   До одобрения вход дойдёт до Microsoft, но закончится ошибкой «Minecraft не принял вход».

Без Azure владелец лицензии может включить вход без пароля сам: зайти на сервер, ввести `/login`, затем `/premium`.
Отключить — `/freemium` или кнопка «Отвязать» в кабинете.

Правила для лицензий:
- привязать можно только лицензию с точно таким же ником;
- ник, уже зарегистрированный с паролем, лицензия не отбирает: владелец входит по паролю и привязывает её;
- если лицензия привязана, а играешь из стороннего лаунчера **без** неё, сервер не пустит, пока её не отвязать.
  Наш лаунчер решает это сам.

## 8. Сайт

В `site/js/config.js` репозитория сайта поставьте `demoMode: false` и
`statusUrl: "https://api.arbuzikland.fun/api/site/status"`. До этого кабинет показывает примерные данные и аккаунтов не создаёт.

### Проверка игрока перед оплатой доната

Чтобы магазин не продавал ранги на несуществующие ники, ранг ниже нынешнего и разбан, который нельзя снять:

1. `openssl rand -hex 32` — это секрет.
2. `plugins/ArbuzikLand_Core/config.yml` → `shop-check`: `enabled: true`, `secret: "…"`, затем `/arbuzik перезагрузить`.
   Нужны ArbuzikLand_Core 1.3.0+, ArbuzikLand_Ranks 1.6.0+ и ArbuzikLand_Moderation 1.2.0+.
3. Блок `/shop/check` уже есть в `deploy/nginx/arbuzikland.conf`: обновите файл на VPS и перезагрузите nginx.
4. Vercel → Settings → Environment Variables (Production): `SHOP_CHECK_URL` = `https://api.arbuzikland.fun/shop/check`,
   `SHOP_CHECK_SECRET` = тот же секрет. Разверните сайт заново.

После этого, пока сервер выключен или перезагружается, оплата на сайте закрыта. Удалите обе переменные — проверка отключится.

### Оплата из России через Coinso (СБП и криптовалюта)

Coinso присылает уведомление на сайт, сайт передаёт заказ серверу через `/shop/deliver` (тот же секрет, что у проверки), ядро выполняет команду `ranks …` / `moderation buyout …`. Повтор не выдаст заказ дважды.

1. Сделайте шаги проверки игрока выше. Нужен ArbuzikLand_Core 1.5.0+. Блок `/shop/deliver` уже есть в nginx-конфиге.
2. Vercel → Environment Variables (Production): `COINSO_PROJECT_ID` (ID проекта из кабинета) и `COINSO_SECRET_KEY` (Secret Key, не API Key). Разверните сайт заново.
3. Кабинет Coinso → Интеграция: URL уведомлений `https://arbuzikland.fun/api/coinso?hook=1`, включите «Повторять при ошибке» (тогда заказ выдастся, даже если сервер был выключен во время оплаты — Coinso повторяет до 24 часов).
4. Проверьте в тестовом режиме Coinso: кнопка «Оплатить» на странице симуляции должна выдать ранг на сервере.

## Проверка всей цепочки

1. На сайте: кабинет → «Регистрация» → новый ник. Тот же ник в лаунчере и на сервере числится занятым.
2. В лаунчере войдите с тем же паролем и нажмите «Играть»: сервер пускает без `/login`.
3. Зайдите тем же ником из другого лаунчера (с модами сервера): появится окно с паролем.
4. Смените пароль в кабинете: на сервере подходит уже новый.

Если что-то не так: логи бэкенда `journalctl -u arbuzik-backend -f`, лог лаунчера — в настройках
лаунчера, раздел «Логи», журнал проверок мода — `GET /api/admin/guard-log` с `X-Admin-Token`.

**Забытый пароль.** Восстановления по почте нет. Убедитесь, что пишет владелец, и выполните в консоли сервера
`authme password <ник> <новый пароль>`: старые входы на сайте и в лаунчере при этом закроются.

**Двухфакторный вход AuthMe (`/totp`)** сайт и лаунчер не спрашивают, поэтому не включайте его как обязательный.
