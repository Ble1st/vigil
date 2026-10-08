#!/usr/bin/env bash
# Vigil-Release (Plan §4.7/§7, E-9, E-98): baut, signiert, prüft und archiviert ein Release – nur lokal, nie in CI.
#
# Ablauf:
#   1. Vorbedingungen: Branch main, sauberer Arbeitsbaum, CHANGELOG-Abschnitt „## <version>“, Tag noch frei,
#      Release-Fingerabdruck (tools/release-fingerprint.txt, E-98) nicht leer, keystore.properties (außerhalb des
#      Repos, Standard ~/.vigil-keys/keystore.properties) mit storeFile/storePassword/keyAlias/keyPassword.
#   2. tools/pruefen.sh (E-104 statt CI: Wrapper-Prüfsumme, Pflicht-Build, Update-Probe, r8test + pruefeR8test),
#      danach unter dem Build-Lock (flock, --no-daemon, nie parallel) assembleRelease; die Release-APK entsteht
#      UNSIGNIERT (-PvigilReleaseSignatur=skript), weil Gradle keine Rotations-Lineage kann.
#   3. apksigner sign: Schema v3 (v2 dazu, v1/v4 aus); liegt eine Lineage (Standard ~/.vigil-keys/vigil-lineage),
#      signiert das Skript v3-only mit --lineage (Schlüsselwechsel, docs/RELEASE-SCHLUESSEL.md).
#   4. apksigner verify --print-certs -v; Zertifikat-SHA-256 des (neuesten) Signers == Fingerabdruck, sonst Abbruch.
#   5. tools/apk-pruefen.sh: apkanalyzer – debuggable=false, keine Debug-/Simulator-Klassen (Dex + R8-Mapping).
#   6. release/vigil-<version>-vc<n>.apk, release/mapping-vc<n>.txt, release/SHA256SUMS (release/ ist gitignored);
#      mit --tag: git tag -a v<version>.
#
# --dry-run: alles bis einschließlich Prüfung, Ausgabe nach release/probelauf/ (wird jedes Mal neu angelegt), kein Tag;
#   Branch/Arbeitsbaum/CHANGELOG sind nur Warnungen. Nur im Probelauf: --fingerprint-file (Wegwerf-Schlüssel) und
#   --ohne-tests. Fingerabdruck und keystore.properties bleiben auch im Probelauf Pflicht.
#
# Sicherheitsregel: Das Skript liest keystore.properties nur zeilenweise (kein source/eval) und gibt Passwörter per
# Umgebungsvariable an apksigner (nie auf der Kommandozeile). Es schreibt nichts nach ~/.vigil-keys und nie in
# tools/release-fingerprint.txt.
#
# Exit-Codes: 0 ok · 1 Werkzeug/intern · 2 Aufruf · 3 Vorbedingung (Branch, Arbeitsbaum, CHANGELOG, Tag, Zieldatei)
#   4 Fingerabdruck fehlt/ungültig · 5 keystore.properties fehlt/unvollständig · 6 Build/Tests rot
#   7 Signieren/Verify scheitert · 8 Fingerabdruck weicht ab · 9 apkanalyzer-Befund · 10 Mapping fehlt
set -euo pipefail

SKRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd -- "$SKRIPT_DIR/.." && pwd)"
PAKET="de.ble1st.vigil"
SCHLUESSEL_DIR="$HOME/.vigil-keys"

hilfe() {
    cat <<'HILFE'
Verwendung: tools/release.sh [Optionen]

Optionen:
  --dry-run                    Probelauf: bauen, signieren, prüfen; Ausgabe release/probelauf/, kein Tag
  --tag                        nach Erfolg git tag -a v<version> (nicht mit --dry-run)
  --keystore-properties <d>    statt ~/.vigil-keys/keystore.properties
  --lineage <d>                Rotations-Lineage (statt ~/.vigil-keys/vigil-lineage, falls vorhanden)
  --ohne-lineage               keine Lineage verwenden, auch wenn die Standarddatei existiert
  --fingerprint-file <d>       nur mit --dry-run: Erwartungswert statt tools/release-fingerprint.txt
  --ohne-tests                 nur mit --dry-run: tools/pruefen.sh überspringen (nur assembleRelease)
  -h, --help                   diese Hilfe

Exit: 0 ok · 1 Werkzeug · 2 Aufruf · 3 Vorbedingung · 4 Fingerabdruck fehlt · 5 keystore.properties ·
6 Build rot · 7 Signatur · 8 Fingerabdruck weicht ab · 9 apkanalyzer · 10 Mapping fehlt
HILFE
}

fehler() { local code="$1"; shift; echo "release: Fehler: $*" >&2; exit "$code"; }
hinweis() { echo "release: $*" >&2; }
wert() { [[ $# -ge 2 && -n "$2" ]] || fehler 2 "Option $1 braucht einen Wert"; }

PROBE=0; TAG=0; OHNE_TESTS=0; OHNE_LINEAGE=0
KS_PROPS="$SCHLUESSEL_DIR/keystore.properties"; LINEAGE=""; FP_DATEI=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --dry-run) PROBE=1; shift ;;
        --tag) TAG=1; shift ;;
        --keystore-properties) wert "$@"; KS_PROPS="$2"; shift 2 ;;
        --lineage) wert "$@"; LINEAGE="$2"; shift 2 ;;
        --ohne-lineage) OHNE_LINEAGE=1; shift ;;
        --fingerprint-file) wert "$@"; FP_DATEI="$2"; shift 2 ;;
        --ohne-tests) OHNE_TESTS=1; shift ;;
        -h|--help) hilfe; exit 0 ;;
        *) hilfe >&2; fehler 2 "unbekannte Option: $1" ;;
    esac
done
[[ $PROBE -eq 1 && $TAG -eq 1 ]] && fehler 2 "--tag geht nicht mit --dry-run"
[[ $PROBE -eq 0 && -n "$FP_DATEI" ]] && fehler 2 "--fingerprint-file nur im Probelauf (ein Release prüft gegen tools/release-fingerprint.txt)"
[[ $PROBE -eq 0 && $OHNE_TESTS -eq 1 ]] && fehler 2 "--ohne-tests nur im Probelauf"
[[ -n "$LINEAGE" && $OHNE_LINEAGE -eq 1 ]] && fehler 2 "--lineage und --ohne-lineage schließen sich aus"
for pfad in "$KS_PROPS" "$LINEAGE" "$FP_DATEI"; do
    [[ "$pfad" != *[[:cntrl:]]* ]] || fehler 2 "Pfad enthält Steuerzeichen"
done
absolut() { [[ "$1" == /* ]] && echo "$1" || echo "$PWD/$1"; }
KS_PROPS="$(absolut "$KS_PROPS")"
[[ -n "$FP_DATEI" ]] && FP_DATEI="$(absolut "$FP_DATEI")"
[[ -n "$LINEAGE" ]] && LINEAGE="$(absolut "$LINEAGE")"
cd -- "$REPO_DIR"

# Vorbedingung: im Release harter Abbruch, im Probelauf nur Warnung.
vorbedingung() { if [[ $PROBE -eq 1 ]]; then hinweis "WARNUNG (Probelauf): $*"; else fehler 3 "$*"; fi; }

# --- Werkzeuge -------------------------------------------------------------------------------------------------
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME:-}/bin/java" ]]; then
    JAVA_HOME="$(ls -d "$HOME"/.gradle/jdks/jdk-25* 2>/dev/null | head -1 || true)"
fi
[[ -n "$JAVA_HOME" && -x "$JAVA_HOME/bin/java" ]] || fehler 1 "kein JDK 25 (JAVA_HOME)"
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT=$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -1)
APKSIGNER="${BT}apksigner"
[[ -n "$BT" && -x "$APKSIGNER" ]] || fehler 1 "apksigner nicht gefunden ($SDK/build-tools)"
AAPT2="${BT}aapt2"
[[ -x "$AAPT2" ]] || fehler 1 "aapt2 nicht gefunden ($SDK/build-tools)"
export APKANALYZER="${APKANALYZER:-$SDK/cmdline-tools/latest/bin/apkanalyzer}"
[[ -x "$APKANALYZER" ]] || fehler 1 "apkanalyzer nicht gefunden ($APKANALYZER)"
for w in git sha256sum flock; do command -v "$w" >/dev/null || fehler 1 "$w wird gebraucht"; done

# --- 1. Vorbedingungen -----------------------------------------------------------------------------------------
GRADLE_DATEI="$REPO_DIR/app/build.gradle.kts"
VERSION_CODE=$(sed -n 's/^val vigilVersionCode: Int = \([0-9]\+\).*/\1/p' "$GRADLE_DATEI" | head -1)
VERSION_NAME=$(sed -n 's/^val vigilVersionName: String = "\([^"]*\)".*/\1/p' "$GRADLE_DATEI" | head -1)
[[ "$VERSION_CODE" =~ ^[0-9]+$ ]] || fehler 1 "versionCode nicht lesbar ($GRADLE_DATEI)"
[[ "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || fehler 1 "versionName „$VERSION_NAME“ ist kein SemVer"
hinweis "Version $VERSION_NAME (versionCode $VERSION_CODE)$([[ $PROBE -eq 1 ]] && echo ' – PROBELAUF')"

ZWEIG=$(git rev-parse --abbrev-ref HEAD)
[[ "$ZWEIG" == "main" ]] || vorbedingung "Branch ist „$ZWEIG“, Release nur von main"
SCHMUTZ=$(git status --porcelain)
[[ -z "$SCHMUTZ" ]] || vorbedingung "Arbeitsbaum nicht sauber ($(wc -l <<<"$SCHMUTZ") Einträge) – erst committen"
grep -qE "^## ${VERSION_NAME//./\\.}( |$)" CHANGELOG.md || vorbedingung "CHANGELOG.md hat keinen Abschnitt „## $VERSION_NAME …“"
if [[ $TAG -eq 1 ]] && git rev-parse -q --verify "refs/tags/v$VERSION_NAME" >/dev/null; then
    fehler 3 "Tag v$VERSION_NAME existiert schon"
fi

# Fingerabdruck (E-98): erste Zeile ohne # – 64 Hex-Zeichen.
FP_QUELLE="${FP_DATEI:-$REPO_DIR/tools/release-fingerprint.txt}"
[[ -f "$FP_QUELLE" ]] || fehler 4 "Fingerabdruck-Datei fehlt: $FP_QUELLE"
ERWARTET=$( (grep -v -- '^[[:space:]]*#' "$FP_QUELLE" || true) | tr -d ': \t\r\n' | tr 'A-F' 'a-f')
[[ -n "$ERWARTET" ]] || fehler 4 "$FP_QUELLE enthält keinen Release-Fingerabdruck (E-98) – der Nutzer trägt ihn nach E-9 ein (docs/RELEASE-SCHLUESSEL.md)"
[[ "$ERWARTET" =~ ^[0-9a-f]{64}$ ]] || fehler 4 "$FP_QUELLE: kein SHA-256 (64 Hex-Zeichen)"

# keystore.properties: nur zeilenweise lesen (kein source).
[[ -f "$KS_PROPS" ]] || fehler 5 "keine keystore.properties unter $KS_PROPS (E-9: Datei außerhalb des Repos anlegen, docs/RELEASE-SCHLUESSEL.md, oder --keystore-properties <datei>)"
prop() { sed -n "s/^[[:space:]]*$1[[:space:]]*[=:][[:space:]]*//p" "$KS_PROPS" | tail -1 | sed 's/[[:space:]]*$//'; }
KS_DATEI=$(prop storeFile); KS_ALIAS=$(prop keyAlias)
VIGIL_KS_PASS=$(prop storePassword); VIGIL_KEY_PASS=$(prop keyPassword)
for feld in KS_DATEI KS_ALIAS VIGIL_KS_PASS VIGIL_KEY_PASS; do
    [[ -n "${!feld}" ]] || fehler 5 "$KS_PROPS: storeFile, storePassword, keyAlias und keyPassword müssen gesetzt sein"
done
[[ "$KS_DATEI" == /* ]] || KS_DATEI="$(dirname -- "$KS_PROPS")/$KS_DATEI"
[[ -f "$KS_DATEI" ]] || fehler 5 "Keystore aus storeFile nicht gefunden"
case "$KS_DATEI" in "$REPO_DIR"/*) fehler 5 "Keystore liegt im Repo – Schlüssel gehören nach außerhalb (E-9)" ;; esac
export VIGIL_KS_PASS VIGIL_KEY_PASS

if [[ $OHNE_LINEAGE -eq 0 && -z "$LINEAGE" && -f "$SCHLUESSEL_DIR/vigil-lineage" ]]; then
    LINEAGE="$SCHLUESSEL_DIR/vigil-lineage"
fi
[[ -z "$LINEAGE" || -f "$LINEAGE" ]] || fehler 5 "Lineage nicht gefunden: $LINEAGE"
if [[ -n "$LINEAGE" ]]; then hinweis "Lineage: $LINEAGE"; else hinweis "Lineage: keine (ein Schlüssel)"; fi

if [[ $PROBE -eq 1 ]]; then
    ZIEL="$REPO_DIR/release/probelauf"; rm -rf -- "$ZIEL"
else
    ZIEL="$REPO_DIR/release"
fi
APK_NAME="vigil-$VERSION_NAME-vc$VERSION_CODE.apk"
MAPPING_NAME="mapping-vc$VERSION_CODE.txt"
[[ -e "$ZIEL/$APK_NAME" || -e "$ZIEL/$MAPPING_NAME" ]] && fehler 3 "$ZIEL/$APK_NAME bzw. $MAPPING_NAME existiert schon – nie überschreiben, versionCode erhöhen"

# --- 2. Prüfung (tools/pruefen.sh, E-104) und Gradle unter dem Build-Lock ---------------------------------------
if [[ $OHNE_TESTS -eq 0 ]]; then
    hinweis "tools/pruefen.sh (Wrapper, Pflicht-Build, Update-Probe, r8test + pruefeR8test)"
    "$SKRIPT_DIR/pruefen.sh" >&2 || fehler 6 "tools/pruefen.sh rot"
fi
exec 9>"$HOME/.warden-build.lock"
hinweis "warte auf den Build-Lock (~/.warden-build.lock) …"
flock -w 3600 9 || fehler 1 "Build-Lock nicht erhalten"
AUFGABEN=(assembleRelease)
GRADLE_ARGS=(--no-daemon "-PvigilKeystoreProperties=$KS_PROPS" -PvigilReleaseSignatur=skript)
[[ -n "$FP_DATEI" ]] && GRADLE_ARGS+=("-PvigilFingerprintDatei=$FP_DATEI")
hinweis "./gradlew ${AUFGABEN[*]}"
./gradlew "${GRADLE_ARGS[@]}" "${AUFGABEN[@]}" >&2 || fehler 6 "Gradle-Build oder Tests rot"
UNSIGNIERT="$REPO_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
MAPPING="$REPO_DIR/app/build/outputs/mapping/release/mapping.txt"
[[ -f "$UNSIGNIERT" ]] || fehler 6 "unsignierte Release-APK fehlt: $UNSIGNIERT"
[[ -f "$MAPPING" ]] || fehler 10 "R8-Mapping fehlt: $MAPPING"

# --- 3. Signieren ---------------------------------------------------------------------------------------------
ARBEIT=$(mktemp -d); trap 'rm -rf -- "$ARBEIT"' EXIT
SIGNIERT="$ARBEIT/$APK_NAME"
SIGN_ARGS=(sign --ks "$KS_DATEI" --ks-key-alias "$KS_ALIAS" --ks-pass env:VIGIL_KS_PASS --key-pass env:VIGIL_KEY_PASS
    --v1-signing-enabled false --v3-signing-enabled true --v4-signing-enabled false)
if [[ -n "$LINEAGE" ]]; then
    # Mit Lineage nur v3: apksigner verlangt für v1/v2 sonst den ältesten Signer (minSdk 35 ⇒ v3 genügt).
    SIGN_ARGS+=(--v2-signing-enabled false --lineage "$LINEAGE")
else
    SIGN_ARGS+=(--v2-signing-enabled true)
fi
"$APKSIGNER" "${SIGN_ARGS[@]}" --out "$SIGNIERT" "$UNSIGNIERT" >&2 || fehler 7 "apksigner sign scheitert"
unset VIGIL_KS_PASS VIGIL_KEY_PASS

# --- 4. Verify + Fingerabdruck --------------------------------------------------------------------------------
VERIFY=$("$APKSIGNER" verify --print-certs -v "$SIGNIERT" 2>&1) || { echo "$VERIFY" >&2; fehler 7 "apksigner verify scheitert"; }
grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" <<<"$VERIFY" || fehler 7 "nicht mit Schema v3 signiert"
grep -E "^(Verifies|Verified using v3 scheme|Number of signers|V3\.[0-9] Signer: certificate (DN|SHA-256))" <<<"$VERIFY" |
    sed 's/^/release:   verify: /' >&2
SIGNER=$(sed -n 's/^Number of signers: *\([0-9]*\).*/\1/p' <<<"$VERIFY" | head -1)
[[ "$SIGNER" == "1" ]] || fehler 7 "${SIGNER:-?} Signer – Vigil erwartet genau einen (aktuellen) Signer"
# „V3.0 Signer: certificate SHA-256 digest: …“ (bzw. „Signer #1 certificate …“ bei älteren apksigner).
ZERT=$(grep -E -m1 "^(V3\.[0-9] Signer:|Signer #1) certificate SHA-256 digest" <<<"$VERIFY" | sed 's/.*digest: *//' | tr -d ': \n' | tr 'A-F' 'a-f')
[[ "$ZERT" =~ ^[0-9a-f]{64}$ ]] || fehler 7 "kein SHA-256 des Signers gelesen"
if [[ "$ZERT" != "$ERWARTET" ]]; then
    hinweis "Zertifikat: $ZERT"; hinweis "erwartet:   $ERWARTET ($FP_QUELLE)"
    fehler 8 "Fingerabdruck weicht ab – falscher Schlüssel oder veraltete tools/release-fingerprint.txt"
fi
LINEAGE_TEXT="keine"
if [[ -n "$LINEAGE" ]]; then
    LINIE=$("$APKSIGNER" lineage --in "$SIGNIERT" --print-certs 2>&1) || { echo "$LINIE" >&2; fehler 7 "Lineage im APK nicht lesbar"; }
    STUFEN=$(grep -c "^Signer #[0-9]* in lineage certificate SHA-256 digest" <<<"$LINIE" || true)
    [[ "$STUFEN" -ge 2 ]] || { echo "$LINIE" >&2; fehler 7 "APK trägt keine Lineage mit mindestens zwei Signern"; }
    LETZTER=$(grep "^Signer #[0-9]* in lineage certificate SHA-256 digest" <<<"$LINIE" | tail -1 | sed 's/.*digest: *//' | tr -d ': \n' | tr 'A-F' 'a-f')
    [[ "$LETZTER" == "$ZERT" ]] || fehler 7 "neuester Lineage-Eintrag ist nicht der signierende Schlüssel"
    LINEAGE_TEXT="$STUFEN Signer in der Lineage"
    echo "$LINIE" | grep "in lineage certificate SHA-256 digest" | sed 's/^/release:   /' >&2
fi
hinweis "Signatur gültig (v3), Fingerabdruck wie erwartet ($ZERT), Lineage: $LINEAGE_TEXT"

BADGING=$("$AAPT2" dump badging "$SIGNIERT" 2>/dev/null) || fehler 9 "aapt2 kann das Manifest nicht lesen"
grep -q "^package: name='$PAKET' versionCode='$VERSION_CODE' versionName='$VERSION_NAME'" <<<"$BADGING" ||
    fehler 9 "Paket/Version im APK passt nicht zu $PAKET $VERSION_NAME ($VERSION_CODE)"

# --- 5. apkanalyzer -------------------------------------------------------------------------------------------
"$SKRIPT_DIR/apk-pruefen.sh" "$SIGNIERT" "$MAPPING" >&2 || fehler 9 "apkanalyzer-Prüfung meldet Befunde"

# --- 6. Ablage -------------------------------------------------------------------------------------------------
mkdir -p -- "$ZIEL"
cp -- "$SIGNIERT" "$ZIEL/$APK_NAME"
cp -- "$MAPPING" "$ZIEL/$MAPPING_NAME"
(
    cd -- "$ZIEL"
    # SHA256SUMS über alle APKs und Mappings im Ordner (frühere Releases bleiben erhalten).
    sha256sum -- vigil-*.apk mapping-vc*.txt > SHA256SUMS.neu && mv -- SHA256SUMS.neu SHA256SUMS
)
APK_SHA=$(sha256sum -- "$ZIEL/$APK_NAME" | cut -d' ' -f1)
hinweis "geschrieben: ${ZIEL#"$REPO_DIR"/}/$APK_NAME (SHA-256 $APK_SHA), ${ZIEL#"$REPO_DIR"/}/$MAPPING_NAME, SHA256SUMS"

if [[ $TAG -eq 1 ]]; then
    git tag -a "v$VERSION_NAME" -m "Vigil $VERSION_NAME (versionCode $VERSION_CODE), APK SHA-256 $APK_SHA, Zertifikat $ZERT"
    hinweis "Tag v$VERSION_NAME gesetzt (pushen: git push origin v$VERSION_NAME)"
elif [[ $PROBE -eq 0 ]]; then
    hinweis "kein Tag (mit --tag setzen: git tag -a v$VERSION_NAME)"
fi
[[ $PROBE -eq 1 ]] && hinweis "PROBELAUF fertig – nichts getaggt; release/probelauf/ ist nur ein Nachweis"
exit 0
