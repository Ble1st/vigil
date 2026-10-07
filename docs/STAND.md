# Stand Vigil

**Stand:** 08.10.2026 · Version 0.1.0 (versionCode 1) · Meilenstein **M1 Kern, Durchlauf 2 von 3 umgesetzt**
(Plan, der eine Änderungspfad, FrischePin, PIN-Hash, Codes, PinBremse; E-22…E-26). M0 am Emulator grün
(`docs/GERAETETEST-VIGIL-M0-2026-10-07.md`).

## Erledigt

### M0 (Gerüst)

- 10 Module, `build-logic/` (6 Plugins), `pruefeModulgraph`, Konsist-Grundregeln, `:design` (Wald), `:ui`
  (Platzhalter), `device_admin.xml` ohne `wipe-data`, `VigilAdminService`-Hülle, Startsymbol, AVD `vigil-api35`,
  Snapshot `vigil-do-basis`.

### M1 Durchlauf 1 (`:kern`, `:testing`)

- Pakete `modell`, `katalog`, `profil`, `pruefstelle`, `ports` (1 191 Zeilen `main`).
- Katalog 48 IDs: 26 Kern, 7 Zusatz Unterwegs, 15 Experte (≤ 20).
- Prüfstelle L1–L11 als reine Funktionen, 20 Codes (19 laut Plan-Tabelle + `FAKTEN_UNLESBAR`).
- Warden-Vektoren eingefroren unter `kern/src/test/resources/vektoren/` (Herkunft und SHA-256 in der README dort):
  148 Fälle, 124 anwendbar und grün, 24 begründet ausgeschlossen (10 Import, 4 `password_quality`, 1 zulässige
  fremde Kiosk-App, 9 JSON-Schema der JNI-Grenze); alle 20 Codes getroffen.
- 20 Eigenschaften (P1–P15 Prüfstelle, PR1–PR5 Profile) mit kotest-property, je 2 000 Fälle, fester Startwert.
- 186 Tests in `:kern`, 12 Konsist-Regeln; Pflicht-Build grün.
- `tools/emulator.sh provisionieren` (Device Owner mit Wiederholung, Befund 1 M0).

### M1 Durchlauf 2 (`:kern`, `:testing`, `:pruefung-architektur`)

- Entscheidungen E-22…E-26 im Plan (Supervisor): L9 und Aktion `LOESCHEN` gestrichen ⇒ **19 Codes**; Kachel nur
  verschärfen; Anfrageart `ABGLEICH` nur fail-closed; kein Einfrieren; Funk-Auto-Aus als Automatik-Einstellung.
- Neue Pakete `plan` (Planung: Auftrag → Schritte, Reihenfolge Lockerungen → neutrale → aussperr-relevante
  Verschärfungen), `aenderung` (der eine Pfad `Aenderungen.ausfuehren(auftrag, freigabe, fakten)`), `sicherheit`
  (FrischePin, PinHash/PinVerfahren, Wiederherstellungscodes, PinBremse); Ports `Geraet`, `SollSpeicher`,
  `Protokoll`, `Uhr`, `Pfeffer`, `Zufall`; Modell `Auftrag`, `Freigabe`, `Soll`, `Protokollzeile` (serialisierbar).
- PIN-Hash: PBKDF2-HMAC-SHA256, 120 000 Iterationen, Salz 16 Byte, 256 Bit, Keystore-Pfeffer als Port (wie Warden v3;
  Anhebung nach Messung am Core-M6 in M2, ohne Formatwechsel).
- Warden-Vektoren: 148 Fälle, 123 anwendbar und grün, 25 begründet ausgeschlossen (+1 L9-Löschfall); alle 19 Codes.
- 33 Eigenschaftstests (P1–P14, PR1–PR5, PF1–PF13), je 2 000 Fälle; 243 Tests in `:kern`, 16 Konsist-Tests
  (neu: „setzen nur im Änderungspfad“ mit Positivliste, „kein Modell kennt Löschen“); `:kern/src/main` 2 337 Zeilen.

## Offen in M1 (Durchlauf 3)

1. `ereignis` (Pipeline-Gerüst, 30 Ereignisarten §5.5), `reaktion` (Tabelle ohne `LOESCHEN`), `protokoll`
   (Zeilenformat mit Laufnummer/Kette/MAC, Kettenprüfung), `bericht`, Prüfstellen-Selbsttest; eigene Vigil-Vektoren
   (`format: vigil-testvektoren`), u. a. für `Anfrage.Abgleich`.
2. Konsist-Regel 4 vollständig (jede `Pruefregel`/`Herkunft` mit Produktionserzeuger – Erzeuger entstehen ab M2–M4).
3. Danach Sonnet-Rauchtest V-M1-01 (App unverändert lauffähig).

## Nächste Schritte

- M1 Durchlauf 3 (Opus): Punkte 1–2 oben.
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
