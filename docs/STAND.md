# Stand Vigil

**Stand:** 08.10.2026 · Version 0.3.0 (versionCode 3; Unreleased 0.4.0) · Meilenstein **M3 Bedienung Kern, Durchlauf 2
von 3** (Schutz-Seiten, Einstellungen mit Maßnahmenwerten, Protokoll-Seite, Code-Eingabe; E-47…E-50). Offen:
Sonnet-Emulatortest Dl. 1 und Dl. 2 (Anleitungen unten), dann Dl. 3.
M2 am Emulator grün (`docs/GERAETETEST-VIGIL-M2-2026-10-08.md`, V-M2-01 mit Hinweis), M1 abgeschlossen, M0 grün.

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

### M3 Durchlauf 1 (Start, Einführung, Nachweis, Sitzung)

- Entscheidungen E-40…E-46 im Plan (Supervisor): Gerätemerker als Ist (App-Logik, `auto_time`), `auto_time` aus
  lässt die Zeit an, DHCP-Vertrag, genaue Werte ab M3, `QUERY_ALL_PACKAGES` in M4, Keystore `SOFTWARE` = WARNUNG
  (M6), einfacher Export in M3 (E-46).
- **UI-Architektur** (`:ui`): ein `ViewModel` je Seite (AndroidX Lifecycle), Zustand als `StateFlow`, Aufträge nur über
  `Aenderungen.ausfuehren` (Interface `NachweisAbhaengigkeiten.ausfuehren`, implementiert in `:app/Bedienung` auf dem
  Strang); `:ui` deklariert seine Abhängigkeits-Interfaces (`StartAbhaengigkeiten`, `EinfuehrungAbhaengigkeiten`,
  `NachweisAbhaengigkeiten`, Summe `Oberflaeche`), `:app` implementiert sie (`Bedienung`). Navigation Compose mit
  typisierten Routen, eine `MainActivity` (jetzt `FragmentActivity` für `BiometricPrompt`).
- **Startseite** (`ui.start`): eine große `StatusAussage` („Geschützt – Festung.“/„Geschützt – Alltag.“, „Einführung
  offen.“, „Achtung.“, „Gefahr.“ bei Kettenbruch), Lage-Karte (Stufe, offene Abweichungen, letzter Export,
  Protokoll-Zustand), Bereiche; solange die Einführung offen ist nur „Einführung fortsetzen“. Ohne Device Owner
  **„Nicht verwaltet.“** mit adb-Hinweis und Kontenhinweis, ohne Knopf. M0-Befund 2 erledigt.
- **Einführung** (`ui.start`): PIN → Codes → Export → Stufe → Abschluss, nicht überspringbar, System-Zurück
  verschluckt, „Schritt n von 5“. Der Schritt ergibt sich nur aus dem gespeicherten Stand (PIN-Speicher,
  `zustand/einfuehrung.json` mit `codesNotiert`/`abgeschlossen`, `zustand/export.json`, Soll-Stufe). PIN zweimal,
  Regeln in `kern/sicherheit/PinRegeln` (6–16 Ziffern, keine Wiederholung, keine Folge auf/ab auch über 9→0, kein
  2er-/3er-Muster); 5 Codes einmal sichtbar, Pflicht-Bestätigung „notiert“ (bis dahin ersetzt die Einführung sie);
  Export per SAF `ACTION_CREATE_DOCUMENT` (E-46: ZIP mit `protokoll.jsonl` + `kopf.json`, setzt
  `letzterExportWandMs`, Zeile SICHERHEIT); Stufe Alltag/Festung mit Vorschau (Anzahl an/aus + IDs), Anwenden als
  `Auftrag.Wahl` (OBERFLAECHE) durch den Pfad mit Wort- und PIN-Rückfrage; Abschluss mit „Zurück kommst du mit deiner
  PIN oder einem deiner Wiederherstellungscodes (übrig: n)“ und optional „Fingerabdruck als Nachweis zulassen“ (nur mit Class 3).
- **Nachweis** (`ui.nachweis`): `Nachweisfluss` (Auftrag → Pfad → Wort-/PIN-Dialog → gleicher Auftrag mit
  `Freigabe`, höchstens 4 Läufe), PIN-Dialog mit `PinZiffernblock` (`:design`, keine Tastatur-App), Bremse „Noch n s
  gesperrt“ (Countdown), Wort-Dialog (Groß/Klein egal, zeitkonstanter Vergleich `kern/sicherheit/Bestaetigungswort`,
  danach das kanonische Wort an den Pfad), Urteil-Dialog mit Titel + „was tun“ je Code (19 Codes, `Urteiltexte`).
  Token = `FrischePin.nachweis(umfang, auftrag)` (30 s, an den Auftrag gebunden; Einmal-Token bei fremder
  Bedienungshilfe, E-31). Route `Nachweis` = Seite „Mit PIN bestätigen“ ohne Auftrag (bis Dl. 2 erreichbar über
  Einstellungen → Wiederherstellungscodes → Nachweis).
- **`kern/sicherheit/Nachweisstelle`**: die **einzige** Stelle in `src/main`, die `FrischePin.bestaetigt()` aufruft
  (Konsist-Regel angepasst): PIN prüfen (Bremse vorher, gesperrt ⇒ kein Rechnen; unlesbar/kein Pfeffer ⇒ kein
  Fehlversuch), Code prüfen (Treffer vor der Freigabe verbraucht), Biometrie (zählt nur, wenn die Krypto-Probe mit
  dem `CryptoObject`-Mac rechnet), PIN setzen (nur ohne PIN), Codes erzeugen. `PinStand` von `:daten` nach `:kern`
  verschoben; Ports `PinAblage`/`BremsAblage` (`PinSpeicher`/`BremseSpeicher`). Neuer **Eintragstyp `SICHERHEIT`**
  (PIN gesetzt, Codes erzeugt/verbraucht, Biometrie-Schlüssel ungültig, Export, Einführung abgeschlossen – nie ein
  Geheimnis; keine Ereignisart).
- **Biometrie** (E-36): `:daten/schluessel/BiometrieSchluessel` `vigil_biometrie` (HMAC, `setUserAuthenticationRequired`,
  je Vorgang nur `BIOMETRIC_STRONG`, `setInvalidatedByBiometricEnrollment`, StrongBox versucht/TEE), nur angelegt,
  wenn der Nutzer sie zulässt und Class 3 eingerichtet ist; `BiometricPrompt` mit `CryptoObject(mac)`.
  Invalidierung ⇒ Schlüssel gelöscht, Biometrie aus, Zeile SICHERHEIT (Kanarienvogel-Grundlage M5).
- **Sitzungsende** (`:laufzeit/Sitzungsende`, angemeldet in `VigilApplication`): `FrischePin.verfallen()` bei
  `SCREEN_OFF` und wenn keine Vigil-Activity mehr sichtbar ist (`ProcessLifecycleOwner` `ON_STOP`) – V-M3-06.
- **Sichere Fenster** (`ui.nachweis.SichererBereich`): `FLAG_SECURE`, `setHideOverlayWindows(true)`
  (`HIDE_OVERLAY_WINDOWS` im Manifest), `setAccessibilityDataSensitive(YES)` **nur** auf PIN-Schritt, Codes-Schritt,
  Nachweis-Seite und in PIN-/Wort-Dialogen (eigenes Dialogfenster). Alle anderen Seiten bleiben in Dl. 1
  fotografierbar. **Release:** FLAG_SECURE immer an (`app/src/release/Fensterregeln`). **Debug:** an, per
  Debug-Schalter abschaltbar (`app/src/debug/Fensterregeln`, Marke `files/debug/bildschirmschutz_aus`, Befehl unten);
  Overlay-Ausblenden und „Bedienungshilfen-sensibel“ bleiben auch dann an.
- **M2-Befunde:** `ProtokollDebugReceiver` `anhaengen … --ez kopf_ueberspringen true` (letzte Zeile ohne Kopf ⇒
  `Abbruch` reproduzierbar, nur `src/debug`); `schluessel` nennt `vigil_protokoll_mac`, `vigil_pin_pfeffer` und
  `vigil_biometrie` (falls vorhanden); Gegenprobe der Restriktionen über `dumpsys device_policy | grep -A6 "Global
  Policies"`; die Start-Logzeilen erscheinen 5–20 s nach dem Boot (der Prozess startet als Device Admin selbst –
  kein `logcat -c` vor `am start`).
- Tests: 31 neue – `:kern` 10 (`NachweisstelleTest`: PIN-Regeln, Setzen, Bremse, Codes, Biometrie-Probe, Wort),
  `:ui` 20 (`NachweisflussTest` 4, `ViewModelTest` 4, `OberflaecheComposeTest` 3 auf Robolectric: Pflichtreihenfolge
  ohne Zurück, falsche PIN ⇒ Bremse, richtige ⇒ Token für genau den Auftrag, „jeder der 19 Codes hat einen Text“;
  `SeitenBilderTest` 9 mit Roborazzi-Referenzbildern hell/dunkel unter `ui/src/test/screenshots/`, nur `record`),
  `:app` 1 (Export-Verdrahtung); gesamt **435 Unit-Tests** + 23 Konsist-Tests (1 abgeschaltet). Zeilen `main`:
  `:ui` 1 843, `:kern` 4 452, `:daten` 1 286, `:app` 443, `:design` 1 108.

### M3 Durchlauf 2 (Schutz, Einstellungen, Protokoll, Code-Eingabe)

- Entscheidungen E-47…E-50 im Plan (Supervisor): Eintragstyp `SICHERHEIT` bestätigt; `debugging`/`factory_reset`
  bleiben in Alltag, Schalter **„ADB-Sperre jetzt“** (Standard an) in Einführung und Stufen-Seite, Lage-Zeile „ADB-Sperre
  offen“, „ADB-Sperre jetzt setzen“ (E-48); Biometrie in den Einstellungen nur mit frischer PIN (E-49); sichere Fenster
  auf allen Seiten erst in Dl. 3 (E-50).
- **Stufen-Seite** (`ui.schutz`, Route `Schutz`; `Vorschau` führt dorthin): aktuelle Stufe groß, Alltag/Festung,
  Zusatz Unterwegs (additiv, Aus nur eigene IDs), „ADB-Sperre jetzt“, **exakter Diff** (Zahl an/aus, Klartextnamen,
  aussperr-relevante IDs, „Abschwächen braucht deine PIN“), Anwenden als `Auftrag.Wahl` (OBERFLAECHE) über den
  Nachweisfluss; Einzelschalter `forensik_schutz`, `usb_otg` als `Auftrag.Einzeln`. Reine Logik in
  `ui/schutz/Stufenlogik` (Entwurf, Wahl, Diff, ADB offen). Der Entwurf übernimmt den gespeicherten ADB-Stand (eine
  offene ADB-Sperre zeigt den Schalter aus); ohne Stufe Standard an.
- **Katalog** (`Katalog`): 26 Kern-IDs in drei Gruppen (Alltag 16, Festung +8, Einzelschalter 2), Zusatz Unterwegs (7),
  Experte (15) eingeklappt mit Warnband; je Zeile Soll/Ist als Text („Soll an · Gerät an · weicht ab“) und Form-Punkt
  (voll/Ring/Quadrat, Textfarbe – kein Wald-Akzent als Status). **Richtlinien-Detail** (`Richtlinie/{id}`):
  Erklärung, Kennung, Bereich, Umsetzung + API-Herkunft, Risiko mit Prüfregeln, Wert-Hinweis mit Weg zu den
  Maßnahmenwerten, Stand, ein Schalter (Einschalten gefüllt, Ausschalten „mit PIN“ als Umriss). Klartext für alle 48
  IDs in `strings_richtlinien.xml` (`Richtlinientexte`, Vollständigkeitstest).
- **Einstellungen** (`ui.einstellungen`): Grund (Darstellung folgt dem System, Hinweise an/aus – steuern die
  Erklärtexte in Katalog und Stufen-Seite, Sprache Deutsch), **PIN ändern** (alt → neu → Wiederholung, ein Aufruf
  `Nachweisstelle.pinAendern`: Regeln/Gleichheit vor der alten PIN, Bremse, Codes bleiben, Zeile SICHERHEIT), **Codes
  neu** (frische PIN, alte sofort ungültig, Anzeige einmal mit „notiert“, sicheres Fenster), **Biometrie**
  zulassen/abschalten nur mit frischer PIN (E-49), **Maßnahmenwerte**, Export (wie Einführung), Info (Version, Commit aus
  `BuildConfig.COMMIT` = HEAD beim Bauen, Lizenz-Hinweis). Frische PIN = `Nachweisfluss.mitPin` →
  `Nachweisstelle.mitPin(pin) { Aktion }` (Prüfung und Aktion unter einer Sperre, ohne Biometrie, ohne 30-s-Fenster).
- **Maßnahmenwerte (E-43)**: `kern/modell/Einstellwerte` (Frist starke Entsperrung 1/2/4/8/24/72 h, Sperre nach
  15 s…10 min, Komplexität niedrig/mittel/hoch, Update-Fenster 00–02/02–04/04–06/22–00, DNS-Anbieter geprüft,
  Eingabe-Freigabe als Paketliste); `:daten/WerteSpeicher` (`zustand/werte.json`, unlesbar ⇒ Fehler statt Vorgabe);
  `Dienste.werte` = `Massnahmenwerte.aus(…)`. **Rücklesen genau:** `strong_auth_timeout`, `max_time_to_lock`,
  `required_password_complexity`, `system_updates`, `private_dns_enforced` (Modus **und** Anbieter, neu
  `DpmZugriff.dnsHost`) und `accessibility_ime_allowlist` (beide Listen = Freigabe) gelten nur bei genau dem
  eingestellten Wert als „an“. **Wertänderung bei aktiver ID:** frische PIN → speichern → `Auftrag.Einzeln(id, an)`
  über den Pfad (das Gerät weicht vom neuen Wert ab, der Pfad setzt und liest zurück); verweigert der Pfad oder bricht
  der Nutzer ab, nimmt die Seite den Wert zurück (`werteZuruecknehmen`, Zeile SICHERHEIT).
- **Protokoll-Seite** (`ui.protokoll`): Kettenstatus oben als Wort + Satz (intakt / Schreiben unterbrochen / Kette
  gebrochen / nicht prüfbar), Liste neueste zuerst mit Laufnummer, Wanduhr, Typ, Kurztext; Filter Typ (Alle,
  Sicherheit, Änderung, Ereignis, Zustand, Sonstige – unbekannte Typen landen dort) und Stufe (Gefahr/Warnung/Hinweis
  aus Ereignis bzw. Wächterbefund); seitenweise je 50; Detail-Dialog mit allen Feldern (n, Wand, Lauf, Typ, Inhalt,
  prev, mac). Gelesen **einmal je Ansicht** (Cache im ViewModel). **M2-Offenpunkt:** `ProtokollDatei.letzte()` liest
  nur das Dateiende (Schreiber vor jedem Eintrag), `JsonlProtokollDatei.anzahl()` zählt nur nach fremden Änderungen
  neu (Regelkürzung) – kein Lesen der ganzen Datei je Eintrag mehr.
- **Code-Eingabe im Nachweis-Dialog**: Umschalter „Mit Wiederherstellungscode“ (nicht bei frischer PIN im selben
  Vorgang) → Feld ohne Vorschläge → `Nachweisstelle.codePruefen` (Treffer vor der Freigabe verbraucht, Zeile
  SICHERHEIT) → weiter wie nach der PIN; danach Hinweis „Noch gültige Codes: n“, unter 2 Rat zu neuen Codes, bei 0
  Warnung und Knopf „Codes neu erzeugen“ (Navigation über `LocalCodesOeffnen`).
- **Startseite**: Lage-Zeilen „ADB-Sperre: offen“ (nur wenn offen, Zustand) und „Wiederherstellungscodes: n“ (unter 2
  „n – neue erzeugen“); Protokoll-Zeile wie bisher.
- `app/src/debug`: `OberflaecheDebugReceiver stand` zusätzlich `aus zusatz debuggingImSoll hinweise`; neuer Befehl
  `werte` (gespeicherte Werte + Gerätewerte Frist/Sperrzeit/Komplexität/Update).
- Tests: +36 – `:ui` `SchutzTest` 9 (Diff, Unterwegs additiv, ADB-Schalter wählt `debugging` ab, Festung → Alltag nur
  mit Nachweis für genau den Auftrag, Einzelschalter, Texte vollständig), `SchutzComposeTest` 1 (26 Kern sichtbar,
  Experte eingeklappt ≤ 20, aufklappbar), `EinstellungenTest` 7 (Wert ⇒ Auftrag, inaktiv ⇒ nur speichern, Verweigerung
  ⇒ zurück, ungültig, Codes neu, Biometrie ohne Biometrie-Knopf, PIN ändern), `ProtokollTest` 2,
  `ProtokollComposeTest` 2 (Filter, Code-Eingabe verbraucht genau einen Code), 7 neue Roborazzi-Seiten hell/dunkel;
  `:kern` 2 (`mitPin`, `pinAendern`); `:geraet` 1 („Rücklesen genauer Wert“); `:daten` 4 (`WerteSpeicher`,
  `OberflaechenSpeicher`, `letzte`/`anzahl`). Gesamt **471 Unit-Tests** + 23 Konsist-Tests (1 abgeschaltet). Zeilen
  `main`: `:ui` 4 384, `:kern` 4 599, `:daten` 1 422, `:geraet` 1 143, `:app` 569.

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

**Seit M3 Dl. 1 zusätzlich:**

| Empfänger / Befehl | Extras | Wirkung |
|---|---|---|
| `AenderungDebugReceiver` `stufe` | `--es stufe ALLTAG\|FESTUNG` | Stufenwahl über den Pfad wie der Einführungsschritt, die IDs „Nie am Emulator setzen“ einzeln abgewählt; Debug-Nachweis, Rückfragen bestätigt |
| `OberflaecheDebugReceiver` `bildschirmschutz` | `--ez an false\|true` | FLAG_SECURE auf PIN-, Codes-, Nachweis-Seiten aus/an (Debug-Build; Release immer an); wirkt beim nächsten Öffnen der Seite |
| `OberflaecheDebugReceiver` `export` | – | einfacher Export (E-46) ohne SAF-Dialog nach `/sdcard/Android/data/de.ble1st.vigil/files/vigil-protokoll-debug.zip`, setzt `letzterExportWandMs` |
| `OberflaecheDebugReceiver` `stand` | – | `pinGesetzt codesUebrig codesNotiert export stufe sollIds offen einfuehrungOffenSoll abgeschlossen sperreRestMs biometrieSchluessel frisch` (ohne Geheimnisse); seit Dl. 2 auch `aus zusatz debuggingImSoll hinweise` |
| `OberflaecheDebugReceiver` `werte` *(Dl. 2)* | – | gespeicherte Maßnahmenwerte und Gerätewerte `starkeAuthMs sperrzeitMs komplexitaet update` |
| `ProtokollDebugReceiver` `anhaengen` | `--ez kopf_ueberspringen true` | letzte Zeile ohne Kettenkopf ⇒ `Abbruch`, beim nächsten Start bereinigt |
| `ProtokollDebugReceiver` `schluessel` | – | Stufe von `vigil_protokoll_mac`, `vigil_pin_pfeffer` (+ `vigil_biometrie`, falls vorhanden) |

**Nie am Emulator setzen** (sperren adb, Installation oder Netz aus): `debugging`, `usb_data_signaling`,
`install_apps`, `uninstall_apps`, `apps_control`, `self_protection`, `wifi_state`, `private_dns_enforced`,
`location_enforce`, `required_password_complexity`, `factory_reset`/`safe_boot` (Trio).
Ungefährlich: `usb_file_transfer`, `camera_dpm`, `keyguard_disable_secure_camera`, `nearby_streaming`,
`bluetooth_sharing`, `content_suggestions`, `dhcp_hostname`, `forensik_schutz` (App-Logik).

**Startzeilen:** Nach dem Boot startet der Prozess als Device Admin selbst; `Vigil: Protokoll beim Start: …` und
`Prüfstellen-Selbsttest …` stehen dann 5–20 s nach „Boot fertig“ schon im Puffer – vor `am start` kein `logcat -c`.

**V-M2-01 – Kette nach `emu kill` = Abbruch statt Bruch** (`ProtokollDebugReceiver`, wie Dl. 1): `--es befehl
anhaengen --ei anzahl 2000 --ei pause_ms 5` an `de.ble1st.vigil/.debug.ProtokollDebugReceiver`, währenddessen
`adb -s emulator-5556 emu kill`, Emulator neu starten. **Neu seit Dl. 2:** Beim Prozessstart prüft die App selbst
(`Vigil: Protokoll beim Start: Abbruch(…) → Intakt(…)`); danach `--es befehl pruefen` ⇒ `befund=Intakt`, und die
Zustandszeile „Schreiben unterbrochen“ steht im Protokoll. Erwartung nie `Bruch`.

**V-M2-02 – Restriktion setzen/rücklesen:**
1. `--es befehl fakten` ⇒ `deviceOwner=true … selbsttest=true`.
2. `--es befehl setzen --es id usb_file_transfer --ez ziel true` ⇒ `versuch=1: AUSGEFUEHRT sollBestaetigt=true
   schritte=[usb_file_transfer an GESETZT ist=true]`; `ruecklesen usb_file_transfer: ist=true … imSoll=true
   offen=false`; Gegenprobe `adb shell dumpsys device_policy | grep -A6 "Global Policies"` (API 35: die Restriktion
   steht dort als `UserRestrictionPolicyKey userRestriction_no_usb_file_transfer` mit `mValue= true`; „user
   restrictions“ liefert nichts, `grep no_usb_file_transfer` allein trifft auch den leeren „Local Policies“-Eintrag).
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

## Emulatortest M3 Durchlauf 1 (Anleitung für Sonnet)

Grundlage: `tools/emulator.sh reset` (Snapshot `vigil-do-basis`), Debug-APK installieren, `am start -n
de.ble1st.vigil/.MainActivity`. Abkürzungen: `B=adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.`,
Ausgabe `adb -s emulator-5556 logcat -d -s VigilDebug:I Vigil:I`. Bedienung per `uiautomator dump` + `input tap`.
**Test-PIN:** eine feste, nicht triviale 6-stellige Ziffernfolge, die nur im Testlauf bekannt ist; in Berichten nur
„Test-PIN“, nie die Ziffern, nie die Codes, nie das Bestätigungswort im Klartext („das Bestätigungswort“).

**Vorsicht – Stufe anwenden:** Alltag und Festung enthalten `debugging` (und `factory_reset`); „Alltag anwenden“
mit richtiger PIN schaltet am Emulator **adb ab**. Im Einführungsschritt Stufe daher Wort- und PIN-Dialog prüfen,
die PIN-Abfrage dann **abbrechen** und die Stufe mit dem Debug-Befehl `stufe` setzen (gleicher Pfad, die am
Emulator verbotenen IDs einzeln abgewählt). Das echte Anwenden ist eine zerstörende Karte (nur angekündigt, danach
`reset`).

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| Start (M0-Befund 2) | App öffnen | „Einführung offen.“ mit Satz, Knopf „Einführung fortsetzen“, Lage-Karte (Stufe keine, Export noch nie, Protokoll „intakt (Zeilen: n)“); Bildschirmfoto möglich |
| V-M3-01 a PIN | „Einführung fortsetzen“; `input keyevent BACK` | „Schritt 1 von 5“ bleibt (Zurück verschluckt). `123456` + „Weiter“ ⇒ „Eine fortlaufende Folge …“; Test-PIN, „Weiter“, andere 6 Ziffern, „PIN speichern“ ⇒ „verschieden“; Test-PIN zweimal ⇒ „Schritt 2 von 5“; Protokoll: Zeile `SICHERHEIT` „PIN gesetzt“ |
| V-M3-07 FLAG_SECURE | auf dem PIN- oder Codes-Schritt `adb exec-out screencap -p > s.png`; `dumpsys window windows \| grep -i -E "mCurrentFocus\|fl=.*SECURE"` | Bild schwarz/leer, Fenster mit `SECURE`; Startseite/Export-Schritt dagegen fotografierbar. Für Fotos: `${B}OberflaecheDebugReceiver --es befehl bildschirmschutz --ez an false`, Seite neu öffnen (Home + App) ⇒ Foto sichtbar; danach `--ez an true` |
| V-M3-01 b Codes | „Codes erzeugen“ | 5 Codes `XXXX-XXXX`; „Weiter“ erst nach Schalter „notiert“; danach „Schritt 3 von 5“; `${B}OberflaecheDebugReceiver --es befehl stand` ⇒ `codesUebrig=5 codesNotiert=true` (Codes nie notieren/fotografieren) |
| V-M3-01 c Export | **ohne SAF-Automatisierung:** `${B}OberflaecheDebugReceiver --es befehl export`; dann Home + App öffnen | Log `export: ok=true datei=/storage/emulated/0/Android/data/de.ble1st.vigil/files/vigil-protokoll-debug.zip bytes=… letzterExportWandMs=…`; `adb pull` der Datei, `unzip -l` ⇒ `protokoll.jsonl` + `kopf.json`; Seite „Schritt 4 von 5“. (Optional SAF: Knopf „Ziel wählen und exportieren“ ⇒ DocumentsUI „Speichern“) |
| V-M3-04 L1-Wort | Stufe „Alltag“ wählen ⇒ Vorschau „Richtlinien an: n · aus: 0“ + IDs; „Alltag anwenden“ | Dialog „Bestätigen“ mit „USB-Debugging wird gesperrt“ + `L1_ADB_BESTAETIGEN`; falsches Wort ⇒ „Das Wort stimmt nicht.“; das Bestätigungswort **klein** geschrieben ⇒ PIN-Dialog |
| Nachweis: Bremse | im PIN-Dialog 5× falsche PIN | 1.–4.: „Falsche PIN (Fehlversuche: n).“; 5.: „Noch 30 s gesperrt“ zählt herunter, Tasten aus; „Abbrechen“ ⇒ nichts angewendet (`stand` ⇒ `stufe=null`, `dumpsys device_policy` ohne neue Restriktion) |
| Stufe (Debug) | `${B}AenderungDebugReceiver --es befehl stufe --es stufe ALLTAG`; Home + App | Log `stufe ALLTAG ohne [debugging, factory_reset] versuch=…: AUSGEFUEHRT …`; Seite „Schritt 5 von 5“ „Fertig“ mit „… (übrig: 5)“ |
| V-M3-01 d Abschluss | „Einführung abschließen“ | Startseite „Geschützt – Alltag.“ (oder „Achtung.“, falls ein Rücklesen offen blieb, z. B. DHCP) mit Lage-Karte und Bereichen; Zeile SICHERHEIT „Einführung abgeschlossen“ |
| V-M3-06 Sitzung ≠ Nachweis | Start → Einstellungen → Wiederherstellungscodes → Nachweis → „Mit PIN bestätigen“, Test-PIN | „Nachweis erbracht …“; `stand` ⇒ `frisch=true`; `input keyevent KEYCODE_POWER` ⇒ `stand` ⇒ `frisch=false`. Wieder wecken, Test-PIN ⇒ `frisch=true`; `input keyevent HOME`, 2 s ⇒ `frisch=false`; Test-PIN, 31 s warten ⇒ `frisch=false` |
| M2-Befund 1 Abbruch | `${B}ProtokollDebugReceiver --es befehl anhaengen --ei anzahl 3 --ez kopf_ueberspringen true` | Log `anhaengen ohne Kopf: letzte Zeile ok=true … befund=Abbruch(…)`; Startseite (Home + App) zeigt Protokoll „Schreiben unterbrochen“; dann `am force-stop de.ble1st.vigil` + `am start …` ⇒ `Vigil: Protokoll beim Start: Abbruch(…) → Intakt(…)`; `pruefen` ⇒ `Intakt`; nie `Bruch` |
| M2-Befund 2 Schlüssel | `${B}ProtokollDebugReceiver --es befehl schluessel` | `vigil_protokoll_mac stufe=… vigil_pin_pfeffer stufe=…` (am Emulator `SOFTWARE` erwartet, E-45); `vigil_biometrie` nur, wenn Biometrie zugelassen |

## Emulatortest M3 Durchlauf 2 (Anleitung für Sonnet)

Grundlage wie Dl. 1: `tools/emulator.sh reset`, Debug-APK installieren, `am start -n de.ble1st.vigil/.MainActivity`,
`B=adb -s emulator-5556 shell am broadcast -n de.ble1st.vigil/.debug.`, Ausgabe `adb -s emulator-5556 logcat -d -s
VigilDebug:I Vigil:I`, Bedienung per `uiautomator dump` + `input tap`. Test-PIN nur als ‹PIN› (nie Ziffern, Codes oder
das Bestätigungswort in Berichten). Vorbereitung: die Einführung wie in Dl. 1 bis „Schritt 5 von 5“ (PIN, Codes,
`export` per Debug-Befehl), dann Stufe – **jetzt über die Oberfläche** (Karte V-M3-02) statt per Debug-Befehl.

**Vorsicht:** Alltag enthält `debugging` und `factory_reset`. Mit dem Schalter „ADB-Sperre jetzt“ **aus** bleibt adb
offen; `factory_reset` sperrt dann nur das Zurücksetzen in den Einstellungen (der Snapshot-`reset` des Emulators ist
davon nicht betroffen). Mit „ADB-Sperre jetzt“ **an** schaltet die richtige PIN adb ab – das ist eine zerstörende Karte
(nur angekündigt, danach `reset`). Am Emulator nie über Katalog/Detail einschalten: die Liste „Nie am Emulator setzen“
oben (die App sperrt sie bewusst nicht).

| Karte | Schritte | Erwartung / Beleg |
|---|---|---|
| V-M3-02 a Alltag mit Diff (Einführung) | „Schritt 4 von 5“: Karte „Alltag“ wählen; Schalter „ADB-Sperre jetzt“ ausschalten | Vorschau „Richtlinien an: n · aus: 0“, n um 1 kleiner als mit Schalter an; „Alltag anwenden“ ⇒ **kein** Wort-Dialog (L1_ADB entfällt, kein Trio), aber PIN-Dialog (`factory_reset` ist L1-relevant) – ‹PIN› ⇒ „Schritt 5 von 5“; `stand` ⇒ `stufe=ALLTAG aus=[debugging] debuggingImSoll=false`; Abschluss ⇒ Startseite mit Lage-Zeile „ADB-Sperre: offen (USB-Debugging erlaubt)“, adb funktioniert weiter |
| V-M3-02 b Stufen-Seite, Diff | Start → Schutz | „Alltag.“ groß, Banner „ADB-Sperre offen“ mit Knopf „ADB-Sperre jetzt setzen“; Karte „Festung“ wählen ⇒ Vorschau „Richtlinien an: 8 · aus: 0“ mit Klartextnamen (u. a. „Tastaturen und Bedienungshilfen begrenzen“, „Selbstschutz von Vigil“) und Zeile „Aussperr-relevant …“; zurück auf Alltag ⇒ „Keine Änderung gegenüber dem Soll.“, „Anwenden“ aus. **Festung nicht anwenden** (`self_protection`, `accessibility_ime_allowlist`) |
| V-M3-02 c Unterwegs | Schalter „Zusatz Unterwegs“ an | Vorschau „an: 7 · aus: 0“; „Anwenden“ ⇒ PIN-Dialog erscheint **nicht** zwingend (nur Verschärfung); `stand` ⇒ `zusatz=[UNTERWEGS]`; Schalter aus ⇒ Vorschau „an: 0 · aus: 7“ + „Abschwächen braucht deine PIN.“ |
| V-M3-03 Abschwächen nur mit PIN | Unterwegs aus anwenden | PIN-Dialog; „Abbrechen“ ⇒ „Nichts geändert.“, `stand` ⇒ `zusatz=[UNTERWEGS]`; erneut, ‹PIN› ⇒ `zusatz=[]`; Protokoll: VORGANG `BRAUCHT_FRISCHE_PIN`, dann `AUSFUEHREN` |
| V-M3-03 Code statt PIN | Einzelschalter „Forensik-Schutz“ an, danach aus; im PIN-Dialog „Mit Wiederherstellungscode“, einen notierten Code (Groß/Klein egal) | „Code prüfen“ ⇒ Dialog „Code verbraucht – Noch gültige Codes: 4.“; `stand` ⇒ `codesUebrig=4`; Protokoll SICHERHEIT „Code verbraucht, übrig 4“; derselbe Code erneut ⇒ „Der Code passt nicht“ |
| Katalog | Schutz → „Alle Richtlinien“ | drei Kern-Gruppen (16/8/2 Zeilen), „Zusatz Unterwegs“ (7), Kopf „Experte (15)“ eingeklappt; „Anzeigen“ ⇒ Warnband „Experte“ + 15 Zeilen; je Zeile „Soll … · Gerät …“ |
| Richtlinie | Katalog → „USB-Dateiübertragung sperren“ | Detail mit Kennung `usb_file_transfer`, „Nutzerrestriktion“, `UserManager.DISALLOW_USB_FILE_TRANSFER`, „Empfohlen“, „Keine Prüfregel …“; „Einschalten“ ⇒ Stand „Soll an · Gerät an“; „Ausschalten (mit PIN)“ ⇒ PIN-Dialog, ‹PIN› ⇒ „Soll aus · Gerät aus“. Gegenprobe `dumpsys device_policy` wie V-M2-02 |
| ADB-Sperre jetzt setzen | nur als **angekündigte zerstörende Karte** | Wort-Dialog (L1_ADB_BESTAETIGEN) + PIN ⇒ adb getrennt; danach `reset` |
| Einstellungen | Start → Einstellungen | Abschnitte Grund/Sicherheit/Protokoll/Info, Version „0.3.0 (3)“, Commit 10 Zeichen; „Hinweise anzeigen“ aus ⇒ Katalog ohne Erklärzeilen |
| PIN ändern | Einstellungen → PIN ändern: falsche alte PIN, neue zweimal | „Die alte PIN stimmt nicht (Fehlversuche: n)“; dann ‹PIN› + neue ‹PIN2› zweimal ⇒ „PIN geändert …“; Protokoll SICHERHEIT „PIN geändert“; danach gilt nur ‹PIN2› (in Berichten nur „neue Test-PIN“) |
| Codes neu | Einstellungen → Wiederherstellungscodes → „Neue Codes erzeugen (mit PIN)“ | PIN-Dialog **ohne** Code-Umschalter und ohne Biometrie; 5 neue Codes (nie notieren/fotografieren; Seite ist FLAG_SECURE), „notiert“ + „Fertig“; `stand` ⇒ `codesUebrig=5`; ein alter Code passt nicht mehr |
| Maßnahmenwerte (E-43) | Einstellungen → Maßnahmenwerte → „Höchste Zeit bis zur Sperre“ → 30 s → „Übernehmen (mit PIN)“ | `werte` ⇒ `sperrzeitSekunden=30`; ist `max_time_to_lock` an (Unterwegs an), folgt ein Auftrag: `werte` ⇒ `sperrzeitMs=30000`, `ruecklesen max_time_to_lock` ⇒ `ist=true`; bei Unterwegs aus nur gespeichert (`sperrzeitMs=0`). Abbruch im PIN-Dialog ⇒ alter Wert |
| Protokoll | Start → Protokoll | „Kette intakt.“ mit Zeilenzahl; Liste neueste zuerst (`#n · Datum · TYP`); Filter „Sicherheit“ ⇒ nur SICHERHEIT; Zeile antippen ⇒ Dialog „Zeile n“ mit Inhalt, Vorgänger, Signatur; nach `ProtokollDebugReceiver anhaengen … kopf_ueberspringen true` + „Neu lesen und prüfen“ ⇒ „Schreiben unterbrochen.“ |
| Startseite | nach den Karten | Lage-Zeilen „ADB-Sperre: offen …“ (solange offen), „Wiederherstellungscodes: n“ (bei 1: „1 – neue erzeugen“) |

## Offen

1. Sonnet-Emulatortest M3 Dl. 1 und Dl. 2 (Anleitungen oben); Bericht `docs/GERAETETEST-VIGIL-M3-…`.
2. **M3 Dl. 3:** Kacheln USB-Übertragung + Neustart, `KachelEntschaerfenActivity`; sichere Fenster auf alle Seiten
   (E-50, Konsist-Regel 9); versionCode 4 / 0.4.0.
3. Konsist-Regel 4, Teil „Produktionserzeuger“ je Ereignisart (abgeschaltet bis M4).
4. PBKDF2-Iterationen am Core-M6 messen; Keystore-Stufe am Core-M6 belegen (E-45, TEE).
5. Kiosk-Fakten bis M6 leer; signierter Export + `ExportPruefen` in M6 (E-46).
6. App-Logik-IDs wirken nur als Merker (E-40); Wächter/Automaten lesen ihn ab M4/M5. `LogMelder` bis M4.

## Nächste Schritte

- Sonnet-Emulatortest M3 Dl. 1 + Dl. 2 mit `reset`, danach M3 Dl. 3.
- Rückfragen an den Nutzer nur für E-9 (Release-Schlüssel, vor M7) und E-20 (`locksettings`, vor M5).
