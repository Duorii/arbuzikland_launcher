# Защита от копирования

| Что | Чем закрыто |
|---|---|
| Исходный код лаунчера, мода, бэкенда, плагинов | приватные репозитории (шаги ниже) |
| `arbuzik-client.jar`, `arbuzik-guard.jar` | ProGuard: имена классов, методов и полей заменены, номера строк убраны (`gradle/protect.gradle`, `*/proguard.pro`) |
| Лаунчер (exe) | код сжат, без карт исходников; замена файлов внутри ломает запуск (asar integrity) |
| Права | `LICENSE`: все права защищены. Основание для жалобы на Modrinth, GitHub (DMCA) или хостингу |

Чего защита не может: всё, что игрок скачал, у него на диске. Картинки из jar достаются обычным архиватором,
а код упорный человек разберёт и без имён. Поэтому в клиенте не должно быть секретов: ключи и пароли только на сервере.
Плагины игрокам не отдаются, их защищают закрытый репозиторий и доступ к хостингу.

## Как закрыть код и не сломать скачивание

Лаунчер берёт обновления из релизов GitHub, поэтому установщики переезжают в отдельный публичный репозиторий без кода.
Порядок важен.

1. Создать **публичный** репозиторий `arbuzikland-downloads` с галочкой «Add a README file» (релизу нужен хотя бы один коммит в `main`).
2. Создать токен: GitHub → Settings → Developer settings → Fine-grained tokens. Repository access — только
   `arbuzikland-downloads`, Permissions → Contents → **Read and write**.
3. В `arbuzikland_launcher`: Settings → Secrets and variables → Actions → New repository secret,
   имя `DOWNLOADS_TOKEN`, значение — токен.
4. Actions → «Сборка лаунчера (Windows)» → Run workflow (ветка `main`, demo). В `arbuzikland-downloads` появится релиз.
   Тот же релиз выйдет и в старом репозитории: из него установленные лаунчеры получат версию, которая дальше
   обновляется из нового места.
5. Подождать, пока лаунчеры обновятся (проверка при запуске и раз в 30 минут). Кто не успеет, скачает установщик с сайта заново.
6. Проверить ссылки в плагине ArbuzikGate: если они ведут на `raw.githubusercontent.com/Duorii/arbuzikland_launcher`, заменить
   на `https://arbuzikland.fun/download/…`, иначе после закрытия они перестанут работать.
7. Закрыть `arbuzikland_launcher`: Settings → General → Danger Zone → Change visibility → Private.
   `arbuzikland-plugins` можно закрыть сразу, от него ничего не зависит.

У приватных репозиториев минуты GitHub Actions ограничены тарифом, сборка на Windows расходует их быстрее.
Когда токен истечёт, выпуск релиза упадёт с ошибкой: выпустить новый и обновить секрет.

## Для разработки

- `./gradlew build` — защищённый jar в `build/libs`; `./gradlew build -Pplain` — без защиты.
- `./gradlew runProtectedClientTest` (в `client-mod/`) — меню и HUD на защищённом jar в боевом Minecraft.
- Расшифровать краш-лог: `build/proguard/mapping.txt` той же сборки. В приватном репозитории CI хранит его в `arbuzik-client-mapping`.
- Новый класс, который ищут по имени (Gson, mixin, точка входа), добавить в `proguard.pro`.
