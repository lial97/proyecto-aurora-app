#!/usr/bin/env bash
# Pruebas de toda la app (ver docs/PRUEBAS.md).
#   bash scripts/probar-todo.sh          rápidas (unos 2 min)
#   bash scripts/probar-todo.sh completo + todas las pantallas, toques al azar, VLC real y análisis de Android (unos 10 min)
#   bash scripts/probar-todo.sh robot    toca todos los botones; deja el informe en build/robot (unos 40 min)
set -euo pipefail
cd "$(dirname "$0")/.."
case "${1:-rapido}" in
  rapido) ./gradlew :composeApp:desktopTest ;;
  completo)
    export AURORA_COMPLETO=1
    [ -d composeApp/resources/linux/vlc ] && export AURORA_VLC_DIR="$PWD/composeApp/resources/linux"
    ./gradlew :composeApp:desktopTest --rerun
    ./gradlew :androidApp:lintRelease ;;
  robot)
    export AURORA_ROBOT="$PWD/build/robot"
    ./gradlew :composeApp:desktopTest --tests app.aurora.robot.RobotTest.everyButtonWorks --rerun
    grep -E '^(CAÍDA|SIN EFECTO|FIN)' "$AURORA_ROBOT/informe.txt" ;;
  *) echo "Uso: $0 [rapido|completo|robot]"; exit 1 ;;
esac
