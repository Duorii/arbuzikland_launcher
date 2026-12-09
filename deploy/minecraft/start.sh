#!/usr/bin/env bash
# Запуск Paper 1.21.11 с authlib-injector, указывающим на наш Yggdrasil.
# server.properties:  online-mode=true   enforce-secure-profile=false   prevent-proxy-connections=false
# Положите authlib-injector.jar рядом (https://authlib-injector.yushi.moe/), плагины: ArbuzikGuard, Grim.
set -euo pipefail
cd "$(dirname "$0")"
exec java \
  -Xms4G -Xmx8G -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 \
  -javaagent:authlib-injector.jar=https://api.arbuzikland.fun/api/yggdrasil \
  -Dauthlibinjector.mojangNamespace=disabled \
  -jar paper.jar --nogui
