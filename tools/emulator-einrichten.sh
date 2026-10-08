#!/usr/bin/env bash
# Richtet den Vigil-Testemulator ein: lädt das API-35-Systemabbild (google_apis, x86_64 – bewusst
# OHNE Play Store, sonst lehnt `dpm set-device-owner` ab) und legt die AVD vigil-api35 an.
# Idempotent: vorhandenes Abbild/AVD werden nicht neu geladen bzw. überschrieben.
# Aufruf: tools/emulator-einrichten.sh [--neu]   (--neu: AVD löschen und neu anlegen)
# Zweite AVD für Android 16 (M7 Dl. 2, V-M7-06), mit dem lokal vorhandenen API-36-Abbild:
#   VIGIL_AVD=vigil-api36 VIGIL_ABBILD="system-images;android-36;default;x86_64" tools/emulator-einrichten.sh
# Die Warden-AVD (warden-api36) wird nie angefasst.
set -euo pipefail

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
AVD="${VIGIL_AVD:-vigil-api35}"
ABBILD="${VIGIL_ABBILD:-system-images;android-35;google_apis;x86_64}"
GERAET="${VIGIL_AVD_GERAET:-pixel_6}"
BIN="$SDK/cmdline-tools/latest/bin"

# sdkmanager/avdmanager brauchen ein JDK; ohne JAVA_HOME das Gradle-JDK 25 nehmen.
if [ -z "${JAVA_HOME:-}" ]; then
  JAVA_HOME="$(ls -d "$HOME"/.gradle/jdks/jdk-25* 2>/dev/null | head -1 || true)"
  export JAVA_HOME
fi
[ -x "$BIN/sdkmanager" ] || { echo "sdkmanager fehlt unter $BIN" >&2; exit 2; }

if [ -d "$SDK/$(tr ';' '/' <<<"$ABBILD")" ]; then
  echo "Systemabbild vorhanden: $ABBILD"
else
  echo "Lade $ABBILD (einige hundert MB) …"
  # Lizenzen bestätigen; Prozess-Substitution statt Pipe, sonst bricht pipefail am SIGPIPE von yes ab.
  "$BIN/sdkmanager" --sdk_root="$SDK" --install "$ABBILD" > /dev/null < <(yes)
  echo "Systemabbild geladen."
fi

if [ "${1:-}" = "--neu" ]; then
  "$BIN/avdmanager" delete avd -n "$AVD" 2>/dev/null || true
fi

if "$BIN/avdmanager" list avd -c | grep -qx "$AVD"; then
  echo "AVD vorhanden: $AVD"
else
  "$BIN/avdmanager" create avd -n "$AVD" -k "$ABBILD" -d "$GERAET" > /dev/null < <(echo no)
  # Kein Play Store, keine Audio-Eingabe; 2 GB RAM reichen für Vigil-Tests.
  CFG="$HOME/.android/avd/$AVD.avd/config.ini"
  setzen() { # Schlüssel ersetzen statt doppelt anhängen
    sed -i "/^$1[ ]*=/d" "$CFG"
    echo "$1=$2" >> "$CFG"
  }
  setzen hw.ramSize 2048M
  setzen hw.audioInput no
  setzen PlayStore.enabled no
  echo "AVD angelegt: $AVD ($ABBILD, Gerät $GERAET)"
fi

echo "Fertig. Weiter: tools/emulator.sh start, dann Provisioning (siehe README, Abschnitt Emulator)."
