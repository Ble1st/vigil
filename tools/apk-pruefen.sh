#!/usr/bin/env bash
# APK-Prüfung mit apkanalyzer (Plan §7/§8 M7: „r8test ohne Simulatoren“, Release ohne Debug-Klassen).
# Gemeinsam benutzt von tools/release.sh (Release-APK) und dem Gradle-Task :app:pruefeR8test (r8test-APK).
#
# Prüft:
#   1. Manifest: debuggable=false; keine Komponente aus de.ble1st.vigil…debug.… und kein Simulator.
#   2. Dex (apkanalyzer dex packages --defined-only): keine Vigil-Klasse in einem Paket „debug“, keine Vigil-Klasse
#      Simulator/Simulation (src/debug gehört nie in r8test/Release).
#   2a. testOnly (S-07): android:testOnly darf nicht „true“ sein (eine testOnly-APK lässt sich nur per -t installieren
#      und ist nie ein Release).
#   2b. Exportierte Komponenten (S-07): jede Activity/Alias/Service/Receiver/Provider mit exported=true muss in
#      tools/exportierte-komponenten.txt (oder $EXPORT_ALLOWLIST) stehen.
#   3. R8-Mapping (falls angegeben): dieselben Muster auf den ORIGINAL-Klassennamen – R8 benennt Klassen um, erst das
#      Mapping zeigt, was wirklich im APK steckt.
# Bibliotheksklassen mit „debug“ im Paket (z. B. kotlinx.coroutines.debug) sind nicht gemeint – nur de.ble1st.vigil.
#
# Aufruf: tools/apk-pruefen.sh <apk> [mapping.txt]
# Umgebung: APKANALYZER (Pfad; sonst $ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer bzw. ~/Android/Sdk/…).
# Exit: 0 sauber · 1 Werkzeug fehlt · 2 Aufruf · 3 Befund (debuggable, testOnly, unbekannte exportierte Komponente,
#       Debug-/Simulator-Klasse)
set -euo pipefail

fehler() { local code="$1"; shift; echo "apk-pruefen: Fehler: $*" >&2; exit "$code"; }

[[ $# -ge 1 && $# -le 2 ]] || fehler 2 "Aufruf: tools/apk-pruefen.sh <apk> [mapping.txt]"
APK="$1"; MAPPING="${2:-}"
[[ -f "$APK" ]] || fehler 2 "APK nicht gefunden: $APK"
[[ -z "$MAPPING" || -f "$MAPPING" ]] || fehler 2 "Mapping nicht gefunden: $MAPPING"
ALLOWLIST="${EXPORT_ALLOWLIST:-$(dirname "${BASH_SOURCE[0]}")/exportierte-komponenten.txt}"
[[ -f "$ALLOWLIST" ]] || fehler 2 "Allowlist der exportierten Komponenten nicht gefunden: $ALLOWLIST"

if [[ -z "${APKANALYZER:-}" ]]; then
    for sdk in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Android/Sdk"; do
        [[ -n "$sdk" && -x "$sdk/cmdline-tools/latest/bin/apkanalyzer" ]] && {
            APKANALYZER="$sdk/cmdline-tools/latest/bin/apkanalyzer"; break; }
    done
fi
[[ -n "${APKANALYZER:-}" && -x "$APKANALYZER" ]] || fehler 1 "apkanalyzer nicht gefunden (Android-SDK cmdline-tools)"
if ! command -v java >/dev/null; then
    for jdk in "${JAVA_HOME:-}" $(ls -d "$HOME"/.gradle/jdks/jdk-25* 2>/dev/null); do
        [[ -n "$jdk" && -x "$jdk/bin/java" ]] && { export JAVA_HOME="$jdk"; export PATH="$jdk/bin:$PATH"; break; }
    done
fi

# Vigil-Klasse in einem Paket „debug“ bzw. Simulator/Simulation im Klassennamen.
MUSTER='de\.ble1st\.vigil\.([A-Za-z0-9_$]+\.)*debug\.|de\.ble1st\.vigil\.[A-Za-z0-9_.$]*Simulat(or|ion)'
befunde=0

DEBUGGABLE=$("$APKANALYZER" manifest debuggable "$APK" 2>/dev/null | tr -d '[:space:]') ||
    fehler 1 "apkanalyzer manifest debuggable scheitert"
if [[ "$DEBUGGABLE" != "false" ]]; then
    echo "apk-pruefen: BEFUND debuggable=$DEBUGGABLE" >&2; befunde=$((befunde + 1))
fi

MANIFEST=$("$APKANALYZER" manifest print "$APK" 2>/dev/null) || fehler 1 "apkanalyzer manifest print scheitert"
MANIFEST_TREFFER=$(grep -oE "($MUSTER)[A-Za-z0-9_$]*" <<<"$MANIFEST" | sort -u || true)
if [[ -n "$MANIFEST_TREFFER" ]]; then
    echo "apk-pruefen: BEFUND Manifest-Komponenten aus src/debug:" >&2; sed 's/^/  /' <<<"$MANIFEST_TREFFER" >&2
    befunde=$((befunde + 1))
fi

# S-07: testOnly. Fehlt das Attribut, ist es false; nur ein ausdrückliches „true“ ist ein Befund.
if grep -qE 'android:testOnly="true"' <<<"$MANIFEST"; then
    echo "apk-pruefen: BEFUND testOnly=true" >&2; befunde=$((befunde + 1))
fi

# S-07: exportierte Komponenten gegen die Allowlist. `manifest print` gibt je Attribut eine Zeile aus; ein
# Öffnungs-Tag endet mit der Zeile, die auf „>“ schließt. Gemerkt werden Elementart und android:name.
EXPORTIERT=$(awk '
    /<(activity-alias|activity|service|receiver|provider)([[:space:]]|$)/ {
        art = $0; sub(/^[[:space:]]*</, "", art); sub(/[[:space:]].*$/, "", art)
        name = ""; ex = ""; offen = 1
    }
    offen && name == "" && /android:name="/ { name = $0; sub(/.*android:name="/, "", name); sub(/".*/, "", name) }
    offen && /android:exported="/ { ex = $0; sub(/.*android:exported="/, "", ex); sub(/".*/, "", ex) }
    offen && />[[:space:]]*$/ { if (ex == "true") print art " " name; offen = 0 }
' <<<"$MANIFEST" | sort -u)
ERLAUBT=$(sed -e 's/#.*//' -e 's/[[:space:]]\+/ /g' -e 's/^ //' -e 's/ $//' "$ALLOWLIST" | grep . | sort -u || true)
UNBEKANNT=$(comm -23 <(printf '%s\n' "$EXPORTIERT" | grep . || true) <(printf '%s\n' "$ERLAUBT") || true)
if [[ -n "$UNBEKANNT" ]]; then
    echo "apk-pruefen: BEFUND exportierte Komponenten außerhalb der Allowlist ($ALLOWLIST):" >&2
    sed 's/^/  /' <<<"$UNBEKANNT" >&2
    befunde=$((befunde + 1))
fi
ANZAHL_EXPORTIERT=$(printf '%s\n' "$EXPORTIERT" | grep -c . || true)

DEX=$("$APKANALYZER" dex packages --defined-only "$APK" 2>/dev/null) || fehler 1 "apkanalyzer dex packages scheitert"
KLASSEN=$(awk '$1 == "C" { print $NF }' <<<"$DEX")
ANZAHL_KLASSEN=$(grep -c . <<<"$KLASSEN" || true)
DEX_TREFFER=$(grep -E "$MUSTER" <<<"$KLASSEN" | sort -u || true)
if [[ -n "$DEX_TREFFER" ]]; then
    echo "apk-pruefen: BEFUND Debug-/Simulator-Klassen im Dex:" >&2; head -20 <<<"$DEX_TREFFER" | sed 's/^/  /' >&2
    befunde=$((befunde + 1))
fi

MAPPING_TEXT="ohne Mapping"
if [[ -n "$MAPPING" ]]; then
    # Klassenzeilen im Mapping: „original.Name -> a.b:“ (Member-Zeilen sind eingerückt).
    ORIGINAL=$(grep -E '^[^[:space:]#].* -> .*:$' "$MAPPING" | sed 's/ -> .*//' || true)
    MAP_TREFFER=$(grep -E "$MUSTER" <<<"$ORIGINAL" | sort -u || true)
    if [[ -n "$MAP_TREFFER" ]]; then
        echo "apk-pruefen: BEFUND Debug-/Simulator-Klassen laut Mapping:" >&2; head -20 <<<"$MAP_TREFFER" | sed 's/^/  /' >&2
        befunde=$((befunde + 1))
    fi
    MAPPING_TEXT="Mapping $(grep -c . <<<"$ORIGINAL" || true) Klassen geprüft"
fi

[[ $befunde -eq 0 ]] || fehler 3 "$befunde Befund(e) in $APK"
echo "apk-pruefen: sauber – debuggable=false, testOnly nicht gesetzt, $ANZAHL_EXPORTIERT exportierte Komponenten" \
    "(alle in der Allowlist), $ANZAHL_KLASSEN Klassen im Dex, keine Debug-/Simulator-Klasse von Vigil, $MAPPING_TEXT ($APK)"
