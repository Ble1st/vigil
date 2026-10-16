#!/usr/bin/env bash
# Vigil-Testemulator (AVD vigil-api35, API 35 google_apis, x86_64). Vorlage: Warden/tools/emulator.sh.
# Port 5556, damit die Warden-AVD (5554) nicht kollidiert – trotzdem nie beide gleichzeitig betreiben.
# Einrichtung einmalig: tools/emulator-einrichten.sh
# Aufruf: tools/emulator.sh start | start-fenster | start-neu [--fenster] [--ja-loeschen] | stop | reset |
#         snapshot-sichern | provisionieren [apk] | displaysperre [pin] | displaysperre-aufraeumen [pin] |
#         status
#   start          ohne Snapshot (Kaltstart, Snapshot wird NICHT geladen; Datenpartition samt Device Owner bleibt)
#   start-neu      frischer Zustand ohne Device Owner (0.8.1-Nachtest Befund 2): -wipe-data -no-snapshot-load
#                  -no-snapshot-save – LÖSCHT die Datenpartition der AVD, schreibt beim Beenden keinen Snapshot.
#                  Verweigert bei einer AVD, die den Basis-Snapshot (vigil-do-basis bzw. VIGIL_SNAPSHOT) trägt, ohne --ja-loeschen.
#                  Empfohlen: eigene AVD für frische Tests, z. B.
#                    tools/emulator-einrichten.sh --name vigil-api35-frisch
#                    VIGIL_AVD=vigil-api35-frisch tools/emulator.sh start-neu
#   reset          Snapshot vigil-do-basis laden (läuft der Emulator, per Konsole; sonst Start damit)
#   snapshot-sichern  aktuellen Zustand als vigil-do-basis speichern (nach Provisioning)
#   provisionieren [apk]  Debug-APK installieren und Vigil als Device Owner setzen, mit Wiederholung:
#                  direkt nach dem Boot meldet dpm „already some accounts“, solange die GMS-Kontosuche
#                  läuft (Befund 1, GERAETETEST-VIGIL-M0) – bis zu 8 Versuche im Abstand von 15 s.
#   displaysperre [pin]  E-20 (Freigabe des Nutzers erteilt): Test-Sperr-PIN per `locksettings set-pin`
#                  setzen, per Debug-Befehl `fakten` prüfen (`displaysperre=true`, `deviceOwner=true`) und den
#                  Zustand als Snapshot vigil-do-gesperrt speichern – Grundlage der „gesperrt“-Karten ohne
#                  Debug-Fakt. PIN: $2 oder VIGIL_TEST_PIN, sonst 123456 (im Bericht nur „Test-Sperr-PIN“).
#   displaysperre-aufraeumen [pin]  E-20 aufräumen: Test-Sperr-PIN per `locksettings clear --old` entfernen
#                  und auf den Basis-Snapshot (vigil-do-basis bzw. VIGIL_SNAPSHOT) zurücksetzen.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
AVD="${VIGIL_AVD:-vigil-api35}"
PORT="${VIGIL_EMU_PORT:-5556}"
SERIAL="emulator-$PORT"
SNAPSHOT="${VIGIL_SNAPSHOT:-vigil-do-basis}"
EMU="$SDK/emulator/emulator"
ADB="$SDK/platform-tools/adb"
LOG="${VIGIL_EMU_LOG:-${TMPDIR:-/tmp}/vigil-emulator.log}"
ADMIN="de.ble1st.vigil/.VigilDeviceAdminReceiver"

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
  # -gpu swangle_indirect: swiftshader_indirect/guest/off stürzen mit SIGSEGV im gfx-Thread ab (13.10.2026, auch Emulator 37.2.12).
  local -a arg=(-avd "$AVD" -no-audio -no-boot-anim -gpu swangle_indirect -port "$PORT")
  [ "$modus" = headless ] && arg+=(-no-window)
  setsid nohup "$EMU" "${arg[@]}" "$@" > "$LOG" 2>&1 &
  echo "Emulator $AVD gestartet auf $SERIAL (Log: $LOG)"
  warten
}

avd_verzeichnis() { # Verzeichnis der AVD (wie der Emulator: ANDROID_AVD_HOME, ANDROID_USER_HOME/avd, ~/.android/avd)
  local basis="${ANDROID_AVD_HOME:-${ANDROID_USER_HOME:-$HOME/.android}/avd}"
  echo "$basis/$AVD.avd"
}

start_neu() { # $@ = --fenster | --ja-loeschen
  local modus=headless ja=0 a
  for a in "$@"; do
    case "$a" in
      --fenster) modus=fenster ;;
      --ja-loeschen) ja=1 ;;
      *) echo "start-neu: unbekannter Parameter $a (erlaubt: --fenster, --ja-loeschen)" >&2; exit 2 ;;
    esac
  done
  if "$ADB" -s "$SERIAL" get-state >/dev/null 2>&1; then
    echo "start-neu: auf $SERIAL läuft schon ein Emulator – erst tools/emulator.sh stop." >&2; exit 1
  fi
  local dir; dir="$(avd_verzeichnis)"
  [ -d "$dir" ] || { echo "start-neu: AVD $AVD nicht gefunden ($dir) – tools/emulator-einrichten.sh --name $AVD" >&2; exit 1; }
  echo "ACHTUNG start-neu: die DATENPARTITION der AVD $AVD wird GELÖSCHT (-wipe-data): Apps, Device Owner," >&2
  echo "  Einstellungen und Testdaten sind danach weg; beim Beenden wird kein Snapshot geschrieben." >&2
  if [ -d "$dir/snapshots/$SNAPSHOT" ]; then
    echo "  Die AVD $AVD trägt den Basis-Snapshot $SNAPSHOT – er kann nach dem Löschen unbrauchbar sein." >&2
    if [ "$ja" != 1 ]; then
      echo "start-neu: verweigert. Für frische Tests eine eigene AVD nehmen:" >&2
      echo "  tools/emulator-einrichten.sh --name vigil-api35-frisch" >&2
      echo "  VIGIL_AVD=vigil-api35-frisch tools/emulator.sh start-neu" >&2
      echo "  (oder bewusst: tools/emulator.sh start-neu --ja-loeschen)" >&2
      exit 1
    fi
  fi
  echo "  Start in ${VIGIL_EMU_WARNZEIT:-5} s – Abbruch mit Strg+C." >&2
  sleep "${VIGIL_EMU_WARNZEIT:-5}"
  starten "$modus" -wipe-data -no-snapshot-load -no-snapshot-save
}

displaysperre() { # E-20: $1 = Test-Sperr-PIN (sonst VIGIL_TEST_PIN, sonst 123456)
  local pin="${1:-${VIGIL_TEST_PIN:-123456}}"
  local snapshot_gesperrt="vigil-do-gesperrt"
  "$ADB" -s "$SERIAL" get-state >/dev/null 2>&1 || { echo "displaysperre: Emulator läuft nicht – erst tools/emulator.sh reset." >&2; exit 1; }
  local pakete; pakete="$("$ADB" -s "$SERIAL" shell pm list packages de.ble1st.vigil 2>/dev/null || true)"
  grep -q 'package:de.ble1st.vigil' <<<"$pakete" || { echo "displaysperre: Vigil nicht installiert – erst tools/emulator.sh provisionieren." >&2; exit 1; }
  echo "E-20: Test-Sperr-PIN per locksettings setzen (Testgerät $AVD; im Bericht nur „Test-Sperr-PIN“)."
  "$ADB" -s "$SERIAL" shell locksettings set-pin "$pin"
  "$ADB" -s "$SERIAL" shell am broadcast -n de.ble1st.vigil/.debug.AenderungDebugReceiver --es befehl fakten >/dev/null
  sleep 2
  local zeilen; zeilen="$("$ADB" -s "$SERIAL" shell logcat -d -s VigilDebug:I 2>/dev/null || true)"
  local fakten zustand
  fakten="$(grep 'fakten:' <<<"$zeilen" | tail -1 || true)"
  zustand="$(grep 'zustand:' <<<"$zeilen" | tail -1 || true)"
  grep -q 'displaysperre=true' <<<"$fakten" || { echo "displaysperre: keine Displaysperre gemeldet – kein Snapshot. ${fakten:-<keine fakten-Zeile>}" >&2; exit 1; }
  grep -q 'deviceOwner=true' <<<"$zustand" || { echo "displaysperre: nicht Device Owner – erst tools/emulator.sh provisionieren. ${zustand:-<keine zustand-Zeile>}" >&2; exit 1; }
  "$ADB" -s "$SERIAL" emu avd snapshot save "$snapshot_gesperrt"
  echo "Snapshot $snapshot_gesperrt gespeichert (mit Test-Sperr-PIN und Device Owner)."
  echo "Karten echt fahren: VIGIL_SNAPSHOT=$snapshot_gesperrt tools/emulator.sh reset"
  echo "Aufräumen: tools/emulator.sh displaysperre-aufraeumen $pin"
}

displaysperre_aufraeumen() { # E-20: $1 = Test-Sperr-PIN (sonst VIGIL_TEST_PIN, sonst 123456)
  local pin="${1:-${VIGIL_TEST_PIN:-123456}}"
  "$ADB" -s "$SERIAL" get-state >/dev/null 2>&1 || { echo "displaysperre-aufraeumen: Emulator läuft nicht." >&2; exit 1; }
  "$ADB" -s "$SERIAL" shell locksettings clear --old "$pin" || true
  "$ADB" -s "$SERIAL" emu avd snapshot load "$SNAPSHOT"
  echo "Test-Sperr-PIN entfernt, Snapshot $SNAPSHOT geladen."
}

case "${1:-}" in
  start)         starten headless -no-snapshot-load ;;
  start-neu)     shift; start_neu "$@" ;;
  start-fenster) starten fenster -no-snapshot-load ;;
  stop)          "$ADB" -s "$SERIAL" emu kill ;;
  reset)
    if "$ADB" -s "$SERIAL" get-state >/dev/null 2>&1; then
      "$ADB" -s "$SERIAL" emu avd snapshot load "$SNAPSHOT"
    else
      starten headless -snapshot "$SNAPSHOT"
    fi ;;
  snapshot-sichern) "$ADB" -s "$SERIAL" emu avd snapshot save "$SNAPSHOT" ;;
  provisionieren)
    APK="${2:-app/build/outputs/apk/debug/app-debug.apk}"
    "$ADB" -s "$SERIAL" install -r "$APK"
    for versuch in $(seq 1 8); do
      if ausgabe=$("$ADB" -s "$SERIAL" shell dpm set-device-owner "$ADMIN" 2>&1) && grep -q '^Success' <<<"$ausgabe"; then
        echo "$ausgabe"; exit 0
      fi
      echo "Versuch $versuch: $(head -1 <<<"$ausgabe") – neuer Versuch in 15 s" >&2
      sleep 15
    done
    echo "Device Owner nach 8 Versuchen nicht gesetzt." >&2; exit 1 ;;
  displaysperre) shift; displaysperre "$@" ;;
  displaysperre-aufraeumen) shift; displaysperre_aufraeumen "$@" ;;
  status)
    "$ADB" devices | grep "$SERIAL" || { echo "Emulator läuft nicht."; exit 1; }
    echo "boot_completed=$("$ADB" -s "$SERIAL" shell getprop sys.boot_completed | tr -d '\r')"
    "$ADB" -s "$SERIAL" emu avd snapshot list || true ;;
  *) echo "Aufruf: $0 start|start-fenster|start-neu [--fenster] [--ja-loeschen]|stop|reset|snapshot-sichern|provisionieren [apk]|displaysperre [pin]|displaysperre-aufraeumen [pin]|status" >&2
     exit 2 ;;
esac
