#!/usr/bin/env bash
# Vigil-Testemulator (AVD vigil-api35, API 35 google_apis, x86_64). Vorlage: Warden/tools/emulator.sh.
# Port 5556, damit die Warden-AVD (5554) nicht kollidiert – trotzdem nie beide gleichzeitig betreiben.
# Einrichtung einmalig: tools/emulator-einrichten.sh
# Aufruf: tools/emulator.sh start | start-fenster | stop | reset | status
#   start          ohne Snapshot (Kaltstart, Snapshot wird NICHT geladen)
#   reset          Snapshot vigil-do-basis laden (läuft der Emulator, per Konsole; sonst Start damit)
#   snapshot-sichern  aktuellen Zustand als vigil-do-basis speichern (nach Provisioning)
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
AVD="${VIGIL_AVD:-vigil-api35}"
PORT="${VIGIL_EMU_PORT:-5556}"
SERIAL="emulator-$PORT"
SNAPSHOT="${VIGIL_SNAPSHOT:-vigil-do-basis}"
EMU="$SDK/emulator/emulator"
ADB="$SDK/platform-tools/adb"
LOG="${VIGIL_EMU_LOG:-${TMPDIR:-/tmp}/vigil-emulator.log}"

warten() {
  "$ADB" -s "$SERIAL" wait-for-device
  for _ in $(seq 1 60); do
    [ "$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { echo "Boot fertig."; return 0; }
    sleep 5
  done
  echo "Boot nach 5 Minuten nicht fertig, Log: $LOG" >&2; return 1
}

starten() { # $1 = headless|fenster, Rest = zusätzliche Emulator-Argumente
  local modus="$1"; shift
  local -a arg=(-avd "$AVD" -no-audio -no-boot-anim -gpu swiftshader_indirect -port "$PORT")
  [ "$modus" = headless ] && arg+=(-no-window)
  setsid nohup "$EMU" "${arg[@]}" "$@" > "$LOG" 2>&1 &
  echo "Emulator $AVD gestartet auf $SERIAL (Log: $LOG)"
  warten
}

case "${1:-}" in
  start)         starten headless -no-snapshot-load ;;
  start-fenster) starten fenster -no-snapshot-load ;;
  stop)          "$ADB" -s "$SERIAL" emu kill ;;
  reset)
    if "$ADB" -s "$SERIAL" get-state >/dev/null 2>&1; then
      "$ADB" -s "$SERIAL" emu avd snapshot load "$SNAPSHOT"
    else
      starten headless -snapshot "$SNAPSHOT"
    fi ;;
  snapshot-sichern) "$ADB" -s "$SERIAL" emu avd snapshot save "$SNAPSHOT" ;;
  status)
    "$ADB" devices | grep "$SERIAL" || { echo "Emulator läuft nicht."; exit 1; }
    echo "boot_completed=$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed | tr -d '\r')"
    "$ADB" -s "$SERIAL" emu avd snapshot list || true ;;
  *) echo "Aufruf: $0 start|start-fenster|stop|reset|snapshot-sichern|status" >&2; exit 2 ;;
esac
