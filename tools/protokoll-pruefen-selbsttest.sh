#!/usr/bin/env bash
# Selbsttest für tools/protokoll-pruefen.sh mit den synthetischen Fixtures unter tools/testdaten/protokoll/
# (erzeugt von erzeugen.py; Erwartung je Datei in erwartet.txt: Exit-Code und Befund-Anfang). Jeder Lauf bekommt die
# synthetische Testwurzel ausdrücklich per --wurzel (N13); echt-wurzel-fremd.zip endet bei einer anderen Wurzel.
# Aufruf: tools/protokoll-pruefen-selbsttest.sh        Exit 0 = alle wie erwartet, 1 = Abweichung/Werkzeugfehler
# Kein Gradle: das Prüfwerkzeug läuft über den gecachten Kotlin-Compiler (siehe protokoll-pruefen.sh).
set -uo pipefail

HIER="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
DATEN="$HIER/testdaten/protokoll"
ERWARTET="$DATEN/erwartet.txt"
[[ -f "$ERWARTET" ]] || { echo "selbsttest: $ERWARTET fehlt" >&2; exit 1; }

fehler=0
while read -r datei code befund; do
    [[ -z "$datei" || "$datei" == \#* ]] && continue
    aus="$("$HIER/protokoll-pruefen.sh" --wurzel "$DATEN/testwurzel.pem" "$DATEN/$datei" 2>/dev/null </dev/null)"
    ist=$?
    letzte="$(printf '%s\n' "$aus" | tail -1)"
    if [[ "$ist" -eq "$code" && "$letzte" == "$befund"* ]]; then
        echo "ok      $datei -> $ist $letzte"
    else
        echo "FEHLER  $datei: erwartet $code/$befund, erhalten $ist/$letzte" >&2
        fehler=1
    fi
done < "$ERWARTET"

# Ohne --wurzel gilt nur die gepinnte Google-Wurzel: derselbe echte Export ist dann UNBELEGT (Exit 5).
aus="$("$HIER/protokoll-pruefen.sh" "$DATEN/echt-intakt.zip" 2>/dev/null </dev/null)"
ist=$?
letzte="$(printf '%s\n' "$aus" | tail -1)"
if [[ "$ist" -eq 5 && "$letzte" == "UNBELEGT"*"Wurzel nicht gepinnt"* ]]; then
    echo "ok      echt-intakt.zip ohne --wurzel -> $ist $letzte"
else
    echo "FEHLER  echt-intakt.zip ohne --wurzel: erwartet 5/UNBELEGT (Wurzel nicht gepinnt), erhalten $ist/$letzte" >&2
    fehler=1
fi
exit "$fehler"
