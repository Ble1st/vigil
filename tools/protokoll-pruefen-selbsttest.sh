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

# N-B1 (Feature-Test 5, 1.1.5): Abgleich früherer Exporte mit dem Löschvermerk (--loeschvermerk) – je Zeile der
# geprüfte Export, der Export mit dem Vermerk und der erwartete Anfang des Hinweises (gleiche Regel wie
# `Exportpruefung.vorkette`, Gleichlauf: kern `ExportpruefungTest`). Befund und Exit-Code bleiben die des geprüften
# Exports – seit SA-02 (1.1.16) UNBELEGT/5, denn die Platzhalter-Fixtures tragen kein schluessel.json.
while IFS='|' read -r datei bezug hinweis; do
    aus="$("$HIER/protokoll-pruefen.sh" --loeschvermerk "$DATEN/$bezug" "$DATEN/$datei" 2>/dev/null </dev/null)"
    ist=$?
    zeile="$(printf '%s\n' "$aus" | grep '^Abgleich mit dem Löschvermerk' | sed 's/^[^:]*: //')"
    if [[ "$ist" -eq 5 && "$zeile" == "$hinweis"* ]]; then
        echo "ok      $datei ~ $bezug -> $zeile"
    else
        echo "FEHLER  $datei ~ $bezug: erwartet 5/$hinweis, erhalten $ist/$zeile" >&2
        fehler=1
    fi
done <<'LISTE'
intakt-sig.zip|geloescht-nach-export.zip|passt – bis Laufnummer 5, vollständig bis zur Löschung (danach nur sein eigener Exportvermerk)
intakt-sig.zip|geloescht-neue-kette.zip|passt – bis Laufnummer 5, vollständig bis zur Löschung (Ende der Kette)
intakt-sig.zip|geloescht-luecke.zip|Lücke – bis Laufnummer 5 passt zum Löschvermerk, danach fehlen 3 weitere Zeilen
vor-loeschen-frueh.zip|geloescht-nach-export.zip|nicht prüfbar – bis Laufnummer 3, bis zur Löschung folgten 3 Zeilen
intakt-mac-alt.zip|geloescht-nach-export.zip|passt NICHT – bis Laufnummer 5
geloescht-nach-export.zip|geloescht-nach-export.zip|dieser Export enthält selbst den Löschvermerk
intakt-sig.zip|intakt-mac-alt.zip|kein Löschvermerk in der Kette
intakt-sig.zip|gekuerzt-neubeginn-weiter.zip|passt – bis Laufnummer 5, vollständig bis zur Löschung (Ende der Kette)
LISTE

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
# SA-03 (1.1.16): Gerätebindung – die Schlüssel-ID von echt-intakt.zip passt (INTAKT), eine andere ID nicht (UNBELEGT).
ID="$(python3 -I -c 'import zipfile,json,sys; print(json.loads(zipfile.ZipFile(sys.argv[1]).read("schluessel.json"))["id"])' \
    "$DATEN/echt-intakt.zip" 2>/dev/null)"
for fall in "$ID|0|INTAKT" "$(printf '%064d' 0)|5|UNBELEGT"; do
    IFS='|' read -r id code befund <<<"$fall"
    aus="$("$HIER/protokoll-pruefen.sh" --wurzel "$DATEN/testwurzel.pem" --geraeteschluessel "$id" \
        "$DATEN/echt-intakt.zip" 2>/dev/null </dev/null)"
    ist=$?
    letzte="$(printf '%s\n' "$aus" | tail -1)"
    if [[ -n "$ID" && "$ist" -eq "$code" && "$letzte" == "$befund"* ]]; then
        echo "ok      echt-intakt.zip --geraeteschluessel ${id:0:8}… -> $ist $letzte"
    else
        echo "FEHLER  echt-intakt.zip --geraeteschluessel ${id:0:8}…: erwartet $code/$befund, erhalten $ist/$letzte" >&2
        fehler=1
    fi
done

# SA-06 (1.1.16): der bei einer Kürzung weitergetragene Löschvermerk wird gemeldet.
aus="$("$HIER/protokoll-pruefen.sh" "$DATEN/gekuerzt-neubeginn-weiter.zip" 2>/dev/null </dev/null)"
if printf '%s\n' "$aus" | grep -q '^Löschvermerk in Zeile n=6 (bei einer Kürzung weitergetragen)'; then
    echo "ok      gekuerzt-neubeginn-weiter.zip -> Löschvermerk weitergetragen gemeldet"
else
    echo "FEHLER  gekuerzt-neubeginn-weiter.zip: kein Hinweis auf den weitergetragenen Löschvermerk" >&2
    fehler=1
fi
exit "$fehler"
