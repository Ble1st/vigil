#!/usr/bin/env bash
# Naechste Version fuer die CI/CD-Pipeline (Auto-Versioning ab 1.2 aufwaerts).
# Liest versionName/versionCode aus app/build.gradle.kts, berechnet die Nachfolgeversion
# (unterhalb 1.2.0 => Sprung auf 1.2.0, danach Patch + 1) und schreibt beide Werte zurueck.
# Aufruf: tools/naechste-version.sh            schreibt App-/Build-Datei, gibt "NAME CODE" aus
#        tools/naechste-version.sh --nur-anzeigen  nur ausgeben, nichts aendern
set -euo pipefail

REPO_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
GRADLE_DATEI="$REPO_DIR/app/build.gradle.kts"
NUR_ANZEIGEN=0
[[ "${1:-}" == "--nur-anzeigen" ]] && NUR_ANZEIGEN=1

VERSION_CODE=$(sed -n 's/^val vigilVersionCode: Int = \([0-9]*\)$/\1/p' "$GRADLE_DATEI" | head -1)
VERSION_NAME=$(sed -n 's/^val vigilVersionName: String = "\([^"]*\)"$/\1/p' "$GRADLE_DATEI" | head -1)
[[ "$VERSION_CODE" =~ ^[0-9]+$ ]] || { echo "naechste-version: versionCode nicht lesbar" >&2; exit 1; }
[[ "$VERSION_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "naechste-version: versionName „$VERSION_NAME“ ist kein SemVer" >&2; exit 1; }

MAJOR="${VERSION_NAME%%.*}"
REST="${VERSION_NAME#*.}"
MINOR="${REST%%.*}"
PATCH="${REST##*.}"

NEUE_VERSION="1.2.0"
if [[ "$((MAJOR * 10000 + MINOR * 100 + PATCH))" -ge 10200 ]]; then
    NEUE_VERSION="$MAJOR.$MINOR.$((PATCH + 1))"
fi
NEUER_CODE=$((VERSION_CODE + 1))

echo "naechste-version: $VERSION_NAME (vc $VERSION_CODE) -> $NEUE_VERSION (vc $NEUER_CODE)"
if [[ "$NUR_ANZEIGEN" -eq 1 ]]; then
    echo "$NEUE_VERSION $NEUER_CODE"
    exit 0
fi

sed -i "s/^val vigilVersionCode: Int = $VERSION_CODE\$/val vigilVersionCode: Int = $NEUER_CODE/" "$GRADLE_DATEI"
sed -i "s/^val vigilVersionName: String = \"$VERSION_NAME\"\$/val vigilVersionName: String = \"$NEUE_VERSION\"/" "$GRADLE_DATEI"
echo "$NEUE_VERSION $NEUER_CODE"
