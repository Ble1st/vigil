#!/usr/bin/env bash
# Lokale Prüfung vor jedem Commit und Release (E-104: kein CI auf GitHub – das Repo ist privat).
# Ersetzt die frühere GitHub-Actions-Kette 1:1:
#   1. Gradle-Wrapper prüfen: SHA-256 von gradle/wrapper/gradle-wrapper.jar gegen die offizielle Prüfsumme in
#      gradle/wrapper/gradle-wrapper.jar.sha256 (Quelle: https://services.gradle.org/distributions/
#      gradle-<version>-wrapper.jar.sha256; bei einem Wrapper-Update dort neu holen und mitcommitten).
#   2. Unter dem Build-Lock (flock -w 3600 ~/.warden-build.lock, --no-daemon, nie parallel), JDK 25 aus
#      ~/.gradle/jdks: pruefeModulgraph spotlessCheck testDebugUnitTest verifyRoborazziDebug lintDebug detekt
#      assembleDebug + Update-Probe + r8test + pruefeR8test (verifyRoborazziDebug vergleicht die Referenzbilder –
#      bis 16.10.2026 fehlte es, und 16 veraltete sowie 2 leere Referenzen fielen nicht auf) – Debug-APK, Probe und r8test stammen damit immer aus demselben
#      Lauf (M7-D1-Befund 1).
# Aufruf: tools/pruefen.sh            Exit 0 = grün, 1 = Werkzeug/Wrapper, 2 = Gradle rot
set -euo pipefail

REPO_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
cd -- "$REPO_DIR"

JAR="gradle/wrapper/gradle-wrapper.jar"
ERWARTET=$(tr -d ' \n\r' < "$JAR.sha256" 2>/dev/null || true)
[[ "$ERWARTET" =~ ^[0-9a-f]{64}$ ]] || { echo "pruefen: $JAR.sha256 fehlt oder ist leer" >&2; exit 1; }
IST=$(sha256sum -- "$JAR" | cut -d' ' -f1)
if [[ "$IST" != "$ERWARTET" ]]; then
    echo "pruefen: Gradle-Wrapper weicht ab ($IST ≠ $ERWARTET) – $JAR nicht verwenden" >&2
    exit 1
fi
echo "pruefen: Gradle-Wrapper ok ($IST)"

# V-05: Baseline-Profil vorhanden (nur Existenz prüfen – kein Emulator/Benchmark im Pflichtlauf).
PROFIL="app/src/main/baseline-prof.txt"
[[ -s "$PROFIL" ]] || { echo "pruefen: $PROFIL fehlt oder ist leer (V-05 Baseline-Profil)" >&2; exit 1; }
echo "pruefen: Baseline-Profil vorhanden ($PROFIL)"

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME:-}/bin/java" ]]; then
    JAVA_HOME="$(ls -d "$HOME"/.gradle/jdks/jdk-25* 2>/dev/null | head -1 || true)"
fi
[[ -n "$JAVA_HOME" && -x "$JAVA_HOME/bin/java" ]] || { echo "pruefen: kein JDK 25 unter ~/.gradle/jdks" >&2; exit 1; }
export JAVA_HOME

# F-Eingriffswerkzeuge (1.1.0): :testapk:assembleEingriff baut die zweite Probe (Attrappen Xposed-Modul/Frida-Gadget,
# testapk/build/outputs/apk/eingriff/testapk-eingriff.apk) für den Emulatortest im selben Lauf.
# F-Kamera/Mikrofon bei Sperre (1.1.0): :testapk:assembleLauscher baut die dritte Probe (Vordergrunddienst mit
# AudioRecord bzw. Camera2, Daten sofort verworfen – testapk/build/outputs/apk/lauscher/testapk-lauscher.apk).
# F-Bildschirmübertragung (1.1.0): :testapk:assembleAnzeige baut die vierte Probe (öffentliches virtuelles Display
# bzw. MediaProjection-Aufnahme, Bilder sofort verworfen – testapk/build/outputs/apk/anzeige/testapk-anzeige.apk).
AUFGABEN=(pruefeModulgraph spotlessCheck testDebugUnitTest lintDebug detekt assembleDebug
    :app:assembleUpdateProbe :app:assembleR8test :app:pruefeR8test :testapk:assembleEingriff
    :testapk:assembleLauscher :testapk:assembleAnzeige)
if [[ "${VIGIL_OHNE_ROBORAZZI:-0}" != "1" ]]; then
    AUFGABEN=(pruefeModulgraph spotlessCheck testDebugUnitTest verifyRoborazziDebug lintDebug detekt assembleDebug
        :app:assembleUpdateProbe :app:assembleR8test :app:pruefeR8test :testapk:assembleEingriff
        :testapk:assembleLauscher :testapk:assembleAnzeige)
fi
echo "pruefen: ./gradlew --no-daemon ${AUFGABEN[*]} (wartet auf ~/.warden-build.lock)"
flock -w 3600 "$HOME/.warden-build.lock" ./gradlew --no-daemon "${AUFGABEN[@]}" || { echo "pruefen: ROT" >&2; exit 2; }
# Commit/Arbeitsbaum nur ausweisen, wenn ein Git-Repo da ist (das Verzeichnis kann ein Export ohne .git sein).
STAND="ohne Git-Repository"
if COMMIT="$(git rev-parse --short=10 HEAD 2>/dev/null)"; then
    STAND="Commit $COMMIT"
    if [[ -n "$(git status --porcelain --untracked-files=no 2>/dev/null || true)" ]]; then
        STAND="$STAND, Arbeitsbaum mit Änderungen"
        # Hinweis (b) 24.10.2026: Arbeitsbaum = Index (etwa im pre-commit-Hook) ⇒ die APKs tragen „+baum:<Baum>“
        # (app/build.gradle.kts); nach dem Commit ist das `git log -1 --format=%t`.
        if git diff --quiet 2>/dev/null && BAUM="$(git write-tree 2>/dev/null)"; then
            STAND="$STAND – Arbeitsbaum = Index, App-Revision $COMMIT+baum:${BAUM:0:10}"
        fi
    elif [[ -n "$(git status --porcelain 2>/dev/null || true)" ]]; then
        STAND="$STAND, nur ungetrackte Dateien"
    fi
fi
echo "pruefen: grün – Debug-APK, Update-Probe und r8test aus diesem Lauf ($STAND)"
