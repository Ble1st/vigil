# Stand Vigil

**Stand:** 08.10.2026 · Version 0.2.0 (versionCode 2) · Meilenstein **M1 Kern umgesetzt (Durchlauf 3 von 3)**
(Ereignis-Pipeline, Reaktionstabelle, Protokollkette, Wochenbericht, Selbsttest, E-27…E-31). Offen für M1 nur der
Sonnet-Rauchtest V-M1-01. M0 am Emulator grün (`docs/GERAETETEST-VIGIL-M0-2026-10-07.md`).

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

## Offen

1. Sonnet-Rauchtest V-M1-01 (App unverändert lauffähig) – Abschluss von M1.
2. Konsist-Regel 4, Teil „Produktionserzeuger“ je Ereignisart und je `Herkunft`/`Pruefregel` – Erzeuger entstehen in
   M2–M5 (Regel für Ereignisarten liegt abgeschaltet bereit).

## Was M2 braucht (aus M1)

- `:daten`: `ProtokollDatei` (Zeile + `FileChannel.force(true)`, dann Kopf mit fsync; unvollständiges Ende vor dem
  Anhängen abschneiden; `ersetzen` atomar), `ProtokollSchluessel` (Keystore `vigil_protokoll_mac`), `Pfeffer`,
  `Zufall`, `SollSpeicher` (mit `einfuehrungOffen`), `ReaktionsSpeicher` (Belegung), `NeustartMerker`; Kürzung vor
  einer Verweigerung wegen vollem Speicher (E-29); Kopf beim Start nachziehen.
- `:geraet`: `Geraet`/`Massnahmen` (DpmGeraet), `FaktenQuelle`, `Geraetezustand` (AFU, Anruf, BOOT_COUNT),
  `Reaktionsgeraet` (Sperren, Neustart mit Anruf-Fehler, Funk, Kiosk, Pakete, Rechte).
- Verdrahtung in `VigilApp`: `Aenderungen(…, Pfadumgebung(ReaktionsSpeicher, SelbsttestStand))`, Selbsttest beim
  Start (bis dahin fail-closed), `Protokollschreiber` als `Protokoll`/`Protokollbuch`.

## Nächste Schritte

- Sonnet-Rauchtest V-M1-01, danach M2 (Opus).
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
