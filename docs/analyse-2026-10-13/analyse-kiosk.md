# Analyse Kioskmodus Vigil (nur lesend, 13.10.2026)

Geprüft: `app/.../KioskActivity.kt`, `Kioskbetrieb.kt`, `Kacheldienst.kt`, `KachelEntschaerfenActivity.kt`, `Fensterschutz.kt`, `AndroidManifest.xml`;
`geraet/.../LockTask.kt`, `Neustart.kt`; `kern/.../pruefstelle/L02Kiosk.kt`, `Pruefstelle.kt`, `L01Trio.kt`; `kern/.../aenderung/Kioskpfad.kt`,
`Kachelschalter.kt`; `kern/.../automatik/Kiosk.kt`; `daten/.../KioskSpeicher.kt`; `laufzeit/.../Bootschritte.kt`, `VigilAdminEmpfaenger.kt`;
`ui/.../KioskFlaeche.kt` + Strings de/en; Geräteteste `docs/GERAETETEST-VIGIL-M6*.md`. Abgleich mit Android-Doku
(developer.android.com/work/dpc/dedicated-devices/lock-task-mode) und eigenem AOSP-Wissen (LockTaskController); wo nicht belegbar, ist "am Gerät zu prüfen" vermerkt.

Gesamteindruck: Das Kioskdesign ist insgesamt sehr solide (Zustand zuerst, Rücklesen der Lock-Task-Merkmale, Rollback, Boot-Abgleich mit
Notausstieg, Wiederanheften bei Austritt ohne Nachweis, Biometrie bewusst ausgeschlossen, Notruf-Weg, FLAG_SECURE, nicht exportierte
Activities, leere Task-Affinität). Die Befunde betreffen vor allem **Aussperr-Randfälle**, einen **Fail-open bei Leseproblemen** und
**fehlende Restriktionen** gegenüber den Empfehlungen der Android-Doku.

---------------------------------------------------------------------------------------------------

## A. Befunde

### K-01 (hoch) Aussperrung: "Ausstiege" zählen Biometrie und Displaysperre mit, obwohl der Kiosk-Ausstieg nur PIN/Code akzeptiert
- Ort: `kern/.../pruefstelle/Pruefstelle.kt:51-56` (`ausstiege`), genutzt in `L02Kiosk.kt:340` (scharf) und `L02Kiosk.kt:349` (boot);
  Ausstieg selbst `Kioskpfad.kt:189-192` (E-89 verweigert BIOMETRIE) und `KioskFlaeche.kt:91` (`ohneBiometrie = true`).
- Szenario 1 (Start): PIN gesetzt, Codes = 0 (verbraucht oder nie erzeugt), Class-3-Biometrie vorhanden => `ausstiege = 2` (PIN + Bio)
  => L2B ist erfüllt, kein Hinweis. Im Kiosk ist aber nur die PIN ein echter Ausstieg. PIN vergessen / Bremse (PinBremse) gesperrt
  => Kiosk nicht mehr verlassbar (Werksreset/Safe-Mode sind per Restriktion gesperrt; es bleibt nur Recovery/Fastboot = Datenverlust).
- Szenario 2 (Boot): PIN-Speicher nicht lesbar (`pinSpeicherLesbar == false`), Biometrie vorhanden, Codes = 0 => `ausstiege = 1`
  => `L02Kiosk.boot` löst den Kiosk **nicht**, obwohl weder PIN noch Code gehen und Biometrie vom Pfad abgelehnt wird (E-89).
  Gleiches gilt für den "Displaysperre-Notweg" (`notweg`): Er ist kein Kiosk-Ausstieg (Pfad verlangt PIN/Code).
- Empfehlung: Für den Kiosk eine eigene Zählung `kioskAusstiege = (pin lesbar ? 1 : 0) + (codes >= 1 ? 1 : 0)`; L2B-Mindestzahl 2 mit
  dieser Zählung; im Boot-Pfad `kioskAusstiege == 0` => lösen (Notausstieg E-06). Test: Vektor "Bio + PIN unlesbar + 0 Codes".

### K-02 (mittel) Fail-open: Lesefehler des Kiosk-Zustands beendet die KioskActivity und damit den Lock Task
- Ort: `KioskActivity.kt:52` (`aktiv != true -> BEENDEN`, `null` = unlesbar zählt wie "aus"), `:124-128` (`finish()`),
  Austritt-Regel `Kiosk.kt:112-117` (UNLESBAR => nicht wieder anheften).
- Szenario: In `onResume` schlägt `kiosk.lesen()` kurz fehl (I/O-Fehler, Datei gerade durch atomares Schreiben ersetzt, Speicher voll).
  `finish()` beendet die Wurzel-Activity des Lock Tasks => Lock Task endet => `onLockTaskModeExiting` => `austritt()` liest wieder,
  evtl. wieder Fehler => UNLESBAR => kein Wiederanheften. Gerät ist bis zum nächsten Boot/Dienststart im Normalbetrieb, Zustand "aktiv".
  Das ist exakt die Lockerung durch einen Lesefehler, die `Kioskpfad.fortsetzen` (Z. 237) an anderer Stelle bewusst vermeidet.
- Empfehlung: `null` nicht zu `BEENDEN` machen: Activity offen lassen (und, falls bereits im Lock Task, nichts tun), nach kurzer
  Wartezeit erneut lesen (Retry mit Backoff, max. 3x), erst dann Ausfall melden. Nur `aktiv == false` schließt.

### K-03 (mittel) Verwaister Home-Alias: Home führt in eine sich sofort schließende Activity
- Ort: `LockTask.kt:80-88` (Alias aus mit Einzelschritten, Fehler werden nur zurückgegeben), `Kioskpfad.kt:207`/`269-280`
  (Fehler "Startbildschirm" wird nur gemeldet), `KioskActivity.kt:52/128`.
- Szenario: Beim Beenden scheitert `clearPackagePersistentPreferredActivities` oder `setComponentEnabledSetting` (z. B. Binder-Fehler,
  Prozess stirbt dazwischen). Der Kiosk ist "aus", aber `KioskStartAlias` bleibt als bevorzugter Home aktiv => jeder Home-Tastendruck
  startet `KioskActivity`, die in `onResume` sofort `finish()` ruft => Nutzer sieht Flackern, bekommt keinen Launcher
  (Aussperr-Light; Recents/Einstellungen noch erreichbar). Nichts repariert das, bis der Boot-Abgleich läuft - und der
  ruft bei `Kiosk aus` `Aus` zurück ohne den Alias zu prüfen (`Kioskpfad.kt:229`).
- Empfehlung: (a) In `KioskActivity` bei `BEENDEN` zusätzlich Alias deaktivieren + echten Launcher starten (`ACTION_MAIN/HOME` mit
  Paket des vorigen Standard-Launchers) statt blind `finish()`. (b) `fortsetzen()` bei `aus` den Alias-Zustand prüfen und
  aufräumen (`Kiosklage.startbildschirm == true && !aktiv` => `startbildschirm(false)`).

### K-04 (mittel) Kiosk-Restriktionen: nur `factory_reset` + `safe_boot` - empfohlene Schutzmaßnahmen fehlen
- Ort: `kern/.../automatik/Kiosk.kt:89` (`RESTRIKTIONEN`), `LockTask.kt:104-116` (Merkmale).
- Fehlt gegenüber Android-Doku/TestDPC:
  - `DISALLOW_CREATE_WINDOWS` (Doku: Toasts/Systemdialoge/Overlays anderer Apps im Lock Task unterbinden; `setHideOverlayWindows` deckt nur Vigil-Fenster).
  - `DISALLOW_ADD_USER`/`DISALLOW_USER_SWITCH`/Gast: Nutzerwechsel am Sperrbildschirm (Keyguard bleibt wegen KEYGUARD-Merkmal aktiv)
    ist ein Fluchtweg, falls ein Zweitnutzer existiert (Lock Task gilt je Nutzer). Prüfung L-Fakten `NUTZER_NEU` existiert,
    der Kiosk selbst setzt nichts.
  - `DISALLOW_SYSTEM_ERROR_DIALOGS` (Absturzdialoge fremder Apps, "System UI isn't responding" lag laut Gerätetest M6-D1 zeitweise über dem Kiosk).
  - `DISALLOW_DEBUGGING_FEATURES`/ADB: im Alltag-Soll nicht gesetzt (Gerätetest: "ADB-Sperre: offen"). Mit ADB lässt sich
    der Kiosk per `input`/`am`/`dpm`/`pm disable` umgehen (Lock-Task-Aufheben per `am task lock stop` ging am Emulator nicht, auf
    Realgeräten nicht belegt). Für STRENG ADB-Sperre optional vorschlagen.
  - `DISALLOW_USB_FILE_TRANSFER`, `DISALLOW_INSTALL_APPS`/`DISALLOW_INSTALL_UNKNOWN_SOURCES` (Fremdinstallation = neuer Launcher).
  - Keine Umschaltung `setStatusBarDisabled`/`setKeyguardDisabledFeatures` (nur Lock-Task-Merkmale) - ausreichend, aber nicht dokumentiert.
- Empfehlung: Kiosk-Restriktionssatz pro Strenge (STRENG: + `create_windows`, `add_user`, `system_error_dialogs`, `debugging_features`;
  jeweils nur Eigenes über Besitzliste `kiosk` zurück, wie bisher). L1-Trio-Prüfung berücksichtigt `kioskEigene` bereits.

### K-05 (mittel) STANDARD/SCHNELL: Benachrichtigungen als Einstiegspunkt
- Ort: `LockTask.kt:105-109` (NOTIFICATIONS, GLOBAL_ACTIONS), `AndroidManifest.xml` (MainActivity exportiert, gleiches Paket).
- Szenarien: (a) Tippt der Nutzer im Schatten auf eine **Vigil-Benachrichtigung** (Kanal `warnungen`, `bericht`; Gerätetest M6-D2: Tippen
  öffnet `MainActivity`), öffnet sich die komplette Vigil-App im Lock Task, weil das Paket auf der Freigabeliste steht (nicht nur
  `KioskActivity`). Der Kiosk wird damit zur normalen App-Oberfläche (hinter Session-PIN, aber unbeabsichtigt). (b) Fremde
  Benachrichtigungen: Inhalt sichtbar, Inline-Antworten und Broadcast-Aktionen laufen weiter (nur Activity-Starts werden blockiert).
  Laut Doku bleiben Quick Settings in jedem Fall deaktiviert (daher keine Kachel im Kiosk - das ist gut so).
- Empfehlung: `LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK` (API 30+) setzen **oder** MainActivity im Kioskbetrieb auf die
  KioskActivity umlenken (`if (kioskAktiv) startet KioskActivity`); Vigil-Benachrichtigungen im Kiosk auf `KioskActivity`
  zeigen lassen. Für STANDARD die Vorschau privater Inhalte (`VISIBILITY_PRIVATE`) dokumentieren.

### K-06 (mittel) Absturzschleife der KioskActivity hat keinen Notausstieg
- Ort: `Kioskbetrieb.kt:210-230` (Wachhund repariert nur: `fortsetzen`), `Kiosk.kt:127-139`.
- Szenario: Ein Fehler in Compose/Theme/Update lässt `KioskActivity.onCreate` reproduzierbar abstürzen (z. B. nach Selbstupdate
  mit Regression). Lock Task bleibt, Home = Alias = abstürzende Activity, Absturzdialog; PIN-Eingabe nie erreichbar. Wachhund
  meldet "3 Prozessstarts in 60 s" und ruft wieder `fortsetzen` - was die Schleife verstärkt. Der Notausstieg (E-06) greift nur bei
  fehlenden Ausstiegen, nicht bei Absturzschleife.
- Empfehlung: Wachhund-Eskalation: beim 2. Auslösen im selben Boot (oder N Auslösungen in 10 min) Kiosk **lösen** (Lock Task frei,
  Alias aus, Zustand aus) und per Benachrichtigung melden. Alternativ: Crash-Zähler in `KioskActivity` vor `setContent` (SafeMode-Fläche
  mit nur PIN-Dialog + Notruf).

### K-07 (mittel) Update/Deinstallation: Lücke zwischen Prozessende und Wiederanheften
- Ort: `Bootschritte.kt:78` (`Kiosk fortsetzen` auch bei `MY_PACKAGE_REPLACED`), `Kioskbetrieb.kt:163-171` (BAL-Bestätigung 2 s).
- Szenario: Selbstupdate bei aktivem Kiosk: Paketersetzung beendet Prozess und Task => Lock Task endet. Bis `MY_PACKAGE_REPLACED`
  verarbeitet ist und `startActivity` aus dem Hintergrund (BAL-Regeln Android 15/16) durchkommt, ist das Gerät aus dem Kiosk. Der
  Home-Alias bleibt (persistent preferred), das hilft. Wird der BAL blockiert ("Kiosk-Bildschirm nicht bestätigt"), bleibt der
  Kiosk offen, nur Zeile im Log/Gesundheit. Im Gerätetest nur Neustart belegt, kein Update.
- Empfehlung: Update-Test mit aktivem Kiosk (STANDARD/STRENG) am Gerät; Fallback: Vollbild-Benachrichtigung
  (`setFullScreenIntent`, bräuchte `USE_FULL_SCREEN_INTENT`) oder Update nur bei `Kiosk aus` zulassen / vor dem Update Warnhinweis.

### K-08 (niedrig bis mittel) Wecker / Anruf / Systemdialoge
- Szenarien (am Gerät nicht belegt; Notruf nie angetippt laut Testberichten):
  - Wecker (System-Uhr): Alarm-Activity gehört nicht zur Freigabeliste => Lock-Task-Verstoß, Activity wird nicht angezeigt; in STRENG
    ist auch der Schatten gesperrt => Alarm klingelt bis Timeout, nicht schließbar. Mit STANDARD per Benachrichtigung (Snooze/Dismiss
    sind Broadcast-Aktionen) möglich.
  - Eingehender Anruf: InCallUI wird vom System gestartet; ob es im Lock Task erscheint, hängt vom Gerät/OEM ab (AOSP erlaubt
    nur Notruf-Tasks; Annehmen über Heads-up nur mit NOTIFICATIONS). In STRENG kann der Nutzer einen Anruf eventuell
    nicht annehmen/auflegen. `Neustart.kt:27` verhindert immerhin Neustart bei laufendem Anruf.
  - Akku-/Systemdialoge: werden ohne `DISALLOW_SYSTEM_ERROR_DIALOGS`/`CREATE_WINDOWS` nicht unterdrückt.
- Empfehlung: Gerätetestplan "Kiosk x {Anruf eingehend, Wecker, Akkuwarnung, USB, Ladegerät}" je Strenge ergänzen; STRENG-Text
  (`kf_notruf_text`/Seite Kiosk) um "Eingehende Anrufe und Wecker können eingeschränkt sein" ergänzen; ggf. `setLockTaskPackages`
  um die System-Uhr/Telefon-App ergänzen (das widerspricht aber E-12 "nur Vigil" - bewusste Entscheidung nötig).

### K-09 (niedrig) Notruf-Pfad
- Ort: `KioskActivity.kt:143-149`, `:157` (`tel:112`).
- (a) Nur `ACTION_DIAL`: Der Nutzer muss in der Telefon-App noch "Anrufen" drücken - kein Fehler, aber im Notfall ein zweiter Schritt;
  `ACTION_CALL_EMERGENCY` ist System-only. Die Annahme, dass die System-Telefon-App im Lock Task startet (AOSP
  `isEmergencyCallTask`), ist als [Wissen] gekennzeichnet und **nie am Gerät belegt** (L2C = Nutzerbestätigung).
- (b) Fest `112`: außerhalb der EU/Roaming (US 911, UK 999 geht auch 112) meist okay, aber nicht lokalisiert.
- (c) Zusammen mit `FLAG_ACTIVITY_NEW_TASK` + `setPackage(systemDialer)`: Fällt der erste Versuch aus (SecurityException), wird ohne
  Paket neu versucht - dann könnte ein Drittanbieter-Dialer gewählt werden, der wiederum Lock-Task-Verstoß ist und still scheitert;
  der Toast erscheint nur, wenn `startActivity` selbst wirft (Verstoß wirft nicht!). Nutzer sieht dann "nichts passiert".
- Empfehlung: nach `startActivity` kurz prüfen, ob die Dialer-Task im Vordergrund ist (`ActivityManager.getAppTasks`/Rückmeldung per
  `onResume`-Timer); sonst Toast "Notruf über den Sperrbildschirm". Notrufnummer per Region (`TelephonyManager.getNetworkCountryIso`)
  oder `PhoneNumberUtils.isLocalEmergencyNumber`.
- Auch: Telefon-App im Notruf-Task kann (Hilfe, Einstellungen, Kontakte) weitere Apps öffnen. In AOSP gelten Folge-Activities
  des Notruf-Tasks als erlaubt - ein theoretischer Ausbruch (Dialer -> Einstellungen -> Browser-Hilfe). Am Gerät prüfen.

### K-10 (niedrig) Schnell-Kachel startet Kiosk ohne PIN auch bei gesperrtem Gerät
- Ort: `Kachelschalter.kt:80-83`, `Kioskpfad.kt:132-145` (Herkunft KACHEL, `ueberKachel`).
- Szenario: Quick-Settings-Kachel ist auch am Sperrbildschirm sichtbar (Android-Einstellung). Ein Dritter kann den Kiosk starten:
  Verschärfung ohne PIN ist laut E-23 gewollt, Beenden braucht PIN. Folge: Denial-of-Service gegen den Besitzer (Kiosk "Streng" bleibt
  nur ohne Notruf-Bestätigung verweigert); Besitzer muss PIN haben (hat er). Bei vergessener PIN siehe K-01.
- Empfehlung: Kachel am Sperrbildschirm optional "entsperren erfordern" (`TileService.isSecure` + `unlockAndRun`) bzw. in
  Doku vermerken.

### K-11 (niedrig) Zustand "aktiv" ohne Lock Task bleibt still ein Soft-Kiosk
- Ort: `KioskActivity.kt:54-55` (`NICHT_ERLAUBT` nur im Log), `Kioskpfad.kt:238-243`.
- Szenario: Nach `fortsetzen` scheitert `setLockTaskPackages`/Rücklesen (z. B. Vigil nicht mehr Device Owner nach `remove-active-admin`,
  OEM-Eigenheit). Zustand bleibt `aktiv`, Alias bleibt, Activity zeigt "Kiosk aktiv", ist aber nicht angeheftet.
  Es gibt eine Ausfall-Meldung, aber keine sichtbare Kennzeichnung auf der Kiosk-Fläche (Nutzer glaubt, gesichert zu sein).
- Empfehlung: Fläche mit Zeile "Nicht angeheftet - Kiosk eingeschränkt" und Beenden-Weg bevorzugt anzeigen (`Anheftung.NICHT_ERLAUBT`
  an das Modell reichen).

### K-12 (niedrig) Marke `beendetMitNachweis` ist reiner Prozesszustand und wird in `loesen()` bedingungslos gesetzt
- Ort: `Kioskpfad.kt:113-118`, `:252-254`.
- (a) `loesen()` setzt die Marke, auch wenn `schreiben(aktiv=false)` scheitert (Rückgabe ignoriert) - Zustand bleibt "aktiv", die
  Freigabeliste ist leer: Kiosk "halb gelöst", beim nächsten Boot wieder fortgesetzt (Gegenstück zu N8 aus dem Bugfindbericht, dort
  nur für `ausschalten` behoben). (b) Stirbt der Prozess zwischen Marke und `onLockTaskModeExiting`, startet der neue Prozess ohne
  Marke; Zustand ist aber bereits "aus" => `NICHTS`, unkritisch. (c) `austrittQuittieren` wird nur bei `SPERRMODUS_AUS`
  gelesen; Marke "klebt" sonst bis zum nächsten Austritt - ein späterer echter Ausbruch ohne Nachweis würde ignoriert, wenn die
  Marke stehen blieb (z. B. Lock Task war schon vorher beendet, kein Austritt-Signal). Fix: Marke mit Zeitstempel (z. B. 10 s gültig).

### K-13 (niedrig) Bedienbarkeit / Barrierefreiheit der Kiosk-Fläche
- Ort: `KioskFlaeche.kt:156-176`, `strings_kiosk.xml` de/en.
- Layoutsprung: Hinweis "Zurück ist im Kiosk gesperrt" wird zwischen Notruf und Beenden eingefügt (`:165`), der Beenden-Knopf
  rutscht herunter (im Gerätetest M6-D1 y 1245 -> 1434, Taps gingen ins Leere). Nicht behoben.
- `kf_zurueck`, `kf_fehler` sind keine Live-Regions => TalkBack liest Fehler/Hinweis nicht von selbst vor.
- Fehlerzustände: `kf_fehler_verweigert` "Prüfe PIN oder Code" - bei Bremse (zu viele Versuche) kein Hinweis auf die Wartezeit.
- Knopf "Beenden …" ohne Kontext für Screenreader (`contentDescription` fehlt, Titel steht im Abschnittskopf, aber Fokusreihenfolge).
- Uhrzeit in Systemformat (gut), `heading()`-Semantik auf der Uhr statt Titel (Heading-Navigation springt auf die Uhrzeit).
- Notruf-Knopf nur rot; Text "Notruf" ausreichend. Kein Hinweis, wie viele Ausstiege vorhanden sind (Codes übrig).
- Texte de/en vorhanden und konsistent; `kf_notruf_text` nennt hartkodiert "112" (siehe K-09), "Wiederherstellungscode" vs. "Code"
  uneinheitlich (`kf_fehler_nachweis` "PIN oder Code").
- Empfehlung: Hinweiszeile in feste Höhe/Overlay-Snackbar, `liveRegion = Polite/Assertive` für Hinweis/Fehler,
  Beenden-Knopf mit `contentDescription` "Kiosk beenden, PIN oder Code erforderlich", Bremse-Restzeit anzeigen.

### K-14 (niedrig) Selbst-Anheften nur bei `onResume`, nicht auf Zustandsänderungen
- Ort: `KioskActivity.kt:107-113`.
- Wird der Kiosk per Reaktion (`KIOSK_EIN`) gestartet, während die Vigil-App im Vordergrund ist, passiert `zeigen()` über `startActivity`;
  schlägt BAL fehl (Gerät gesperrt/aus), kommt die Activity erst beim Entsperren. Bis dahin Zustand "aktiv", Gerät offen
  (`Kioskbetrieb.zeigenBestaetigt` meldet das ehrlich, aber der Schutz greift verspätet; bei Diebstahl-Reaktion relevant).
- Empfehlung: `Kioskfortsetzung`/Reaktion mit `full-screen intent` oder `ACTION_USER_PRESENT`-Signal (`Entsperrt` existiert schon)
  zum erneuten `zeigen()` nutzen, solange Zustand aktiv und `lockTaskModeState == NONE`.

### K-15 (Info) Weitere Beobachtungen und Randfälle
- **Power-Menü**: STANDARD/SCHNELL enthält `GLOBAL_ACTIONS` (Ausschalten/Neustart; Neustart führt wegen Boot-Abgleich zurück in den
  Kiosk). STRENG: kein Ausschalten möglich - nur Akku leer oder erzwungener Neustart per Tasten; in der UI nicht erklärt.
- **Assistent/Task-Switcher**: Home/Übersicht sind in STRENG ausgeblendet, SCHNELL zeigt Übersicht nur mit Vigil-Task. Assistent per
  Power-Langdruck/Gesten: im Lock Task blockiert, OEM-abhängig (Gerätetest am Core ausstehend).
- **Screenshots/Share**: `FLAG_SECURE` in Release auf jedem Fenster (`Fensterschutz.kt`), `setHideOverlayWindows` an. Kein Teilen-Pfad in der Kiosk-Fläche.
- **Intent-Umleitungen**: `KioskActivity` nicht exportiert, leere Affinität, `singleTask`, `excludeFromRecents`; Alias exportiert (HOME) - von
  außen gestartet zeigt es nur den Kiosk oder schließt sich (siehe K-03).
- **Safe Mode/Recovery**: `DISALLOW_SAFE_BOOT` greift auch für Tastenkombination beim Start (Android 9+). Recovery/Fastboot (Bootloader-
  Tasten) wird von DISALLOW_FACTORY_RESET nicht verhindert (FRP schützt, wenn Konto vorhanden). Das ist die letzte Rückfallebene.
- **Boot**: Vigil ist nicht Direct-Boot-aware; vor der ersten Entsperrung (BFU) startet weder Kiosk noch Alias (Systemlauncher hinter
  Credential). Nach `BOOT_COMPLETED` fortgesetzt (belegt im Gerätetest M6). Kurzes Fenster ohne Kiosk ist unvermeidbar.
- **Akku leer**: nach Aufladen wie Neustart - belegt nicht separat.
- **USB**: Kiosk setzt nichts; die vorhandenen USB-Automaten laufen unabhängig. Dateiübertragung/ADB siehe K-04.
- **Deinstallation**: Device-Owner-App ist nicht deinstallierbar (ADB `dpm remove-active-admin` nur bei Test-DPC); danach entfällt Lock
  Task, Alias bleibt eventuell verwaist.
- **Zeit**: `KioskSpeicher` fail-closed bei unbekannten Namen (gut), aber dadurch führt ein Downgrade der App mit neuer Datei zu
  `Unlesbar` => nichts angefasst, Kiosk läuft weiter (K-02 verschärft).
- **Konsistenz**: `LockTask.kt` Doku nennt `STRENG` "Home-/Übersicht-Taste: keine"; im Gerätetest führt Home in STRENG weiter zum Alias
  (kein Fehler, nur Doku "wirkungslos" ungenau, siehe M6-D1 Befund 6).
- **Android 15/16 Abgleich**: Die Doku nennt keine neuen Lock-Task-Merkmale für 15/16; relevant bleiben BAL-Verschärfungen
  (Hintergrund-Starts) und `LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK` (API 30). TestDPC setzt zusätzlich
  `setStatusBarDisabled`/`setKeyguardDisabled`, benutzerdefinierten Launcher und `DISALLOW_*`-Sätze (siehe K-04).

---------------------------------------------------------------------------------------------------

## B. Fehlende Kiosk-Funktionen und Vorschläge

| Funktion | Stand | Vorschlag |
|---|---|---|
| Mehrere-App-Kiosk (Freigabeliste) | bewusst ausgeschlossen (E-12, L2D verweigert fremde App) | Optionale Freigabeliste mit Prüfstelle-Regel "nur Apps mit Launcher-Intent, Systemapps ausgenommen"; Dialer/Uhr/Kamera als Vorlagen |
| Kiosk-Launcher/Kacheln | Nur Uhr, Status, Notruf, Beenden | Eigenes Raster mit freigegebenen Apps/Verknüpfungen; große Kacheln, Barrierefreiheit |
| Zeitplan | Nur manuell, Kachel, Reaktion | Zeitplan (Wochentage/Zeiten) als Automat `KIOSK_ZEITPLAN` über die vorhandenen fünf Alarme (Alarm-Obergrenze beachten) |
| Gastzugang/zeitlich begrenzter Ausstieg | nicht vorhanden | Einmal-Code für N Minuten ("Gast-Pause"), danach automatisch wieder an (Pfad `Kiosk(aus, befristet)`) |
| Admin-Fernentsperrung | nicht vorhanden (bewusst offline) | Optional: signierter Entsperrcode (Challenge-Response, offline) für vergessene PIN, statt Recovery/Werksreset (löst K-01) |
| Kiosk-Launcher-Anpassung | Alias als Home | Pro Strenge Wallpaper/Hintergrund, Schriftgröße, Sprache; Ausblenden der Uhr |
| Hinweistext/Besitzerinfo | nicht vorhanden | Sperrbildschirm-Nachricht ("Gerät verloren? Kontakt …", `setDeviceOwnerLockScreenInfo`) im Kiosk anzeigen |
| Fehlversuchs-/Aussperrschutz | Bremse, 2 Ausstiege | Notausstieg bei Absturzschleife (K-06), Kiosk-Selbstdiagnose auf der Fläche (K-11) |
| Statusanzeige | Uhr, Strenge | Akku, Netz, Codes übrig, Zeit seit Start; Diebstahl-Hinweis |
| Auto-Wiederanlauf nach Update | Boot-Schritt | Update-Fenster mit Vorab-Prüfung (K-07) |
| Anruf-/Wecker-Unterstützung | nicht geprüft | Optionale Freigabe der System-Telefon-/Uhr-App (K-08) |
| Protokoll auf der Fläche | nein | Letzte Kioskereignisse (Austritt ohne Nachweis, Wachhund) sichtbar machen |

---------------------------------------------------------------------------------------------------

## C. Priorität der Maßnahmen
1. K-01 (Ausstiegszählung) und K-02 (Lesefehler = nicht beenden) - kleine Änderung, größter Sicherheitsgewinn.
2. K-03/K-06 (Alias-Aufräumen, Absturz-Notausstieg) - Aussperr-/Funktionsrisiken.
3. K-04/K-05 (Restriktionssatz, BLOCK_ACTIVITY_START_IN_TASK) - Hardening.
4. K-07..K-09 (Update, Anruf/Wecker, Notruf) - gezielter Gerätetest am Core-Gerät; Ergebnisse in `docs/GERAETETEST-*` aufnehmen.
5. K-10..K-15 - Komfort/Barrierefreiheit.
