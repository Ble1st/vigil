# Stand Vigil

**Stand:** 08.10.2026 · Version 0.2.0 (versionCode 2) · Meilenstein **M2 Daten und Gerät, Durchlauf 1 von 2**
(`:daten`: Protokolldatei mit fsync, Keystore-Schlüssel, Zustandsdateien, Migration, Startroutine; E-32…E-35).
M1 abgeschlossen (Rauchtest V-M1-01), M0 am Emulator grün (`docs/GERAETETEST-VIGIL-M0-2026-10-07.md`).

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

### M1 Durchlauf 3 (`:kern`, `:testing`, `:pruefung-architektur`)

- Entscheidungen E-27…E-31 im Plan (Supervisor). E-27: `Auftrag.Uebernahme` (Ist als Soll, nur bei leerem Soll,
  Prüfung wie Abgleich, keine Gerätewirkung), danach `Soll.einfuehrungOffen` bis PIN, Codes und Export. E-31:
  `FrischePin` gibt bei fremdem Dienst nur ein an den Auftrag gebundenes Einmal-Token mit genau dem Umfang aus.
- Neue Pakete: `ereignis` (30 Ereignisarten, Entprellung 60 s, Flutschutz 10 je Art und Stunde, Wächterbefund
  Ausfall/Zustand, Pipeline über Port `Strang`), `reaktion` (10 Aktionen ohne Löschen, Reaktionstabelle mit 30 Zeilen,
  Neustartregel, Reaktionen über den Änderungspfad mit Herkunft REAKTION; Tabelle einstellbar nur über
  `Auftrag.Reaktionswahl`, E-13), `protokoll` (Kettenzeile mit Laufnummer, SHA-256-Vorgänger, HMAC über Port,
  Kettenkopf, Kettenprüfung INTAKT/ABBRUCH/BRUCH/nicht prüfbar, Kürzung mit Vermerk, `Protokollschreiber`,
  fsync-Vertrag im Port `ProtokollDatei`), `bericht` (Wochenbericht), `selbsttest` (21 Goldfälle, alle 19 Codes,
  Katalog↔Maßnahmen-Abgleich; der Änderungspfad verweigert ohne bestandenen Selbsttest jede Verschärfung am Gerät).
- Vektoren: Warden 148 Fälle, 123 anwendbar und grün, 25 begründet ausgeschlossen; **38 eigene Vigil-Vektoren** in
  6 Dateien (`kern/src/test/resources/vektoren-vigil/`, Funktionen GATE/PFAD/REAKTION), alle grün.
- 41 Eigenschaftstests (P1–P14, PR1–PR5, PF1–PF13, PE1–PE7) je 2 000 Fälle; 328 Tests in `:kern`, 19 Konsist-Tests
  (1 vorbereitet und abgeschaltet: Erzeuger je Ereignisart ab M4), 13 Android-Unit-Tests; `:kern/src/main` 4 112 Zeilen.

### M2 Durchlauf 1 (`:daten`, E-34-Port in `:kern`, Debug-Empfänger)

- Entscheidungen E-32…E-35 im Plan (Supervisor): Aktionsmenge (10) und Neustart-Verbot bestätigt, Kiosk-Reaktion
  streng/fail-closed, Flutschutz/Entprellung bestätigt und **persistent** (E-34), `Unpruefbar` = Ausfall WARNUNG
  (E-35).
- `:daten/protokoll`: `JsonlProtokollDatei` (Port `ProtokollDatei`: `filesDir/protokoll/protokoll.jsonl` + `kopf.json`;
  Zeile + `fsync` vor dem atomaren Kopf; unvollständiges Ende ergänzen bzw. abschneiden; `ersetzen` atomar; eigene
  Obergrenze 4 MiB), `DatenProtokoll` (Ports `Protokoll`/`Protokollbuch`, Regelkürzung ab 2 100 auf 2 000 Zeilen,
  **E-29:** Kürzung vor der Verweigerung mit Reserve für den Vermerk), `DatenStart.pruefen()` (prüfen vor jeder
  Bereinigung; Abbruch ⇒ Ende bereinigen, Kopf nachziehen, Zustandszeile ins Protokoll; Bruch ⇒ `PROTOKOLL_BRUCH`,
  Datei unberührt; nicht prüfbar ⇒ Ausfall, E-35).
- `:daten/schluessel`: AndroidKeyStore `vigil_protokoll_mac` (HMAC, ohne Nutzer-Auth, ohne „nur entsperrt“) und
  `vigil_pin_pfeffer` (HMAC, ohne Nutzer-Auth, „nur entsperrt“ bei sicherer Displaysperre wie Warden v3); StrongBox
  nur versucht, Rückfall TEE; Selbsttest je erzeugtem Schlüssel; **neu erzeugt nur ohne abhängige Daten** (Protokoll
  leer bzw. keine PIN/Codes) – sonst `null` ⇒ „nicht prüfbar“, keine PIN (E-28). `SicherZufall`.
- `:daten/speicher`: eigene atomare JSON-Dateien (Temp + `fsync` + `rename` + Verzeichnis-`fsync`) mit Schemafeld
  `v` und Migration (M0→M2 leer) statt DataStore (Begründung in `JsonSpeicher.kt`): `DateiSollSpeicher` (inkl.
  `einfuehrungOffen`, fail-closed), `DateiReaktionsSpeicher`, `DateiNeustartMerker` (DE-Speicher), `PinSpeicher`
  (`v1|…`, verbrauchte Codes, „beschädigt“ ≠ „leer“), `BremseSpeicher` (unlesbar ⇒ volle gedeckelte Sperre),
  `FlutschutzSpeicher` (E-34, mit `BOOT_COUNT`), `Hochwassermarke`, `Besitzlisten` (für M5). `Daten`/`DatenOrte`
  bauen alles (Verdrahtung in `VigilApp` folgt in Dl. 2).
- `:kern/ereignis`: Port `Ereignisstandspeicher` + `Ereignisstand`; `Ereignisse` lädt/sichert den Stand (E-34).
- `app/src/debug`: `ProtokollDebugReceiver` (nur Debug, `DUMP`-geschützt) für V-M2-01.
- Tests: 34 neue Android-Unit-Tests in `:daten` (Dateien im Temp-Ordner, 1 Robolectric), Eigenschaften **PD1**
  (beliebige Folge von Anhängen/Kürzen/Neustarts ⇒ INTAKT) und **PD2** (Abschneiden an beliebiger Byte-Position ⇒
  ABBRUCH oder INTAKT, nie BRUCH) je 500 Fälle auf echten Dateien; 3 neue `:kern`-Tests (E-34); Konsist +1
  (`:daten` ohne `:geraet`/`:waechter`/`:laufzeit`/`:ui`). `:daten/src/main` 1 090 Zeilen.

## Offen

1. Sonnet-Emulatortest V-M2-01 (Kette nach `emu kill` = Abbruch statt Bruch, echter Keystore) mit dem
   Debug-Empfänger.
2. M2 Durchlauf 2: `:geraet` (`DpmGeraet`, `Massnahmen` Kern + Experte, `FaktenSammler`, Rücklesen inkl. DHCP,
   `Geraetezustand` mit `BOOT_COUNT`), Verdrahtung `VigilApp` (`Daten`, `DatenStart.pruefen()` beim Start,
   `Aenderungen` mit `Pfadumgebung`, `Ereignisse` mit `FlutschutzSpeicher`), Debug-Knopf Änderungspfad,
   V-M2-02/03, versionCode 3.
3. Konsist-Regel 4, Teil „Produktionserzeuger“ je Ereignisart (abgeschaltet bis M4); `PROTOKOLL_BRUCH` hat mit
   `DatenStart` den ersten Erzeuger.
4. PBKDF2-Iterationen am Core-M6 messen (M2 Dl. 2 oder M3).

## Nächste Schritte

- Sonnet-Emulatortest V-M2-01 (Debug-Empfänger), danach M2 Durchlauf 2 (Opus): `:geraet` und Verdrahtung.
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
