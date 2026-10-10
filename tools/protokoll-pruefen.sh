#!/usr/bin/env bash
# PC-Prüfung eines Vigil-Protokoll-Exports (V-03, Bericht 2026-10-09 §5, Konzept §5c): SHA-256-Kette ohne
# Schlüssel prüfen (die HMAC-Prüfung bleibt am Gerät) – Ausgabe INTAKT / ABBRUCH / BRUCH, siehe
# tools/protokoll-pruefen.kts. Es gibt keinen kotlinc im PATH: das Skript läuft über den Gradle-gecachten
# Kotlin-Compiler (java -cp … org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -script tools/protokoll-pruefen.kts).
# Der Compiler meldet auf stderr JVM-Warnungen (jansi/Unsafe ab JDK 24) – harmlos, der Befund steht auf stdout.
#
# Aufruf: tools/protokoll-pruefen.sh <export.zip | protokoll.jsonl>
# Exit: 0 INTAKT · 1 Werkzeugfehler (kein Java/Compiler im Cache, Datei nicht lesbar) · 2 Aufruf falsch ·
#       3 ABBRUCH (Ende nicht bestätigt/unterbrochen) · 4 BRUCH (Kette gebrochen)
set -euo pipefail

REPO_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
SKRIPT="$REPO_DIR/tools/protokoll-pruefen.kts"
KATALOG="$REPO_DIR/gradle/libs.versions.toml"
CACHE="$HOME/.gradle/caches/modules-2/files-2.1"

fehler() { local code="$1"; shift; echo "protokoll-pruefen: Fehler: $*" >&2; exit "$code"; }

[[ $# -eq 1 ]] || fehler 2 "Aufruf: tools/protokoll-pruefen.sh <export.zip | protokoll.jsonl>"
[[ -f "$1" ]] || fehler 2 "Datei nicht gefunden: $1"
[[ -f "$SKRIPT" ]] || fehler 1 "Skript fehlt: $SKRIPT"
[[ -f "$KATALOG" ]] || fehler 1 "Version Catalog fehlt: $KATALOG"

# Java: JAVA_HOME, sonst neueste JDK aus ~/.gradle/jdks, sonst PATH.
JAVA_BIN=""
if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
    JAVA_BIN="$JAVA_HOME/bin/java"
else
    JAVA_BIN="$(ls -1 "$HOME"/.gradle/jdks/jdk-*/bin/java 2>/dev/null | sort -V | tail -1 || true)"
    [[ -n "$JAVA_BIN" ]] || JAVA_BIN="$(command -v java 2>/dev/null || true)"
fi
[[ -n "$JAVA_BIN" && -x "$JAVA_BIN" ]] || fehler 1 "kein Java gefunden (JAVA_HOME, ~/.gradle/jdks/jdk-*, PATH)"

# Version aus dem Catalog (kotlin = "…", serialization = "…"), sonst Neueste im Cache.
katalogVersion() { sed -n "s/^$1 = \"\([^\"]*\)\"/\1/p" "$KATALOG" | head -1; }
neueste() { ls -1 "$CACHE/$1" 2>/dev/null | sort -V | tail -1; }
version() { # version <catalog-schlüssel> <artifact-pfad>
    local v; v="$(katalogVersion "$1")"
    if [[ -z "$v" ]] || [[ ! -d "$CACHE/$2/$v" ]]; then v="$(neueste "$2")"; fi
    [[ -n "$v" ]] || return 1
    echo "$v"
}
jar() { # jar <artifact-pfad> <version> – erstes Jar ohne -sources
    local j
    j="$(find "$CACHE/$1/$2" -name '*.jar' 2>/dev/null | grep -v -- '-sources' | head -1 || true)"
    [[ -n "$j" ]] || return 1
    echo "$j"
}
jarOderFehler() { local j; j="$(jar "$1" "$2")" || fehler 1 "kein Jar im Gradle-Cache: $1:$2"; echo "$j"; }

# Kotlin-Compiler + Laufzeit-Jars (POM kotlin-compiler-embeddable: kotlin-reflect 1.6.10,
# kotlinx-coroutines-core-jvm 1.8.0; trove4j/annotations in beliebiger gecachter Version).
V="$(version kotlin org.jetbrains.kotlin/kotlin-compiler-embeddable)" \
    || fehler 1 "kein kotlin-compiler-embeddable im Gradle-Cache ($CACHE)"
JARS=()
for a in kotlin-compiler-embeddable kotlin-scripting-compiler-embeddable kotlin-scripting-compiler-impl-embeddable \
    kotlin-scripting-common kotlin-scripting-jvm kotlin-build-tools-api kotlin-stdlib kotlin-script-runtime \
    kotlin-daemon-embeddable; do
    JARS+=("$(jarOderFehler "org.jetbrains.kotlin/$a" "$V")")
done
JARS+=("$(jarOderFehler org.jetbrains.kotlin/kotlin-reflect 1.6.10)")
JARS+=("$(jarOderFehler org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm 1.8.0)")
JARS+=("$(jarOderFehler org.jetbrains.intellij.deps/trove4j "$(neueste org.jetbrains.intellij.deps/trove4j)")")
JARS+=("$(jarOderFehler org.jetbrains/annotations "$(neueste org.jetbrains/annotations)")")
CP="$(IFS=:; echo "${JARS[*]}")"

# Skript-Classpath: stdlib + script-runtime + serialization-json (gleiches JSON wie die App).
S="$(version serialization org.jetbrains.kotlinx/kotlinx-serialization-json-jvm)" \
    || fehler 1 "kein kotlinx-serialization-json-jvm im Gradle-Cache ($CACHE)"
SKRIPT_CP="$(jarOderFehler org.jetbrains.kotlin/kotlin-stdlib "$V")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlin/kotlin-script-runtime "$V")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlinx/kotlinx-serialization-core-jvm "$S")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlinx/kotlinx-serialization-json-jvm "$S")"

exec "$JAVA_BIN" -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
    -script "$SKRIPT" -cp "$SKRIPT_CP" -- "$1"
