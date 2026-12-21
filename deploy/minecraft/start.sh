#!/usr/bin/env bash
# Запуск Paper 1.21.11. server.properties: online-mode=false  enforce-secure-profile=false
# Плагины: AuthMe (настройки — AuthMe/config.yml рядом), PacketEvents, ArbuzikGuard, Grim.
set -euo pipefail
cd "$(dirname "$0")"
exec java \
  -Xms4G -Xmx8G -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 \
  -jar paper.jar --nogui
