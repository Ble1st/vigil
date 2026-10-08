# Stand Vigil

**Stand:** 08.10.2026 · Version 0.3.0 (versionCode 3) · Meilenstein **M2 Daten und Gerät, Durchlauf 2 von 2**
(`:geraet`: Maßnahmen-Tabelle 48/48, `DpmGeraet`, `FaktenSammler`; Verdrahtung `VigilApplication`/`Dienste`;
Debug-Knopf Änderungspfad; E-36…E-39). Offen für M2: Sonnet-Emulatortest V-M2-01…03 (Befehle unten).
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

### M2 Durchlauf 2 (`:geraet`, Verdrahtung, Debug-Knopf)

- Entscheidungen E-36…E-39 im Plan (Supervisor): Nutzer-Authentifizierung nur für den Biometrie-Schlüssel (M3),
  Pfeffer „nur entsperrt“ bei sicherer Displaysperre; Kettenbefund `Abbruch` = Wächterbefund ZUSTAND (keine
  Meldung, keine Ereignisart); Ausweg „neuer Protokollschlüssel“ erst M6; DataStore aus dem Version Catalog.
- `:geraet` (neu, 1 100 Zeilen `main`): `DpmZugriff`/`AndroidDpmZugriff` (dünne Hülle, Admin
  `de.ble1st.vigil/.VigilDeviceAdminReceiver`, **einzige SDK-Weiche**: automatische Zeit ab API 36),
  `Massnahmentabelle` (**48/48**: 17 Restriktionen, 4 Keyguard-Bits, 18 DPM-Methoden, 9 App-Logik über den
  Gerätemerker; `setzen` nur Systemaufruf, Rücklesen frisch, unlesbar ⇒ `null`), `DpmGeraet` (Port `Geraet`,
  ohne Device Owner fail-closed, nie Hauptfaden), `FaktenSammler` + `Systemlage` (alle `Fakten`, unlesbar ⇒
  `null`; PIN/Codes/Uhr-Marke über Port `Eigenquelle`), `AndroidGeraetezustand` (AFU, Anruf über
  `AudioManager.mode`, `BOOT_COUNT`, Konten, USB abschaltbar, Selbstupdate-Sessions), `Neustart` (einziger Weg,
  Anruf-Regel), `SperrenJetzt`, `Pakete` (`setPackagesSuspended`), `DpmReaktionsgeraet`.
- **DHCP-Rücklesen** (`dhcp_hostname`, API 35): nach dem Rückruf von `querySendDhcpHostnameRestriction`, höchstens
  2 s, nie auf dem Hauptfaden; ohne Antwort `null` = ungeprüft (Schritt `UNLESBAR`, Soll bleibt offen, Abgleich
  versucht es erneut). Kein Merker als Ersatz.
- `:daten`: `Merkerliste` (`zustand/geraetemerker.json`) für App-Logik-IDs und `auto_time` (API 35).
- `:laufzeit`: `EinStrang` (ein Faden „VigilStrang“, FIFO), `LogMelder` (Übergang bis M4: nur Logcat).
- `:app`: `VigilApplication` + `Dienste` (Verdrahtung von Hand, kein DI-Framework): `Daten`,
  `Massnahmentabelle`, `DpmGeraet`, `FaktenSammler`, `FrischePin`, `Aenderungen` mit `Pfadumgebung`,
  `Reaktionen`, `Ereignisse` mit `FlutschutzSpeicher`. **Start** auf dem Strang: `DatenStart.pruefen()`
  (Ereignis/Ausfall in die Pipeline), dann Prüfstellen-Selbsttest (Zeile `SELBSTTEST`); bis er bestanden ist,
  verweigert der Pfad jede Verschärfung am Gerät.
- `app/src/debug`: `AenderungDebugReceiver` (Debug-Knopf, Befehle unten); `ProtokollDebugReceiver` nutzt jetzt die
  `Daten` der App (eine Instanz je Prozess).
- Konsist +3: Systemsetter nur in `:geraet` (Regel 1), genau eine SDK-Weiche nur in `:geraet` und nur `>= 36`
  (Regel 7), `FrischePin.bestaetigt()` nie in `src/main`; `DpmGeraet` in der setzen-Positivliste.
- Tests: 24 neue in `:geraet` (Tabelle vollständig, Selbsttest besteht mit echter Tabelle, Richtung je ID,
  Keyguard-Bits überschneidungsfrei, DHCP, Eingabeliste, Hardware, Merker, Änderungspfad mit echter Tabelle,
  Robolectric-Hüllen), 1 in `:daten`, 1 Verdrahtungstest in `:app` (Robolectric: Start, Selbsttest, ohne Device
  Owner fail-closed); gesamt 404 Unit-Tests + 23 Konsist-Tests (1 abgeschaltet).

## Debug-Befehle für den Emulatortest (nur Debug-Build)

Alle Befehle: `adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.AenderungDebugReceiver --es befehl …`
(der Empfänger ist mit `android.permission.DUMP` geschützt, das hat nur die adb-Shell). Ausgabe:
`adb -s emulator-5556 logcat -d -s VigilDebug:I Vigil:I` (Zeilen beginnen mit dem Befehl, Ergebnis mit Urteil-Codes:
`AUSGEFUEHRT sollBestaetigt=… schritte=[<id> an|aus <GESETZT|ABWEICHUNG|UNLESBAR|…> ist=…]`, `VERWEIGERT codes=[…]`,
`BRAUCHT_FRISCHE_PIN ids=[…]`, `BRAUCHT_BESTAETIGUNG codes=[…]`, `ABGEBROCHEN grund=…`).

| Befehl | Extras | Wirkung |
|---|---|---|
| `setzen` | `--es id <katalogId> --ez ziel true\|false`, optional `--es herkunft OBERFLAECHE\|KACHEL\|REAKTION`, `--ez bestaetigen true`, `--es unlesbar alle\|<feld>` | Einzel-ID über den Änderungspfad (Standard OBERFLAECHE). Verlangt der Pfad einen frischen Nachweis, simuliert der Empfänger die PIN (Zeile `versuch=2`). `bestaetigen` bestätigt eine Prüfstellen-Rückfrage (Wort automatisch). `unlesbar` macht Fakten nur für diesen Auftrag unlesbar: `alle` oder `systemImes`, `aktiveIme`, `imeAllowlist`, `displaysperre`, `codesUebrig`, `pinSpeicherLesbar`, `notfallPakete`, `mobileDatenAn`, `komplexitaetNeueSperre`. Danach immer eine `ruecklesen`-Zeile. |
| `ruecklesen` | `--es id <katalogId>` | `ist` (vom Gerät), `unterstuetzt`, `imSoll`, `offen`, `deviceOwner` |
| `fakten` | optional `--es unlesbar …` | alle Fakten der Prüfstelle (`fakten: Fakten(…)`) und `zustand: deviceOwner=… afu=… anrufAktiv=… boot=… konten=… usbAbschaltbar=… selbstupdateSessions=… selbsttest=…` |
| `selbsttest` | – | Prüfstellen-Selbsttest erneut, Zeile `SELBSTTEST` ins Protokoll |
| `abgleich` | – | Soll-Abgleich (Herkunft ABGLEICH, nur verschärfend) für alle Soll-IDs |

**Nie am Emulator setzen** (sperren adb, Installation oder Netz aus): `debugging`, `usb_data_signaling`,
`install_apps`, `uninstall_apps`, `apps_control`, `self_protection`, `wifi_state`, `private_dns_enforced`,
`location_enforce`, `required_password_complexity`, `factory_reset`/`safe_boot` (Trio).
Ungefährlich: `usb_file_transfer`, `camera_dpm`, `keyguard_disable_secure_camera`, `nearby_streaming`,
`bluetooth_sharing`, `content_suggestions`, `dhcp_hostname`, `forensik_schutz` (App-Logik).

**V-M2-01 – Kette nach `emu kill` = Abbruch statt Bruch** (`ProtokollDebugReceiver`, wie Dl. 1): `--es befehl
anhaengen --ei anzahl 2000 --ei pause_ms 5` an `de.ble1st.vigil/.debug.ProtokollDebugReceiver`, währenddessen
`adb -s emulator-5556 emu kill`, Emulator neu starten. **Neu seit Dl. 2:** Beim Prozessstart prüft die App selbst
(`Vigil: Protokoll beim Start: Abbruch(…) → Intakt(…)`); danach `--es befehl pruefen` ⇒ `befund=Intakt`, und die
Zustandszeile „Schreiben unterbrochen“ steht im Protokoll. Erwartung nie `Bruch`.

**V-M2-02 – Restriktion setzen/rücklesen:**
1. `--es befehl fakten` ⇒ `deviceOwner=true … selbsttest=true`.
2. `--es befehl setzen --es id usb_file_transfer --ez ziel true` ⇒ `versuch=1: AUSGEFUEHRT sollBestaetigt=true
   schritte=[usb_file_transfer an GESETZT ist=true]`; `ruecklesen usb_file_transfer: ist=true … imSoll=true
   offen=false`; Gegenprobe `adb shell dumpsys device_policy | grep no_usb_file_transfer`.
3. `--es befehl setzen --es id usb_file_transfer --ez ziel false` ⇒ `versuch=1: BRAUCHT_FRISCHE_PIN
   ids=[usb_file_transfer]`, `versuch=2: AUSGEFUEHRT … usb_file_transfer aus GESETZT ist=false`; `ist=false
   imSoll=false`.
4. Je eine Zeile für Keyguard-Bit, DPM-Methode und App-Logik: `keyguard_disable_secure_camera`, `camera_dpm`,
   `forensik_schutz` an und aus (wie 2/3).
5. `--es befehl setzen --es id dhcp_hostname --ez ziel true` ⇒ `GESETZT ist=true` (Rückruf kam) oder
   `UNLESBAR ist=null` (Rückruf nicht binnen 2 s, Soll `offen=true`) – beides ist vertragsgemäß, nie `ABWEICHUNG`.
   Danach wieder `ziel false`.
6. `--es befehl abgleich` ⇒ `AUSGEFUEHRT` (oder leer, wenn nichts abweicht); Herkunft ABGLEICH schaltet nie ab.

**V-M2-03 – unlesbarer Fakt ⇒ Verweigern:**
1. `--es befehl setzen --es id accessibility_ime_allowlist --ez ziel true --es unlesbar systemImes` ⇒
   `VERWEIGERT codes=[FAKTEN_UNLESBAR]`; `ruecklesen … ist=false imSoll=false` (nichts geändert).
2. Dasselbe mit `--es unlesbar alle` ⇒ `VERWEIGERT codes=[FAKTEN_UNLESBAR] grund=Fakten nicht lesbar`.
3. Gegenprobe ohne Prüfregel: `--es befehl setzen --es id usb_file_transfer --ez ziel true --es unlesbar alle` ⇒
   `AUSGEFUEHRT` (keine Regel braucht Fakten), danach `ziel false` zurück.

## Offen

1. Sonnet-Emulatortest V-M2-01…03 (Befehle oben); Bericht `docs/GERAETETEST-VIGIL-M2-…`.
2. Konsist-Regel 4, Teil „Produktionserzeuger“ je Ereignisart (abgeschaltet bis M4); `PROTOKOLL_BRUCH` hat mit
   `DatenStart` den ersten Erzeuger.
3. PBKDF2-Iterationen am Core-M6 messen (M3).
4. Einstellungen der Maßnahmen (`Massnahmenwerte`: Eingabe-Freigabe, FRP-Konten, Zeiten, DNS, Komplexität,
   Update-Fenster) sind Vorgaben; Speicher und Seite in M3. Export-Alter (`letzterExportWandMs`) bleibt bis M6
   `null` (nie exportiert), Kiosk-Fakten bis M6 leer.
5. App-Logik-IDs wirken nur als Merker; Wächter/Automaten lesen ihn ab M4/M5. `LogMelder` wird in M4 durch die
   drei Kanäle ersetzt.

## Nächste Schritte

- Sonnet-Emulatortest V-M2-01…03 mit `reset`, danach M3 (Bedienung Kern).
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
