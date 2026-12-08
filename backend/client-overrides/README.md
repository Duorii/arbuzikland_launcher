# client-overrides

Всё из этой папки попадает в клиент как есть и защищается манифестом:

- `mods/arbuzik-guard-<версия>.jar` — соберите `guard-mod/` (`./gradlew build`) и положите сюда jar из `guard-mod/build/libs/`.
- `config/*.json` — конфиги модов, которые нужно зафиксировать (например, `config/modmenu.json`).
  Не кладите сюда `config/sodium-options.json` и `config/iris.properties` — их игрок меняет сам.

Файлы `resourcepacks/`, `shaderpacks/`, `options.txt`, `screenshots/`, `logs/` в манифест не попадают никогда.
