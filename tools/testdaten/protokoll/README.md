# Testdaten für `tools/protokoll-pruefen.sh`

Synthetische Protokoll-Exporte im aktuellen Zeilenformat (E-45: `sig`, ECDSA) und im Alt-Format (`mac`, vor
0.9.3), korrekt SHA-256-verkettet wie `kern/protokoll/Kette.kt` – plus manipulierte Varianten. Die
`sig`-/`mac`-Werte der Dateien ohne `echt-` sind **Platzhalter** (keine gültigen Signaturen, keine echten
Nutzdaten): ohne `schluessel.json` prüft das PC-Werkzeug nur Laufnummern, Verkettung (SHA-256 über Rumpf +
Auth-Feld) und Kopf – und meldet seit **SA-02 (1.1.16)** dann nie INTAKT, sondern UNBELEGT (Exit 5): die Kette
lässt sich ohne Schlüssel neu rechnen.

**N13 Echtheit (`echt-*`, `gesperrt/`):** Exporte mit `schluessel.json`, Manifest und Export-Signatur und
**echten** ECDSA-Signaturen einer synthetischen Test-PKI (`erzeugen.py`, Schlüssel fest aus kleinen Zahlen
abgeleitet, nur für Tests): Leaf mit Attestierungs-Erweiterung (KeyDescription v200, TEE, RootOfTrust,
Patchlevel, `creationDateTime` 2026-10-13; seit SA-03 auch Zweck SIGN, Algorithmus EC, `origin` GENERATED und eine
echte `attestationApplicationId` mit Paket `de.ble1st.vigil` und dem Release-Fingerabdruck aus
`tools/release-fingerprint.txt`) ← kurzlebiges Zwischenzertifikat ← `testwurzel.pem`. Die Testwurzel
ist **nicht** gepinnt; der Selbsttest übergibt sie mit `--wurzel`. `daten/SchluesselbelegTest` liest
`echt-intakt.zip` mit der App-eigenen `Attestierungspruefung` (Gleichlauf Generator ↔ App).

| Datei | Inhalt | Erwartung |
|---|---|---|
| `intakt-sig.zip` | 5 Zeilen mit `sig`, Kopf n=5 | UNBELEGT, Exit 5 (SA-02) |
| `intakt-mac-alt.zip` | 5 Zeilen mit `mac` (Alt-Format) | UNBELEGT, Exit 5 |
| `migration-mit-archiv.zip` | neue Kette (`sig`) beginnt mit Schlüsselwechsel-Vermerk, Archiv (`mac`) liegt bei | UNBELEGT, Exit 5 (Archiv-Hinweise) |
| `geloescht-neue-kette.zip` | neue Kette nach „Protokoll löschen“ beginnt mit dem Löschvermerk (Feature-Test 4, 1.1.4) | UNBELEGT, Exit 5 (Hinweis „Löschvermerk in Zeile n=1“) |
| `geloescht-nach-export.zip` | Löschvermerk mit dem Anker des letzten Exports (N-B1, 1.1.5): gelöschte Kette = `intakt-sig.zip` + dessen Exportzeile (#6) | UNBELEGT, Exit 5; mit `--loeschvermerk` passt `intakt-sig.zip` („danach nur sein eigener Exportvermerk“) |
| `geloescht-luecke.zip` | wie oben, nach der Exportzeile noch 3 Zeilen | UNBELEGT, Exit 5; `intakt-sig.zip` dagegen: „Lücke … 3 weitere Zeilen“ |
| `vor-loeschen-frueh.zip` | älterer Export derselben Kette (Zeilen 1–3) | UNBELEGT, Exit 5; gegen `geloescht-nach-export.zip`: „nicht prüfbar … 3 Zeilen“; `intakt-mac-alt.zip` (andere Kette, n=5) dagegen: „passt NICHT“ |
| `gekuerzt-mit-vermerk.zip` | Kürzung mit verkettetem Vermerk | UNBELEGT, Exit 5 |
| `gekuerzt-neubeginn-weiter.zip` | nach „Protokoll löschen“ gekürzt, Löschvermerk vor dem Kürzungsvermerk weitergetragen (SA-06) | UNBELEGT, Exit 5; Hinweis „Löschvermerk in Zeile n=6 (bei einer Kürzung weitergetragen)“ |
| `gemischt-sig-mac.zip` | Zeilen 1–3 `sig`, 4–5 `mac`, Hashes und Kopf neu (SA-02) | BRUCH, Exit 4 |
| `ohne-kopf.jsonl` | reine JSONL, Dateiende unbestätigt | ABBRUCH, Exit 3 |
| `unvollstaendig-letzte-zeile.zip` | letzte Zeile abgeschnitten, Kopf = Zeile davor | ABBRUCH, Exit 3 |
| `gekuerzt-ende.zip` | letzte Zeile fehlt, Kopf kennt sie | BRUCH, Exit 4 |
| `manipuliert-zeile.zip` | Inhalt von Zeile 3 verändert | BRUCH, Exit 4 |
| `manipuliert-sig.zip` | `sig` von Zeile 3 ausgetauscht | BRUCH, Exit 4 |
| `beide-auth-felder.zip` | Zeile mit `sig` **und** `mac` | BRUCH, Exit 4 |
| `anfang-fehlt.zip` | Anfang gekürzt ohne Vermerk | BRUCH, Exit 4 |
| `echt-intakt.zip` | Signaturen, Manifest, Kette bis zur Testwurzel | INTAKT, Exit 0 (ohne `--wurzel`: UNBELEGT, Exit 5) |
| `echt-bootloader-offen.zip` | wie oben, `deviceLocked=false`, Unverified | INTAKT, Exit 0 (nur Bericht) |
| `echt-manipuliert-sig.zip` | Inhalt Zeile 3 umgeschrieben, Hashes/Kopf neu gerechnet | BRUCH, Exit 4 (sig) |
| `echt-manifest-veraendert.zip` | Lagebericht nach dem Manifest verändert | BRUCH, Exit 4 |
| `echt-ohne-manifest.zip` | Ende gekürzt, Kopf neu, Manifest und Export-Signatur entfernt, `schluessel.json` bleibt (SA-02) | BRUCH, Exit 4 |
| `echt-fremder-schluessel.zip` | Zeilen + `schluessel.json` von fremdem Schlüssel, echte Kette | UNBELEGT, Exit 5 |
| `echt-abgelaufen.zip` | Zwischenzertifikat zum Erzeugungszeitpunkt abgelaufen | UNBELEGT, Exit 5 |
| `echt-wurzel-fremd.zip` | Kette endet bei einer nicht gepinnten Wurzel | UNBELEGT, Exit 5 |
| `echt-software.zip` | `attestationSecurityLevel` Software | UNBELEGT, Exit 5 |
| `gesperrt/echt-gesperrt.zip` | `attestation-status.json` daneben sperrt das Zwischenzertifikat | UNBELEGT, Exit 5 |
| `echt-fremde-app.zip` | Attestierung nennt das Paket `com.example.fremd` (SA-03) | UNBELEGT, Exit 5 |
| `echt-app-signatur-fremd.zip` | richtiges Paket, anderes App-Zertifikat (SA-03) | UNBELEGT, Exit 5 |
| `echt-importiert.zip` | Schlüssel importiert (`origin` 2) (SA-03) | UNBELEGT, Exit 5 |
| `echt-kette-verlaengert.zip` | der echte attestierte Schlüssel stellt ein Leaf für den Angreifer-Schlüssel aus (SA-03) | UNBELEGT, Exit 5 |

Prüfen:

```bash
tools/protokoll-pruefen-selbsttest.sh                       # alle Fixtures gegen erwartet.txt
tools/protokoll-pruefen.sh tools/testdaten/protokoll/manipuliert-zeile.zip
tools/protokoll-pruefen.sh --loeschvermerk tools/testdaten/protokoll/geloescht-nach-export.zip \
    tools/testdaten/protokoll/intakt-sig.zip                # Abgleich mit dem Löschvermerk (N-B1, 1.1.5)
python3 tools/testdaten/protokoll/erzeugen.py               # Fixtures neu erzeugen (deterministisch, braucht
                                                            # das Python-Paket cryptography >= 44)
```

Das Werkzeug braucht Java und den Gradle-Cache (`~/.gradle/caches`) mit den Kotlin-Compiler-Jars; es startet
**kein** Gradle. Fehlt der Cache, meldet es das mit Exit 1.
