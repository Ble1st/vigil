#!/usr/bin/env bash
# PC-Prüfung eines Vigil-Protokoll-Exports (V-03, Bericht 2026-10-09 §5, Konzept §5c): SHA-256-Kette prüfen und –
# trägt der Export schluessel.json (N13) – die Echtheit: jede sig und die Export-Signatur gegen den exportierten
# Schlüssel, dessen Attestierungskette gegen die gepinnten Google-Wurzeln, optional die Sperrliste
# (attestation-status.json neben dem Export). Ausgabe INTAKT / ABBRUCH / BRUCH / UNBELEGT, siehe
# tools/protokoll-pruefen.kts. Es gibt keinen kotlinc im PATH: das Skript läuft über den Gradle-gecachten
# Kotlin-Compiler (java -cp … org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -script tools/protokoll-pruefen.kts).
# Der Compiler meldet auf stderr JVM-Warnungen (jansi/Unsafe ab JDK 24) – harmlos, der Befund steht auf stdout.
#
# Aufruf: tools/protokoll-pruefen.sh [--wurzel <wurzel.pem>]… [--app-zertifikat <sha256>]… [--geraeteschluessel <id>]
#         [--loeschvermerk <export-danach.zip>] <export.zip | protokoll.jsonl>
#   --wurzel: zusätzliche Vertrauenswurzel (z. B. die Testwurzel des Selbsttests) – ausdrücklich, nie Google.
#   --app-zertifikat (SA-03, 1.1.16): weiteres erlaubtes App-Signaturzertifikat (SHA-256) in der Attestierung; der
#     Release-Fingerabdruck aus tools/release-fingerprint.txt gilt immer (das Skript gibt ihn selbst mit).
#   --geraeteschluessel (SA-03): Schlüssel-ID, die Vigil auf der Seite „Export“ zeigt – bindet den Export an das Gerät.
#   --loeschvermerk (N-B1, 1.1.5): den geprüften (früheren) Export mit dem Löschvermerk in Zeile n=1 eines Exports von
#     nach „Protokoll löschen“ abgleichen – Zeile „Abgleich mit dem Löschvermerk …: passt / Lücke / nicht prüfbar /
#     passt NICHT“ (Hinweis; Befund und Exit-Code bleiben die des geprüften Exports).
# Exit: 0 INTAKT · 1 Werkzeugfehler (kein Java/Compiler im Cache, Datei nicht lesbar) · 2 Aufruf falsch ·
#       3 ABBRUCH (Ende nicht bestätigt/unterbrochen) · 4 BRUCH (Kette gebrochen, sig/Export-Signatur/Manifest
#       passt nicht) · 5 UNBELEGT (Kette intakt, Echtheit nicht belegt – auch ohne schluessel.json, SA-02)
# Selbsttest mit den Fixtures: tools/protokoll-pruefen-selbsttest.sh (tools/testdaten/protokoll/README.md).
set -euo pipefail

REPO_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
SKRIPT="$REPO_DIR/tools/protokoll-pruefen.kts"
KATALOG="$REPO_DIR/gradle/libs.versions.toml"
CACHE="$HOME/.gradle/caches/modules-2/files-2.1"

fehler() { local code="$1"; shift; echo "protokoll-pruefen: Fehler: $*" >&2; exit "$code"; }

AUFRUF="Aufruf: tools/protokoll-pruefen.sh [--wurzel <wurzel.pem>]… [--app-zertifikat <sha256>]… \
[--geraeteschluessel <id>] [--loeschvermerk <export-danach.zip>] <export.zip | protokoll.jsonl>"
ARGUMENTE=("$@")
DATEI=""
VERMERK=""
while [[ $# -gt 0 ]]; do
    case "$1" in
        --wurzel) [[ $# -ge 2 && -f "$2" ]] || fehler 2 "--wurzel braucht eine PEM-Datei"; shift 2 ;;
        --app-zertifikat|--geraeteschluessel) [[ $# -ge 2 ]] || fehler 2 "$1 braucht einen SHA-256-Wert"; shift 2 ;;
        --loeschvermerk)
            [[ $# -ge 2 && -f "$2" && -z "$VERMERK" ]] || fehler 2 "--loeschvermerk braucht genau eine Exportdatei"
            VERMERK="$2"; shift 2 ;;
        *) [[ -z "$DATEI" ]] || fehler 2 "$AUFRUF"; DATEI="$1"; shift ;;
    esac
done
[[ -n "$DATEI" ]] || fehler 2 "$AUFRUF"
[[ -f "$DATEI" ]] || fehler 2 "Datei nicht gefunden: $DATEI"
[[ -f "$SKRIPT" ]] || fehler 1 "Skript fehlt: $SKRIPT"
[[ -f "$KATALOG" ]] || fehler 1 "Version Catalog fehlt: $KATALOG"

# SA-03 (1.1.16): der Release-Fingerabdruck (E-98, öffentlich) ist das erwartete App-Zertifikat der Attestierung.
FINGERABDRUCK="$(grep -v '^[[:space:]]*#' "$REPO_DIR/tools/release-fingerprint.txt" 2>/dev/null \
    | tr -d ' \r' | grep -v '^$' | head -1 || true)"
[[ -z "$FINGERABDRUCK" ]] || ARGUMENTE=(--app-zertifikat "$FINGERABDRUCK" "${ARGUMENTE[@]}")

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
neueste() { ls -1 "$CACHE/$1" 2>/dev/null | sort -V | tail -1 || true; }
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

# Kotlin-Compiler + Laufzeit-Jars. Die Laufzeit-Abhängigkeiten (kotlin-reflect, kotlinx-coroutines-core-jvm)
# stehen mit ihrer Version im POM des gecachten kotlin-compiler-embeddable – dort wird gelesen, nichts ist
# fest verdrahtet. Fehlt das POM oder die genannte Version im Cache, nimmt das Skript die neueste gecachte
# Version desselben Artefakts. trove4j/annotations sind nur bei älteren Compilern nötig (optional).
KOTLIN_ARTEFAKTE=(kotlin-compiler-embeddable kotlin-scripting-compiler-embeddable
    kotlin-scripting-compiler-impl-embeddable kotlin-scripting-common kotlin-scripting-jvm kotlin-build-tools-api
    kotlin-stdlib kotlin-script-runtime kotlin-daemon-embeddable)

# Welche Kotlin-Version? Bevorzugt die des Catalogs, sonst die neueste gecachte, für die **alle** Jars vorhanden
# sind (ein Cache kann den Compiler in neuer, die Scripting-Jars nur in älterer Version enthalten).
vollstaendig() { # vollstaendig <version> – liegen alle Compiler-/Scripting-Jars in dieser Version vor?
    local a
    for a in "${KOTLIN_ARTEFAKTE[@]}"; do jar "org.jetbrains.kotlin/$a" "$1" >/dev/null || return 1; done
}
V=""
KATALOG_KOTLIN="$(katalogVersion kotlin)"
for kandidat in "$KATALOG_KOTLIN" $(ls -1 "$CACHE/org.jetbrains.kotlin/kotlin-compiler-embeddable" 2>/dev/null | sort -rV || true); do
    if [[ -n "$kandidat" ]] && vollstaendig "$kandidat"; then V="$kandidat"; break; fi
done
if [[ -z "$V" ]]; then
    fehler 1 "kein vollständiger Kotlin-Compiler im Gradle-Cache ($CACHE): gebraucht werden ${KOTLIN_ARTEFAKTE[*]} \
in derselben Version (Catalog: ${KATALOG_KOTLIN:-?}). Cache füllen: einmal einen Gradle-Build ausführen, der die \
Kotlin-Scripting-Artefakte lädt, oder kotlinc/kotlin im PATH installieren (dann: kotlin -cp <serialization-jars> \
tools/protokoll-pruefen.kts <datei>)."
fi
[[ "$V" == "$KATALOG_KOTLIN" ]] || echo "protokoll-pruefen: Hinweis: Kotlin $V aus dem Cache (Catalog: ${KATALOG_KOTLIN:-?})" >&2
POM="$(find "$CACHE/org.jetbrains.kotlin/kotlin-compiler-embeddable/$V" -name '*.pom' 2>/dev/null | head -1 || true)"

pomVersion() { # pomVersion <artifactId> – Version der Abhängigkeit aus dem POM, leer wenn nicht gefunden
    [[ -n "$POM" ]] || return 0
    awk -v a="$1" '
        /<artifactId>/ { gsub(/.*<artifactId>|<\/artifactId>.*/, ""); id = $0; next }
        /<version>/ && id == a { gsub(/.*<version>|<\/version>.*/, ""); print; exit }
    ' "$POM"
}
abhaengigkeit() { # abhaengigkeit <artifact-pfad> [bevorzugte-version] – Jar der Version, sonst POM, sonst neueste
    local pfad="$1" v j
    v="${2:-}"
    if [[ -z "$v" || ! -d "$CACHE/$pfad/$v" ]]; then v="$(pomVersion "${pfad##*/}")"; fi
    if [[ -z "$v" || ! -d "$CACHE/$pfad/$v" ]]; then v="$(neueste "$pfad")"; fi
    [[ -n "$v" ]] || fehler 1 "Abhängigkeit des Kotlin-Compilers nicht im Gradle-Cache: $pfad \
(POM: ${POM:-keines}) – Cache $CACHE; Gradle-Build ausführen, damit sie geladen wird"
    j="$(jar "$pfad" "$v")" || fehler 1 "kein Jar für $pfad:$v im Gradle-Cache"
    echo "$j"
}

JARS=()
for a in "${KOTLIN_ARTEFAKTE[@]}"; do
    JARS+=("$(jarOderFehler "org.jetbrains.kotlin/$a" "$V")")
done
JARS+=("$(abhaengigkeit org.jetbrains.kotlin/kotlin-reflect "$V")")
JARS+=("$(abhaengigkeit org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm)")
for opt in org.jetbrains.intellij.deps/trove4j org.jetbrains/annotations; do # nur ältere Compiler brauchen sie
    ov="$(neueste "$opt")"
    if [[ -n "$ov" ]] && oj="$(jar "$opt" "$ov")"; then JARS+=("$oj"); fi
done
CP="$(IFS=:; echo "${JARS[*]}")"

# Skript-Classpath: stdlib + script-runtime + serialization-json (gleiches JSON wie die App).
S="$(version serialization org.jetbrains.kotlinx/kotlinx-serialization-json-jvm)" \
    || fehler 1 "kein kotlinx-serialization-json-jvm im Gradle-Cache ($CACHE)"
SKRIPT_CP="$(jarOderFehler org.jetbrains.kotlin/kotlin-stdlib "$V")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlin/kotlin-script-runtime "$V")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlinx/kotlinx-serialization-core-jvm "$S")"
SKRIPT_CP="$SKRIPT_CP:$(jarOderFehler org.jetbrains.kotlinx/kotlinx-serialization-json-jvm "$S")"

# Nicht exec: Ein Skript, das (z. B. durch einen Compilerfehler oder einen unbemerkt endenden Lauf) gar keinen
# Befund ausgibt, darf nicht als „INTAKT“ (Exit 0) durchgehen – dann Werkzeugfehler (Exit 1).
set +e
AUS="$("$JAVA_BIN" -cp "$CP" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
    -script "$SKRIPT" -cp "$SKRIPT_CP" -- "${ARGUMENTE[@]}")"
RC=$?
set -e
[[ -z "$AUS" ]] || printf '%s\n' "$AUS"
LETZTE="$(printf '%s\n' "$AUS" | tail -1)"
case "$LETZTE" in
    INTAKT*|ABBRUCH*|BRUCH*|UNBELEGT*) exit "$RC" ;;
    *) fehler 1 "das Prüfskript lieferte keinen Befund (Exit $RC) – Compilerfehler? Aufruf mit stderr prüfen" ;;
esac
