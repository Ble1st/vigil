# Testdaten für `tools/protokoll-pruefen.sh`

Synthetische Protokoll-Exporte im aktuellen Zeilenformat (E-45: `sig`, ECDSA) und im Alt-Format (`mac`, vor
0.9.3), korrekt SHA-256-verkettet wie `kern/protokoll/Kette.kt` – plus manipulierte Varianten. Die
`sig`-/`mac`-Werte sind **Platzhalter** (keine gültigen Signaturen, keine Schlüssel, keine echten Nutzdaten):
das PC-Werkzeug prüft ohnehin nur Laufnummern, Verkettung (SHA-256 über Rumpf + Auth-Feld) und Kopf; die
Signaturprüfung bleibt am Gerät.

| Datei | Inhalt | Erwartung |
|---|---|---|
| `intakt-sig.zip` | 5 Zeilen mit `sig`, Kopf n=5 | INTAKT, Exit 0 |
| `intakt-mac-alt.zip` | 5 Zeilen mit `mac` (Alt-Format) | INTAKT, Exit 0 |
| `migration-mit-archiv.zip` | neue Kette (`sig`) beginnt mit Schlüsselwechsel-Vermerk, Archiv (`mac`) liegt bei | INTAKT, Exit 0 (Archiv-Hinweise) |
| `gekuerzt-mit-vermerk.zip` | Kürzung mit verkettetem Vermerk | INTAKT, Exit 0 |
| `ohne-kopf.jsonl` | reine JSONL, Dateiende unbestätigt | ABBRUCH, Exit 3 |
| `unvollstaendig-letzte-zeile.zip` | letzte Zeile abgeschnitten, Kopf = Zeile davor | ABBRUCH, Exit 3 |
| `gekuerzt-ende.zip` | letzte Zeile fehlt, Kopf kennt sie | BRUCH, Exit 4 |
| `manipuliert-zeile.zip` | Inhalt von Zeile 3 verändert | BRUCH, Exit 4 |
| `manipuliert-sig.zip` | `sig` von Zeile 3 ausgetauscht | BRUCH, Exit 4 |
| `beide-auth-felder.zip` | Zeile mit `sig` **und** `mac` | BRUCH, Exit 4 |
| `anfang-fehlt.zip` | Anfang gekürzt ohne Vermerk | BRUCH, Exit 4 |

Prüfen:

```bash
tools/protokoll-pruefen-selbsttest.sh                       # alle Fixtures gegen erwartet.txt
tools/protokoll-pruefen.sh tools/testdaten/protokoll/manipuliert-zeile.zip
python3 tools/testdaten/protokoll/erzeugen.py               # Fixtures neu erzeugen (deterministisch)
```

Das Werkzeug braucht Java und den Gradle-Cache (`~/.gradle/caches`) mit den Kotlin-Compiler-Jars; es startet
**kein** Gradle. Fehlt der Cache, meldet es das mit Exit 1.
