# Änderungen

## naechste-version: – CI/CD-Auto-Build (versionCode 1.1.16) – 29.11.2026

**Version naechste-version: (versionCode 1.1.16).** Automatisch von der CI/CD-Pipeline erzeugt.

## 1.1.16 – Sicherheitsaudit 11.11.2026: Kiosk, PC-Prüfer, Löschvermerk, PIN-Bremse, Update (versionCode 48) – 11.11.2026

**Version 1.1.16 (versionCode 48; Update-Probe 1.1.16-probe, vc 49).** Grundlage: Sicherheitsaudit vom 11.11.2026
(Code-Lektüre, 15 Befunde SA-01…SA-15) und Nutzerauftrag „Gehe alles durch, danach Emulatortest; Zielgerät hat keinen
Fingerabdrucksensor“. Umgesetzt: SA-01…SA-04, SA-06, SA-08…SA-12, SA-14. Bewusst nicht geändert: SA-05 (Biometrie statt
PIN – das Zielgerät hat keinen Fingerabdrucksensor), SA-07 (USB-Datenleitung bei Sperre bleibt Standard aus – E-78:
kappt adb, den Rettungsweg des Device Owners, sowie Kopfhörer und Android Auto; Einschalten bleibt mit Wort und PIN),
SA-13 (Bedienungshilfen-Freigabeliste und Smart-Lock-Sperre in „Alltag“ – neue Stufenzusammensetzung ist eine
Nutzerentscheidung), SA-15 (`READ_PHONE_STATE` braucht der Wächter „Rufumleitung“). Emulatortest:
`docs/GERAETETEST-EMULATOR-2026-11-11.md`.

### SA-01 – Kiosk ohne PIN beenden durch Drehen (Sicherheit, hoch)

- **Befund:** Die Bremse gegen Startschleifen (U-B1, 1.1.8) zählte jede neue Instanz der Kiosk-Fläche – auch den
  Neuaufbau nach einem Konfigurationswechsel. Zehn Neuaufbauten binnen 10 s lösten `Kioskpfad.absturzschleifeLoesen`
  aus, der den Kiosk ohne PIN beendet. Wer das Gerät im Kiosk hält, konnte es bei eingeschalteter automatischer Drehung
  einfach hin und her drehen (oder eine Tastatur ein- und ausstecken, den Automodus schalten).
- **Fix:** `KioskActivity.onCreate` meldet der Bremse nur noch Starts ohne `savedInstanceState`. Die Schleife aus
  1.1.7 (ein beendeter Startbildschirm, den Android neu startet) erzeugt immer frische Instanzen und bleibt erkannt.
- **Test:** `FeatureTestAchtBremseTest` „SA-01 – viele Neuaufbauten … loesen die Bremse nie aus“ (30 Neuaufbauten ohne
  Zeit dazwischen, der Kiosk bleibt, Lock Task bleibt).

### SA-02 – PC-Prüfer und Export-Prüfung fail-closed (Sicherheit, hoch)

- **Befund:** Die SHA-256-Kette hat keinen Schlüssel. `tools/protokoll-pruefen.sh` meldete einen Export **ohne**
  `schluessel.json` als INTAKT (Exit 0) – wer Zeilen löschte, die Kette neu rechnete und Manifest, Signatur und Schlüssel
  aus dem ZIP nahm, bekam ein sauberes Ergebnis. Fehlende `manifest.json`/`signatur.json` trotz Schlüssel und
  `mac`-Zeilen in einer signierten Kette ergaben nur UNBELEGT; die Export-Prüfung am Gerät prüfte einen unsignierten
  Export nur auf Verkettung.
- **Fix (PC):** ohne `schluessel.json` UNBELEGT (Exit 5); mit Schlüssel ist ein fehlendes Manifest bzw. eine fehlende
  Export-Signatur ein BRUCH (Vigil schreibt alle drei gemeinsam); `sig`- und `mac`-Zeilen in einer Kette sind ein
  BRUCH; das ZIP wird mit den Grenzen des Geräts gelesen (256 Dateien, 32 MiB entpackt, SA-14).
- **Fix (Gerät):** `Kettenpruefung` wertet ein Gemisch aus Signatur- und HMAC-Zeilen als Bruch (mit oder ohne
  Schlüssel); `Exportpruefung` prüft auch einen unsignierten Export mit dem Schlüssel, solange die erste Zeile zu ihm
  passt.
- **Fixtures:** `erwartet.txt` neu (die Platzhalter-Exporte ohne Schlüssel sind jetzt UNBELEGT), neu
  `gemischt-sig-mac.zip` und `echt-ohne-manifest.zip` (BRUCH).

### SA-03 – Attestierung an Vigil und an das Gerät binden (Sicherheit, mittel)

- **Befund:** Der PC-Prüfer prüfte weder `attestationApplicationId` noch `origin`, Zweck oder Algorithmus, noch ob die
  Zertifikate über dem Leaf CAs sind – ein attestierter Schlüssel irgendeines Android-Geräts (oder eine Kette, die ein
  echter attestierter Schlüssel um ein selbst ausgestelltes Leaf verlängert) ergab „Echtheit belegt“.
- **Fix:** Die Attestierung muss genau das Paket `de.ble1st.vigil` nennen und als Signatur das hinterlegte
  App-Zertifikat (der Release-Fingerabdruck aus `tools/release-fingerprint.txt`, das Skript gibt ihn mit; weitere mit
  `--app-zertifikat`); der Schlüssel muss im Gerät erzeugt sein (`origin` GENERATED) und ein EC-Signaturschlüssel sein;
  über dem Leaf nur CAs (`basicConstraints`), die Attestierungs-Erweiterung nur im Leaf. Gerätebindung: die Seite
  „Export“ zeigt die **Schlüssel-ID** (neu), `--geraeteschluessel <ID>` vergleicht sie.
- **Fixtures:** der Generator schreibt eine echte `attestationApplicationId` (Paket + Release-Fingerabdruck), `origin`,
  Zweck und Algorithmus; neu `echt-fremde-app.zip`, `echt-app-signatur-fremd.zip`, `echt-importiert.zip`,
  `echt-kette-verlaengert.zip` (UNBELEGT); der Selbsttest prüft `--geraeteschluessel` (passt ⇒ INTAKT, fremd ⇒
  UNBELEGT).

### SA-04 – im Kiosk die ganze App über eine Mitteilung (Sicherheit, mittel)

- **Befund:** Die Lock-Task-Freigabeliste gilt je Paket; Vigil steht darauf. `BLOCK_ACTIVITY_START_IN_TASK` (K-05)
  sperrt nur nicht freigegebene Pakete – eine angetippte Vigil-Mitteilung (STANDARD/SCHNELL) öffnete die
  `MainActivity` als neue, mitgesperrte Aufgabe; Protokoll, Apps und WLAN-Lage lagen ohne PIN offen.
- **Fix:** `MainActivity` mit `android:lockTaskMode="never"` – jeder Start im Lock Task ist eine Verletzung. Der
  Kiosk-Ausstieg liegt auf der Kiosk-Fläche.

### SA-06 – der Löschvermerk übersteht die Kürzung (Nachvollziehbarkeit, mittel)

- **Befund:** Die Kürzung entfernte die ältesten Zeilen ohne Rücksicht auf ihren Typ – nach rund 2 100 neuen Einträgen
  (die sich auch erzeugen lassen) war der Vermerk „Protokoll gelöscht (…)“ weg. Scheiterte der Vermerk und gelang eine
  spätere Zeile, verwarf `DatenStart` ihn beim nächsten Start still.
- **Fix:** `Kuerzung.neubeginnWeitertragen` – liegt der Vermerk unter den entfernten Zeilen, schreibt der Schreiber ihn
  vor dem Kürzungsvermerk als neue, signierte Zeile (gleicher Text) weiter. `DatenStart` trägt einen offenen Vermerk
  auch in eine nicht leere Kette nach. Der PC-Prüfer meldet „Löschvermerk in Zeile n=… (bei einer Kürzung
  weitergetragen)“ (Fixture `gekuerzt-neubeginn-weiter.zip`).

### SA-08 – gewählte Dateien außerhalb des Strangs lesen (Verfügbarkeit, mittel)

- **Befund:** Update- und Export-Prüfung lasen die im Dateiauswahl-Dialog gewählte Datei auf dem einen Strang, ohne
  Frist – ein langsamer oder böswilliger Dokumentenanbieter hielt alle Wächter an.
- **Fix:** `:app/Dateieingang` kopiert die Datei auf einem IO-Faden (Obergrenze, Frist 2 min, danach wird der Strom
  geschlossen) nach `noBackupFilesDir/eingang`; erst die lokale Kopie geht auf den Strang, danach wird sie gelöscht.

### SA-09 – PIN-Bremse fail-closed (Sicherheit, niedrig)

- **Befund:** Die Bremse schrieb den Fehlversuch erst nach dem Rechnen und überging Schreibfehler – bei vollem Speicher
  zählte kein Fehlversuch mehr.
- **Fix:** `Nachweisstelle.vormerken` schreibt den Fehlversuch **vor** jeder PIN-/Code-Rechnung; lässt er sich nicht
  speichern, wird nicht geprüft („nicht prüfbar“). Erfolg setzt wie bisher zurück; „nicht prüfbar“ und ein bestandener
  Vorab-Code („PIN vergessen“, Schritt 1) nehmen die Vormerkung zurück.

### SA-10 – Rotationsregel des Selbstupdates wie dokumentiert (niedrig)

- **Fix:** `Updateregeln.rotationPasst` – neben dem Release-Fingerabdruck muss jeder Signer der installierten App in
  der Lineage der Datei stehen. Kommentare korrigiert (ohne Rotation liefert Android den aktuellen Signer als History).

### SA-11 – verwaiste Update-Session (niedrig)

- **Fix:** Betriebsstart, Schritt „Betrieb“ (Teil „Selbstupdate-Reste“, `Installierer.verwaisteVerwerfen`): eigene, nie übergebene
  Sessions werden verworfen – sonst hielten sie `selbstupdateOffen` wahr, und L7 verweigerte jede neue
  Installations-Sperre.

### SA-12 – Kiosk mit Trio und ohne Codes (Sicherheit, niedrig)

- **Fix:** L2 verweigert das Einschalten des Kiosks, wenn das Trio schon steht und keine Wiederherstellungscodes übrig
  sind (`L1_TRIO_KEINE_CODES`) – dieselbe Regel wie beim Wiederanheften nach dem Neustart (E-06), die den Kiosk sonst
  nach jedem erzwungenen Neustart löste.

### Fehlertestlauf 12.11.2026 (Code-Review der 1.1.16-Änderungen)

- **DatenStart (SA-06):** der offene Löschvermerk wird in eine **nicht leere** Kette erst nach der Kettenprüfung und
  nur bei intakter Kette nachgetragen – vorher hätte das Anhängen ein unterbrochenes Ende (Abbruch) bereinigt, bevor
  die Prüfung es sah, und einem Bruch wurde etwas angehängt. Test „SA-06 offener Vermerk – ein Abbruch am Ende wird
  zuerst erkannt und vermerkt, erst dann der Vermerk“.
- **Dateieingang (SA-08):** die Frist-Wache hängt nicht mehr am Aufrufer (`NonCancellable`) – verließ man die Seite,
  lief ein hängendes `read` sonst ohne Frist weiter. Die Kopie gehört der Aufgabe auf dem Strang (sie wurde bisher
  schon beim Verlassen der Seite gelöscht, während die Aufgabe noch wartete). Das Update wird nicht mehr doppelt
  kopiert: `Updateablage.uebernehmen` übernimmt die lokale Kopie per Umbenennen (Hash 1 aus der übernommenen Datei).
- **Abgleich mit dem weitergetragenen Löschvermerk (SA-06):** Gerät (`Exportpruefung.praefix`) und PC
  (`--loeschvermerk`) finden den Vermerk auch nach einer Kürzung (nicht nur in Zeile 1); ein Export der gelöschten
  Kette wird so weiter ihr zugeordnet. Neuer Test, Selbsttest um `gekuerzt-neubeginn-weiter.zip` ergänzt.
- **Betrieb (SA-11):** die verwaisten Update-Sessions werden vor `betrieb.beimStart()` verworfen (scheitert dieser,
  bleibt die Bereinigung nicht aus).
- **Kleinigkeiten:** `TEMP_ENDUNG` verweist auf `AtomareDatei.ENDUNG`; die Schlüssel-ID hat eine Quelle
  (`Schluesselbeleg.id`, auch für die Seite „Export“).
- **Geprüft, nicht geändert:** (a) die Bremse zählt Neuaufbauten mit gespeichertem Zustand nicht – eine
  Absturzschleife beendet den Prozess und zählt im Wachhund (K-06), ein Absturz entfernt den Activity-Eintrag (der
  nächste Start ist frisch); (b) CA-/Leaf-Prüfung der Attestierungskette nur am PC – am Gerät stammt die Kette aus dem
  eigenen Keystore (kein Angreifer-Pfad), Vigil nutzt keine eigenen Attest-Schlüssel.

### Dritter Fehlertestlauf 12.11.2026

- **Dateieingang:** jede Zwischendatei hat einen eigenen Namen (zwei Versuche kurz nacheinander löschten sich sonst
  gegenseitig die Kopie); wird der Aufrufer abgebrochen, wird sie gelöscht; Reste räumt Vigil beim Start und vor jeder
  neuen Kopie weg. SHA-256 wird beim Kopieren mitgerechnet – `Updateablage.uebernehmen` liest die bis zu 100 MiB auf
  dem Strang nicht noch einmal (Hash 1 wie bis 1.1.15 beim Kopieren nebenher; Größe muss passen).
- **Export-Prüfung:** die Obergrenze der ZIP-Datei liegt 1 MiB über der entpackten Grenze des Exportlesers (eine
  zulässige STORED-Datei an der Grenze wurde sonst abgeschnitten und „nicht lesbar“).
- **Weitergetragener Löschvermerk:** ordnet einen Export nur zu, wenn der Abgleich nicht widerspricht – sonst bleibt
  „abweichend ab Zeile …“ bzw. „vorher“ stehen (fremde Exporte verloren sonst die genauere Angabe).
- **Kettenprüfung:** von Gemisch (sig/mac) und Signaturfehler zählt die erste Bruchstelle; der PC-Prüfer prüft das
  Gemisch nach der Verkettung. Ein von Vigil nachgetragener Löschvermerk heißt am PC „von Vigil nachgetragen“.
- **Daten:** `quelle` als Feld statt einer zweiten Property für die Schlüssel-ID.
- **Geprüft, nicht geändert:** ein unsignierter Export ist grundsätzlich nicht belegbar – wer `sig` und Hashes umschreibt,
  erreicht höchstens „nicht prüfbar“, nie „intakt“, und der Abgleich mit der Kette des Geräts zeigt die Abweichung;
  ein Löschvermerk mitten in der Kette ist signiert, also von Vigil (der PC-Abgleich darf ihn nutzen).

### SA-14 – Temp-Dateien bei „Protokoll löschen“ (Datenschutz, niedrig)

- **Fix:** `JsonlProtokollDatei.dateienLoeschen` löscht auch `protokoll.jsonl.neu`/`kopf.json.neu` (nach einem Abbruch
  beim Kürzen lagen dort alte Zeilen).

## 1.1.15 – Nutzerauftrag 27.10.2026: Kiosk unter Dauerfeuer (X-B1), WLAN-Seite frischt selbst auf (AA-A1), Erinnerungssatz ehrlich (AC-A1) (versionCode 47) – 27.10.2026

**Version 1.1.15 (versionCode 47; Update-Probe 1.1.15-probe, vc 48).** Grundlage: Nutzerauftrag vom 27.10.2026,
wörtlich „satz abschwächen und xb1 und aa-a1“ – drei Punkte, kein weiterer Umfang. Belege:
`docs/GERAETETEST-EMULATOR-2026-10-25.md` (FT11 X-B1/W-15, FT14 Anmerkung AA-A1, FT15 AB-11 und Anmerkung AC-A1);
Ursachen im AOSP-Quelltext (`android15-release`) bestätigt. **Nicht** am Emulator geprüft – Prüfanweisungen für den
Feature-Test 16 am Ende des Berichts („Umsetzung in 1.1.15“, Tabelle AD). FT15 hat 1.1.14 ohne neue Befunde bestätigt.

### X-B1 – Kiosk unter Dauerfeuer von Settings-Starts (Funktion/Sicherheit, niedrig)

- **Befund (FT11, W-15):** 13 × `am start -n com.android.settings/.Settings` im Abstand ≈ 0,6 s ab `boot_completed`
  hielten die Einstellungen ≈ 10 s ohne Lock Task vorn. Android hatte die Kiosk-Fläche um 20:29:01,069 angelegt
  (`wm_create_activity`) und die Einstellungen pausiert, startete sie aber erst um 20:29:10,744
  (`realStartActivityLocked`) – nach dem letzten Fremdstart; die Kiosk-Wache zeigte sie 5 × erneut, jedes Mal vergebens.
- **Ursache (AOSP):** `TaskFragment.resumeTopActivity` pausiert die obere Activity (`pauseBackTasks` →
  `startPausing`) und setzt die neue erst fort, wenn die Pause gemeldet ist oder nach `ActivityRecord.PAUSE_TIMEOUT`
  (500 ms) – „Skip resume: need to start pausing“. Dann ruft `completePause(resumeNext = true)`
  `resumeFocusedTasksTopActivities` für die **dann** obere Aufgabe. Ein Fremdstart in dieser Zeit holt die Einstellungen
  zurück nach vorn (`wm_task_to_front`, `bringingFoundTaskToFront`, `result code=2/3`) – fortgesetzt werden sie, die
  Fläche bleibt ein nicht gestarteter Eintrag. Die Sperre beim Start (`lockTaskMode="if_whitelisted"`, 1.1.10) setzt
  Android erst in `ActivityTaskSupervisor.realStartActivityLocked` (`LockTaskController.startLockTaskMode` →
  `mLockTaskModeTasks`). Im Mitschnitt pausierten die Einstellungen beim Hochfahren 425…570 ms (`Activity pause
  timeout`, `wm_failed_to_pause`), die Fremdstarts trafen alle 0,4…1,5 s ein – jedes Zeigen verlor das Rennen, bis sie
  aufhörten.
- **Bewertete Wege:** (a) `ActivityManager.moveTaskToFront` (Recht `REORDER_TASKS`): geht über
  `findTaskToMoveToFront` → `resumeFocusedTasksTopActivities` – dieselbe Pause, dasselbe Rennen; verworfen (dazu ein
  neues Recht). (b) BAL-Ausnahmen des Device Owners: Vigils Starts sind schon erlaubt (W-15: `BAL_ALLOW_ALLOWLISTED_COMPONENT`,
  `result code=0/2`), BAL ist nicht die Ursache. (c) Takt der Wache bzw. Intent-Flags: ein dichteres Zeigen verkürzt das Fenster nur statistisch (das
  Rennen bleibt: Pause ≈ 0,5 s gegen Fremdstarts alle ≈ 0,6 s) und nähert sich der Grenze „rapid activity launch“; kein
  Intent-Flag überspringt die Pause; `ActivityOptions.setLockTaskEnabled` wirkt wie `if_whitelisted` (erst beim Start).
  (d) früheres `startLockTask()`: braucht ein Activity-Token – vor `realStartActivityLocked` gibt es keine Instanz –,
  und `ATMS.startLockTaskMode` lehnt eine Aufgabe ab, die nicht oben ist („Invalid task, not in foreground“).
  (e) **gewählt:** `android:resumeWhilePausing="true"` (öffentliches Manifest-Attribut seit API 21, kein Recht):
  `TaskFragment.startPausing` setzt dann `pauseImmediately` und schließt die Pause der oberen Activity sofort ab
  (`completePause(false, resuming)`), `resumeTopActivity` startet die Fläche im **selben** Aufruf
  (`realStartActivityLocked`), Android sperrt sie (`mLockTaskModeTasks`), und jeder weitere Fremdstart ist eine
  Lock-Task-Verletzung (STANDARD `BlockedAppActivity`, STRENG `result code=101`). Der Alias erbt das Attribut
  (`ParsedActivityImpl.makeAlias` kopiert `flags`). Bedingung der Doku: die Activity belegt beim Start nichts
  Exklusives (Kamera, Mikrofon) – die Fläche tut das nicht.
- **Unverändert:** Kiosk-Wache (Takt 500 ms, frühestens 1 s nach einem Zeigen, höchstens 20 s), Notruf-Vorrang,
  Bremse `Startschleife`, Wachhund, HOME ohne Schleife (dieselbe Instanz, `onNewIntent`), Beenden erst nach gelöstem
  Lock Task und zurückgenommenem Alias. Nichts wird versteckt, gesperrt, suspendiert oder deaktiviert; ADB sperrt Vigil
  nicht selbst; kein neues Recht, kein Netzwerkcode, keine Aufrufstelle von `Geraet.setzen`.
- **Grenzen (ehrlich, AOSP):** (1) kann die obere Activity gerade in Bild-im-Bild wechseln
  (`checkEnterPictureInPictureState`), wartet Android weiter auf ihre Pause – die Einstellungen können das nicht, eine
  Video-App schon. (2) Pausiert gerade eine **andere** Activity (etwa `FallbackHome`, die ein Fremdstart verdrängte),
  wartet jeder Start (`allPausedActivitiesComplete`); dann zeigt die Wache die Fläche nach ≥ 1 s erneut, und dieses
  Zeigen sperrt sofort – im Modell höchstens 0,96 s Settings vorn nach der Anlage. (3) ADB ist mächtiger als jeder Kiosk:
  `cmd activity task lock stop` beendet einen **voll** gesperrten Kiosk zwar nicht (`stopSystemLockTaskMode` →
  `LockTaskController.stopLockTaskMode(…, stopAppPinning = true)`: bei `LOCKED` nur „Attempted to stop app pinning while
  fully locked“), aber `am stack remove <Aufgabe>` (Recht `REMOVE_TASKS` der Shell) räumt die gesperrte Aufgabe ab
  (`ActivityTaskSupervisor.removeTask` → `clearLockedTask`), dazu `am force-stop`, Eingaben, Installationen usw. Gegen
  einen USB-Angreifer schützt nur gesperrtes ADB (Nutzeraktion: Richtlinie „USB-Debugging aus“) und die sichere
  Displaysperre davor.
- **Manifest (`:app`):** `KioskActivity` `+ android:resumeWhilePausing="true"` (mit Kommentar) – sonst nichts.

### AA-A1 – die offene WLAN-Seite frischt bei Verbindungswechsel selbst auf (Funktion/Anzeige, sehr niedrig)

- **Anmerkung (FT14):** Seite offen und vorn; nach `svc wifi disable` zeigte sie nach 20 und 60 s weiter „Security:
  open“ und das alte „Connected since …“, nach `svc wifi enable` den alten Beginn – erst „Check now“ oder erneutes
  Öffnen half.
- **Ursache:** die Wächter-Seiten lesen nur beim Öffnen, nach „Jetzt prüfen“ und nach einer neuen Protokollzeile neu
  (`NeuLesenImVordergrund(lageStand)`, E-97). Der Lauf des WLAN-Wächters nach einem Rückruf der Wache (verbunden,
  getrennt, wesentliche Änderung; 2 s entprellt) schreibt die Grundlinie (aktuelle Verbindung), aber oft keine
  Protokollzeile (Trennen eines bekannten offenen Netzes, neue Verbindung ohne Meldung).
- **Fix:** `Waechterbereich.nachLauf` – ein Beobachter je Wächter, nach jedem Lauf auf dem Strang aufgerufen (nach dem
  Schreiben der Grundlinie); `:app/Bedienung` zählt damit die Läufe des WLAN-Wächters (`WlanortAbhaengigkeiten.wlanStand`),
  und die **sichtbare** WLAN-Seite liest danach sofort neu (`NeuLesenImVordergrund(wlanStand, ruheMs = 0)`, nur
  `RESUMED`). Rückruf → 2 s Entprellung → Lauf → Seite: ≈ 2 s. Kein Takt, kein Scan, kein zusätzlicher Lauf – ein Sprung
  von Signalpegel, Datenrate oder Bandbreite löst wie bisher keinen Lauf aus (nur wesentliche Merkmale). Der Netzname
  bleibt nur live (`Wlanortlage.netzname`), nichts Neues gespeichert.
- **Gleiches Muster, nicht geändert:** alle anderen Wächter-Detailseiten lesen weiter nur beim Öffnen, nach einer
  Protokollzeile und nach „Jetzt prüfen“ – mit eigener, signalgetriebener Lage etwa Rufumleitung (`RUFUMLEITUNG`),
  Bildschirmübertragung (`UEBERTRAGUNG`), Kamera/Mikrofon bei Sperre (`SENSOR`, `AUDIOMODUS`), Bluetooth-Kopplung,
  Datenträger und die Grundlinien-Seiten der übrigen signalgetriebenen Wächter.
- **Debug:** Logcat `Vigil: WLAN-Seite: Lauf <n> fertig – eine sichtbare WLAN-Seite liest neu` (r8test ohne).

### AC-A1 – Erinnerungssatz ehrlich (Wortlaut)

- Karte und Dialog der zweiten Stufe sagten „Android reminds you of this regularly“ / „Android erinnert dich
  regelmäßig …“. Am Emulator kam die Erinnerung nie. **AOSP:** `LocationAccessCheck` (PermissionController) nimmt nur
  Apps mit `OpEntry.getLastAccessBackgroundTime(OP_FLAGS_ALL_TRUSTED)` auf – Zugriffe im Uid-Zustand
  `UID_STATE_BACKGROUND` (600) bis `CACHED` (700); Vigils Prozess steht über den `DeviceAdminService`
  (`BIND_FOREGROUND_SERVICE`) auf `PROCESS_STATE_BOUND_FOREGROUND_SERVICE` ⇒ `UID_STATE_FOREGROUND` („fg“), sichtbar
  `top` – kein Zugriff zählt als Hintergrund, die Erinnerung kommt womöglich nie.
- **Neu (en/de):** Karte „Android may remind you of this with a notification – whether and how often is up to Android.
  The privacy dashboard shows the accesses.“ / „Android kann dich mit einer Mitteilung daran erinnern – ob und wie oft,
  entscheidet Android. Die Datenschutz-Übersicht zeigt die Zugriffe.“; Dialog „Cost: Android may remind you with a
  notification that Vigil uses location in the background – whether and how often is up to Android. The privacy
  dashboard shows the accesses. …“ / „Kosten: Android kann dich mit einer Mitteilung daran erinnern, dass Vigil den
  Standort im Hintergrund nutzt – ob und wie oft, entscheidet Android. Die Datenschutz-Übersicht zeigt die Zugriffe. …“.
  Grenzen-Text und Wächterbeschreibung enthielten den Satz nicht. Nachgezogen: Teilbericht
  `docs/changelog-teile/1.1.14-wlan-hintergrund.md` (§2 Nr. 7, §3, §5, §8, §9, Nachtrag §10), `PRIVACY.md`,
  `docs/STAND.md`, Plan E-114 (Vermerk), CHANGELOG 1.1.14 (Vermerk).

### Tests

- **X-B1:** Modell `FeatureTestZehnModellTest` erweitert (`Stand.sofort` = `resumeWhilePausing`, `ALT_1110` = 1.1.10…1.1.14,
  langsame Pause unter Dauerfeuer, „andere Pause läuft“ als Grenze nachgebildet, Messung „Settings vorn nach der Anlage“);
  neu `FeatureTestElfDauerfeuerTest`: `NS … 0 1 2 … 12` nachgebildet (Zeilen 0,6…0,9 s, Ankunft +0,1…0,45 s), 300 Saaten
  × STANDARD/STRENG – 1.1.15 höchstens 0,96 s Settings vorn nach der Anlage (Frist 2 s), höchstens 1 × erneut gezeigt;
  **Kontrolle 1.1.14 rot** in 164 von 600 Läufen, bis 7,5 s, in 114 Läufen > 3 × gezeigt; Folge B für beide Stände grün.
  Reproduktionen von FT10 (Folgen A, B, `4 30`, `2`, `0 1`) für 1.1.15 **und** 1.1.10 grün (Rückschritt 1.1.7…1.1.10:
  Eigenschaften 1–7 inkl. Bremse, Notruf, Beenden). Robolectric `FeatureTestZehnFlaecheTest`: Manifest-Test
  `FLAG_RESUME_WHILE_PAUSING` an Fläche und Alias, sonst an keiner Activity. **Grenze der Nachbildung:** Android ist ein
  Test-Doppel (Zeiten aus den Mitschnitten); maßgeblich ist die Messung am Emulator.
- **AA-A1:** laufzeit `WlanSeiteLaufTest` (echte Wache → echter Wächterbereich: getrennt und neu verbunden je ein Lauf
  und eine Meldung an die Seite, fünf Signalpegel-/Datenraten-/Kanalsprünge kein Signal, anderer Wächter keine
  Meldung); ui `WlanSeiteAuffrischenTest` (sichtbare Seite: „No Wi-Fi connection.“ bzw. neuer Beginn nach dem Lauf
  ohne „Check now“, 60 s ohne Lauf kein Neulesen; nicht sichtbar kein Neulesen, beim Wiedererscheinen gelesen).
- **Rot-Probe:** mit dem Manifest bzw. Code von 1.1.14 sind der Manifest-Test, `WlanSeiteLaufTest` und der erste Fall von
  `WlanSeiteAuffrischenTest` rot (3 von 3; der Sichtbarkeits-Fall prüft eine Grenze und ist mit beiden Ständen grün).
- **AC-A1:** `WlanHintergrundAblaufTest` (Karte und Dialog en ohne „regularly“/„every access“, neuer Test en und de aus
  den Ressourcen); 10 Bilder `waechter_wlan_hg_aktiv*`, `waechter_wlan_hg_dialog*`, `waechter_wlan_hg_seite` neu
  aufgenommen und angesehen (nur der Satz geändert).

## 1.1.14 – WLAN-Wächter auch im Hintergrund (Nutzerentscheidung 27.10.2026) (versionCode 46) – 27.10.2026

**Version 1.1.14 (versionCode 46; Update-Probe 1.1.14-probe, vc 47).** Grundlage: Nutzerentscheidung vom 27.10.2026,
wörtlich „Standortrecht im Hintergrund genehmigt“ (Plan **E-114**, erweitert E-113). Details, Recherche (AOSP
`android15-release`), Grenzen und Prüfanweisungen: `docs/changelog-teile/1.1.14-wlan-hintergrund.md`; ausführliche
Prüfanweisungen für den Feature-Test 15 am Ende von `docs/GERAETETEST-EMULATOR-2026-10-25.md`. **Nicht** am Emulator
geprüft.

- **„Auch im Hintergrund prüfen“** – die zweite Stufe von „Netznamen prüfen“ auf der WLAN-Seite, nur wenn „Netznamen
  prüfen“ an und das genaue Standortrecht erteilt ist: erst ein erklärender Dialog (Nutzen; Kosten: Android erinnert
  regelmäßig an den Hintergrund-Standort – in 1.1.15 abgeschwächt auf „kann erinnern“, AC-A1 –, die
  Datenschutz-Übersicht zeigt jeden Zugriff; Daten wie bisher), dann führt
  Android selbst weiter – `ACCESS_BACKGROUND_LOCATION` allein angefragt öffnet ab API 30 seine Einstellungsseite, dort
  „Immer zulassen“. Eingeschaltet wird erst mit erteiltem Recht (ohne PIN, Verschärfung); nur „Bei Nutzung der App“ ⇒
  Hinweis und App-Einstellungen. Ohne das Recht läuft alles wie in 1.1.13.
- **Mit „Immer zulassen“** gibt Android Netznamen, `networkId` und die gespeicherten WLANs auch heraus, wenn keine
  Vigil-Seite sichtbar ist (App-Op `FINE_LOCATION` „erlaubt“ statt „Vordergrund“): ein untergeschobenes offenes WLAN mit
  dem Namen eines gesicherten Netzes meldet Vigil sofort (Gefahr „Möglicher WLAN-Zwilling“, ohne Namen), eine offene
  Verbindung mit dem Namen des Heimnetzes schon beim Verbinden. Neuer, ereignisgesteuerter Auslöser: der geschützte
  Broadcast `CONFIGURED_NETWORKS_CHANGE` (geänderte gespeicherte WLANs) – kein Abfragen, kein Scan.
- **Ausschalten mit frischer PIN:** danach nutzt Vigil Netznamen nur noch, solange eine Vigil-Seite sichtbar ist – auch
  wenn „Immer zulassen“ noch erteilt ist (eigene Schranke in Wache und Leser). Zurücknehmen kann das Recht nur Android;
  die Karte bietet die App-Einstellungen an. `revokeSelfPermissionOnKill` bewusst nicht genutzt (der Widerruf wartete auf
  das Ende von Vigils Prozess, den das System über den `DeviceAdminService` am Leben hält). „Netznamen prüfen“ ganz
  ausschalten schaltet die zweite Stufe mit aus.
- **Entzug von außen** („Immer zulassen“ in den Android-Einstellungen zurückgenommen): still zurück auf „nur
  Vordergrund“, höchstens eine Zustandszeile je 24 h („Netznamen im Hintergrund: „Immer zulassen“ fehlt – …“, „… wieder
  aktiv“ nur danach), kein Alarm, keine Mitteilung; Wächterzustand Hinweis.
- **Lagen und Texte** en/de: aus, nur Vordergrund (Recht noch erteilt), auch im Hintergrund, entzogen, ruht
  (Standortrecht fehlt bzw. Standortfunktion aus), abgelehnt, „Android öffnet nicht mehr“, **Kiosk aktiv** („erst den
  Kiosk beenden“ statt der Knöpfe zur Einstellungsseite). Hinweise, Grenzen, Wächterbeschreibung und der erste Dialog
  sagen jetzt ehrlich „ohne „Immer zulassen“ nur, solange Vigil geöffnet ist“.
- **Vigil erteilt sich nichts:** kein `setPermissionGrantState`, keine Auto-Grant-Richtlinie, `Selbstgewaehrung`
  unverändert, kein `POLICY_FIXED`; Standortfunktion nie selbst ein; kein Standort, kein `LocationManager`-Abruf, keine
  Fused-API, kein `startScan`, kein `NEARBY_WIFI_DEVICES`, **kein Vordergrunddienst** (nicht nötig: mit dem Recht ist der
  App-Op „erlaubt“).
- **Manifest (`:waechter`):** `+ ACCESS_BACKGROUND_LOCATION` (mit erklärendem Kommentar) – sonst nichts.
  `WlanStandortRegelnTest` erweitert: Sensorrechte nur FINE+COARSE+BACKGROUND in `:waechter`, BACKGROUND nie neben einer
  Selbstgewährung oder Rechte-Richtlinie, nie zusammen mit einem anderen Recht angefragt, kein Standort-Vordergrunddienst.
- **Datenschutz:** Netznamen wie bisher nur als Prüfwert, nie in Mitteilung, Protokoll, Export, Wochenbericht oder Log –
  auch Meldungen aus dem Hintergrund nennen keinen Namen. `PRIVACY.md` nachgezogen.
- **Debug:** `wlan_ort --es fall hintergrund|hintergrund_entzug`; `wlan_lesen` zeigt `Hintergrund: in Vigil=… immer=…
  stufe=… sichtbar=… namenNutzbar=… appop=…`.
- **Tests:** Kern `WlanHintergrundTest` (9: Schranke, Betriebsarten, Stand, Entzug 24 h, Zeilen der ersten Stufe,
  untergeschobenes WLAN und Verbinden im Hintergrund ohne Doppelmeldung über Vordergrund/Hintergrund, Prozess- und
  Geräteneustart, Update von 1.1.13, Eigenschaft über zufällige Wechsel), Robolectric `WlanwacheHintergrundTest` (2),
  `WlanLeserTest` (+1), App `WlanHintergrundDienstTest` (3), UI `WlanHintergrundUiTest` (Abläufe, ViewModel mit PIN,
  Texte en/de, 21 neue Referenzbilder `waechter_wlan_hg_*`), angepasst `FeatureTestZwoelfTest`, `WlanStandortUiTest`;
  12 WLAN-Bilder neu aufgenommen (geänderte Texte).

## 1.1.13 – Befund Emulator-Feature-Test 13 (Z-B1) behoben, „Verbunden seit“ bleibt auch bei zwei Neuanmeldungen kurz hintereinander, veraltete WLAN-Rückrufe wirkungslos (versionCode 45) – 27.10.2026

**Version 1.1.13 (versionCode 45; Update-Probe 1.1.13-probe, vc 46).** Grundlage:
`docs/GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 13 (1.1.12, Bestätigung)“ (§3 Y1-2, §9 Z-B1; Belege
`emutest21`). 1.1.12 ist dort bestätigt (Y-B1…Y-B5 behoben, Rückschritt-Proben grün). Kein neuer Umfang, kein neues
Recht, keine Manifest-Änderung. Einzelheiten: `docs/changelog-teile/1.1.11-wlan-standort.md` §9 (Nachtrag Z-B1); am
Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 14 am Ende des Berichts („Umsetzung in
1.1.13“).

- **Z-B1 (sehr niedrig, Race):** beim Einschalten von „Netznamen prüfen“ über den Android-Dialog meldet sich die
  WLAN-Wache zweimal kurz hintereinander neu an (`einschalten` und `auffrischen` beim Wiedererscheinen der Seite). Kam
  die zweite, bevor Android der ersten die bestehende Verbindung meldete, verlor die Wache deren Beginn, „bekannt“ und
  die Lage beim Verbinden (`seit` = Anmeldung; sichtbar blieb „Verbunden seit“, weil die Lage die Verbindung trägt).
  Ursache: die zweite Neuanmeldung ersetzte den Merker durch die noch leeren Verbindungen. Die Belege zeigen zwei Wege:
  der Rückruf der ersten, schon abgemeldeten Anmeldung kam noch an (zweimal „(schon da)“ binnen 1 ms – Android holt den
  Rückruf vor dem Abmelden und ruft ihn danach auf) oder Android verwarf ihn („callback not found for
  CALLBACK_AVAILABLE message“, in den Wiederholungen 2 und 4 des Testers – auch dort sprang `seit`). **Fix:** der
  Merker wird über alle Neuanmeldungen zusammengeführt (`verbunden` hat Vorrang), hält keinen Netznamen und leert sich,
  sobald die neue Anmeldung bereit ist (I-1) oder die Verbindung getrennt ist; Rückrufe einer abgemeldeten Anmeldung
  (verbunden, Fähigkeiten, getrennt) ändern nichts mehr (Logcat Debug `WLAN-Rückruf einer früheren Anmeldung
  übergangen: …`) – sie können auch I-1 nicht mehr vorzeitig erfüllen und keine bestehende Verbindung trennen.
- **Debug:** `wlan_lesen --ez doppelt true [--el pause_ms <n>]` meldet die Wache zweimal direkt hintereinander neu an,
  ohne Rückruf dazwischen (mit `pause_ms` kommt der Rückruf der ersten veraltet an); `wlan_lesen` zeigt `vorher=<n>`
  (Merker der Neuanmeldung).
- **Tests:** `WlanwacheTest` (Robolectric) bildet die Reihenfolgen nach – zweifach, dreifach, mit veralteten Rückrufen
  dazwischen und danach, ein Handle, der nicht wiederkommt, Trennen; mit der Wache von 1.1.12 rot (4 von 6).

## 1.1.12 – Befunde Emulator-Feature-Test 12 (Y-B1…Y-B5) behoben, Ausschalten löscht jeden Prüfwert der Netze, „Verbunden seit“ bleibt, Ablehnungshinweis übersteht den Neuaufbau (versionCode 44) – 27.10.2026

**Version 1.1.12 (versionCode 44; Update-Probe 1.1.12-probe, vc 45).** Grundlage:
`docs/GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 12 (1.1.11, WLAN-Standortrecht)“ (§6, §11 Y-B1…Y-B5; Belege
`emutest20`). 1.1.11 ist am Emulator in allen Tabellenzeilen bestätigt (kein Absturz, kein Rückschritt, kein
Klartextname außerhalb der Live-Zeile). Kein neuer Umfang, kein neues Recht, keine Manifest-Änderung. Einzelheiten:
`docs/changelog-teile/1.1.11-wlan-standort.md` §9; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den
Feature-Test 13 am Ende des Berichts („Umsetzung in 1.1.12“).

- **Y-B3 (niedrig, Datenschutz-Zusage):** „Netznamen prüfen“ ausschalten (mit PIN) löscht jetzt **jeden** aus Netznamen
  abgeleiteten Prüfwert im Wächter. Bis 1.1.11 blieben die Netzkennung der Sitzungen (Liste „Letzte unsichere
  Verbindungen“), die Drossel-Eimer je Netz und die vertrauten Netze stehen, obwohl Rückmeldung, Protokollzeile und
  Karte „Prüfwerte der Netze gelöscht“ sagten. Verlauf, gespeicherte WLANs samt Grundlinie, vertraute Netze und das Netz
  der Lage fallen weg; Sitzungen und Drossel gehen in die namenlose Form ohne Recht über (Liste bleibt ohne Netzkennung,
  die Drossel gilt je Sicherheitsart weiter – keine Doppelmeldung, kein Fehlalarm, eine laufende Sitzung meldet nicht
  neu). Was im Protokoll steht, bleibt (Hash-Kette). Rückmeldung, Sicherheitszeile, Karte, Dialog und `PRIVACY.md` sagen
  das jetzt ehrlich.
- **Y-B1 (niedrig):** „Verbunden seit“ sprang bei jedem Öffnen der WLAN-Seite auf die Öffnungszeit – die Wache vergaß
  beim Neuanmelden die Verbindungen. Jetzt behält dieselbe Verbindung Beginn, „bekannt“ und Lage beim Verbinden (Logcat
  „… (schon da, Beginn behalten)“); auch nach einem Prozess-Neustart bleibt der Beginn (Lage merkt sich die Verbindung).
- **Y-B5 (niedrig):** der Hinweis „Standortrecht abgelehnt“ mit „Erneut fragen“ bzw. „Android fragt nicht mehr“ ging
  verloren, sobald die WLAN-Seite neu entstand (erneutes Öffnen über Meldeziel bzw. Mitteilung, Zurück und wieder hin –
  im Test nach dem Sprachwechsel). Das Ergebnis der Anfrage merkt sich jetzt der Prozess; es verschwindet mit erteiltem
  Recht.
- **Y-B2 (sehr niedrig):** „Netzname: nicht lesbar – …“ und der Wächterzustand nennen den Grund je Lage (Recht fehlt,
  nur ungefähr, Standortfunktion aus, Funktion aus bei erteiltem Recht, Hintergrund); en nicht mehr „location permission
  or location missing“.
- **Y-B4 (sehr niedrig):** der erklärende Dialog sagt bei erteiltem Recht nicht mehr „Danach fragt Android …“; fragt
  Android nicht mehr, führt sein Knopf in die App-Einstellungen.
- **Tests:** `WlanVergessenTest` (Eigenschaft über zufällige Verläufe mit und ohne Recht), `WlanwacheTest`
  (Robolectric), `FeatureTestZwoelfNeuaufbauTest` (echte Neuerstellung und erneutes Öffnen), `FeatureTestZwoelfTest`
  (Texte je Lage en/de, Bilder) – mit dem Code von 1.1.11 rot. Neue bzw. neu aufgenommene WLAN-Bilder.

## 1.1.11 – WLAN-Wächter mit optionalem Standortrecht (Nutzerentscheidung 26.10.2026) (versionCode 43) – 26.10.2026

**Version 1.1.11 (versionCode 43; Update-Probe 1.1.11-probe, vc 44).** Grundlage: die offene Nutzerentscheidung aus
`docs/changelog-teile/1.1.0-wlan-waechter.md` §6 – der Nutzer hat **„optional“** gewählt (Plan **E-113**). Details,
Recherche, Grenzen und Prüfanweisungen für den Feature-Test 12: `docs/changelog-teile/1.1.11-wlan-standort.md`.
**Nicht** am Emulator geprüft.

- **„Netznamen prüfen (Standortrecht)“** – neue Karte auf der WLAN-Seite. Vigil fragt das Recht **nur**, wenn der
  Nutzer die Funktion dort selbst einschaltet: erst ein erklärender Dialog (Nutzen; Kosten: Standortfunktion geräteweit,
  mehr Akku, Vigil als App mit Standortzugriff, Namen nur solange Vigil geöffnet ist; Daten: nur Prüfwerte, keine
  BSSID, kein Standort), dann der Android-Dialog (`ACCESS_FINE_LOCATION` mit `ACCESS_COARSE_LOCATION`). Abgelehnt bzw.
  „nicht mehr fragen“ ⇒ Weg in die App-Einstellungen; nur „ungefähr“ ⇒ Hinweis auf den genauen Standort. Zustand: in
  Vigil an/aus, Recht, Standortfunktion, Netzname lesbar; Standortfunktion aus ⇒ „Standort-Einstellungen öffnen“ (Vigil
  schaltet sie nie ein). Einschalten ohne PIN (Verschärfung), **Ausschalten mit frischer PIN** (vergisst die Prüfwerte
  der Netze); das Recht entziehen kann nur Android – die Karte sagt das und bietet die App-Einstellungen an.
- **Mit Recht und Standortfunktion an:** Wache mit `FLAG_INCLUDE_LOCATION_INFO` (Netzname, `networkId`), Leser mit
  `getConfiguredNetworks()` (nur in einem Wächterlauf, kein Abfragen, kein Scan). Neu: ein **neu gespeichertes WLAN
  ohne Passwort mit dem Namen eines gesicherten Netzes** ⇒ `WLAN_ZWILLING` **GEFAHR** (Befund „Konfiguration“, keine neue
  Ereignisart, einmal je Konfiguration, nie mit Klartextnamen); feste Geräte-MAC einer neuen Konfiguration ⇒
  Hinweiszeile; Grundlinie (TOFU) beim ersten Lesen ohne Alarm; Zuordnung Verbindung ↔ Konfiguration; Nachbewertung,
  wenn der Name einer offenen Verbindung erst später lesbar wird; keine Doppelmeldung an den Übergängen mit/ohne Namen.
- **Grenze (Recherche, AOSP):** ohne `ACCESS_BACKGROUND_LOCATION` gibt Android Namen und gespeicherte WLANs **nur im
  Vordergrund** heraus (App-Op `FINE_LOCATION` „Vordergrund“, der Prozessanker hat keine Standort-Fähigkeit). Kein
  Hintergrund-Standort ohne neue Nutzerentscheidung; beim Öffnen der WLAN-Seite meldet sich die Wache neu an.
- **Entzug** (außerhalb von Vigil) bzw. **Standortfunktion aus**: als Betriebsart erkannt (Rückruf, Dienststart, 6 h),
  je Art höchstens eine Zustandszeile in 24 h, „wieder aktiv“ nur danach; keine Mitteilung, keine Reaktion.
- **Datenschutz:** Netznamen nur im Speicher und als Prüfwert; der Name des verbundenen WLANs nur live auf der WLAN-Seite
  (nie gespeichert, nie in Mitteilung, Protokoll, Export, Wochenbericht, Logcat – auch `wlan_lesen` loggt nur
  „‹lesbar›“ + Prüfwert). `PRIVACY.md` nachgezogen.
- **Manifest (`:waechter`):** `+ ACCESS_FINE_LOCATION`, `+ ACCESS_COARSE_LOCATION` – kein Hintergrund-Standort, kein
  `NEARBY_WIFI_DEVICES`. Vigil gewährt sich nichts (Plan §4.1, E-112). Neue Architekturregel `WlanStandortRegelnTest`:
  Sensorrecht im Manifest nur FINE+COARSE in `:waechter`, Berechtigungsdialog nur auf der WLAN-Seite, Standort-Flagge
  nur in der Wache, `getConfiguredNetworks` nur im Leser, keine Ortsabfrage, kein Scan.
- **Debug:** `wlan_lesen` zeigt Recht, Standortfunktion, Betriebsart und die Zahl gespeicherter Netze (ohne Namen); neu
  `wlan_ort --es fall entzug|standort_aus|aktiv|aus`, `wlan_konfig --es ssid … --es sicherheit …`.
- **Tests:** `WlanStandortTest` (Kern, 12), `WlanLeserTest` (Robolectric, 4), `WlanStandortUiTest` (Bilder Karte/Seite/
  Dialog de/en und 200 %, Abläufe, Englisch), Proben `NachtestSechsTest`, Konsist `WlanStandortRegelnTest`.

## 1.1.10 – Befunde Emulator-Feature-Test 10 (W-B1…W-B3) behoben, Lock Task schon beim Start der Kiosk-Fläche, Kiosk-Wache, Anheften geprüft, Wachhund im Boot-Weg (versionCode 42) – 26.10.2026

**Version 1.1.10 (versionCode 42; Update-Probe 1.1.10-probe, vc 43).** Grundlage:
`docs/GERAETETEST-EMULATOR-2026-10-25.md` „Feature-Test 10 (1.1.9, Bestätigung)“ (§2/§3 Tabelle V, §5 r8test, §7 Logcat,
§8 FallbackHome/BAL, §9 Befunde, §11 Gesamttabelle; Logcat `emutest18/lc/v-2.log`, `v-3.log`, `v-5.log`, `v-10.log`,
`v-12.log`). Kein neuer Umfang. Die Ursachen sind im Logcat und im AOSP-Quelltext (android15-release:
`ActivityTaskSupervisor`, `LockTaskController`, `ParsedActivityImpl`, `SafeActivityOptions`, `UserController`,
`UserManagerService`, `DevicePolicyManagerService`, `BackgroundActivityStartController`, `WindowProcessController`)
bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 11 (Bestätigung) am Ende des
Berichts („Umsetzung in 1.1.10“). 1.1.9 bleibt am Emulator bestätigt (V-B1 im Normalfall behoben, kein Rückschritt
gegenüber 1.1.8).

### Befunde

- **W-B1 V-B1 nur teilweise behoben: ein Fremdstart in den ersten Sekunden hielt die Einstellungen 12…22 s ohne Lock
  Task vorn (mittel, Funktion/Sicherheit).** **Ursache (Logcat und Code):** 1.1.9 heftete erst in `onResume` an – nach
  dem Lesen auf dem Lesefaden und hinter dem ersten Frame auf dem Hauptfaden (am Emulator 2…9 s). V-12: Android startet
  die Fläche 17:35:54,996 als Startbildschirm, `onCreate` 55,880, `onResume` 56,214; `am start … Settings` 57,276
  pausiert sie (`wm_pause_activity … userLeaving=true`), die Entscheidung kommt erst 58,120 („nach 1672 ms“), Android
  lehnt `startLockTask()` 58,096 ab („Invalid task, not in foreground“), `onPause` erreicht die App erst 59,249. Der
  Vorlauf zeigte die Fläche genau einmal, `entscheiden` heftete nur an, solange die Fläche noch `RESUMED` war – niemand
  holte sie zurück, bis der Betriebsstart sie 19,2 s nach dem Entsperren wieder zeigte. Variante V-2: die Einstellungen
  lagen schon vor dem Entsperren vorn; der Start der Fläche aus dem Vorlauf (38,508) wartete auf die Pause der
  Einstellungen, Android startete sie 39,018, der nächste Fremdstart 39,220 kam vor das Anheften. **Entscheidung
  (geprüft wurden alle vier Ansätze des Auftrags):** (1) **Start direkt in den Lock Task – als Manifest-Attribut**
  `android:lockTaskMode="if_whitelisted"` an der `KioskActivity`, nicht als `ActivityOptions.setLockTaskEnabled(true)`.
  AOSP: `ActivityRecord.getLockTaskLaunchMode(aInfo, options)` – die Option wirkt nur bei Vigils eigenen Starts; nach
  einem Neustart startet aber oft Android selbst die Fläche als Startbildschirm (V-3, V-12, V-13: `START …
  flg=0x10000100 cmp=…KioskStartAlias`), dort gibt es keine Optionen; außerdem wirft
  `SafeActivityOptions.checkPermissions` eine `SecurityException`, wenn Vigil nicht in der Freigabeliste steht (Kiosk
  aus). Das Attribut erbt der Alias (`ParsedActivityImpl.makeAlias`: `alias.lockTaskLaunchMode =
  target.getLockTaskLaunchMode()`), die Startbildschirm- Aufgabe bekommt bei Freigabe `LOCK_TASK_AUTH_LAUNCHABLE`
  (`LockTaskController.getLockTaskAuth`), und `ActivityTaskSupervisor.realStartActivityLocked` sperrt sie beim Start
  selbst (`startLockTaskMode(task, false, 0)` → `setLockTaskMode(…, LOCKED, andResume = true)`: holt sie nach vorn) –
  **vor** `onCreate`, unabhängig vom Hauptfaden der App, egal ob Vigil oder Android sie startet; ein danach gestarteter
  Fremdstart ist ein Lock-Task-Verstoß (STANDARD `BlockedAppActivity`, STRENG `result code=101`). Ohne Freigabeliste
  (Kiosk aus) ist die Fläche eine gewöhnliche Activity (`LOCK_TASK_AUTH_PINNABLE`). `stopLockTask()` der Fläche bleibt
  erlaubt (`mLockTaskUid` 0 ⇒ Vergleich mit `effectiveUid`), das Beenden erst nach gelöstem Lock Task (T-B1) bleibt;
  setzt der Kioskpfad die Freigabeliste bei laufender Fläche erneut (Betriebsstart), sperrt Android eine oben laufende
  Fläche ebenfalls (`updateLockTaskPackages`, „package updated“). Damit ist der Wettlauf für **jeden Start** der Fläche
  geschlossen. Offen bleibt nur, dass ein Fremdstart den Start der Fläche **überholt**, bevor Android sie startet (Pause
  der bisher oberen Activity, 50…600 ms, V-2) – dafür (4). (2) **Anheften auch beim Wiederkehren**
  (`onTopResumedActivityChanged`, `onStart`, `onWindowFocusChanged`): nicht als eigener Auslöser übernommen – nach (1)
  gibt es für neue Instanzen nichts mehr anzuheften, jede Rückkehr einer lebenden Fläche nach vorn läuft ohnehin durch
  `onResume` (die anderen Rückrufe kommen danach und hätten nur ein zweites Lesen ausgelöst); „vorn, aber nicht
  gesperrt“ deckt (4). (3) **Nach dem Anheften prüfen** (`Anheftpruefung`): W-B2. (4) **Kiosk-Wache**
  (`Kioskwache`/`Anheftwache`/`Wachregel`): ein eigener Hintergrundfaden (`vigil-kiosk-wache`, nicht Strang, nicht
  Hauptfaden), angestoßen beim Prozessstart (Vorlauf), wenn eine Fläche entsteht, wenn sie ohne Lock Task pausiert wird,
  nach einem abgelehnten Anheften und nach einem Austritt ohne Nachweis; alle 0,5 s höchstens 20 s, eine laufende Wache
  wird nie verlängert. Sie endet bei `LOCKED`/`PINNED`, „Kiosk aus“ und sobald die Fläche den Lock Task löst
  (PIN-Ausgang, Notausgang); sie **wartet**, solange die Notruf-Wahl offen ist, ein Anruf läuft
  (`TelecomManager.isInCall`, Recht `READ_PHONE_STATE` vorhanden; nicht feststellbar ⇒ wie ein Anruf) oder der
  Sperrbildschirm davor liegt, und solange die Freigabeliste fehlt. Sonst: ist die Fläche vorn, liest sie neu und heftet
  an; ist sie nicht vorn, zeigt die Wache sie erneut (Startbildschirm-Intent – eine lebende Instanz bekommt ihn als
  `onNewIntent`, keine neue Activity), frühestens 1 s nach dem letzten Zeigen, es sei denn, die Fläche kam inzwischen
  nach vorn; ohne lebende Fläche höchstens 2 neue Instanzen je Wache. **Notruf-Vorrang** (Teil von W-B1): solange die
  aus der Fläche geöffnete Notruf-Wahl offen ist, zeigt nichts in Vigil die Fläche (`KioskActivity.zeigen`: Vorlauf,
  Betriebsstart, Reaktion, Austritt, Wache) – bis 1.1.9 holte der Betriebsstart (10…25 s nach dem Entsperren) die Fläche
  über eine in den ersten Sekunden geöffnete Notruf-Wahl (im Modell belegt). Freigegeben wird erst mit dem ersten
  `onResume` nach einer Pause (ein noch wartendes `onResume` von vorher zählt nicht).
- **W-B2 `Kiosk-Bildschirm: ANGEHEFTET` stand im Log, obwohl Android `startLockTask()` ablehnte (niedrig).**
  **Ursache:** `startLockTask()` ist ein Einweg-Aufruf (`IActivityClientController.startLockTaskModeByToken` `oneway`);
  die Prüfung `ActivityTaskManagerService.startLockTaskMode` („Invalid task, not in foreground“) läuft im System, die
  App erfährt nichts, 1.1.9 loggte gleich nach dem Aufruf. **Fix:** `Anheftpruefung` – nach dem Aufruf alle 100 ms
  `lockTaskModeState`, höchstens 1 s; `ANGEHEFTET (nach … ms, STANDARD, Merkmale 119, LOCKED nach … ms)` erst, wenn
  Android den Lock Task meldet, sonst `Kiosk-Bildschirm: Anheften abgelehnt (Lock Task NONE … ms nach startLockTask,
  Fläche vorn|nicht vorn) – die Kiosk-Wache versucht es erneut`, und die Wache stößt einen neuen Versuch an (Lesen und
  Entscheiden wie in `onResume`). Hat Android die Fläche beim Start schon gesperrt, steht `SCHON (LOCKED, nach … ms,
  STANDARD, Merkmale 119)`.
- **W-B3 Nebenbefund K-3 aus 1.1.9 nicht behoben: im Boot-Weg fehlte „Wachhund: Prozessstart schon früh gezählt“, ohne
  Kiosk „Wachhund: 1 Prozessstart(s) in 60 s“ (niedrig).** **Geklärt: nicht nur die Logzeile – ohne Kiosk blieb die
  Zählung des Boot-Starts aus** (keine Wachhund-Marke), mit Kiosk zählte der frühe Schritt, nur die Zeile der
  Ankerbindung fehlte; mit ihr gingen die ersten Netz-, USB- und SIM-Signale des Ankers verloren. **Ursache (Hypothese
  des Testers bestätigt, AOSP und Logcat):** Android entsperrt in zwei Stufen – `RUNNING_UNLOCKING` (CE-Speicher offen,
  App-Daten vorbereitet, `SystemServiceManager.onUserUnlocking` ⇒ `DevicePolicyManagerService.handleUnlockUser` bindet
  den Anker, „unlock-user“), danach `RUNNING_UNLOCKED`; `UserManager.isUserUnlocked()` meldet erst dann `true`
  (`UserManagerService.LocalService.isUserUnlocked`). V-10: `ssm_user_unlocking` 17:29:36,056, `uc_finish_user_unlocked`
  36,447, „Prozessanker gebunden“ (Ende seines `onCreate`) 36,625 – `Direktstart.nachholen` im `onCreate` sah `false`,
  `ANKER_GEBUNDEN` stand vor der Startroutine und fand keinen Leser. Die Anleitung von 1.1.9 hatte richtig erwartet;
  falsch war der Code (und sein Test, der den Anker erst nach `isUserUnlocked() == true` entstehen ließ). **Fix:**
  `Direktstart.nachholen(…, ceKomponente = true)` aus Komponenten, die **nicht** `directBootAware` sind (Prozessanker,
  Device-Admin-Empfänger, Kiosk-Fläche): Android erzeugt sie erst ab `RUNNING_UNLOCKING`, ihr Dasein belegt den offenen
  CE-Speicher – sie holen den Start auch vor `isUserUnlocked()` nach. Logzeile dann `Nutzer entsperrt: Prozessstart vor
  Prozessanker nachgeholt (Entsperrung läuft, CE-Speicher offen)`. Der `directBootAware` Richtlinien-Empfänger prüft
  weiter selbst (puffert in `RUNNING_UNLOCKING` im DE-Speicher). Konsist prüft, dass `ceKomponente = true` nur in diesen
  drei Dateien steht und keine der Komponenten `directBootAware` ist.

### BAL, Bremse, Notruf, Beenden

- **BAL:** jeder Start der Fläche aus Vigil (Vorlauf, Wache, Betriebsstart, Austritt; auch vom Hintergrundfaden) läuft
  unter derselben UID wie bisher, `BAL_ALLOW_VISIBLE_WINDOW` bzw. – ohne sichtbares Fenster –
  `BAL_ALLOW_ALLOWLISTED_COMPONENT` (`BackgroundActivityStartController`: `isDeviceOwner(callingUid)`); Feature-Test 10:
  `BAL_BLOCK` 0. Die Sperre beim Start ist kein Start (kein BAL).
- **Bremse:** sie zählt neue Instanzen (`onCreate`). Ein Zeigen einer lebenden Fläche ist `onNewIntent`
  (`ActivityStarter.recycleTask`/`deliverNewIntent`, `wm_new_intent`), zählt also nicht; ohne lebende Fläche erzeugt die
  Wache höchstens 2 Instanzen in 20 s (Grenze 10 in 10 s). `rapidActivityLaunch` zählt nur echte Starts
  (`realStartActivityLocked`, Abstand < 500 ms, über 200 in Folge) – die Wache startet keine neuen Instanzen im Takt.
- **Notruf:** die Wache zeigt nie über einer offenen Notruf-Wahl, einem Anruf oder dem Sperrbildschirm; `zeigen` hält
  sich zurück. Grenze (Android, vorbestehend): stirbt der Vigil-Prozess bei offener, gesperrter Notruf-Wahl, räumt
  Android die gesperrten Aufgaben ab, auch die Notruf-Wahl (`LockTaskController.clearLockedTask`).
- **Beenden:** der Pfad schreibt „aus“, dann löst die Fläche (`flaecheLoesen`, T-B1); die Wache endet dabei sofort
  (`Kiosk-Wache: aus (Beenden läuft …)` bzw. `(Kiosk aus …)`), danach wird nichts mehr gezeigt oder angeheftet.
  Kiosk-Ende erst nach gelöstem Lock Task und zurückgenommenem Alias, HOME ohne Schleife, P-B1 – unverändert.

### Tests

- app `FeatureTestZehnModellTest`: Modell mit virtueller Uhr, **Android als Test-Doppel** (Entsperren in zwei Stufen,
  Anker in `RUNNING_UNLOCKING`, FallbackHome, Start wartet auf die Pause der oberen Activity und kann überholt werden,
  `onNewIntent` für die lebende Startbildschirm-Fläche, Fremdstart pausiert sie vor dem Anheften, `startLockTask()`
  einweg und abgelehnt, wenn nicht vorn, Lock-Task-Zustand über den Handler, Sperre beim Start bei `if_whitelisted`,
  `updateLockTaskPackages`, BlockedAppActivity/101, erster Frame 0,1…9 s, Prozess-Tod mit `clearLockedTask` und Neustart
  des leeren Startbildschirms, Eingaben nach den Lebenszyklus-Nachrichten); die echten `Kiosklesung`, `Kioskanheftung`,
  `Anheftpruefung`, `Anheftwache`/`Wachregel`, `Startschleife`. Eigenschaft über 2 000 zufällige Läufe (Fremdstarts 0…5
  s und später, STRENG, Prozess-Tod, Notruf, Beenden): nie „Fläche erschienen, NONE“ über 2 s, ohne Fremdstart nie über
  3 s, nach einem Fremdstart `LOCKED` binnen 2 s, nie die Einstellungen nach `LOCKED`, nie 10 Instanzen in 10 s, Notruf
  nie verdrängt, `ANGEHEFTET` nur bei `LOCKED`, nach dem Beenden nie wieder gesperrt (außerdem einmalig 30 000 Läufe
  ohne Abweichung: höchstens 29 ms bzw. 1,6 s). **Reproduktionen des Testers** (Folge A `NS v-3 2 10 20 40 58`, Folge B
  `NS v-2 0 1 2 4 6 8 12 30 50`, `NS v-12 4 30`, Escape bei Zeile 2, bei Zeile 0/1; je 300 Saaten, STANDARD und STRENG):
  1.1.10 in jedem Lauf grün; **mit der Verdrahtung von 1.1.9 rot** in 182, 283, 232, 182 bzw. 147 von 300 Läufen
  (längste Zeit ohne Lock Task je Reproduktion 22…59 s), `ANGEHEFTET` trotz Ablehnung bis zu 129-mal je Reproduktion.
  Kontrolle ohne Sperre beim Start (nur Wache und Prüfung): Wache und Prüfung halten die übrigen Eigenschaften, die
  Frist aber nicht (der erste Frame hält das Anheften bis 9,9 s auf) – deshalb die Manifest-Änderung. V-9 (Prozess-Tod
  mit Escape), Notruf in den ersten Sekunden (1.1.9 verdrängte sie durch den Betriebsstart), Kiosk aus (nichts gezeigt).
- app `FeatureTestZehnFlaecheTest` (Robolectric, echte `KioskActivity`, Kiosk-Wache auf ihrem Faden, Test-Doppel
  `AnheftenShadow` für ein abgelehntes `startLockTask()`): kein `ANGEHEFTET` bei Ablehnung, sondern „Anheften
  abgelehnt“, danach neuer Versuch und `ANGEHEFTET … LOCKED nach … ms`; pausiert ohne Lock Task ⇒ die Wache zeigt den
  Startbildschirm-Intent (ohne Komponente, keine neue Instanz); Notruf-Wahl offen ⇒ kein Zeigen, Wache wartet, nach
  Zurück frei; Lösen beendet die Wache, danach weder Zeigen noch Anheften; Kiosk aus ⇒ Wache endet; Sperre beim Start ⇒
  `neu (…, Lock Task LOCKED)`, `SCHON (LOCKED, …)`, kein `startLockTask`; Vorlauf stößt die Wache an; Manifest
  (`lockTaskMode` an der Fläche, der Alias erbt es, sonst keine Activity); W-B3 Boot-Weg mit und ohne Kiosk mit dem
  Anker vor `isUserUnlocked()` (Zeilen und Wachhund-Marke) und Kontrolle mit der Prüfung von 1.1.9. **Mit kurz
  zurückgesetztem Stand (Logzeile sofort, keine Wache, kein Notruf-Vorrang, ohne `lockTaskMode`) sind 8 der 11 Tests
  rot** (die W-B3-Fälle prüfen `Direktstart` direkt).
- app `KioskwacheTest` (Regeln, Wache mit virtueller Uhr, Frist, kein Verlängern, Abstand, neue Instanzen, Notruf,
  Beenden, Eigenschaft über 20 000 zufällige Lagen, `Anheftpruefung`); laufzeit `DirektstartTest` (Anker, Device-Admin-
  und Richtlinien-Rückruf in `RUNNING_UNLOCKING`, `ceKomponente` – **mit den Aufrufen von 1.1.9 sind die beiden
  Anker-/Admin-Tests rot**, der 1.1.9-Test mit `isUserUnlocked() == true` war grün); pruefung-architektur
  `DirektstartRegelnTest` („CE-Beleg nur aus Komponenten, die nicht directBootAware sind“). Alle Kiosk-Tests aus 1.1.7,
  1.1.8 und 1.1.9 unverändert grün.

### Sprache, Rechte, Datenschutz, Manifest

Keine neuen Kern- oder Oberflächentexte (neu sind nur Logcat-Zeilen, Wortlaut in „Umsetzung in 1.1.10“). Kein neues
Recht (`READ_PHONE_STATE` ist seit F-Rufumleitung vorhanden und selbst gewährt), kein Netzwerkcode, keine neuen Daten
(`PRIVACY.md` unverändert). **Manifest: eine Änderung** – `android:lockTaskMode="if_whitelisted"` an `.KioskActivity`
(der Alias erbt es); unvermeidbar, weil nur so Android die Fläche auch bei seinem eigenen Start als Startbildschirm
sperrt (siehe W-B1). Sonst unverändert (nicht exportiert, `singleTask`, leere Affinität, nicht `directBootAware`).

## 1.1.9 – Befund Emulator-Feature-Test 9 (V-B1) behoben, Lock Task nach dem Neustart sofort, Kiosk-Fläche liest ohne den Strang, Start im Direktstart in der richtigen Reihenfolge (versionCode 41) – 26.10.2026

**Version 1.1.9 (versionCode 41; Update-Probe 1.1.9-probe, vc 42).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 9 (1.1.8, Bestätigung)“ (§3 K-3 mit den Zeiten der vier Neustarts, §7 K-5, §9 V-B1; Logcat
`emutest17/lc/k3-lauf1.log`, `k3b-lauf2.log`, `k3c-lauf3.log`, `k3d.log`, `k4.log`, `k5.log`). Kein neuer Umfang. Die
Ursache ist im Code und im Logcat bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den
Feature-Test 10 (Bestätigung) am Ende des Berichts („Umsetzung in 1.1.9“). 1.1.8 bleibt am Emulator bestätigt (U-B1,
Bremse, U-B2); 1.1.9 ändert daran nichts.

### Befund

- **V-B1 Nach einem Neustart mit aktivem Kiosk galt der Lock Task in 3 von 6 Neustarts erst nach 20,5 / 21,9 /
  25,3 s (mittel, Funktion/Sicherheit, vorbestehend).** Die Kiosk-Fläche stand sofort als Startbildschirm vorn, aber
  `mLockTaskModeState=NONE`; `am start -n com.android.settings/.Settings` brachte die Einstellungen 16 s lang nach
  vorn. **Ursache (im Code und im Logcat bestätigt):** die Fläche las ihren Zustand in `onResume` über den einen Strang
  (`dienste.strang.einreihen`) und heftete erst danach an. Nach einem Neustart startet Android den Prozess im
  Direktstart (Policy-Engine-Rückruf), der Start der Application wartet auf `ACTION_USER_UNLOCKED`, und Android startet
  die Fläche als Startbildschirm ungefähr gleichzeitig. Kam der Broadcast vor dem `onResume` der Fläche, stand die
  ganze Start-Arbeit vor dem Lesen: Lauf 1 „Prozessstart nachgeholt“ 15:25:54,61, Fläche 55,07, „Protokoll beim Start“
  (Prüfung der Protokollkette) erst 15:26:04,76, Selbsttest, Wachhund, Betriebsstart mit Wächterlauf bis 13,82 –
  `ANGEHEFTET` 0,13 s danach. Kam die Fläche zuerst (Lauf 2: `onResume` 15:28:16,84, „nachgeholt“ 17,16), las sie vor
  der Start-Arbeit – `ANGEHEFTET` 17,16. Daher 3 schnelle, 3 langsame Läufe; in 1.1.7 nach dem Logcat gleich. Dasselbe
  nach einem Prozess-Tod im Kiosk (K-4: die neue Fläche 15:41:54,98, `ANGEHEFTET` erst nach dem Betriebsstart 59,70).
  **Entscheidung:** kein eigener Zustand im gerätegeschützten Speicher und keine `directBootAware`-Fläche – die Fläche
  kann vor der ersten Entsperrung gar nicht laufen (nicht `directBootAware`; Konsist: nur der Richtlinien-Empfänger ist
  es, N14 B-1), und danach ist `zustand/kiosk.json` lesbar. Der schnelle Pfad liest deshalb den **vorhandenen** Zustand,
  aber nie mehr hinter der Start-Arbeit. **Fix:** (1) **Kiosk-Lesefaden** (`Kiosklesefaden`, `Kiosklesung`): die Fläche
  liest Aktiv und Strenge auf einem eigenen Hintergrundfaden – nicht auf dem Strang, nicht auf dem Hauptfaden, mit
  einer eigenen, nur lesenden `KioskSpeicher`-Instanz auf dieselbe Datei (atomar ersetzt: alt oder neu, nie ein
  Gemisch) – und heftet gleich danach auf dem Hauptfaden an (`startLockTask()` bleibt die einzige Stelle, die Fläche).
  Wie lange der Strang belegt ist, spielt keine Rolle mehr. (2) **K-02 ohne Wartezeit:** ein unlesbarer Zustand wird wie
  bisher dreimal mit Backoff gelesen, schon nach dem ersten Fehlversuch heftet die Fläche aber **vorläufig** fail-closed
  an, falls Android es erlaubt (nie schließen, kein Ausfall); endgültig (mit Ausfall, wenn es so bleibt) erst nach dem
  letzten Versuch. (3) **Freigabeliste und Merkmale vor `startLockTask`:** geprüft – sie stehen als **eine**
  DPM-Richtlinie `lockTask` (Pakete und Merkmale zusammen) über den Neustart; Beleg im Feature-Test 9: `LOCKED` (nicht
  `PINNED`) vor dem Betriebsstart in Lauf 2, K-4 und K-5, `isLockTaskPermitted` wahr, und nach „Kiosk aus“ setzt
  Android mit der Liste auch die Merkmale zurück (`merkmale=16`). Der schnelle Pfad setzt deshalb nichts (keine zweite
  Aufrufstelle); der Kioskpfad setzt beides beim Betriebsstart wie bisher erneut (dieselben Werte – so lief es in den
  schnellen Läufen schon, der Lock Task blieb). Fehlte die Freigabe doch, heftet die Fläche nicht an (`NICHT_ERLAUBT`,
  nie das normale Bildschirm-Anheften) und wartet auf den Kioskpfad. Beim Anheften schreibt sie Zeit, Strenge und die
  gesetzten Merkmale ins Log (`Kiosk-Bildschirm: ANGEHEFTET (nach 6 ms, STANDARD, Merkmale 119)`; weichen sie vom Soll
  ab, steht es dahinter) – so ist am Gerät belegbar, dass beides schon vor dem Kioskpfad galt
  (`LockTask.merkmaleGesetzt`, nur lesend). (4) **Vorlauf beim Prozessstart** (`Kiosklesefaden.vorlauf` aus
  `VigilApplication.starten`): ist der Kiosk aktiv (oder der Zustand unlesbar und die Freigabe steht), zeigt Vigil die
  Fläche sofort, nicht erst der Betriebsstart nach der Start-Arbeit – so kommt sie auch nach vorn, wenn beim Entsperren
  eine andere Activity oben lag (dann startet Android den Startbildschirm nicht von selbst). Der Betriebsstart zeigt sie
  wie bisher noch einmal (dieselbe Instanz, `onNewIntent`). (5) Während eines laufenden Schlusses (`Kioskschluss`, er
  löst gerade den Lock Task) heftet die Fläche nie an – die Reihenfolge des Beendens aus 1.1.7/1.1.8 (erst frei, dann
  Alias aus, dann schließen) bleibt.
- **Nebenbefund „`Wachhund: Prozessstart schon früh gezählt` fehlt im Boot-Weg“ (K-3) – geprüft, ein Fehler (niedrig,
  vorbestehend).** **Ursache (im Logcat bestätigt):** Android bindet den Prozessanker (`VigilAdminService`, nicht
  `directBootAware`) gleich nach der Entsperrung, **vor** `ACTION_USER_UNLOCKED` an den dynamischen Empfänger (Lauf 1:
  Anker 15:25:54,39, „nachgeholt“ 54,61). Seine ersten Signale (`ANKER_GEBUNDEN`, Netz, USB- und SIM-Grundlinie)
  standen so vor der Startroutine auf dem Strang und fanden noch keine angemeldeten Leser – sie gingen verloren. Bei
  aktivem Kiosk fiel es nicht auf (der frühe Zählschritt zählt), bei ausgeschaltetem Kiosk fehlte der Zählschritt des
  Boot-Starts ganz. Im normalen Start reiht die Application die Startroutine immer zuerst ein (K-4 zeigt die Zeile).
  **Fix:** `Direktstart.nachholen` – Prozessanker, Device-Admin- und Richtlinien-Empfänger (nach der Sperrprüfung) und die
  Kiosk-Fläche holen einen wartenden Prozessstart vor ihrem ersten Einreihen nach, genau einmal; der späte Broadcast ist
  danach ohne Wirkung, vor der Entsperrung bleibt alles wie bisher (kein CE-Zugriff). Damit steht im Boot-Weg wie im
  Normalstart: Startroutine → `Wachhund (früh)` → Betriebsstart → „Wachhund: Prozessstart schon früh gezählt“.
- **Grenzen (ehrlich):** vor der **ersten** Entsperrung kann keine Activity von Vigil laufen. Mit sicherer
  Displaysperre deckt der Sperrbildschirm diese Zeit (nur Notruf); ohne Displaysperre entsperrt Android selbst, die
  kurze Zeit mit `FallbackHome` davor (am Emulator ≈ 1 s um `sys.boot_completed`) gehört Android – eine dort gestartete
  App holt der Vorlauf binnen ≈ 1–2 s nach der Entsperrung hinter die gesperrte Fläche. Fehlte die Lock-Task-Freigabe
  nach dem Neustart (nie beobachtet), bliebe es beim Weg über den Betriebsstart. Der Lesefaden ist ein zweiter
  Hintergrundfaden neben dem Strang; er liest nur (keine Änderung, kein Schreiben, keine DPM-Wirkung – im Test aus dem
  Quelltext geprüft).
- **Tests:** app `FeatureTestNeunModellTest` (ereignisgesteuertes Modell mit virtueller Uhr, 2 000 zufällige
  Reihenfolgen aus Direktstart, Entsperren, Anker, `USER_UNLOCKED`, Startbildschirm, Start-Arbeit 0…30 s, verzögerter
  und kurz unlesbarer Datei, Konfigurationswechsel, Prozess-Tod und einer anderen Activity vorn: nie „Fläche sichtbar,
  Lock Task NONE“ über 2 s, nie „nicht gesperrt vorn“ über 3 s nach Entsperren bzw. Prozessstart; mit der Verdrahtung
  von 1.1.8 ist das Modell rot – 1 319 von 2 000 Läufen über 2 s, bis 30 s; `Kiosklesung` mit Fehlversuchen),
  `FeatureTestNeunFlaecheTest` (Robolectric: Start-Arbeit hängt auf dem Strang ⇒ `LOCKED` binnen 2 s, während der Strang
  noch hängt; STRENG mit 800 ms verzögertem Lesen; Prozess-Tod; Konfigurationswechsel und Home; Vorlauf bei hängendem
  Strang, bei Kiosk aus, bei unlesbarem Zustand mit und ohne Freigabe; K-02 vorläufig fail-closed, ohne Freigabe offen
  mit Ausfall erst nach den Wiederholungen; Lesefaden weder Haupt- noch Strangfaden; Direktstart: die Fläche vor
  `USER_UNLOCKED` holt den Start nach; Beenden nach dem schnellen Anheften wie T-B1/U-B1; Verdrahtung im Quelltext) –
  mit dem `KioskActivity` von 1.1.8 sind 9 der 12 Tests rot (geprüft); `KioskActivityTest` („onResume liest nicht auf
  dem Hauptfaden“ ist umgekehrt: bis 1.1.8 stand dort „solange der Strang hängt, wird nicht angeheftet“ – genau V-B1);
  laufzeit `DirektstartTest` (`nachholen` genau einmal, gesperrt ohne Wirkung; Prozessanker, Device-Admin- und
  Richtlinien-Rückruf zwischen Entsperrung und `USER_UNLOCKED`: erst die Startroutine, dann ihr Signal – mit den
  Komponenten von 1.1.8 rot); pruefung-architektur `DirektstartRegelnTest` (nachholen vor dem ersten Einreihen in allen
  vier Komponenten). Die Kiosk-Tests aus 1.1.7/1.1.8 (`FeatureTestSiebenKioskTest`, `FeatureTestAcht*`) laufen
  unverändert grün; ihre Hilfen warten jetzt auch auf den Lesefaden.

### Sprache, Rechte, Datenschutz, Manifest

Keine neuen Kern- oder Oberflächentexte (neu sind nur Logcat-Zeilen: `Kiosk-Vorlauf: …`, der Zusatz hinter
`Kiosk-Bildschirm: ANGEHEFTET`, `Nutzer entsperrt: Prozessstart vor … nachgeholt`). Kein neues Recht, kein
Netzwerkcode, keine neuen Daten (`PRIVACY.md` unverändert). **Manifest unverändert** (die Fläche bleibt nicht
`directBootAware`, der Alias unverändert). Freigabeliste und Merkmale des Lock Task unverändert.

## 1.1.8 – Rückschritt aus 1.1.7 behoben (U-B1, Home im Kiosk), Bremse gegen Startschleifen, Notruf-Wahl im Kiosk (U-B2) (versionCode 40) – 26.10.2026

**Version 1.1.8 (versionCode 40; Update-Probe 1.1.8-probe, vc 41).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 8 (1.1.7, Bestätigung)“ (§2–§7 Läufe und Logcat, §11 Befunde U-B1/U-B2, §12 Übersicht; Logcat
`emutest16/lc/u1-03.log`, `u1-loop-final.log`, `live-2.log`). Kein neuer Umfang. Jede Ursache im Code und im Logcat
bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 9 (Bestätigung) am Ende des
Berichts („Umsetzung in 1.1.8“). **1.1.7 nicht freigeben.**

### Befunde

- **U-B1 „Home“ im aktiven Kiosk löste eine Endlosschleife aus (hoch, Funktion/Sicherheit/Stabilität) – ein
  Rückschritt, den 1.1.7 selbst eingeführt hat.** Die Korrektur von T-B1 ließ den Startbildschirm-Alias
  (`KioskStartAlias`) in `onCreate` die Kiosk-Fläche nach vorn holen und sich sofort schließen. **Ursache (im Code und
  im Logcat bestätigt):** (1) Android startet eine beendete Startbildschirm-Activity sofort neu (der Startbildschirm
  darf nie fehlen: „noMoreActivities“ → `START … HOME … KioskStartAlias … from uid 0`); (2) der Start der Fläche aus dem
  Alias landete beim Alias selbst – gleiche Ziel-Activity, `singleTask`, obenauf ⇒ `START … KioskActivity … result
  code=3` (an die oberste Instanz zugestellt, `wm_new_intent` auf den Alias), die echte Fläche kam nie nach vorn. Der
  Alias schloss sich, Android startete ihn neu – ≈ 28 Starts je Sekunde, kein App-Fenster bedienbar, `system_server`
  ≈ 96 % CPU, Android tötete Vigil alle ≈ 7 s (`rapidActivityLaunch`), „Exit kiosk“ und `kiosk_test aus` kamen nicht
  an, nur ein Neustart half (im Test viermal). Dieselbe Schleife lief nach einem Neustart mit aktivem Kiosk an (der
  Alias ist Startbildschirm) und endete dort nur zufällig nach ≈ 3 s. Die Robolectric-Tests von 1.1.7 bildeten das
  Verhalten des Systems nicht nach – einer schrieb „der Alias schließt sich“ sogar als Erwartung fest. **Entscheidung:**
  die Kiosk-Fläche ist selbst die Startbildschirm-Activity im Lock Task – genau **eine** Activity in **einer** Aufgabe
  (Weg 3 des Auftrags; Weg 1 allein – der Alias zeigt die Fläche – ließe zwei gesperrte Aufgaben wie in 1.1.6, deren
  Beenden T-B1 wieder öffnet; Weg 2 kann die zweite Aufgabe nicht sauber lösen, `stopLockTask` wirkt nur aus der
  ersten, und deren Lösen räumt die Startbildschirm-Aufgabe ab, die Android sofort neu startet). **Fix:** (1) Der Alias
  leitet nie mehr weiter und schließt sich nie, solange der Kiosk aktiv ist (`KioskActivity.onCreate`). (2) Vigil zeigt
  die Fläche bei aktivem Alias als Startbildschirm (`KioskActivity.zeigen`/`zeigenIntent`: `ACTION_MAIN` + nur
  `CATEGORY_HOME`, ohne Komponente, auf das eigene Paket beschränkt – Android führt sie dann als Startbildschirm in der
  Startbildschirm-Aufgabe, `type=home`); Pfad, Reaktion, Kachel, Boot und Austritt nutzen das. „Home“ trifft so dieselbe
  Instanz (`onNewIntent`), es entsteht keine neue Activity und keine zweite gesperrte Aufgabe; `stopLockTask()` der
  Fläche löst den Lock Task, ohne etwas abzuräumen. Ohne aktiven Alias (Kiosk aus, Alias nicht setzbar) bleibt der
  direkte Start. (3) **Schließen erst, wenn der Alias aus ist:** `Kioskschluss` wartet nach „frei“ zusätzlich, bis der
  Alias zurückgenommen ist (der Pfad tut das gleich nach „frei“), stößt bei einem verwaisten Alias einmal das Aufräumen
  an (K-03) und gibt nach ≈ 30 s auf – dann bleibt die Fläche offen mit dem Ausfall „Startbildschirm-Alias nach dem
  Beenden noch aktiv – Kiosk-Bildschirm bleibt offen“ (en „Home screen alias still active after ending the kiosk – kiosk
  screen stays open“); schlösse sie sich vorher, startete Android sie sofort neu. Danach zeigt Android den Launcher –
  der Lock Task ist da schon frei, also kein „App is not available“ (T-B1 bleibt behoben). (4) `LOCK_TASK_FEATURE_HOME`
  und STRENG geprüft: STRENG setzt kein `HOME` (die Home-**Schaltfläche** fehlt), der Alias ist aber auch dort
  Startbildschirm (`addPersistentPreferredActivity`, für den Neustart) – eine Home-**Taste** (`input keyevent`,
  Hardware, Bedienungshilfe) startet weiter den Startbildschirm, und der ist jetzt dieselbe Fläche. Die Prüftabelle von
  1.1.7 (U-3 b „HOME ohne Wirkung“) war dafür falsch und ist in den neuen Prüfanweisungen korrigiert. **Tests:** app
  `FeatureTestAchtHomeTest` (Robolectric mit nachgebildetem System: „Home“ stellt der lebenden Instanz zu, eine beendete
  Startbildschirm-Activity startet Android bei aktivem Alias sofort neu – mit dem `onCreate` von 1.1.7 zählt die
  Nachbildung 25 Starts statt einem, alle Tests rot; Home 1×/3×/5×/schnell, STRENG, Debug-Beenden und Beenden wie nach
  „Exit kiosk“ nach Home, verwaister Alias; Eigenschaft über Folgen aus Home, Zurück, Zeigen, Prozess-Tod und
  Neuaufbau, dann Beenden: nie mehr Starts als erlaubt, immer LOCKED, am Ende frei, Alias aus, kein Neustart),
  `KioskschlussStartbildschirmTest` (schließen nie bei aktivem Alias, begrenzt, Eigenschaft), `FeatureTestAchtManifestTest`
  (Fläche `singleTask`, leere Affinität, nicht exportiert, ohne Filter; Alias auf die Fläche, erbt `singleTask`, aus,
  genau `MAIN`/`HOME`/`DEFAULT`, eingeschaltet der einzige Startbildschirm-Kandidat des Pakets); der Test von 1.1.7
  „der Alias schließt sich“ ist umgekehrt (`FeatureTestSiebenKioskTest`).
- **Schutz gegen solche Schleifen – warum der Wachhund nicht griff.** **Ursache (im Logcat bestätigt):** der Wachhund
  (#47, K-06) zählt Prozessstarts erst, wenn der Strang das Signal `ANKER_GEBUNDEN` erreicht – hinter Startroutine und
  Betriebsstart (Selbstgewährung, Abgleich, Wächterlauf), auf dem belasteten Emulator länger als die ≈ 7 s, die Android
  Vigil in der Schleife leben ließ (der Prozess kam bis zum Wächter `DATENTRAEGER`, dann `am_kill … rapidActivityLaunch`):
  kein einziger Zählschritt, keine Auslösung. **Fix:** (1) **Bremse gegen Startschleifen** (`kern/automatik/Startschleife`):
  jede neue Instanz der Kiosk-Fläche wird im Hauptfaden gezählt (`Kioskbetrieb.flaecheGestartet` aus `onCreate`; „Home“
  auf die bestehende Fläche zählt nicht); 10 neue Instanzen binnen 10 s lösen **einmal** den Notausgang aus – derselbe
  wie bei der Absturzschleife (`Kioskpfad.absturzschleifeLoesen` mit der Art „Startschleife“: Lock Task über die Fläche
  lösen, Alias aus, eigene Restriktionen zurück, Freigabeliste leer, Zustand aus), ehrlich gemeldet: Protokoll „Kiosk
  gelöst (Startschleife): Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht“, Ausfall „Kiosk nach Startschleife gelöst:
  …“ (en „Kiosk released after start loop: Kiosk screen: start limit 10 within 10 s reached“). Danach schweigt sie, bis
  10 s lang keine neue Instanz kam. Kein Fehlalarm: neu erzeugt wird die Fläche nur beim Kiosk-Start, nach einem
  Prozess-Tod und bei einem Konfigurationswechsel. (2) **Prozessstart früh zählen:** bei aktivem Kiosk zählt
  `Dienste.startenAufStrang` den Prozessstart gleich nach der Startroutine und **vor** dem Betriebsstart
  (`Kioskbetrieb.prozessstartFrueh`), einmal je Prozess; die spätere Ankerbindung zählt dann nicht doppelt („Wachhund:
  Prozessstart schon früh gezählt“). Ohne Kiosk bleibt es beim Zählen über die Ankerbindung. **Grenze (ehrlich):** stirbt
  der Prozess schon vor dem Ende der Startroutine (≈ 1,5 s), zählt auch das nicht – eine solche Schleife fängt die
  Bremse nur, wenn sie über neue Instanzen der Fläche läuft. **Debug:** `startschleife_test [--ei anzahl 10]` (die echte
  Schleife gibt es nicht mehr). **Tests:** kern `StartschleifeTest` (die Schleife von 1.1.7 nach 10 Starts in < 0,4 s
  erkannt, genau einmal; Normalbetrieb nie; Ruhe macht wieder scharf; Eigenschaft über zufällige Abstände), `KioskTest`
  (Notausgang mit der Art „Startschleife“, Protokoll ehrlich); app `FeatureTestAchtBremseTest` (10 neue Instanzen ⇒
  Kiosk gelöst, Ausfall-Wortlaut; Abstand 1,2 s und viele Home-Intents ⇒ nie; früher Zählschritt einmal je Prozess,
  Ankerbindung nicht doppelt, ohne Kiosk wie bisher; Reihenfolge im Dienststart).
- **U-B2 Der Notruf-Knopf der Kiosk-Fläche öffnete im Emulator nur „Phone is not available right now“ (mittel,
  Funktion, vorbestehend).** **Ursache (im Logcat bestätigt):** der Knopf öffnete die System-Telefon-App (`ACTION_DIAL
  tel:112`, `com.google.android.dialer`) im Vertrauen darauf, dass AOSP `LockTaskController.isEmergencyCallTask` sie im
  Lock Task zulässt [Wissen]; im gesperrten Zustand prüft Android aber jede Activity vorab gegen die Freigabeliste
  (`ActivityStartInterceptor`, `isActivityAllowed`) und ersetzt ein nicht freigegebenes Paket durch `BlockedAppActivity`
  – die Notruf-Ausnahme greift dort nicht. **Fix:** der Knopf öffnet zuerst die **Notruf-Wahl des Systems**
  (`ACTION_DIAL_EMERGENCY`, vorbelegt mit 112, fest an das Paket gerichtet – dieselbe Activity wie hinter der
  Notruf-Taste des Sperrbildschirms, auf AOSP/Pixel `com.android.phone/.EmergencyDialer`; sie wählt nur Notrufnummern),
  und **nur deren Paket** kommt in die Lock-Task-Freigabeliste (`LockTask.notrufPaket`: erste System-Activity für die
  Aktion, nur System-Apps, nie Vigil; `vorbereiten` setzt Vigil + dieses Paket). Die normale Telefon-App bleibt gesperrt
  – auf AOSP/Pixel ist das trennbar. Erst ohne Notruf-Wahl fällt der Knopf auf die Telefon-App bzw. den Hinweis
  „Notruf über den Sperrbildschirm“ zurück. Texte: „Öffnet die Notruf-Wahl mit 112 …“ / „Opens the emergency dialer with
  112 …“, Hinweis „Notruf-Wahl nicht startbar – …“ / „Emergency dialer cannot be started – …“. **Grenzen (ehrlich):**
  liegt die Notruf-Wahl bei einem Hersteller in der Telefon-App selbst, ist im Kiosk diese eine App erreichbar („Notruf
  nie blockieren“ geht vor E-12); andere Activities des Pakets der Notruf-Wahl (auf AOSP etwa Anrufeinstellungen aus
  einer Mitteilung – nur in STANDARD/SCHNELL, die Mitteilungen zeigen) können sich im Kiosk öffnen, andere Apps nicht;
  der Anrufbildschirm während eines echten Notrufs (die Telefon-App startet ihn) ist am Emulator nicht prüfbar und nie
  zu prüfen (Plan: Notrufpfad nie bedienen) – das bleibt L2C am echten Gerät (Core-M6). **Tests:** app
  `FeatureTestAchtNotrufTest` (System-Notruf-Wahl zuerst, mit 112 und Paket; Freigabeliste Vigil + Notruf-Wahl, nie die
  Telefon-App; eine fremde App mit demselben Filter nie; `vorbereiten` setzt die Liste und Vigil bleibt erlaubt).

### Sprache, Rechte, Datenschutz, Manifest

Neue Kern-Texte mit englischer Übersetzung (`Kernmuster`, `strings_kernmuster.xml`): `km_ki_startgrenze`,
`km_ki_start_aber`, `km_ki_start_aus`, `km_ki_alias_offen`, `km_bn_startschleife`; geprüft von den Erzeuger-Proben
(`NachtestSechsTest`, Quelltext-Literale und eine neue Wortlaut-Probe). Geänderte Oberflächentexte des Notruf-Knopfs
(de/en). Kein neues Recht (die Notruf-Wahl braucht keins), kein Netzwerkcode, keine neuen Daten. **Manifest:** `:geraet`
`<queries>` um `android.intent.action.DIAL_EMERGENCY` ergänzt (dokumentiert die Sichtbarkeit der Notruf-Wahl; Vigil hat
ohnehin `QUERY_ALL_PACKAGES`); `KioskActivity`/`KioskStartAlias` unverändert (singleTask, leere Affinität, Alias
standardmäßig aus) – das neue Verhalten kommt aus der Startform und dem Schluss, nicht aus dem Manifest. **Freigabeliste
des Lock Task:** Vigil **und** die Notruf-Wahl des Systems (bis 1.1.7 nur Vigil).

## 1.1.7 – Befund Emulator-Feature-Test 7 26.10.2026 (T-B1) behoben, Kiosk-Ende erst nach gelöstem Lock Task (versionCode 39) – 26.10.2026

**Version 1.1.7 (versionCode 39; Update-Probe 1.1.7-probe, vc 40).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 7 (1.1.6, Bestätigung)“ (R-3 Kiosk, §12 Befund T-B1, Logcat `lc/live-1.log` 10:41:03). Kein neuer Umfang.
Die Ursache ist im Code und im Logcat bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den
Feature-Test 8 (Bestätigung) am Ende des Berichts („Umsetzung in 1.1.7“).

### Befund

- **T-B1 Kiosk beenden nach „Home“ im Kiosk zeigte einmal „App is not available“ und blieb gesperrt (niedrig,
  Funktion).** **Ursache (im Code und im Logcat bestätigt, nicht durch 1.1.6):** `Kioskpfad.aufraeumen` nahm beim
  Beenden zuerst den Startbildschirm-Alias zurück und leerte dann die Freigabeliste (`setLockTaskPackages([])`),
  während der Kiosk noch gesperrt war. Android räumt dann die gesperrten Kiosk-Aufgaben im selben Aufruf ab
  (`wm_finish_activity … clear-task-all`) und holt den Startbildschirm nach vorn – der war nach „Home“ der
  Kiosk-Alias und ist jetzt wieder der Launcher –, setzt den Lock-Task-Zustand aber erst danach über einen eigenen
  Handler auf NONE [Wissen, AOSP `LockTaskController.updateLockTaskPackages` → `removeLockedTask` →
  `mHandler.post(performStopLockTask)`]. Gewinnt der Start des Launchers den Wettlauf, gilt er als gesperrte fremde App:
  Android setzt `BlockedAppActivity` („App is not available – Pixel Launcher is not available right now“) als
  Startbildschirm-Ersatz, und weil diese im Lock Task immer starten darf, war der Zustand danach wieder LOCKED (Task
  `type=home A=1000:android`, Signal `SPERRMODUS_EIN {paket=android}`) – bis „OK“. Im Logcat liegt der Start des
  Launchers ≈ 600 ms vor „Richtlinie lockTask aufgehoben“; in drei von vier Läufen gewann Android. „Home“ im Kiosk
  verschärfte es: der Alias lag als **zweite** gesperrte Aufgabe obenauf (Startbildschirm-Aufgabe). `singleTask` der
  `MainActivity` (1.1.6) spielt nicht hinein (andere Affinität, kein Kiosk-Task). **Fix:** (1) **Erst lösen** – der
  Pfad bittet die lebende Kiosk-Fläche, `stopLockTask()` zu rufen (`KioskActivity.flaecheLoesen`, Hauptfaden), und
  wartet begrenzt auf `lockTaskModeState == NONE` (`Kioskgeraet.sperreLoesen`, `:geraet/LockTask`, Ablauf
  `kern/automatik/Sperrende`: alle 50 ms lesen, höchstens drei Anforderungen, ≈ 3 s; „unlesbar“ gilt nie als frei).
  Die Fläche bleibt dabei vorn, Android räumt keine Aufgabe ab und startet keinen Startbildschirm. **Erst danach**
  Alias aus (eine Home-Taste in der Zwischenzeit führt noch in den Kiosk, nie in einen gesperrten Launcher),
  eigene Restriktionen zurück, Freigabeliste leer (räumt jetzt nichts mehr ab). (2) **Dann schließen** – die Fläche
  schließt sich nur bei NONE (`Kioskschluss`, nicht blockierend über einen Handler, auch nach „Exit kiosk“ mit PIN und
  beim Lesen „Kiosk aus“); bleibt der Lock Task gesperrt, bleibt sie offen und meldet den Ausfall „Lock Task nach dem
  Beenden nicht gelöst – Kiosk-Bildschirm bleibt offen“ (en „Lock task mode not released after ending the kiosk – kiosk
  screen stays open“) – nie ein gesperrtes Gerät ohne Kiosk-Fläche. (3) **Home im Kiosk** startet weiter den Alias;
  der zeigt keine eigene Fläche mehr, sondern holt die eine Kiosk-Fläche nach vorn und schließt sich – im Lock Task
  liegt nur noch **eine** Kiosk-Aufgabe (bis 1.1.6: `topResumedActivity` = `KioskStartAlias`, jetzt `KioskActivity`).
  (4) **Notausgang:** ohne lebende Fläche (Prozess neu, Absturzschleife) bleibt das Leeren der Freigabeliste der
  Ausweg (Aussperrschutz); danach prüft `sperreFrei` begrenzt, ob Android dauerhaft frei meldet (≈ 0,75 s stabil, im
  Wettlauf war es kurz frei und danach wieder gesperrt); bleibt es gesperrt, steht „Lock Task“ unter den offenen
  Schritten („Kiosk beendet, offen: [Lock Task]“ im Protokoll). Gilt für jeden Weg: Fläche „Exit kiosk“ mit PIN oder
  Code, Kachel-Entschärfen, Debug `kiosk_test aus`, Kiosk-Boot ohne prüfbaren Ausstieg und Absturzschleife (K-06; dort
  schließt sich eine lebende Fläche danach selbst, `KioskActivity.flaecheSchliessen`). **Tests:** kern
  `SperrendeTest` (nachgebildeter `lockTaskModeState`, der verzögert auf NONE wechselt: gelöst erst danach, erneut
  angefordert, begrenzt, ohne Fläche sofort gescheitert, unlesbar nie frei, „nur kurz frei“ zählt nach der Freigabe
  nicht; Eigenschaft über zufällige Verzögerungen), `KioskendeTest` (nachgebildetes Android samt Wettlauf der
  Freigabeliste und Home-Druck: Reihenfolge „sperre loesen → startbildschirm false → freigeben“, Gegenprobe der alten
  Reihenfolge reproduziert T-B1, Notausgang nachgeprüft und ehrlich offen; Eigenschaft: nie „Fläche weg, Lock Task
  gesperrt“, nie unbemerkt gesperrt), `KioskTest` (Reihenfolge), app `KioskschlussTest` (schließen nur bei NONE,
  Eigenschaft über zufällige Verzögerungen) und `FeatureTestSiebenKioskTest` (Robolectric: der Pfad wartet auf die
  lebende Fläche, Freigabeliste erst nach NONE; verzögertes NONE – erst dann geschlossen; bleibt gesperrt – Fläche
  offen, Ausfall; Home im Kiosk – Alias holt die eine Fläche nach vorn, bleibt gesperrt; Rückschritt Wachhund K-06),
  geraet `LockTaskSperreTest`; bestehende `KioskActivityTest` (Kiosk-Start, Notruf-Knopf, Austritt ohne Nachweis)
  unverändert grün.

### Sprache, Rechte, Datenschutz

Ein neuer Kern-Text (der Ausfall oben) mit englischer Übersetzung (`km_ki_sperre_offen`, `Kernmuster`), geprüft von
den bestehenden Erzeuger-Proben (`NachtestSechsTest`). Kein neues Recht, kein Netzwerkcode, keine neuen Daten.
**Manifest unverändert** (der Alias bleibt `activity-alias` auf `KioskActivity`, standardmäßig aus).

## 1.1.6 – Befunde Emulator-Feature-Test 6 26.10.2026 (P-B1, P-B2) behoben, genau eine Haupt-Activity, Typ im Protokoll-Detail übersetzt (versionCode 38) – 26.10.2026

**Version 1.1.6 (versionCode 38; Update-Probe 1.1.6-probe, vc 39).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 6 (1.1.5, Abschluss)“ (§11 Q-6 im r8test, §13 Befunde P-B1/P-B2 und Beobachtungen S-1…S-6, §17
Aufräumen, §19 Fazit). Kein neuer Umfang. Jede Ursache im Code bestätigt; am Emulator **noch nicht** nachgeprüft –
Prüfanweisungen für den Feature-Test 7 (Bestätigung) am Ende des Berichts („Umsetzung in 1.1.6“).

### Befunde

- **P-B1 Nach dem Antippen einer Mitteilung stapelte jeder Launcher-Start eine weitere `MainActivity` (niedrig,
  Funktion).** **Ursache (im Code bestätigt):** `MainActivity` hatte den Standard-Startmodus, und `Melder.oeffnen`
  baute den Intent jeder Mitteilung aus `getLaunchIntentForPackage` – der trägt neben MAIN/LAUNCHER und der Komponente
  auch das **Paket** (AOSP `ApplicationPackageManager`; im Test belegt). Die Kachel „Leihnutzer“ nahm
  `Intent(app, MainActivity::class.java)` (ohne Aktion). Beim Antippen stellt Android den Intent per CLEAR_TOP +
  SINGLE_TOP an die Wurzel und übernimmt ihn als Identität des Tasks (`Task.setIntent`); der nächste Launcher-Intent
  (`Intent.makeMainActivity`, ohne Paket) gilt dem Task als anderer (`Task.isSameIntentFilter` → `Intent.filterEquals`
  falsch) ⇒ eine neue Instanz obenauf (im Test 5; ein Zurück von der Startseite blieb in Vigil). Ebenso nach
  `am start … ZIEL` ohne Aktion. **Fix:** (1) `MainActivity` im Manifest `launchMode="singleTask"` (Standard-Affinität
  des Pakets): genau eine Instanz an der Wurzel ihres Tasks – Launcher, Mitteilung, Kachel, „Zuletzt verwendet“, Neustart
  und fremde Starts landen in ihr; ein Meldeziel kommt über `onNewIntent` an und navigiert dort (`meldezielOeffnen`,
  O-4: „Startseite → Ziel“), ein Start ohne Ziel lässt die offene Seite stehen. (2) **Eine Intent-Form:**
  `laufzeit/Appstart` baut den Intent wie der Launcher (`Intent.makeMainActivity`, **ohne** Paket, Flags
  NEW_TASK | CLEAR_TOP | SINGLE_TOP, Ziel als Extra) – für den Melder (Meldung, Gefahr, Ausfall, Reaktion samt Knopf
  „Freigeben“, Bericht, Sammelmitteilung), die Kachel „Leihnutzer“ und die Kacheln im Leihnutzer
  (`MainActivity.intent`). Kiosk (`KioskActivity`) und Entschärfen bleiben eigene Tasks (singleTask, leere Affinität);
  FLAG_SECURE, Einführung und PIN-Dialoge unverändert (Compose in derselben Instanz, `Fensterregeln` bei jedem
  Fortsetzen); M-1 (Startseite oben mit Banner) und O-4 (ein Zurück nach Meldezielen) bleiben. **Grenze (gewollt):**
  ein Launcher-Start zeigt immer die Vigil-Oberfläche – eine aus Vigil geöffnete fremde Seite im Task von Vigil (etwa
  die App-Info aus „Apps“ oder eine offene Dateiauswahl für Export/Update) schließt er (die Auswahl gilt als
  abgebrochen); bis 1.1.5 lag sie danach obenauf. **Tests:** app `FeatureTestSechsManifestTest` (singleTask,
  Affinität des Pakets, nicht aus „Zuletzt verwendet“ ausgenommen, einzige Launcher-Activity, Kiosk/Entschärfen
  unverändert; eine Intent-Form für Mitteilung, Kachel und Launcher; die Ursache: `getLaunchIntentForPackage` mit
  Paket), `FeatureTestSechsNavigationTest` (Robolectric: `onNewIntent` in derselben Instanz – Meldeziel öffnet, Start
  ohne Ziel lässt die Seite stehen, fremder Start ohne Aktion öffnet; ein Zurück zur Startseite, danach hält die
  Navigation kein Zurück mehr), laufzeit `AppstartTest` (jede Mitteilungsart und der Knopf mit demselben Intent wie der
  Launcher, ohne Paket), Konsist `AppstartRegelnTest` (Intents auf die Haupt-Activity nur über `Appstart`).
- **P-B2 Detail einer Protokollzeile zeigte den Typ roh (sehr niedrig, Sprache).** **Ursache:** `ProtokollDetailInhalt`
  setzte den gespeicherten Namen (`k.typ`, etwa „SICHERHEIT“) ein; nur der Zeilenkopf ging über `typName`. **Fix:** das
  Detail zeigt denselben Anzeigenamen wie Liste und Filter (en „Type Security“, „Type Reaction“, „Type Event“ …, de
  „Typ Sicherheit“, „Typ Reaktion“, „Typ Ereignis“ …); die Zuordnung ist ein vollständiges `when` über `Eintragstyp`
  (ein neuer Typ braucht sein Wort), ein unbekannter Typ einer späteren Version bleibt stehen. **Test:** ui
  `FeatureTestSechsProtokollTest` (alle `Eintragstyp.entries`, en und de: Zeilenkopf und Detail gleich, nie der rohe
  Name; Filter „Security“/„Sicherheit“ gleich dem Typ); Referenzbild `protokoll_detail_loeschvermerk_en` neu
  aufgenommen („Type Security“ statt „Type SICHERHEIT“, sonst gleich).
- **Aufräumen `/sdcard/Download` (nur Bericht):** die Test-Exporte (SAF) dürfen bleiben (Testdaten des Emulators,
  signiert, keine Geheimnisse; Belege des Berichts); wer sie entfernen will, löscht sie von Hand in der App „Dateien“ –
  die Shell darf es nicht (Eigentümer ist der Speicheranbieter, S-5), Root und `pm clear` bleiben tabu. Anleitung im
  Testbericht.

### Sprache, Rechte, Datenschutz

Keine neuen Texte (vorhandene `prot_typ_*`), kein neues Recht, kein Netzwerkcode, keine neuen Daten. Manifest:
`MainActivity` `android:launchMode="singleTask"` (sonst unverändert).

## 1.1.5 – Befund Emulator-Feature-Test 5 26.10.2026 (N-B1) behoben, Export passt zum Löschvermerk, Löschvermerk lesbar, DoT in der Lernphase, ein Zurück nach Meldezielen (versionCode 37) – 26.10.2026

**Version 1.1.5 (versionCode 37; Update-Probe 1.1.5-probe, vc 38).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 5 (1.1.4)“ (§9 P-1/P-2, §11 Befund N-B1 und Beobachtungen O-1…O-6, §17 Fazit). Jede Ursache im Code
bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 6 (Abschluss) am Ende des
Berichts („Umsetzung in 1.1.5“). Teilbericht Netzauswertung ergänzt „Umsetzung in 1.1.5“ (§14).

### Befund und Beobachtungen

- **N-B1 Abgleich eines Exports mit dem Löschvermerk lieferte nie `passt=true` (niedrig, Prüfwerkzeug).** **Ursache
  (im Code bestätigt):** `Exportpruefung.ausVorkette` verlangte `ende.n == letzteN(vermerk)` und denselben Kopf-Hash.
  Jeder Export zieht aber selbst die Zeile SICHERHEIT „Export geschrieben (… bis Laufnummer n …)“ nach sich
  (`Exportdienst`); ein Export direkt vor „Protokoll löschen“ endet deshalb immer eine Zeile vor der gelöschten Kette
  (Test: Export bis 230, Vermerk „letzte Laufnummer 231“). **Entscheidung:** der Vermerk nennt zusätzlich den **Anker
  des letzten Exports** – „…, archivierte Ketten 0, letzter Export bis Laufnummer 230 mit Kopf-Hash g)“
  (`Neubeginn.bestand` liest die letzte Exportzeile der alten Kette, `Exportformat.vermerkBis`; Laufnummer und Hash
  ihrer Zeile 230, keine Inhalte). Nur an den zwei genannten Stellen (Ende der Kette, letzter Export) lässt sich die
  letzte Exportzeile per Hash mit der gelöschten Kette verbinden; daraus die abgestufte Antwort
  `Praefixbefund.AusVorkette(bisN, abgleich, fehlend)` (`Vorkettenabgleich`, `Exportpruefung.vorkette`):
  **PASST** (Ende der Kette, oder Anker des letzten Exports und danach nur dessen eigener Exportvermerk),
  **LUECKE** (Anker stimmt, danach kamen k weitere Zeilen – `fehlend` = k ohne den Exportvermerk), **UNBELEGT**
  (älterer Export oder Vermerk ohne Anker: nicht prüfbar, `fehlend` = Zeilen bis zum Ende der gelöschten Kette – ein
  älterer Export gilt nie als vollständig), **WIDERSPRICHT** (gleiche Laufnummer wie eine genannte Stelle, anderer
  Hash, oder über das Ende hinaus: andere Kette oder verändert). Seite „Export prüfen“ mit je einem Text (de/en,
  Zähler als Plural); Vermerke von 1.1.4 (ohne Anker) bleiben lesbar und übersetzt. `Exportformat.vermerk` baut die
  Exportzeile jetzt in `:kern` (wortgleich wie bisher). **PC-Werkzeug:** `tools/protokoll-pruefen.sh --loeschvermerk
  <export-danach.zip> <export.zip>` rechnet dieselbe Regel („Abgleich mit dem Löschvermerk …: passt / Lücke / nicht
  prüfbar / passt NICHT“, Hinweis – Befund und Exit-Code unverändert); die Zeile „Löschvermerk in Zeile n=1“ nennt den
  Anker. Neue Fixtures `geloescht-nach-export.zip`, `geloescht-luecke.zip`, `vor-loeschen-frueh.zip` (Export direkt
  vor dem Löschen, letzter Export mit Folgezeilen, älterer Export; `intakt-mac-alt.zip` als fremde Kette);
  `ExportpruefungTest` prüft dieselben Fixtures mit der App-Regel (Gleichlauf). **Tests:** `ExportpruefungTest`
  (Export direkt vor dem Löschen, letzter Export mit 12 Folgezeilen, älterer Export, fremde Kette bei Anker, Ende und
  darüber hinaus, Vermerk ohne Anker, Exportzeile, Fixtures), `ProtokollDateiTest` (der echte Löschweg schreibt den
  Anker), Selbsttest des PC-Werkzeugs (+7 Abgleiche).
- **O-1 Löschvermerk für en-Nutzer unvollständig.** **Ursache:** die Liste kürzt jeden Text auf 140 Zeichen
  (`ProtokollZustand.kurz`) – der Vermerk mit vollem Kopf-Hash brach vor „also deleted: …“ ab; das Detail zeigte immer
  den gespeicherten (deutschen) Rohtext. **Fix:** der Löschvermerk steht in der Liste ganz, nur seine Prüfwerte auf
  12 Zeichen + „…“ gekürzt (`ProtokollZustand.hashKurz`); das Detail (`ProtokollDetailInhalt`) zeigt Sicherheitszeilen
  mit Vorlage unter „Content“ in der Sprache der Oberfläche (wie die Liste) und den gespeicherten Text darunter als
  „Original (log)“ / „Original (Protokoll)“ – auf Deutsch (keine Übersetzung) nur den Text wie bisher; Zeilen ohne
  Vorlage („Vigil-PIN falsch …“, „Export geschrieben …“) unverändert. **Referenzbilder neu:**
  `protokoll_loeschvermerk_en`, `protokoll_detail_loeschvermerk_en`. **Tests:** `FeatureTestFuenfTest`,
  `-ProtokollTest` (en/de), `-BilderTest`.
- **O-3 Netzauswertung nach „Protokoll löschen“.** **Im Code geprüft:** die Lernphase endet von selbst 7 Tage nach dem
  ersten Stapel mit Domains (`Netzverkehr.lernphase`), vorher nur mit „Grundlinie jetzt setzen“ (PIN). Die
  DNS-Umgehung schwieg bis dahin über den TOFU aller Etiketten – auch DoT, das kein „neu für diese App“ ist.
  **Entscheidung:** DoT meldet immer (auch ohne Grundlinie, auch für Etiketten aus der Lernphase) – eine Verbindung zu
  Port 853 baut der Systemresolver nie über das Netzprotokoll auf, sie ist stets das eigene DNS einer App; der TOFU
  bleibt für DoH (Browser mit „Sicherem DNS“, Webseiten auf Resolver-Adressen). `Netzauswertung.bekannt(s, u, spur)`;
  ein offener Befund geht im Zustand vor „Lernphase“ (Wächter-Zeile und Seite); die Seite „Netzauswertung“ sagt in der
  Lernphase, was schon meldet und was erst nach der Grundlinie. **Tests:** kern `NetzauswertungTest`,
  `NetzauswertungWaechterTest`; ui `NetzauswertungTest`.
- **O-4 Rückstapel durch Meldeziele.** **Ursache:** `VigilNavigation` öffnete jedes Meldeziel mit `nav.navigate(ziel)`
  ohne Optionen – jede Mitteilung (bzw. `am start … ZIEL`) legte eine Seite obenauf (nach 31 Zielen über 20 × Zurück).
  **Fix:** `meldezielOeffnen`: `popUpTo<Start>` (Start bleibt) und `launchSingleTop` – es bleibt höchstens
  „Startseite → Ziel“, ein Zurück führt zur Startseite, die oben beginnt (M-1 aus 1.1.4 unverändert). Wie ein Zurück
  verwirft das eine offene Unterseite (etwa eine PIN-Eingabe); die Einführung setzt am ersten offenen Schritt fort.
  **Test:** `FeatureTestFuenfNavigationTest` (17 Ziele nacheinander, darunter immer die Startseite; ein Zurück, Startseite
  oben).
- **Anleitungen (nur Bericht):** O-2 `am force-stop` wirkt auf Vigil nicht (gewollt, `setUserControlDisabledPackages`) –
  Kaltstart im Debug-Bau mit `run-as de.ble1st.vigil kill -9 <pid>`; O-3 DoH-Regression vor „Protokoll löschen“ oder
  mit Grundlinie; O-5 der echte WLAN-Umweg ist 24 h gedrosselt – Debug mit neuem Netznamen; O-6 Altformen nach dem
  Löschen am Emulator nicht prüfbar (Kern-Tests).

### Sprache, Rechte, Datenschutz

Neue Texte mit englischer Fassung: `km_lv_vermerk_export` (Vorlage des Vermerks mit Anker), `ex_p_vor_loeschung_*`
(Abgleich-Stufen, Plural), `prot_feld_original`, `w_na_lernphase_dot`. Kein neues Recht, kein Netzwerkcode. Der
Löschvermerk speichert zusätzlich Laufnummer und Hash der letzten Zeile des letzten Exports (kein Inhalt;
`PRIVACY.md` ergänzt).

## 1.1.4 – Befunde Emulator-Feature-Test 4 26.10.2026 (L-B1) behoben, Startseite beginnt oben, Plakette wächst mit, „Protokoll löschen“ mit Spur (versionCode 36) – 26.10.2026

**Version 1.1.4 (versionCode 36; Update-Probe 1.1.4-probe, vc 37).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 4 (1.1.3)“ (§12 Befund L-B1, §16 Umgebungshinweise und Beobachtungen, §19 Fazit). Jede Ursache im Code
bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 5 am Ende des Berichts
(„Umsetzung in 1.1.4“). Teilbericht Netzauswertung ergänzt „Umsetzung in 1.1.4“.

### Beobachtungen und Befund

- **Startseite: Statusbanner fehlte im Abzug (§16, höchste Priorität).** **Befund:** bei bestehendem Ausfall
  (Boot-Integrität) stand das Banner „Failure / Attention – a watchdog failed. …“ nur einmal im `uiautomator`-Abzug
  (direkt nach einem Sprachwechsel), in 20 weiteren nicht; „Failure: Boot integrity“ und „To the watchdogs“ waren da.
  **Ursache (im Code und im Logcat des Testers bestätigt):** Das Banner wurde gezeichnet, lag aber **oberhalb des
  sichtbaren Bereichs**. Die Startseite scrollte über einen gemerkten Stand (`rememberScrollState` in `VigilSeite`, von
  der Navigation gespeichert und bei „Zurück“ wiederhergestellt). Das Testwerkzeug wischt die Startseite nach unten, um
  „Bereiche“ zu erreichen; nach jeder Rückkehr (`go.sh` + `KEYCODE_BACK`) stand sie wieder unten (am Emulator rund
  125 dp, genau die Höhe des Banners), unter dem Titel gleich „To the watchdogs“. Compose 1.12 legt den Text eines
  zusammengefassten Knotens in seine Kind-Knoten; außerhalb des sichtbaren Bereichs meldet der Barrierefreiheitsbaum sie
  als unsichtbar (`AccessibilityNodeInfoDumper: Skipping invisible child … text: Attention – a watchdog failed.;
  visible: false`, 30× im Mitschnitt, stets dieselben Koordinaten über der Kopfzeile). Nach dem Sprachwechsel war die
  Aktivität neu und die Seite oben. Für Nutzer und Bildschirmleser dasselbe: nach der Rückkehr war der Ausfall nicht zu
  sehen. **Fix:** Die Startseite merkt sich ihren Scroll-Stand nicht mehr über die Navigation (`StartSeite`: eigener
  `ScrollState`, `VigilSeite(scrollZustand = …)`), springt bei jeder Rückkehr in den Vordergrund (`RESUMED`) nach oben
  und holt sich bei einer neuen Aussage ab Warnung (Banner) nach oben. **Tests:** `FeatureTestVierStartTest` prüft den
  Baum, den TalkBack und `uiautomator` lesen (`AccessibilityNodeInfo`): Titel und Satz des Banners vorhanden und sichtbar
  nach dem Laden, nach einer Neuzusammensetzung, nach „nach unten scrollen – andere Seite – zurück“ (mit dem alten
  Stand rot: genau der Abzug des Testers) und nach einem Sprachwechsel en → de → en. **Referenzbilder neu:**
  `start_ausfall_hell`, `start_ausfall_dunkel`, `start_ausfall_200` (Banner oben, darunter „Zu den Wächtern“).
- **L-B1 Ovalplakette schneidet mehrzeiligen Text an (sehr niedrig, Darstellung).** **Ursache:** `StatusBadge` schnitt
  immer mit `VigilFormen.voll` (Kreisform, Ecken = halbe Höhe) – bei fünf Zeilen lagen die erste und letzte Zeile in den
  Rundungen. **Fix:** eigene Form `Plakettenform`: einzeilig weiter eine Pille (unverändert), ab dem 1,5-Fachen der
  einzeiligen Höhe ein abgerundetes Rechteck mit den Ecken von `VigilFormen.mittel` (12 dp) – ohne Zustand, ohne zweiten
  Durchlauf; gilt für alle Plaketten (auch Boot-Integrität). **Referenzbilder neu:** `plakette_ausfall_200_de`,
  `plakette_ausfall_200_en` (Wächterseite „Benachrichtigungen“, zwei Kanäle stumm, 200 % Schrift, de fünf, en vier
  Zeilen). Bestehende Referenzbilder unverändert (einzeilige Plaketten bleiben Pillen).
- **Zwei Zeilen für denselben Sachverhalt im Wochenbericht.** „Permissions revoked: …lauscher (Notifications, Camera,
  Microphone) (2×)“ und „… (Camera, Notifications, Microphone) (2×)“. **Ursache:** der Kern-Text 1.1.3 sortierte die
  Rechte nach deutschem Namen, die Altform 1.1.2 stand in der gespeicherten Folge der Kennungen; der Bericht zählt nach
  Rohtext. **Fix:** feste Folge **nach Kennung** (`Rechtenamen.namen`: `CAMERA` < `POST_NOTIFICATIONS` <
  `RECORD_AUDIO` ⇒ „Kamera, Benachrichtigungen, Mikrofon“ / „Camera, Notifications, Microphone“, wie der Knopf
  „Rechte zurückgeben“) in Zustandszeile und Mitteilung; `Rechtenamen.einheitlich` bringt jede gespeicherte Form
  (Kennungen, Namen in anderer Folge) in diese Form – im Wochenbericht vor dem Zählen (eine Zeile „(4×)“), in der
  Anzeige über `Kernaltform`. Gespeicherte ältere Berichte bleiben, wie sie sind. **Tests:** `AppWaechterTest`,
  `WochenberichtTest`, `FeatureTestVierTest`.
- **Ausfalltext bei wiederholtem `lauf MELDER` je nach Ausfall-Mitteilung.** **Ursache:** die Probe speicherte
  „Benachrichtigungen eingeschränkt: …“; scheiterte danach die Ausfall-Mitteilung (Kanal „Warnungen“ stumm), schrieb der
  Melder den Grund aller offenen Hindernisse darüber, sonst blieb der Probentext. **Fix:** gespeichert (Wächterseite,
  `gesundheit.json`) wird immer der Grund aller offenen Hindernisse wie beim Posten (`Gesundheit.ausfallWiederholt(w,
  grund, meldetext)`: Protokollzeile und Ausfall-Mitteilung weiter „Benachrichtigungen eingeschränkt: …“). Gleicher
  Hindernis-Stand ⇒ gleiche Seite („Failure: channel “Danger” muted (since …)“). **Test:** `MelderAusfallTest`
  (Gefahr, Warnungen, beide stumm – je zwei Proben; mit dem alten Stand rot).
- **„Protokoll löschen“ hinterlässt keine Spur (E-108, Bugfind M1).** **Entscheidung:** KONZEPT und PLAN verlangen keine
  spurlose Löschung (KONZEPT §6.2 Invariante 2: Löschen „nur als direkte Handlung mit frischer PIN und
  Nutzerentscheidung“; §6.1 Nr. 3 verlangt eine Kette, die Abbruch und Manipulation unterscheidet; PLAN E-8/E-22 betreffen
  Löschreaktionen des Geräts); STAND (M8 Dl. 1, E-108) und PRIVACY.md beschreiben nur, **was** gelöscht wird; der Bugfind M1 empfahl
  „hilfsweise Lösch-Vermerk“. **Umsetzung:** die neue Kette beginnt mit dem Löschvermerk (Typ SICHERHEIT, signiert und
  verkettet, `kern/protokoll/Neubeginn` – der Name meidet „lösch“, Architekturregel E-8/E-22): „Protokoll gelöscht (vorherige Kette: Zeilen n, letzte Laufnummer x,
  Kopf-Hash h, archivierte Ketten k) – mit gelöscht: Netzprotokoll, Auswertung „Netzverkehr“, Sperrverlauf“ (nur die
  Ablagen, die Daten hatten) – **keine** Inhalte der alten Zeilen. Crash-fest: der Vermerk steht vor dem Löschen im
  Übergangs-Marker (`loeschen:<vermerk>` → `vermerk:<vermerk>`), `DatenStart` holt ihn nach (nur als erste Zeile einer
  leeren Datei). Übersetzung `km_lv_*`; die Seite „Protokoll“ zeigt Sicherheitszeilen jetzt über die Kern-Übersetzung
  (der Vermerk englisch „Log deleted (previous chain: …)“). Export-Prüfung am Gerät: ein Export von vor der Löschung
  heißt „stammt aus der Kette vor „Protokoll löschen“ – … passt zum Löschvermerk“ statt „abweichend ab 1“
  (`Praefixbefund.AusVorkette`). `tools/protokoll-pruefen.sh` meldet „Löschvermerk in Zeile n=1: vorherige Kette bis
  Laufnummer x, Kopf-Hash h; mit gelöscht: …“ (Hinweis, Befund unverändert) und nennt in der Kopfzeile den Kopf-Hash
  des geprüften Exports; neues Fixture `geloescht-neue-kette.zip` (INTAKT). Dialog „Protokoll löschen?“ nennt den
  Vermerk. **Tests:** `ProtokollDateiTest` (Vermerk, Abbruch zwischen Löschen und Vermerk, nie mitten in einer Kette),
  `AuswerterSpeicherTest`, `ExportpruefungTest`, `FeatureTestVierTest`/`-ProtokollTest`, Selbsttest des PC-Werkzeugs.
- **Kleinigkeiten:** „Debug: provozierter Ausfall (ausfall_test, E-84)“ hat eine englische Fassung („Debug: provoked
  failure (ausfall_test, E-84)“, nur Debug-Bau). Anleitungsnotizen des Testers (Diebstahl-Sperre 17 → 25 → 17 mit
  Mikrofon-Zugabe, 24 nur ohne; Entprellung bei `konto_test`; r8test-Stichproben vor L-3) im Testbericht.

### Sprache, Rechte, Datenschutz

Neue Kern-Texte mit englischer Vorlage: Löschvermerk (`km_lv_vermerk`, `km_lv_unlesbar`, `km_lv_mit`, Namen der
Ablagen), Debug-Ausfall (`km_debug_ausfall`); Export-Prüfung `ex_p_vor_loeschung*`. Kein neues Recht, kein Netzwerkcode.
Neu gespeichert wird nur der Löschvermerk (Zahlen und ein Hash, keine Inhalte; `PRIVACY.md` ergänzt).

## 1.1.3 – Befunde Emulator-Feature-Test 3 25.10.2026 (K-1…K-3) behoben, Ausfall „Benachrichtigungen“ je Hindernis, Kanal und Rechte mit Namen, Lesemarken je Zeile (versionCode 35) – 25.10.2026

**Version 1.1.3 (versionCode 35; Update-Probe 1.1.3-probe, vc 36).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 3 (1.1.2)“ (§11 Befunde K-1…K-3, §12 Umgebungshinweise und Beobachtungen). Jede Ursache im Code bestätigt;
am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 4 am Ende des Berichts („Umsetzung in
1.1.3“). Betroffene Teilberichte ergänzen „Umsetzung in 1.1.3“ (Rufumleitung, Netzauswertung,
Eingriffswerkzeuge).

### Befunde

- **K-2 Ausfall „Kanal gefahr stummgeschaltet“ hielt nicht (niedrig, Funktion).** **Befund:** bei stummem Kanal
  „Gefahr“ protokollierte Vigil den Ausfall, `gesundheit.json` zeigte aber gleich danach `ausfall = null`, die
  Wächterseite keinen Ausfall, und vor jedem Ausfall stand „wieder in Ordnung“ (#646/#647, auch nach `lauf MELDER`).
  **Ursache (im Code bestätigt, wie vom Tester vermutet):** `Melder.gesperrtPosten` meldete **jedes** erfolgreiche
  Posten als Erfolg an die Gesundheit. Die verschluckte Gefahr setzte den Ausfall, `Ereignisse.befund` postete gleich
  darauf die Ausfall-Mitteilung im Kanal „Warnungen“ – deren Erfolg hob den Ausfall wieder auf (die Zeile „wieder in
  Ordnung“ entstand noch vor der Ausfall-Zeile). Bei stummem Kanal „Warnungen“, „App aus“ und „Grenze“ scheiterte auch
  die Ausfall-Mitteilung – deshalb nur beim Gefahr-Kanal (ebenso bei einem herabgestuften Gefahr-Kanal und einem
  gescheiterten `notify()`). **Fix:** `laufzeit/melder/Hindernisstand` (rein) hält die offenen Hindernisse je Kanal
  (stumm/fehlt/herabgestuft, Posten gescheitert) bzw. für alle (App aus, Grenze). Ein Hindernis endet nur durch eine
  **gezeigte Meldung desselben Kanals** (Meldung, Reaktions-Mitteilung, Bericht; App aus und Grenze widerlegt jede
  gezeigte) oder durch eine **Probe**, die es nicht mehr sieht (`Melder.probe`: Recht/App, Kanäle „Gefahr“ und
  „Warnungen“, Grenze – echt oder vorgetäuscht); „Posten gescheitert“ widerlegt keine Probe. Die **eigenen Ausfall- und
  Sammelmitteilungen heben nie einen Ausfall auf**; Erfolg erst, wenn kein Hindernis mehr offen ist. Der Ausfall nennt
  alle offenen Hindernisse („Kanal „Gefahr“ stummgeschaltet; Kanal „Warnungen“ stummgeschaltet“). `lauf --es id
  MELDER` bzw. die Ausfall-Nachprüfung (`Laufzeit.melderNachpruefen`) schreiben „wieder in Ordnung“ nur, wenn die Probe
  nichts mehr sieht (sonst „Benachrichtigungen weiter eingeschränkt (…)“). **Mehrere Hindernisse geprüft (Gefahr und
  Warnungen stumm):** die Ausfall-Mitteilung geht – wie jede Warnung – in den Kanal „Warnungen“ und wird dort nicht
  gezeigt; der Ausfall (Wächterseite, Protokoll) nennt beide Kanäle. Kein Ausweichen in den Kanal „Gefahr“ (der Nutzer
  hat „Warnungen“ bewusst stummgeschaltet; Ausfälle sind Warnungen, Plan §3.2). Neu und ehrlich: kann die
  Ausfall-Mitteilung eines Wächters nicht gezeigt werden und nennt die Zeile den Grund nicht schon selbst, vermerkt
  `Ereignisse.befund` „… – Mitteilung nicht angezeigt: Kanal „Warnungen“ stummgeschaltet“ (`Meldungsport.ausfall`
  liefert dafür den `Meldeausgang`). **Entscheidung:** ein stummer Kanal „Bericht“ (Wochenbericht, Export-Erinnerung)
  ist – wie schon im 6-h-Lauf (W-05) – eine Entscheidung des Nutzers und **kein** Ausfall; der Ausgang bleibt ehrlich
  („Mitteilung nicht angezeigt: Kanal „Bericht“ stummgeschaltet“). Debug: `mitteilungen_test … --es zwinge
  kanal_stumm,app_aus --es kanal gefahr,warnungen` (mehrere mit Komma), `mitteilungen_lesen` zeigt zusätzlich
  `offen=<Grund>`. **Tests:** `MelderAusfallTest` (neu: Befund wörtlich, gleiche Regel für Kanal, App aus, Grenze,
  Posten gescheitert, beide Kanäle stumm, stummer Bericht; **Eigenschaft** über beliebige Folgen von Hindernissen,
  Meldungen, Mitteilungen, Berichten, Proben und fremden Ausfällen: „wieder in Ordnung“ nur ohne prüfbares Hindernis,
  höchstens einmal je Änderung der Welt, freie Welt beendet den Ausfall – mit der alten Regel schlagen fünf der sechs
  Tests fehl), `HindernisstandTest` (neu), `MelderTest`, `MitteilungsbuchTest`, `AusfallAbloesungTest`.
- **K-3 rohe Kanal-ID im Ausfalltext (sehr niedrig, Sprache).** **Befund:** „Failure: channel warnungen muted“, de
  „Kanal warnungen stummgeschaltet“. **Ursache:** `Melder` schrieb `Meldekanal.id` in die Kern-Texte; die Vorlagen
  „Kanal {} …“ übersetzten nur den Rahmen. **Fix:** `Meldekanal.anzeigename` („Gefahr“, „Warnungen“, „Bericht“ –
  wörtlich der deutsche Kanalname in den App-Einstellungen, `:laufzeit` `kanal_*`) und `Meldekanal.inText`; die
  Kern-Texte lauten „Kanal „Warnungen“ stummgeschaltet“ / „… fehlt“ / „… herabgestuft“, englisch „channel “Warnings”
  muted“ (Name wie Android ihn zeigt: Danger, Warnings, Report). Ältere Zeilen (Protokoll, `gesundheit.json`,
  gespeicherte Berichte) schreibt `ui/gemeinsam/Kernaltform` vor jeder Anzeige in beiden Sprachen um – Ausfall,
  Ausfall-Mitteilung, Wächterseite, Ereignisse der Wächterseite, Wochenbericht; das Rohprotokoll bleibt unverändert.
  **Tests:** `FeatureTestDreiTest` (Ausfall, Probe, Liste, Zusatz, Altform), `FeatureTestDreiSeitenTest` (Wächterseite
  „Benachrichtigungen“ de/en mit gespeicherter Altform), `MeldungsspracheTest` (Kanalname = Name des angelegten Kanals,
  beide Sprachen).
- **K-1 „Neustart BOOT_COUNT 26 → 27“ im deutschen Wochenbericht (sehr niedrig, Sprache).** **Ursache:** der
  Boot-Spur-Bewerter schrieb den Namen der Android-Einstellung in die Zustandszeile; die englische Oberfläche
  übersetzte über eine Vorlage, die deutsche zeigte den Kern-Text wörtlich. **Fix:** schon der Kern-Text trägt keinen
  rohen Namen mehr: „Neustart (Startzähler 26 → 27): sauber heruntergefahren“, „Grundlinie gesetzt: Startzähler 7“,
  Ausfall „Startzähler nicht lesbar“ (`BootspurBewerter.STARTZAEHLER`); ältere Zeilen schreibt `Kernaltform` um.
  **Dieselbe Art in allen Anzeigen gesucht** (Kern-Texte der Erzeuger, Ressourcen, Seiten): behoben außerdem die
  **Rechte** – „Rechte entzogen: … (Kamera, Benachrichtigungen, Mikrofon)“ statt „(CAMERA, POST_NOTIFICATIONS,
  RECORD_AUDIO)“, ebenso die Mitteilung dazu, die Ausfallzeile der Rufumleitung („Recht „Telefonstatus lesen“ fehlt?“
  statt „Recht READ_PHONE_STATE?“) und die Seite „Apps“ (Knopf „Rechte zurückgeben“, Hinweis „selbst erteilen“; in den
  Regelzeilen der Name, die Android-Kennung darunter als Zusatz). **Entscheidung Berechtigungsnamen:** eigene Texte
  (`kern/waechter/Rechtenamen`, 41 gefährliche Rechte bis Android 15; `ui/gemeinsam/Rechtetexte`, de/en) statt
  `PermissionInfo.loadLabel` – der System-Text käme in der Systemsprache statt in Vigils App-Sprache, ist je Hersteller
  anders und in `:kern` nicht prüfbar; kein neues Recht nötig. Ein Recht ohne Eintrag (spätere Android-Version) bleibt
  bei seiner Kennung. **Bewusst geblieben** (Kennungen, kein Anzeigename): Prüfcodes (`L3_KRITISCHES_PAKET`), die
  Kennung des Rechts im Meldungsdetail der App-Prüfung („neu angefordert: CAMERA“) und als Zusatz in der Regelzeile,
  Tags des Sicherheitsprotokolls im Detail, die API-Herkunft einer Richtlinie („Reaktion NEUSTART_BFU“), die
  Rohprotokoll-Ansicht (Seite „Protokoll“ zeigt Reaktions- und Vorgangszeilen wörtlich). **Schutztest:** `[A-Z]{2,}_[A-Z_]+`
  ist in Wochenbericht-Zeilen beider Sprachen nur noch für die Ausnahmen im Test zulässig (Prüfcode, unbekanntes Recht;
  je mit Begründung) – über alle Erzeuger-Zeilen, die getriebene Boot-Spur, alle Rechte, die Melder-Gründe und die
  Altformen bis 1.1.2 (`FeatureTestDreiTest`); `AppWaechterTest`, `BootbefundTest`, `RufumleitungWaechterTest`,
  `NachtestSechsTest`, `RufumleitungTest`, `M4ComposeTest`. **Referenzbilder** `app_detail`, `app_detail_browser`,
  `app_detail_zurueckgegeben` (je hell/dunkel) neu: Regelzeile der Rechte „Kamera“ / „Kontakte lesen“ mit der Kennung
  darunter statt nur „CAMERA“ / „READ_CONTACTS“, sonst unverändert.

### Beobachtungen und Anleitungen

- **Wachhund-Zeile bei ausgeschaltetem Kiosk (bewertet, geändert).** „Wachhund: 3 Prozessstarts in 60 s“ stand auf der
  Kiosk-Seite wie eine Auslösung, obwohl der Kiosk aus war (nur Zustand, keine Reparatur). Die Zeile bleibt (drei
  Prozessstarts binnen einer Minute sind ein Hinweis, etwa schnelle Installationen oder ein Absturz), sagt aber jetzt
  „… bei ausgeschaltetem Kiosk – nur zur Information, nichts ausgelöst“; ältere Zeilen schreibt die Anzeige um.
- **„Mark all as read“ wirkte einmal nicht, 35 s nach `kill -9` (bewertet, behoben).** Ein Wettlauf zwischen dem Buch
  der Mitteilungen und „Alle gelesen“ besteht nicht: `Melder.entfernen` gleicht das Buch unter seiner Sperre mit
  Androids Liste ab (nach dem Prozess-Neustart übernimmt es die 40 aus den Extras). Gefunden wurden zwei andere
  Ursachen: (1) **die Lesemarken hingen nur an der Laufnummer** – „Protokoll löschen“ (im Feature-Test 1 ausgeführt)
  beginnt die Kette wieder bei #1, eine neue Meldung (#607) traf die Marke einer alten #607 und galt sofort als gelesen
  (Seite „0 unread“, kein Knopf) – passt zum Bild „nicht reproduzierbar“ (die nächste Meldung #609 hatte keine alte
  Marke). Jetzt trägt jede Marke Laufnummer **und** Zeit der Zeile (`kern/protokoll/Lesemarke`, `zustand/oberflaeche.json`
  Feld `marken`); Marken bis 1.1.2 (nur Laufnummer) gelten nicht mehr – nach dem Update sind die Meldungen einmal
  ungelesen. (2) Ein Lesen der Seite (nach jeder Protokollzeile), das während „Alle gelesen“ lief, setzte die Marken
  auf den alten Stand zurück; jetzt werden sie vereinigt (gelesen wird nie zurückgenommen). **Tests:**
  `FeatureTestDreiMeldungenTest`, `BedienungTest`, `M4SeitenTest`.
- **Anleitungsabweichungen** (§12 Punkte 1–7 und Entprellung) in den Prüftabellen von Teilberichten und Testbericht
  korrigiert: Wischen erst nach `uiautomator dump`; „Mark all as read“ nur bei ungelesenen Meldungen (Auslöser
  `$R konto_test`); `grep`-Erwartung bei J-3a; `netzverkehr_einspeisen` nur mit eingeschaltetem Netzprotokoll; kein
  „Ignored enqueue“-Log, stattdessen fehlendes `notification_enqueue`; `adb uninstall` + `adb install`; A-1 (6) mit der
  echten SIM in Slot 1; R-1 mit mindestens 1 min Abstand.

### Sprache, Rechte, Datenschutz

Neue Kern-Texte mit englischer Vorlage: Kanalnamen (`km_kanal_*`), „Kanal „{}“ …“, „{} – Mitteilung nicht angezeigt:
{}“, „Neustart (Startzähler {} → {}): {}“, „Startzähler {}“, „Startzähler nicht lesbar“, die neutrale Wachhund-Zeile,
die Ausfallzeile der Rufumleitung und 41 Rechtenamen (`rn_*`). Keine neue Berechtigung, kein Netzwerkcode. Gespeichert
wird nur die Zeit der Zeile zusätzlich zur Laufnummer einer Lesemarke (lokal, wie bisher in `zustand/oberflaeche.json`).

## 1.1.2 – Befunde Emulator-Feature-Test 2 25.10.2026 (J-1…J-3) behoben, Buch der Mitteilungen, Gefahr je Vorfall, Wochenbericht ohne rohe Namen (versionCode 34) – 25.10.2026

**Version 1.1.2 (versionCode 34; Update-Probe 1.1.2-probe, vc 35).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
„Feature-Test 2 (1.1.1)“ (§16 Befunde J-1…J-3, §17 Umgebungshinweise U-2 und Anleitungsabweichungen). Jede Ursache im
Code bestätigt; am Emulator **noch nicht** nachgeprüft – Prüfanweisungen für den Feature-Test 3 am Ende des Berichts
(„Umsetzung in 1.1.2“). Je betroffener Funktion ergänzt „Umsetzung in 1.1.2“ im Teilbericht die Einzelheiten.

### Befunde

- **J-1 Zahl der Sammelmitteilung bei schnellen Folgen falsch (niedrig).** **Befund:** nach einem Stoß von 60
  Meldungen „Older notifications combined: 11“ statt 66, der erste Stoß aus dem leeren Zustand „2“ statt der
  gefalteten. **Ursache (im Code bestätigt):** `Melder.platzSchaffen` las vor jedem Posten die bisherige Zahl aus den
  Extras der Sammelmitteilung in `getActiveNotifications()` und rechnete von dort weiter. Android stellt `notify()` und
  `cancel()` aber über den Handler des Systemdienstes verzögert zu und **verwirft Aktualisierungen einer schon
  gezeigten Mitteilung**, solange die App mehr als 5 Aufträge je Sekunde stellt („Package enqueue rate … Shedding“) –
  bei einem Stoß blieb die Sammelmitteilung auf einem frühen Stand, jede weitere Faltung rechnete von dort; gerade
  entfernte, noch gelistete Mitteilungen wurden erneut „gefaltet“. **Fix:** `laufzeit/melder/Mitteilungsbuch` (rein):
  Vigil hält die Menge der gezeigten Nummern und den Zähler je Kanal selbst, alle Fäden posten unter **einer** Sperre
  des Melders (Buch, Grenze, `notify()`); Android dient nur dem Abgleich (weggewischt/angetippt ⇒ weg; unbekannt ⇒
  übernommen). Nach jeder Änderung einer Sammelmitteilung postet der Melder sie 2 s später noch einmal leise mit der
  Zahl des Buchs (**Nachzug**, Logcat „Sammelmitteilung nachgezogen: warnungen=n“) – so kommt auch der letzte Stand
  eines Stoßes an. **Zurückgesetzt** wird der Zähler, wenn die Sammelmitteilung weggewischt oder angetippt wurde, mit
  „Alle gelesen“, beim Paketersatz und nach einem Geräteneustart (Android entfernt dann alle Mitteilungen von Vigil);
  ein Prozess-Neustart übernimmt die Zahl aus den Extras. **Tests:** `MitteilungsbuchTest` mit einer trägen
  Nachbildung von Android (verzögerte Zustellung, verworfene Aktualisierungen, Zurückstellungen): Stoß von 60 nach 45
  einzelnen (66), Eigenschaft „beliebige Stöße, Verzögerung und Pausen ⇒ Zahl = gefaltete, ≤ 50 aktiv“, vier Fäden
  parallel, Zurücksetzen.
- **J-2 Mischsprache „Entprellt (Sicherheitsprotokoll: …; Security log: …)“ im englischen Wochenbericht (niedrig,
  Rückschritt aus B-7).** **Ursache:** `Berichttexte.zeile` übersetzte bei einer Zählzeile zuerst den Teil vor „: n“;
  bei „Entprellt (Titel; Titel)“ griff dort die Verknüpfung „{}; {}“ die ganze Klammer („Entprellt (Titel“ und
  „Titel)“) und ließ Rahmen und ersten Titel deutsch. **Fix:** die Entprellt-Zeile wird als Rahmen über die Vorlage
  „Entprellt ({}): {}“ und jeder Einzeltitel des Sammeltitels für sich übersetzt (`Berichttexte.titel`), ebenso in
  „Ereignisse der Woche“ und „Hinweise der Woche“. **Tests:** `FeatureTestZweiTest` (die Zeile des Befunds wörtlich,
  Schutztest über alle Arten und Abschnitte).
- **J-3 rohe Ereignisart-Namen im deutschen Wochenbericht (niedrig, alt).** **Ursache:** `Berichtsform` setzte für
  eine Art ohne Titel der Woche `art.name` ein („Entprellt (UHR_VERSTELLT): 4“), die englische Oberfläche übersetzte
  ihn, die deutsche nicht. **Fix:** `kern/ereignis/Ereignisnamen` – jede der 46 Arten hat einen deutschen
  Anzeigenamen (wörtlich die deutsche Ressource `ea_*`, `when` ohne `else`), die Oberfläche übersetzt ihn über
  dieselbe Ressource; verwendet in Berichtsform (Ereignisse, Nur gezählt, Entprellt), Kurzzeile des Berichts
  („gezählt Bildschirm aus 12, Gerät entsperrt 9“), Titel-Ersatz von Wochenbericht und Wächter-Detailseite.
  Gespeicherte Berichte bis 1.1.1 schreibt die Seite in beiden Sprachen um. Dieselbe Suche (`.name`/`simpleName` in
  Anzeige- und Berichtspfaden) fand und behob: „Stufe: FESTUNG“ im Wochenbericht (`Stufe.anzeigename`), „Kiosk:
  Strenge der Kachel STANDARD → STRENG“ auf der Kiosk-Detailseite (`KioskStrenge.anzeigename`), „(Reaktion
  FEHLVERSUCHE_SCHWELLE)“ in der Boot-Spur-Zeile eines von Vigil veranlassten Neustarts, den Klassennamen einer
  Rückfrage im Ausfall „Laufzeitwirkung: …“ der Automaten (im R8-Bau verschleiert). Bewusst geblieben (Kennungen, kein
  Anzeigename): Prüfcodes (`L3_…`), der Tag des Sicherheitsprotokolls im Detail („Tag: ADB_SHELL_INTERACTIVE“),
  Verified-Boot-Zustände der Attestierung, Kanal-IDs, Ausnahme-Klassen in Ausfällen, die Felder von
  `lagebericht.json` (maschinenlesbar). **Tests:** `FeatureTestZweiTest` (Schutztest über `Ereignisart.entries` und
  beide Sprachen, Muster `[A-Z]{2,}_[A-Z_]+` und jeder Art- und Stufenname; Ressource = Anzeigename; Altform),
  `WochenberichtTest` (J-3), `ReaktionTest`; Referenzbilder `wochenbericht_hell`/`_dunkel` neu (der gespeicherte
  Beispielbericht zeigt jetzt „Stufe: Alltag“ statt „Stufe: ALLTAG“, sonst unverändert).

### Umgebung und Beobachtungen

- **U-2 „Geister“ in `getActiveNotifications()` (bewertet, behoben).** Android listet zurückgestellte Mitteilungen
  weiter in der Liste der App – auch nachdem Vigil sie entfernt hat, bis die Zurückstellung abläuft; ein Nutzer, der eine
  Vigil-Mitteilung zurückstellt, löst das am Gerät genauso aus. Bis 1.1.1 zählten sie dauerhaft zur Grenze und wurden
  bei jeder Meldung erneut gefaltet. Jetzt: eine zurückgestellte zählt, bis sie selbst weicht, danach ist sie ein Geist
  (von Vigil entfernt, von Android weiter gelistet) – zählt nicht, ihre Nummer wird gemieden; die Grenze füllt sie nie
  dauerhaft, eine neue Gefahr verdrängt sie nie.
- **Entscheidung: Gefahr-Mitteilungen haben eine Nummer je Vorfall.** Android verwirft jeden Posten einer gerade
  zurückgestellten Nummer bis zum Ablauf (im Test 24 h über `cmd notification snooze`, in der Leiste bis 2 h; nach einem
  Neustart auch die gespeicherten Zurückstellungen) – eine neue Gefahr derselben Sache (gleiche Nummer = Sache + Stufe)
  wäre so stumm geblieben, `notify()` meldet keinen Fehler. Eine neue Gefahr nimmt jetzt eine neue Nummer und entfernt
  die ältere derselben Sache: weiter **eine** Mitteilung je Sache (Ersetzung bleibt), sofort sichtbar, mit Ton; die
  zurückgestellte ältere taucht nicht wieder auf. Warnungen, Ausfälle, Berichte und Reaktions-Mitteilungen behalten die
  Nummer je Sache – die Zurückstellung des Nutzers gilt für dieselbe Sache weiter (Android zeigt danach die neueste
  Fassung).
- **I-3c Schritt 2 am Emulator prüfbar:** `POST_NOTIFICATIONS` ist am Emulator `POLICY_FIXED` (Device Owner), Kanäle
  lassen sich nicht stummschalten. Debug `mitteilungen_test … --es zwinge kanal_stumm|app_aus|grenze|aus [--es kanal
  gefahr]` täuscht im Debug-Bau eines der drei Hindernisse vor (`app/src/debug/Meldezwaenge`; der Release liefert immer
  `null`, kein Schalter) – derselbe Weg über `Melder`/`Meldungsport`, dieselben Gründe, Ausfälle und Proben;
  `lauf --es id MELDER` ist verdrahtet (Probe wie die Ausfall-Nachprüfung, `Laufzeit.melderPruefen`).
- **WLAN „Lage unbekannt“ nach einem Neustart (bewertet, behoben).** Ohne Debug-Befehl erreichbar: eine Grundlinie mit
  offenem WLAN (frische Installation, Update ohne WLAN-Grundlinie, fehlende oder unlesbare Grundlinie) legt keine
  Meldedrossel an, eine entsperrt aufgebaute Verbindung meldet nur HINWEIS, die Drossel läuft nach 24 h ab (täglicher
  Neustart) – der nächste Geräteneustart meldete die längst bestehende Verbindung als neue WARNUNG. Jetzt setzt eine
  Verbindung „schon da“ nach dem Neustart die beim Herunterfahren offene Sitzung desselben Netzes fort (gleiche
  Sicherheitsart, gleicher Netzschlüssel bzw. beide ohne lesbaren Namen), wenn ihr letzter Stand höchstens 24 h
  zurückliegt (wie die Drossel; trennte Android das WLAN erst beim Herunterfahren, höchstens 10 min vor dem Start);
  eine andere Sicherheitsart, eine erst nach Vigils Start aufgebaute Verbindung oder ein
  länger ausgeschaltetes Gerät bleiben neu. **Tests:** `WlanNeustartTest` (Grundlinie, Hinweis, drei Neustarts; andere
  Art, Verbindung nach Vigil, > 24 h; Eigenschaft über Geräte-/Prozess-Neustarts), `WlanWaechterTest` angepasst.
- **Anleitungsabweichungen** (§17 Punkte 1–6) in den Prüftabellen der Teilberichte und im Testbericht korrigiert:
  Lauscher-App vor `kill -9`-Proben vertrauen; B-3 „gleiches Abo“ (ohne vorheriges `neu`); Reihenfolge der Logzeilen
  bei I-1b; `lauf --es id MELDER` verdrahtet; `netzverkehr_einspeisen` nur über den `AuswerterDebugReceiver`;
  „Ausschalten mit Ruhe“ ohne `lauf alle` vor Ablauf der 5 min.

### Sprache, Rechte, Datenschutz

Neue Kern-Texte mit englischer Vorlage: die 46 Anzeigenamen der Arten (bestehende Ressourcen `ea_*`), „Alltag“/„Festung“
(`stufe_*`), „Streng“/„Standard“/„Schnell“ (`ki_*`), „nicht ausgeführt – Rückfrage nötig“/„… frische PIN nötig“
(`km_lw_*`). Keine neue Berechtigung, kein Netzwerkcode, keine neuen gespeicherten Daten (das Buch der Mitteilungen
liegt nur im Speicher; die Extras der Mitteilungen tragen zusätzlich den Platz – wie die Sache nur auf dem Gerät).

## 1.1.1 – Befunde Emulator-Feature-Test 1 25.10.2026 (I-1…I-5) behoben, Grenze der Mitteilungen, Wächter warten auf den ersten Rückruf (versionCode 33) – 25.10.2026

**Version 1.1.1 (versionCode 33; Update-Probe 1.1.1-probe, vc 34).** Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-25.md`
(Feature-Test 1 der Runde 1.1.0, API 35). Jede Ursache im Code bestätigt; am Emulator **noch nicht** nachgeprüft –
Prüfanweisungen für den Feature-Test 2 am Ende des Berichts („Umsetzung in 1.1.1“). Je Funktion ergänzt der Abschnitt
„Umsetzung in 1.1.1“ des Teilberichts (`docs/changelog-teile/1.1.0-*.md`) die Einzelheiten.

### Befunde

- **I-1 Fehlalarm des WLAN-Wächters im Erstlauf (mittel).** **Befund:** nach dem Update bzw. „Grundlinie
  zurücksetzen“ + Prozessneustart Grundlinie „keine WLAN-Verbindung“, drei Sekunden später WARNUNG „Insecure Wi-Fi
  connected“ für das längst verbundene offene „AndroidWifi“. **Ursache:** `Wlanwache.stand()` meldete den
  `NetworkCallback` erst im ersten Wächterlauf an und las die Liste sofort; Android stellt die Rückrufe der bestehenden
  Verbindungen erst danach über den Hauptfaden zu. **Fix:** Momentaufnahme der bestehenden WLAN-Netze bei der Anmeldung
  (`getAllNetworks`, einmalig) – jede davon (und jede binnen 3 s gemeldete) ist „schon da“ mit Beginn = Anmeldung; der
  Stand ist erst **bereit**, wenn jede Verbindung der Momentaufnahme ihre Fähigkeiten gemeldet hat (sonst nach 3 s,
  spätestens nach 15 s) – bis dahin wartet der Wächter (keine Grundlinie, keine Meldung, kein Ausfall), den Nachlauf
  reiht die Wache ein; im Bewerter gehört eine „schon da“-Verbindung, die nicht nach dem Setzen der Grundlinie begann,
  immer zur Grundlinie; eine wieder gemeldete offene Sitzung verliert ihr vorläufiges Ende (sonst nach einem
  Prozessneustart später eine Doppelmeldung). **Gleiches Muster in den anderen fünf Wachen geprüft:** betroffen nur die
  **Kamera** der Sensorwache (die ersten `AvailabilityCallback`-Rückrufe kommen nach dem Anmelden; Erstlauf „Kamera
  frei“, nach einem Prozessneustart vorzeitiges Sitzungsende) – behoben mit `Sensorbelegung.bereit` (alle Kameras aus
  `cameraIdList` gemeldet, sonst nach 1 s, spätestens 5 s; Erstlauf wartet, offene Sitzung bleibt offen). Nicht
  betroffen: Mikrofon und Displays (Ist synchron gelesen), Rufumleitung (erster Wert `null` geht still in die
  Grundlinie), Eingriffswerkzeuge, Netzauswertung und Sperrverlauf (kein Rückruf beim Anmelden). **Tests:**
  `WlanWaechterTest` (drei Fälle, Eigenschaft „schon bei der Anmeldung bestehende Verbindungen melden nie, egal wann
  der Rückruf kommt“), `SensorWaechterTest` (zwei Kamera-Fälle).
- **I-3 Grenze von 50 Mitteilungen (mittel).** **Befund:** bei 48–50 offenen Vigil-Mitteilungen verwarf Android eine
  neue WARNUNG still („Package has already posted or enqueued 50 notifications“), das Protokoll sagte „MELDEN –
  ausgeführt“. **Ursache:** jede Sache hat eine eigene Nummer, nichts begrenzte die Zahl der aktiven; `Melder.melden`
  gab kein Ergebnis zurück. **Fix:** vor jedem neuen Posten hält der Melder höchstens **40** eigene aktive Mitteilungen
  (`laufzeit/melder/Mitteilungsgrenze`, rein): die ältesten Berichte, dann Warnungen und Ausfälle weichen in eine
  **Sammelmitteilung je Kanal** („Ältere Mitteilungen zusammengefasst: n. Alle Meldungen stehen in Vigil unter
  „Meldungen“.“, leise, Antippen öffnet die Meldungen); **GEFAHR geht nie verloren** – Gefahr-Mitteilungen weichen nie
  für die weiche Grenze, erst über 48 wird die älteste in die Gefahr-Sammelmitteilung gefaltet, die neue wird immer
  gezeigt. `Meldungsport.melden` liefert jetzt einen `Meldeausgang` (gezeigt, bewusst ohne Mitteilung, nicht gezeigt
  mit Grund); die Reaktion protokolliert ehrlich „MELDEN – Mitteilung nicht angezeigt: <Grund>“ (Recht fehlt, Kanal
  stumm, Grenze erreicht, Posten gescheitert) und der Melder meldet den Ausfall wie bisher. **B-6 geprüft:**
  Vigil-Mitteilungen sind wegwischbar (`setAutoCancel`, weder `ongoing` noch `FLAG_NO_CLEAR`; KONZEPT/PLAN sehen nichts
  anderes vor) – der Logcat des Tests zeigt eine Wegwisch-Entfernung (`notification_canceled` Grund 2) und eine durch
  Antippen (Grund 1); der Wisch des Testwerkzeugs griff nur nicht. Neu: „Gelesen“ (Detail geöffnet) entfernt die
  Mitteilung dieser Meldung, „Alle gelesen“ alle Meldungs-Mitteilungen samt Sammelmitteilungen (Ausfälle, Berichte und
  Reaktions-Mitteilungen bleiben); jede Mitteilung trägt dafür ihre Art und Sache in den Extras. Neuer Debug-Befehl
  `mitteilungen_test` / `mitteilungen_lesen`. **Tests:** `MitteilungsgrenzeTest` (Fälle, Eigenschaft „Gefahr zuletzt,
  nie über 50“), `MelderTest` (Grenze, Gefahr bleibt, wegwischbar, Gelesen/Alle gelesen, ehrlicher Ausgang),
  `ReaktionTest`, `M4SeitenTest`.
- **I-2 Zweite Aufnahme-Sitzung derselben Sperrphase fehlte (niedrig).** **Ursache:** nach der ersten Meldung kein
  Zeitgeber für die Schwelle der nächsten Sitzung, `gezaehlt` blieb `false`, `schliessen` verwarf sie. **Fix:**
  „gezählt“ entscheidet auch das Ende (Dauer ≥ Schwelle), „bei ausgeschaltetem Bildschirm“ ebenso; Zeitgeber für die
  Schwelle einer noch nicht gezählten Sitzung. Endzeile „… nicht gemeldet“, Liste und Wochenzahl zählen jede Sitzung ab
  der Schwelle, keine neue Mitteilung. **Tests:** `SensorWaechterTest` (Fall und Eigenschaft).
- **I-4 Domain „null“ auf „Netzverkehr“ (niedrig).** **Ursache:** Android liefert für PTR-Abfragen den Text „null“ als
  Hostnamen. **Fix:** Rückwärtsauflösungen („null“, leer, `*.in-addr.arpa`, `*.ip6.arpa`, `Netzprotokoll.rueckwaerts`)
  werden nicht übernommen, sind keine Domain und zählen nirgends; gespeicherte fallen beim nächsten Schreiben heraus
  (Fenster/Bereinigung, keine Löschfunktion, E-8) und sind bis dahin ausgeblendet. **Tests:** `NetzverkehrTest`.
- **I-5 Dauer eines Displays nach einem Geräteneustart (sehr niedrig).** **Ursache:** die Dauer setzte beim
  Wiederbeleben mit der Zeit bis zum letzten Lauf vor dem Neustart fort. **Fix:** über die Wanduhr ab dem gespeicherten
  Beginn; nicht sicher bestimmbar (Lücke > 10 min, Uhr zurückgestellt) ⇒ die sicher gezählte Zeit als „mindestens …“
  (Endzeile, Detailseite, en „at least …“). Sensorwache geprüft: Sitzungen enden mit dem Neustart („zuletzt nach …“).
  **Tests:** `UebertragungWaechterTest`, `UebertragungTest`.

### Beobachtungen

- **B-1** Richtlinienzeilen der Seiten WLAN-Wächter/Bildschirmübertragung zeigten den Stand des letzten Laufs: nach
  einem ausgeführten Richtlinien-Auftrag mit `wifi_min_security`, `add_wifi_config_locked`, `screen_capture_disabled`
  oder `network_logging` läuft der zugehörige Wächter sofort nach (`app/Richtliniennachlauf.kt`).
- **B-2** Wochenbericht „Wächter“ ohne Zeile für die Rufumleitung: angeglichen – „Zustand – Rufumleitung: Rufumleitung
  an: SIM-Slot n“, solange eine Umleitung in einer aktiven SIM an ist; die Prüftabelle (Grundlinien-Zeile dort) ist
  korrigiert (die steht wie bei allen Wächtern unter „Hinweise der Woche“).
- **B-3** abgemeldetes/ersetztes SIM-Abo hielt „Rufumleitung an“: inaktive Abos bleiben gemerkt (`Rufmerkmal.aktiv`,
  Zusatz `|a=0`), fallen aber aus Zustand, `gemeldet` und Wochenzeile; Wiederkommen ohne Fehlalarm.
- **B-4** Diebstahl-Sperre blockiert `svc wifi`: gewollt, nur die Anleitung des WLAN-Teilberichts beschreibt den Umweg.
- **B-5** „EINGRIFFSWERKZEUG: PAKETE_PAUSIEREN – Ausgefuehrt“: das Ergebnis des Änderungspfads steht jetzt als Wort
  („ausgeführt“, „verweigert [Codes]“, …) statt des Klassennamens; alte Zeilen bleiben (Hash-Kette); die Seite
  „Protokoll“ bleibt bewusst deutsch.
- **B-6** siehe I-3.
- **B-7** Anleitungen korrigiert (Namen mit Leerzeichen bei `adb shell` quoten, `vor_minuten` relativ zur Grundlinie,
  Flatter-Abstand ≥ 12 s für `svc wifi`); Wochenbericht: verschiedene Titel einer Art stehen unter einem neutralen
  Sammeltitel (nur der Name verschieden ⇒ „…“ statt des Namens, sonst die Titel mit „; “ – etwa „Möglicher
  WLAN-Zwilling; WLAN-Sicherheit herabgestuft: 3“), nicht mehr unter dem Titel des letzten Ereignisses.

### Sprache, Rechte, Datenschutz

Neue Kern-Texte mit englischer Vorlage (`Kernmuster`): „Rufumleitung an: SIM-Slot {}“, „mindestens {}“, „Grenze der
Mitteilungen erreicht“; neue Ressourcen de/en: Sammelmitteilung (`strings_melder`), „SIM-Abo nicht mehr aktiv …“,
„mindestens %1$s“. Keine neue Berechtigung, keine neuen gespeicherten Daten (die Extras der Mitteilungen enthalten nur
Art, Sache und eine Folgenummer – wie die Mitteilung selbst nur auf dem Gerät), kein Netzwerkcode.

## 1.1.0 – Feature-Runde 1.1.0 (Nutzerauftrag 25.10.2026) und Restbefunde Emulator-Nachtest 6 (versionCode 32) – 25.10.2026

**Version 1.1.0 (versionCode 32; Update-Probe 1.1.0-probe, vc 33)** – gesetzt mit dem Teil „Rufumleitung“; die
übrigen Teile der Runde ergänzen hier. Teilberichte mit Prüfanweisungen: `docs/changelog-teile/1.1.0-*.md`.
**Abgeschlossen am 25.10.2026;** am Emulator geprüft im Feature-Test 1 (`docs/GERAETETEST-EMULATOR-2026-10-25.md`:
kein Absturz, alle sechs Funktionen belegt, Befunde I-1…I-5 und Beobachtungen B-1…B-7) – behoben in 1.1.1.

### Restbefunde Emulator-Nachtest 6 (H-1…H-3) – Sprache der Anzeige

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Nachtest 6 (1.0.9)“ (API 35). Am Emulator **noch
nicht** nachgeprüft; Prüfanweisungen dort am Ende („Umsetzung in 1.1.0“).

- **H-1 Englische Meldungsdetails mit deutschen Nutzlast-Werten (niedrig).** **Befund:** „Time window: offen“
  (SIM-Notschalter), „Direction: hinzu“ (Konto). **Ursache:** die Detaildaten übersetzten nur die Beschriftung; der
  Wert lief durch die Kern-Übersetzung, für die festen Kern-Werte (`frist = offen|abgelaufen`, `richtung =
  hinzu|weg`, `schritt = angelegt|gestartet`) gab es keine Vorlage. Bei der systematischen Prüfung aller
  Nutzlast-Werte aller Ereignisarten fielen zusätzlich die Befunde der Kettenprüfung (`PROTOKOLL_BRUCH`, „Zeile 3:
  Vorgänger-Hash passt nicht“; ebenso die Abbruch-Zeile „Protokoll: Schreiben unterbrochen (Abbruch an Zeile …)“)
  auf. **Fix:** Vorlagen für alle festen Werte und alle Gründe der Kettenprüfung; das Meldungsdetail baut seine
  Zeilen über `Detailfelder.zeilen` (dieselbe Funktion prüft der Test). Deutsch unverändert („Frist: offen“).
  **Beobachtung mitgenommen:** Benachrichtigungen „Permissions revoked“/„New app paused“ en „Detail: Package: …“
  (mit Doppelpunkt wie alle übrigen; nur die englische Ressource `km_bn_paket`, `:kern` unverändert).
- **H-2 Wochenbericht en „Notices of the week“ mit deutschen Automaten-Zeilen (niedrig).** **Befund:** „Offline
  watchdog (state): Wieder online nach 30 min ohne Netz“, „SIM emergency switch (state): SIM aus Slot 1 erneut
  entnommen – …“, „… SIM-Notschalter: Reaktion abgebrochen – …“. **Ursache:** die Zustandszeilen der Automaten
  (`Automatikbefehl.Zeile`, z. B. `Netzautomaten.kt`) und die Zeilen des `AutomatikAusfuehrer` hatten keine Vorlagen
  und keine Erzeuger-Probe – die Schutztests kannten nur die Wächter in `kern/waechter`. **Fix:** Vorlagen für jede
  Zeile jedes Automaten mit jedem Grund (SIM-Notschalter, Offline, Netzweg mit allen Gründen des Mobilfunkwegs,
  Inaktivitäts- und täglicher Neustart samt Neustart-Gründen und -Anlässen), Funk-Auto-Aus, Termine,
  Laufzeitwirkung mit allen Abbruch-Gründen, die Ablehnungsgründe des Änderungspfads, Kachel-, Kiosk- und
  Nutzer-Zeilen in `:app`; die neuen Vorlagen stehen vorn in `KERNMUSTER` (sonst verdeckte „{} nicht lesbar“
  „… ausgesetzt: Anruf läuft oder nicht lesbar“).
- **H-3 Wochenbericht „Runtime effect diebstahl_sperre setzen: 2“ (sehr niedrig).** **Ursache:** der Bericht schrieb
  den Zählschlüssel der Laufzeitwirkung (`Laufzeitpfad.zaehlschluessel`, gespeichert) in die Zeile. **Fix:**
  `Besitzer.wirkung` liefert den Anzeigenamen („Laufzeitwirkung Diebstahl-Sperre gesetzt: 2“, „… Kiosk-Sperren
  zurückgenommen“, Netzweg „WLAN-Sperre ausgesetzt (Netzweg)“); `Berichtsformen` nutzt ihn (`:kern`, nur der
  Berichtstext – der Zählschlüssel und das Protokoll bleiben gleich), die Seite schreibt gespeicherte Berichte bis
  1.0.9 (Altform) in beiden Sprachen um; englisch „Runtime effect Theft lock set: 2“. Referenzbilder
  `wochenbericht_hell/dunkel` neu (das Beispiel trägt die Altform).
- **Neue Schutztests** (`ui/…/NachtestSechsTest.kt`; `Erzeugerproben.alle()`/`zustaende()` erweitert):
  `NachtestSechsNutzlastTest` – die gemeldeten Werte; jeder Nutzlast-Wert jeder Ereignisart über die echten
  Erzeuger bzw. ihre Konstanten (Konten, Bluetooth, SIM-Frist, Leihnutzer, ADB-Phase, Sicherheitsprotokoll-Herkunft,
  Gerätestart, Rollen, alle Befunde der Kettenprüfung aus dem Quelltext, Einzelheiten von USB/App/Tracker) in
  Meldungsdetail und Benachrichtigung englisch, deutsch wörtlich; jedes beschriftete Nutzlast-Feld ist als roh, frei
  oder aufgezählt eingeordnet (ein neues Feld ohne Einordnung wird rot). `NachtestSechsLaufzeitTest` – die
  gemeldeten Zeilen; die Automaten werden **getrieben** (jede Zeile mit jedem Grund, Neustart-Anlässe in der
  Boot-Spur) und im Wochenbericht (Hinweis, Zustand, Ausfall) geprüft; jede `Automatikbefehl.Zeile`/`Neustart` im
  Quelltext von `kern/automatik` muss eine getriebene Probe haben; die Zeilen-Literale von `:laufzeit`, `:app`,
  `:daten` und die Ablehnungsgründe des Änderungspfads englisch. `NachtestSechsWirkungTest` – jeder Besitzer und
  jede Richtung, Neu- und Altform, en/de. `WochenberichtTest` (`:kern`) für `Besitzer.wirkung`.

### Funktion „Rufumleitung“ (Vorschlag Nr. 3) – neuer Wächter `RUFUMLEITUNG`

Teilbericht mit Begründungen, Grenzen und Prüfanweisungen: `docs/changelog-teile/1.1.0-rufumleitung.md`. Am Emulator
**noch nicht** geprüft (echte Auslöser nur mit Telefon-App, also am Core-M6).

- **Zweck:** eine heimlich eingeschaltete Umleitung aller Anrufe fängt Anruf-Codes (Zwei-Faktor per Sprachanruf) und
  den Mailbox-Zugang ab. Der Wächter liest den Umleitungs-Indikator je SIM-Abo
  (`TelephonyCallback.CallForwardingIndicatorListener`, API 31, je aktiver Subscription – Dual-SIM/eSIM, neu
  angemeldet bei jeder Änderung der Abos), sofort über den Rückruf, dazu Dienststart und 6-h-Lauf. Kein Abfragen,
  kein Takt.
- **Zwei neue Ereignisarten (34 → 36, Nutzerauftrag 25.10.2026):** `RUFUMLEITUNG_AN` (WARNUNG; **GEFAHR**, wenn das
  Gerät gesperrt ist oder das Abo erst seit weniger als 24 h bekannt ist – neue SIM/eSIM) und `RUFUMLEITUNG_AUS`
  (HINWEIS, erst nach 5 min Ruhe). Pflicht- und Entprellfeld `slot`. Reaktionen: an = volle Menge ohne Paket, aus =
  Grundmenge; Standard beide **nur Melden** (Vigil kann eine Umleitung nicht selbst löschen).
- **Grundlinie (TOFU)** beim ersten Lauf, auch eine schon bestehende Umleitung ohne Meldung (Zustand und
  Zustandszeile); neue Abos danach mit Umleitung = GEFAHR, ohne = still („Neue SIM in Slot n – Grundlinie ergänzt“).
  Werte nur bei bereiter SIM (`SIM_STATE_READY`) – kein „aus/an“ nach jedem Start. Entprellung 5 s (Wache), 5 min für
  „aus“ (Bewerter, Nachprüfung geplant), 60 s Pipeline. Keine Doppelmeldung nach Neustart/Update (Grundlinie vor dem
  Ereignis auf der Platte; Eigenschaftstest).
- **Was tun:** „*#21#“ (prüfen, zeigt das Ziel) oder Telefon-App → Anrufweiterleitung; „##21#“ löscht die Umleitung,
  „##002#“ alle (auch zur Mailbox); Anbieter informieren.
- **Oberfläche:** Wächter „Rufumleitung“ (K-B), Zustand „Rufumleitung an (n SIM)“ (Warnung) / „keine Rufumleitung“ /
  „ruht – keine aktive SIM“, Detailseite mit je SIM-Abo Slot, Zustand und „neue SIM seit“, Abschnitte „Prüfen und
  löschen“ und „Grenzen“ (Indikator ohne Ziel, nur unbedingte Umleitung, manche Netze melden ihn nicht); Texte de/en,
  Meldungsdetail „SIM slot: 1“, Wochenbericht-Zeilen über die Meldetitel. Referenzbilder `waechter_rufumleitung_*`.
- **Recht `READ_PHONE_STATE` (neu, unvermeidbar)** – der Indikator ist nur damit lesbar; als Device Owner selbst
  gewährt (Betriebsstart-Schritt „Telefonie-Recht (Rufumleitung)“, `Selbstgewaehrung.telefonie`, drittes und letztes
  selbst gewährtes Recht). Nicht gelesen: Rufnummer, IMEI, ICCID. **Nebenwirkung abgefangen:** die Anruf-Erkennung der
  Neustart-Regel fragt jetzt `isInManagedCall` statt `isInCall` – mit dem Recht würde `isInCall` auch selbstverwaltete
  VoIP-Anrufe jeder App zählen und könnte den Defensiv-Neustart aufschieben. `PRIVACY.md` nachgezogen.
- **Debug (nur Debug-Build):** `rufumleitung_test --ei slot <n> --ez an <b> [--ez gesperrt <b>] [--ez neu true]
  [--ez sofort true]`, `rufumleitung_signal --ei slot <n> --ez an <b>`, `rufumleitung_lesen`; Simulator-Fälle
  `RUFUMLEITUNG_AN`/`_AUS`.
- **Tests:** `RufumleitungWaechterTest` (`:kern`, 11 Fälle inkl. Eigenschaft), `RufumleitungTest` (`:ui`, Bilder,
  Zustand, Reaktionen, englische Detailseite/Meldung/Zustandszeilen/Wochenbericht), Erzeuger-/Nutzlast-Proben,
  Architektur-Zähler 36, `EreignisTest`, `M5SeitenTest`.

### Funktion „Eingriffswerkzeuge erkennen“ (Vorschlag Nr. 15) – neuer Wächter `EINGRIFFSWERKZEUGE`

Teilbericht mit Begründungen, Grenzen und Prüfanweisungen: `docs/changelog-teile/1.1.0-eingriffswerkzeuge.md`. Am
Emulator **noch nicht** geprüft; echter Auslöser dort ist die neue Test-APK `testapk-eingriff.apk`.

- **Zweck:** die Boot-Integrität prüft die Startkette; der neue Wächter sucht die Werkzeuge, mit denen ein System
  **nach** dem Start verändert wird – Root-Verwaltungen (Magisk, KernelSU, APatch …), Hooking-Rahmen (LSPosed, Xposed
  …) und ihre Module, das Frida-Gadget in Apps, mit LSPatch umgebaute Apps – sowie Anzeichen im Systembau. Nur mit
  dem, was jede App lesen darf: Paketname (feste Liste, 17 Einträge mit Quelle im KDoc), Schlüssel der
  Manifest-Metadaten (`xposedmodule`/`xposedminversion`/`xposeddescription`), **Namen** im Zip-Zentralverzeichnis der
  Basis- und Split-APKs (`lib/<abi>/libfrida-gadget*.so`, `assets/xposed_init`, `META-INF/xposed/`,
  `assets/lspatch/`), `Build.TAGS`/`Build.TYPE`. **Kein Netz** (keine Portabfrage, auch nicht localhost), **kein
  Root-Befehl**, keine Dateiprobe im System (SELinux-Lärm auf `userdebug`, bei getarntem Root wirkungslos).
- **Zwei neue Ereignisarten (36 → 38, Nutzerauftrag 25.10.2026):** `EINGRIFFSWERKZEUG` (GEFAHR, Pflicht/Entprellung
  `paket` + `befund`, je Befund ein Ereignis) und `EINGRIFF_INDIZ` (WARNUNG, `befund`; Test-/Entwicklerschlüssel,
  `userdebug`/`eng`). Reaktionen Standard **nur Melden**; wählbar beim Werkzeug die volle Menge **mit** Paket
  (Pausieren, Rechte entziehen über den Paketpfad), beim Anzeichen die Grundmenge.
- **Grundlinie (TOFU)** beim ersten Lauf ohne Ereignis, aber sichtbar (Zustand GEFAHR „n Apps mit offenem Befund“ bzw.
  WARNUNG „Anzeichen für verändertes System“, Zustandszeilen, Detailseite, Wochenbericht). Danach meldet jeder Befund
  **einmal** (Merkmal je App `k|s|b|m|v|t|i` in `waechter/grundlinien.json`, vor den Ereignissen geschrieben) – keine
  Doppelmeldung nach Neustart oder Update (Eigenschaftstest). Geprüft werden nur neue/geänderte Nutzer-Apps
  (`lastUpdateTime` + Signaturdigest wie beim Tracker-Scan), höchstens 5 s je Lauf, Rest nach 60 s; Apps der ersten
  Inventur melden nie, ein Update beendet die Inventur. System-Apps nur am Paketnamen. Nicht lesbar ⇒ „nicht prüfbar“.
- **Vertrauen je App mit PIN** („Als Werkzeug vertrauen“, `Dienste.eintragBestaetigen` → `bestaetigen`), gebunden an
  die jetzigen Befunde und das Signaturzertifikat – ein neuer Befund oder ein anderer Herausgeber meldet wieder; der
  Systembau lässt sich ebenso vertrauen (gilt über Systemupdates).
- **Tracker-Scan geprüft, nicht mitgenutzt:** er streamt DEX-Inhalte mit 10-s-Budget, überspringt große/kaputte DEX
  und hätte für den Bestand nach dem Update keine Daten – GEFAHR soll nicht hinter seinem Rückstand warten. Gemeinsam
  bleiben App-Leser, APK-Dateien, Prüfschlüssel und das Budget-/Fortsetzungsmuster; der eigene Durchlauf liest nur
  Namen (Millisekunden je APK). Auslöser: Paket neu/ersetzt (vor dem Tracker-Scan), entfernt, Dienststart, 6-h-Lauf.
- **Oberfläche:** Wächter „Eingriffswerkzeuge“ (K-B, jede Stufe), Detailseite mit offenen Befunden je App/Systembau
  und Knopf „Als Werkzeug vertrauen (mit PIN)“, vertrauten Werkzeugen, Prüfstand, „Was tun“ und „Grenzen“ (u. a.: „Ein
  versteckter frida-server oder ein gut getarntes Root (z. B. Magisk mit DenyList/Zygisk-Tarnung) ist für eine App
  nicht erkennbar; auf einem Gerät mit gesperrtem Bootloader setzt Root praktisch einen Boot-Befund voraus – siehe
  Boot-Integrität.“; versteckter Magisk-Manager ohne robustes Merkmal). Texte de/en (`strings_eingriff.xml`,
  Kern-Vorlagen), Wochenbericht-Zeile „Zustand – Eingriffswerkzeuge: Offene Befunde: n (…)“ in jedem Bericht, solange
  offen (`Berichtdienst`). Referenzbilder `waechter_eingriff_*`.
- **Test-APK:** `:testapk` mit neuem Bautyp `eingriff` (`de.ble1st.vigil.testapp.eingriff`, Textattrappen eines
  Xposed-Moduls und eines Frida-Gadgets, kein Code), gebaut im Gate (`:testapk:assembleEingriff`, `tools/pruefen.sh`) –
  `testapk/build/outputs/apk/eingriff/testapk-eingriff.apk`.
- **Debug (nur Debug-Build):** `eingriff_test [--es befund <B>] [--es paket <p>] [--es tags <t>] [--es typ <t>]`,
  `eingriff_pruefen --es paket <p>`, `eingriff_lesen`, `eingriff_vertrauen --es paket <p|@system>`; Simulator-Fälle
  `EINGRIFFSWERKZEUG`/`EINGRIFF_INDIZ`.
- **Kein neues Recht.** `PRIVACY.md` nachgezogen (gelesen nur Namen, gespeichert nur Befund-Kürzel und Prüfstand).
- **Tests:** `EingriffWaechterTest` (`:kern`, 16 Fälle inkl. Eigenschaft), `ApkEingriffsprueferTest` (`:waechter`),
  `EingriffTest` (`:ui`: Bilder, Vertrauen-Knopf, Zustand, Reaktionen, englische Detailseite/Meldungen/Zustandszeilen/
  Wochenbericht), Nutzlast-Proben, Architektur-Zähler 38, `EreignisTest`, `MeldetexteTest`, `M5SeitenTest`.

### Funktion „Kamera/Mikrofon bei Sperre“ (Vorschlag Nr. 14) – neuer Wächter `SENSOR_BEI_SPERRE`

Teilbericht mit Begründungen, Grenzen und Prüfanweisungen: `docs/changelog-teile/1.1.0-kamera-mikrofon-sperre.md`. Am
Emulator **noch nicht** geprüft; echter Auslöser dort ist die neue Test-APK `testapk-lauscher.apk`.

- **Zweck:** meldet, wenn eine fremde App Kamera oder Mikrofon benutzt, während das Gerät gesperrt ist – besonders bei
  ausgeschaltetem Bildschirm (heimliches Mitschneiden durch Stalkerware/Spyware). Ergänzt die Zugaben der
  Diebstahl-Sperre „Kamera bei Sperre abschalten“ und „Mikrofon bei Sperre stummschalten“ (verhindern) um das Erkennen.
- **Erkennung nur über Rückrufe** (`laufzeit/anker/Sensorwache`): `CameraManager.registerAvailabilityCallback`
  (`onCameraUnavailable` = belegt; der erste Rückruf je Kamera ist Grundlinie), `AudioManager.registerAudioRecording
  Callback` + `getActiveRecordingConfigurations()` (nur Anzahl, Quelle, `isClientSilenced` – Paket/UID sind für Apps
  verborgen), Sperrphase aus Bildschirm aus/an und Entsperren, `isDeviceLocked`, `isInteractive`, `isInCall`;
  Lebensdauer = Prozess, An-/Abmelden idempotent. Vigil öffnet nie eine Kamera und nimmt nie auf (kein Recht dafür).
- **Bewertung** (`kern/waechter/Sensorsperre.kt`, rein): Kamera ≥ 3 s bei Sperre und ausgeschaltetem Bildschirm ⇒
  GEFAHR, Bildschirm an (Sperrbildschirm-Kamera) ⇒ HINWEIS; Mikrofon ≥ 15 s ⇒ WARNUNG, > 2 min bei ausgeschaltetem
  Bildschirm ⇒ GEFAHR, Bildschirm an (Assistent) ⇒ HINWEIS; stummgeschaltet (Restriktion `no_unmute_microphone`,
  System stumm oder jede Aufnahme `isClientSilenced`) eine Stufe milder mit Zusatz; Anruf (`isInCall`) und nur
  Mikrofon ⇒ keine Meldung, danach zählt es neu (der Audio-Modus ist nie eine Ausnahme). Höchstens eine Mitteilung je
  Sensor und Sperrphase, eine Steigerung meldet einmal nach; Sitzungsende nur als Zustandszeile mit Dauer. Phase und
  offene Sitzungen in der Grundlinie (vor dem Ereignis geschrieben): nach Prozess-Neustart dieselbe Sitzung ohne
  zweite Meldung (die 2-min-Grenze läuft weiter), nach Geräteneustart neu (Eigenschaftstest). Schwellen per
  einmaligem Zeitgeber (frühester Termin gewinnt), kein Takt.
- **Zwei neue Ereignisarten (38 → 40, Nutzerauftrag 25.10.2026):** `KAMERA_BEI_SPERRE` (GEFAHR) und
  `MIKROFON_BEI_SPERRE` (WARNUNG), Pflicht-/Entprellfeld `bildschirm`; Nutzlast `sekunden`, `anruf`, `stumm`,
  `aufnahmequelle` – alle Werte übersetzt (`an/aus`, `ja/nein/unbekannt`, Etiketten statt Plattform-Zahlen).
  Reaktionen Standard **nur Melden**, wählbar nur die Grundmenge (die App ist unbekannt).
- **App nicht erkennbar** (kein Nutzungsstatistik-Recht, Aufnahmen anonymisiert) – ehrlich in „Grenzen“ mit dem Weg
  zum Datenschutz-Dashboard; kein „zuletzt im Vordergrund“.
- **Oberfläche:** Wächter „Kamera/Mikrofon bei Sperre“ (K-B, jede Stufe), Zustand (gemeldete Sitzung in 30 Tagen ⇒
  Warnung), Detailseite mit den letzten Sitzungen bei Sperre (Zeit, Sensor, Dauer, Bildschirm, Anruf, stumm, Meldung,
  Quelle), „Was tun“ mit Knopf „Datenschutz öffnen“ und Hinweis auf beide Zugaben, „Grenzen“; Texte de/en
  (`strings_sensorsperre.xml`, Kern-Vorlagen), Wochenbericht-Zeile „Sitzungen der letzten 7 Tage: Kamera n× (zusammen
  …), Mikrofon n× (…)“ nur, wenn es Sitzungen gab (`Berichtdienst`). Referenzbilder `waechter_sensor_*`.
- **Test-APK:** `:testapk` mit neuem Bautyp `lauscher` (`de.ble1st.vigil.testapp.lauscher`, „Vigil-Testapp
  Lauscher“): Vordergrunddienst (Typ microphone/camera) belegt nach einer Verzögerung das Mikrofon (`AudioRecord`) bzw.
  die Kamera (Camera2, `ImageReader`) und verwirft alle Daten sofort; Extras `sensor`, `verzoegerung`, `sekunden`,
  `runden`, `pause`. Gebaut im Gate (`:testapk:assembleLauscher`) – `testapk/build/outputs/apk/lauscher/
  testapk-lauscher.apk`.
- **Debug (nur Debug-Build):** `sensor_sperre_test --es sensor kamera|mikrofon --ez an <b> [--ez bildschirm_aus <b>]
  [--ez gesperrt <b>] [--ez anruf <b>] [--ez stumm <b>] [--ei sekunden <s>] [--ez neu true]`, `sensor_sperre_lesen
  [--ez neu true]`; Simulator-Fälle `KAMERA_BEI_SPERRE`/`MIKROFON_BEI_SPERRE`.
- **Kein neues Recht** (`isInCall` nutzt das seit F-Rufumleitung selbst gewährte `READ_PHONE_STATE`). `PRIVACY.md`
  nachgezogen (gespeichert nur Sitzungszeiten, Sensor, Dauer und Umstände; kein Inhalt, kein Paket).
- **Tests:** `SensorWaechterTest` (`:kern`, 19 Fälle inkl. Eigenschaft über Prozess- und Geräteneustarts),
  `SensorSperreTest` (`:ui`: Bilder, Knopf, Zustand, Reaktionen, englische Detailseite/Meldungen/Zeilen/Wochenbericht,
  deutsch wörtlich), Nutzlast-Proben (`NachtestSechsTest`), Architektur-Zähler 40, `EreignisTest`, `MeldetexteTest`,
  `M5SeitenTest`.

### Funktion „Bildschirmübertragung“ (Vorschlag Nr. 5) – neuer Wächter `BILDSCHIRM_UEBERTRAGUNG`

Teilbericht mit Begründungen, Grenzen und Prüfanweisungen: `docs/changelog-teile/1.1.0-bildschirmuebertragung.md`. Am
Emulator **noch nicht** geprüft; echte Auslöser dort sind die Entwickleroption „Sekundäre Displays simulieren“
(`settings put global overlay_display_devices 1280x720/320`) und die neue Test-APK `testapk-anzeige.apk`.

- **Zweck:** meldet, wenn der Bildschirminhalt an ein anderes Ziel geht oder gehen kann – externer Bildschirm
  (HDMI/USB-C, auch eine präparierte Ladestation), Übertragung (Miracast), öffentliches virtuelles Display einer App,
  simuliertes Display (Entwickleroption) oder eine Bildschirmaufnahme, in der Vigil zu sehen war; besonders bei
  gesperrtem Gerät. Ergänzt N5 „Bildschirmaufnahme sperren“ (verhindert) um das Erkennen.
- **Erkennung nur über Rückrufe** (`laufzeit/anker/Displaywache`): `DisplayManager.registerDisplayListener`
  (`onDisplayAdded/Removed/Changed`, Ist per `getDisplays()` = Grundlinie; nur wesentliche Änderungen – Name, Größe,
  Flags, Zustand; eingebaute Displays lösen nie etwas aus), 2 s entprellt; nur öffentliche Merkmale (Name,
  `FLAG_PRESENTATION`/`FLAG_SECURE`/`FLAG_PRIVATE`, Zustand, Modi, `DeviceProductInfo`), keine versteckte API, keine
  Reflection (`Display.getType()` versteckt, `isInternal()` erst ab 36.1 – Regel 7 erlaubt keine zweite SDK-Weiche).
  Einordnung extern/Übertragung/virtuell/simuliert über EDID, `MediaRouter.getSelectedRoute(ROUTE_TYPE_LIVE_VIDEO)`
  (ohne Recht und ohne Suche – als eigenes Signal nicht zuverlässig, nur Miracast sichtbar) und `overlay_display_devices`
  (falls lesbar). `WindowManager.addScreenRecordingCallback` sieht eine MediaProjection-Aufnahme, solange ein
  Vigil-Fenster darin ist – neues **normales** Recht `DETECT_SCREEN_RECORDING` (einziger öffentlicher Weg, eine
  Aufnahme überhaupt zu bemerken). Sperrphase als Signalleser, Lage beim Erscheinen im Rückruf gelesen; Leser
  `waechter/UebertragungLeser` (`isDeviceLocked`, `isInteractive`, `getScreenCaptureDisabled(null)`, `BOOT_COUNT`).
- **Bewertung** (`kern/waechter/Uebertragung.kt`, rein): entsperrt ⇒ HINWEIS (keine Mitteilung); gesperrt ⇒ WARNUNG;
  gesperrt und Bildschirm aus oder ohne sichere Ausgabe (kein HDCP) ⇒ GEFAHR; N5 im Soll **und** wirksam ⇒ für Displays
  ohne sichere Ausgabe eine Stufe milder mit Zusatz „Bildschirmaufnahme gesperrt – Inhalt bleibt auf unsicheren
  Displays schwarz.“ (auf sicheren wirkt N5 nicht – begründete Abweichung). Ein Ziel unter 2 s ⇒ eine Zeile; Schlüssel
  aus Name, größtem Modus, EDID und Präsentations-Flag (nicht die Display-ID); höchstens eine Meldung je Ziel und
  Sperrphase bzw. Verbindung, eine Steigerung meldet nach; Phasen (mit Historie) und Sitzungen in der Grundlinie – kein
  erneutes Melden nach Prozess- oder Geräteneustart (Eigenschaftstest); Ende nur als Zeile mit Dauer, gedrosselt auf
  6 Zeilen je Ziel und Stunde (ein Wackelkontakt spült das Protokoll nicht leer). TOFU, Vertrauen je Display mit PIN
  (gebunden an Schlüssel und Art).
- **Neue Ereignisart (40 → 41, Nutzerauftrag 25.10.2026):** `BILDSCHIRM_UEBERTRAGUNG` (Standard WARNUNG), Nutzlast
  `ziel`, `displayart` (Etikett), `name` (Fremdtext, unübersetzt), `aufloesung`, `sicher`, `gesperrt`, `bildschirm`,
  `bildschirmaufnahme` – alle Werte übersetzt. Reaktionen Standard **nur Melden**, wählbar nur die Grundmenge (darin
  „Richtlinie einschalten“ mit `screen_capture_disabled` über den einen Änderungspfad und WLAN aus).
- **Oberfläche:** Wächter „Bildschirmübertragung“ (K-B, jede Stufe), Zustand (gemeldet in 30 Tagen ⇒ Warnung, fremdes
  Ziel aktiv ⇒ Hinweis), Detailseite mit aktiven Displays und Übertragungen (dazu eingebaute Displays,
  Entwickleroption, N5), vertrauten Displays, letzten Ereignissen, „Diesem Display vertrauen (mit PIN)“, „Was tun“ mit
  „Übertragung beenden (Einstellungen)“ und „Entwickleroptionen öffnen“, „Grenzen“ (private virtuelle Displays –
  die meisten MediaProjection-Aufnahmen, Fernwartung, Screenshots über Bedienungshilfen – unsichtbar, Hinweis auf den
  Wächter Bedienungshilfen; Kamera auf den Bildschirm, Root, fälschbare Namen); Texte de/en
  (`strings_uebertragung.xml`, Kern-Vorlagen mit Einzahl); Wochenbericht-Zeile „Neue Displays und Übertragungen der
  letzten 7 Tage: n× bei gesperrtem Gerät, m× bei entsperrtem Gerät“ nur bei Vorkommen. Referenzbilder
  `waechter_uebertragung_*`.
- **Test-APK:** `:testapk` mit neuem Bautyp `anzeige` (`de.ble1st.vigil.testapp.anzeige`, „Vigil-Testapp Anzeige“):
  Vordergrunddienst legt nach einer Verzögerung ein **öffentliches virtuelles Display** (eigener Inhalt, ohne
  Sonderrecht) bzw. eine **MediaProjection-Aufnahme** (Zustimmungsdialog, per uiautomator bestätigt) in einen
  `ImageReader` an, Bilder sofort verworfen; Extras `art`, `verzoegerung`, `sekunden`, `name`, `breite`, `hoehe`, `dpi`,
  `praesentation`. Gebaut im Gate (`:testapk:assembleAnzeige`) – `testapk/build/outputs/apk/anzeige/
  testapk-anzeige.apk`.
- **Debug (nur Debug-Build):** `anzeige_test --es art extern|virtuell|uebertragung|simuliert|aufnahme --ez an <b>
  [--es name <n>] [--ez sicher <b>] [--ez gesperrt <b>] [--ez bildschirm_aus <b>] [--ei breite/hoehe <px>]
  [--ez neu true]`, `anzeige_lesen [--ez neu true]`, `anzeige_vertrauen --es schluessel <k>`; Simulator-Fall
  `BILDSCHIRM_UEBERTRAGUNG`.
- **Datenschutz:** gespeichert nur Display-Merkmale (Name, Größe, Art, sichere Ausgabe) und Zeiten – kein Bildinhalt;
  `PRIVACY.md` nachgezogen (neues Recht `DETECT_SCREEN_RECORDING`).
- **Tests:** `UebertragungWaechterTest` (`:kern`, 18 Fälle inkl. Eigenschaft über Prozess- und Geräteneustarts),
  `UebertragungTest` (`:ui`: Bilder, Knöpfe, Vertrauen, Zustand, Reaktionen, englische Detailseite/Meldungen/Zeilen/
  Wochenbericht, deutsch wörtlich), Nutzlast-Proben (`NachtestSechsTest`), Architektur-Zähler 41, `EreignisTest`,
  `MeldetexteTest`, `M5SeitenTest`.

### Funktion „WLAN-Wächter“ (Vorschlag Nr. 20) – neuer Wächter `WLAN_SICHERHEIT`

Teilbericht mit Rechercheergebnis (AOSP-Quellen), Begründungen, Grenzen, offener Nutzerentscheidung „Standortrecht“
und Prüfanweisungen: `docs/changelog-teile/1.1.0-wlan-waechter.md`. Am Emulator **noch nicht** geprüft; echter
Auslöser dort ist das offene „AndroidWifi“ (`svc wifi disable`/`enable`), die Evil-Twin-Konfiguration mit
`cmd wifi add-network VigilTest wpa2 …`/`… open` belegt die Grenze.

- **Zweck:** meldet Verbindungen mit offenen, WEP- und OWE-WLANs – besonders das Auto-Verbinden bei gesperrtem Gerät,
  über das ein „böser Zwilling“ greift; ergänzt „Nur gesicherte WLANs“ (`wifi_min_security`) und „Keine neuen WLANs“
  (`add_wifi_config_locked`) um das Erkennen.
- **Recherche (ohne Standortrecht):** `WifiInfo.getCurrentSecurityType()` wird nie geschwärzt (Kopierkonstruktor
  `WifiInfo(source, redactions)`), Frequenz, Standard und Datenraten ebenso; Netzname (`<unknown ssid>`), BSSID
  (`02:00:00:00:00:00`) und `networkId` (−1) schon – im Rückruf ohne `FLAG_INCLUDE_LOCATION_INFO`, synchron immer und
  über `getConnectionInfo()` ohne Ausnahme für den Device Owner. `getConfiguredNetworks()` liefert einem DO ohne
  Standortrecht eine **leere Liste** (`enforceCanAccessScanResults` vor `isAdmin`). `CONFIGURED_NETWORKS_CHANGE` ist
  empfangbar, aber ohne Daten und verrauscht (Netzvorschläge, Boot, WLAN-Neustart) – **nicht benutzt**. OWE zählt bei
  der Mindeststufe als offen, WEP als „Personal“; Anheben trennt die Verbindung. `no_add_wifi_config` sperrt weder
  Shell noch DO.
- **Erkennung** (`laufzeit/anker/Wlanwache`): ein eigener `NetworkCallback` auf `TRANSPORT_WIFI` (nur `NOT_VPN`) –
  der Standardnetz-Rückruf des Ankers (#39/#40, unverändert) sieht WLAN hinter einem VPN oder mit Anmeldeseite nicht.
  Lage beim Verbinden im Rückruf; nur wesentliche Änderungen (nie Signalpegel), Signal `WLAN` 2 s entprellt; Leser
  `waechter/WlanLeser` (Mindeststufe wirksam, `DISALLOW_ADD_WIFI_CONFIG`, `BOOT_COUNT`). Kein Scan, kein neues Recht.
- **Bewertung** (`kern/waechter/WlanBewerter.kt`, rein): offen bei gesperrtem Gerät oder unbekannter Lage ⇒ WARNUNG,
  entsperrt ⇒ HINWEIS; WEP ⇒ WARNUNG; OWE ⇒ HINWEIS; „Nur gesicherte WLANs“ im Soll **und** wirksam und doch
  offen/OWE ⇒ GEFAHR (umgangen). Flattern ≤ 10 s zählt einmal; dieselbe Verbindung (Handle und `BOOT_COUNT`) einmal,
  auch nach Prozess-Neustart; je Eimer – ohne Netzname je Sicherheitsart – höchstens einmal in **24 h**, eine höhere
  Stufe meldet nach, über Prozess- und Geräteneustart (Eigenschaftstest). TOFU (am Emulator: „AndroidWifi“ offen ⇒ nur
  Zustand). **Nur mit lesbarem Netznamen** (ohne Standortrecht nie, im Debug-Build prüfbar): Verlauf je Prüfwert ⇒
  `WLAN_ZWILLING` (gesichert → offen GEFAHR, Herabstufung WARNUNG), Vertrauen je Netz mit PIN (Schlüssel und
  Sicherheitsart).
- **Neue Ereignisarten (41 → 43, Nutzerauftrag 25.10.2026):** `WLAN_UNSICHER` (Standard WARNUNG), `WLAN_ZWILLING`
  (Standard GEFAHR); Nutzlast `sicherheit`, `gesperrt`, `mindestsicherheit`, `band`, `wlanstandard`, `anmeldeseite`,
  nur mit Netzname `netz` (Prüfwert), `befund`, `frueher` – alle Werte übersetzt; **nie** Netzname, BSSID, MAC.
  Reaktionen Standard **nur Melden**, wählbar die Grundmenge (darin „Richtlinie einschalten“ mit `wifi_min_security`
  bzw. `add_wifi_config_locked` und „WLAN aus“).
- **Oberfläche:** Wächter „WLAN-Sicherheit“ (K-B, jede Stufe), Zustand (gemeldet in 30 Tagen ⇒ Warnung, gerade
  unsicher verbunden ⇒ Hinweis), Detailseite mit aktueller Verbindung (Sicherheit, Band, Standard, Prüfung, Netzname
  „nicht lesbar“), beiden Richtlinien, gespeicherten Netzen (ehrlich: nicht lesbar), vertrauten Netzen, letzten
  unsicheren Verbindungen (Vertrauen nur mit Netzschlüssel), „Was tun“ (trennen/entfernen über die
  WLAN-Einstellungen per Knopf, beide Richtlinien, VPN neutral – Vigil hat keins) und „Grenzen“; Texte de/en
  (`strings_wlan.xml`, Kern-Vorlagen); Wochenbericht-Zeile nur bei Vorkommen; Referenzbilder `waechter_wlan_*`.
- **Offene Nutzerentscheidung:** ein vom Nutzer erteiltes Standortrecht (plus eingeschaltete Standortfunktion) brächte
  Netznamen und gespeicherte Netze – Nutzen und Kosten im Teilbericht §6; diese Runde nimmt es **nicht** auf.
- **Debug (nur Debug-Build):** `wlan_test [--es sicherheit offen|wep|owe|wpa2|wpa3|eap|unbekannt] [--es ssid <s>]
  [--es frueher <art>] [--ez gesperrt <b>] [--ez anmeldeseite <b>] [--ei frequenz <MHz>] [--ez mindest <b>]
  [--ez neu true] [--ez trennen true]`, `wlan_lesen [--ez neu true]` (zeigt, was ohne Standortrecht lesbar ist),
  `wlan_vertrauen --es schluessel <k>`; Simulator-Fälle `WLAN_UNSICHER`, `WLAN_ZWILLING`.
- **Datenschutz:** gespeichert nur Sicherheitsart, Band, Standard, Zeiten, Lage und eine Verbindungs-Nummer; Netznamen
  nie im Klartext (nur HMAC-Prüfwert, und nur wenn lesbar); `PRIVACY.md` nachgezogen. Kein neues Recht.
- **Tests:** `WlanWaechterTest` (`:kern`, 18 Fälle inkl. Eigenschaft über Prozess- und Geräteneustarts), `WlanTest`
  (`:ui`: Bilder, Knopf, Vertrauen nur mit Schlüssel, Zustand, Reaktionen, englische Detailseite/Meldungen/Zeilen/
  Wochenbericht, deutsch wörtlich), Nutzlast-Proben (`NachtestSechsTest`), Architektur-Zähler 43, `EreignisTest`,
  `MeldetexteTest`, `M5SeitenTest`.

### Funktion „Netzprotokoll-Auswertung“ (Vorschlag Nr. 2) – neuer Wächter `NETZ_AUSWERTUNG`

Teilbericht mit Rechercheergebnis (AOSP-Quellen, Chromium, Anbieter-Dokumentation), Begründungen, Grenzen und
Prüfanweisungen: `docs/changelog-teile/1.1.0-netzauswertung.md`. Am Emulator **noch nicht** geprüft; echte Auslöser
dort sind DNS-Anfragen der Shell (`adb shell ping -c 1 <name>`) und `adb shell dpm force-network-logs` (liefert den
Stapel sofort), Lernzeiten und Sperrlagen ergänzen Debug-Befehle. Der E-14a-Punkt „kein Wächter, keine Ereignisart“ ist
für diese Funktion aufgehoben (Nutzerauftrag), alles Übrige an E-14/E-14a gilt unverändert.

- **Zweck:** wertet das Netzprotokoll #58 (Experte) aus und **meldet** Auffälligkeiten je App, statt nur die Domains
  zu zeigen – ohne je einen Hostnamen, eine Adresse oder einen Port in Ereignis, Mitteilung oder Wochenbericht.
- **Recherche:** DNS-Ereignisse kommen aus netd/DnsResolver mit der UID der anfragenden App (auch hinter Privatem
  DNS); Verbindungen nur für TCP über `libnetd_client` (UDP/QUIC/eigenes UDP-53-DNS unsichtbar); der Systemresolver
  verbindet sich für DoT direkt (`DnsTlsSocket::tcpConnect`) und erzeugt **nie** ein Verbindungs-Ereignis, der
  NetworkStack (`android.uid.networkstack:1073`) nur DNS-Ereignisse für die Prüfung des Privaten DNS – beide
  ausgenommen. Stapel ≤ 1200 Ereignisse oder 90 min; ein abgeholter Stapel kommt 5 min lang noch einmal, nach einem
  Neustart beginnen die Token neu. `dpm force-network-logs` ist für die Shell erlaubt (10 s Drossel). Chrome hat als
  Gerät mit Device Owner kein DoH und löst ohne Privates DNS selbst über UDP auf; Firefox löst den TRR-Namen über den
  Systemresolver auf. Feste Liste der DoH-/DoT-Dienste mit Quellen (Google, Cloudflare, Quad9, OpenDNS, AdGuard,
  NextDNS, CleanBrowsing, DNS.SB, Mullvad, Control D, DNS4EU).
- **Erkennungen** (`kern/auswertung/Netzauswertung.kt`, rein): ≥ 5 neue registrierbare Domains (eTLD+1, feste
  Suffixliste statt Public Suffix List) in 24 h nach Grundlinie und 3 Tagen Lernzeit der App ⇒ HINWEIS (Browser
  ausgenommen); eine vor der Lernphase installierte, im Fenster stille Nutzer-App sendet ⇒ WARNUNG; Ereignisse einer
  Sperrphase ≥ max(20, 5× Lernwert) nach 7 Tagen Lernzeit ⇒ WARNUNG; ≥ 2 neue Domains zuerst bei Sperre ⇒ WARNUNG;
  Port 853 ⇒ WARNUNG; 443 zu einer DoH-Adresse ohne DNS-Anfrage ⇒ WARNUNG; DoH-Name ⇒ HINWEIS (Browser auch bei fester
  Adresse nur so); optional heute ≥ 50 und 10× so viele Verbindungen ohne DNS-Namen ⇒ HINWEIS. „Nachts“ bewusst
  weggelassen (rauscharm nur mit Sperre, die schon zählt). TOFU der DNS-Etiketten bis max(Grundlinie, Beginn + 24 h),
  je Etikett eine Meldung.
- **Sperrverlauf** (`kern/auswertung/Sperrverlauf.kt`, `app/Sperrverlaufdienst`, `waechter/sperrverlauf.json` ≤ 48 h):
  „war das Gerät zu t gesperrt?“ aus Bildschirm aus/an, Entsperren und Zeitumstellung (Wanduhr), Bildschirm aus ohne
  bestätigte Sperre vorläufig = unklar; Lücken aus der Entsperr-Chronik nur eingeklammert; **unklare Lage zählt nie**.
  Nur aktiv, solange die Auswertung wirkt.
- **Drossel und Doppelmeldung:** je App und Erkennung höchstens eine Meldung in 24 h (höhere Stufe meldet nach), je
  Stapel zusammengefasst; Marke vor den Ereignissen im Stand; Stapelmarke gegen doppelt gelieferte Stapel –
  Eigenschaftstest über Neustarts und doppelte Stapel. Vertrauen je App mit PIN, gebunden an den Signaturdigest.
- **Neue Ereignisarten (43 → 46, Nutzerauftrag 25.10.2026):** `NETZ_NEUE_ZIELE` (HINWEIS; stille App WARNUNG),
  `NETZ_BEI_SPERRE` (WARNUNG), `NETZ_DNS_UMGEHUNG` (WARNUNG; DoH-Name HINWEIS); Nutzlast `paket`, `name`, `befund`,
  `anzahl`, `bisher`, `minuten`, `dienst` – feste Etiketten, übersetzt. Reaktionen mit Paket (Pausieren, Rechte),
  Standard **nur Melden**.
- **Bereitschaft:** wirksam nur mit `network_logging` im Soll **und** „Domains aufzeichnen“ an; sonst Zustand
  „inaktiv – Netzprotokoll aus (Experte)“ bzw. „… „Domains aufzeichnen“ aus“ mit Knopf dorthin. Ausgewertet wird im
  bestehenden Stapelpfad (ein Abruf, ein Schreiben), nicht im Takt.
- **Oberfläche:** Wächter „Netzprotokoll-Auswertung“ (Aufzählung `Waechter` jetzt 51), Zustand (offene Befunde der
  letzten 7 Tage, nie Gefahr), Detailseite (Stand mit Grundlinie, Lernzeiten, letztem Stapel; offene Befunde mit
  „Dieser App vertrauen (mit PIN)“; vertraute Apps; Was tun mit Knöpfen zu Netzverkehr, Apps und Privatem DNS; Grenzen),
  Seite Netzverkehr mit Markierung „Auffällig: …“, Abschnitten DNS-Umgehung/Verkehr bei Sperre/Vertraut und Badge
  „erstmals bei Sperre“; Texte de/en; Wochenbericht-Zeile nur bei Vorkommen; Referenzbilder
  `waechter_netzauswertung_*`, `waechter_netzauswertung_aus_*`, `netzverkehr_befunde_*`, `netzverkehr_app_befunde_*`.
- **Debug (nur Debug-Build):** `netzverkehr_einspeisen` erweitert (`--es verbindungen "1.1.1.1:853,…"`,
  `--ez mit_namen`, `--ei vor_minuten`, `--ei wiederholen`, `--ez gesperrt true|false`), `netzauswertung_lauf`,
  `netzauswertung_lesen [--es paket]`, `netzauswertung_vertrauen --es paket`, `netzauswertung_beginn [--ei vor_tagen]`;
  Simulator-Fälle `NETZ_NEUE_ZIELE`, `NETZ_BEI_SPERRE`, `NETZ_DNS_UMGEHUNG`.
- **Datenschutz:** abgeleitete Zustände nur als Zähler und Etiketten in `waechter/netzverkehr.json` (30-Tage-Fenster,
  nie Export/Backup, „Protokoll löschen“), Adressen und Ports nur im Speicher verglichen; Sperrverlauf ≤ 48 h, ebenso
  gelöscht; Konsist-Regeln erweitert. `PRIVACY.md` nachgezogen. Kein neues Recht, kein Netzwerkcode.
- **Tests:** `NetzzieleTest`, `SperrverlaufTest`, `NetzauswertungTest`, `NetzauswertungWaechterTest` (mit Eigenschaft),
  `NetzverkehrTest` (`:kern`); `AuswerterSpeicherTest` (`:daten`); `ArchitekturTest` (46 Arten),
  `AuswerterRegelnTest` (+3); `NetzauswertungTest` (`:ui`: Bilder, Englisch, deutsch wörtlich), Nutzlast-Proben
  (`NachtestSechsTest`), `EreignisTest`, `MeldetexteTest`, `M5SeitenTest`.

## 1.0.9 – Befunde Emulator-Nachtest 5 24.10.2026 (G-1…G-3) behoben, Listentrenner, freie Erzeuger-Texte und Kongruenz (versionCode 31) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Nachtest 5 (1.0.8)“ (API 35). Letzter
Sprach-Durchgang: die Klasse „Kern-Text in englischer Anzeige ganz oder teilweise deutsch“ ist mit Erzeuger-Proben in
jedem Anzeige-Kontext abgeschlossen. Am Emulator **noch nicht** nachgeprüft; Prüfanweisungen am Ende des Berichts
(Abschnitt „Umsetzung in 1.0.9“).

- **G-1 Benachrichtigung „Check recovery options“ englisch gemischt (niedrig).**
  **Befund:** „1 recovery option verifiable – only 1 of at least 2 recovery options verifiable; Schlüssel nicht
  attestierbar – nur Software, kein Hardware-Nachweis (E-45)“. **Ursache:** `AuswegBewerter` hängt die Mängel mit
  „; “ an („{} Auswege prüfbar – {}“); `Kernuebersetzung` kannte nur „ · “ als Grenze eines Werts. Die erste passende
  Vorlage griff den ganzen Rest als einen Wert, der Teil hinter „; “ blieb deutsch (mit zwei Auswegen und nur einem
  Mangel gab es kein „; “ – deshalb fiel es erst jetzt auf). Dieselbe Bauart: Zustandszeile des Soll-Abgleichs
  („Rücklesen nicht möglich: …; am Gerät an, nicht im Soll: …“), Befunde der App-Prüfung, Integritäts- und
  Abgleich-Ausfälle. **Fix:** „; “ ist ein Listentrenner wie „ · “: ein Wert darf nur über „; “ reichen, wenn die
  Vorlage selbst damit trennt oder der Wert als Ganzes eine eigene „; “-Vorlage ist („{} Einträge gesichert; {}“,
  `listeGeschlossen`); sonst übernimmt „{}; {}“ und übersetzt je Teil. E-1 und F-2 unverändert (eigene Tests grün).
  Verschachtelungstiefe 4 → 6 (drei Mängel hinter „Zustand – Quelle: …“).
- **G-2 Wochenbericht „Datenträger: Datenträger mounted“ (sehr niedrig).** **Ursache:** zwei Stellen. (1)
  `Berichttexte.zeile` übersetzte zuerst die ganze Hinweiszeile „Quelle: Titel“; die Vorlage „{} eingehängt“ (Zahl der
  Laufzeile) schluckte dabei „Datenträger: Datenträger“ als Wert. (2) „{} eingehängt“ stand vor „Sicherheitsprotokoll:
  {}“ und machte auch den Titel „Sicherheitsprotokoll: USB-/Wechseldatenträger eingehängt“ zu „Security log:
  USB-/Wechseldatenträger mounted“. **Fix:** Hinweiszeilen mit bekannter Quelle (ein ganzer Kern-Text, etwa ein
  Wächtername, `Kernuebersetzung.bekannt`) und übersetzbarem Titel werden je Teil übersetzt („Storage media: Storage
  medium mounted“); „{} eingehängt“ steht hinter den Titeln; im Abschnitt „Wächter“ gibt es keine Zählzeilen („Zustand
  – Quelle: …: 3“). Alle Datenträger-Texte: „Wechseldatenträger eingehängt[ bei gesperrtem Gerät]: … – tragbar,
  unverschlüsselt“, „Wechseldatenträger entfernt: …“, Reparatur „Datenträger trotz Sperre eingehängt – Abgleich“ neu
  als Vorlagen (Benachrichtigung „What happened“, Meldungsdetail).
- **G-3 Tracker-Bilanz „0 of 1 user app contain known trackers“ (sehr niedrig).** **Ursache:** das Verb richtete sich
  nach keinem der Zähler (en „contain“, de „enthalten“ fest). **Fix:** ohne Verb gefasst – en „Known trackers in 0 of
  1 user app (0 different signatures).“, de „Bekannte Tracker in 0 von 1 Nutzer-App (0 verschiedene Signaturen).“;
  Referenzbilder `waechter_tracker_hell/dunkel` neu aufgenommen. Alle `values`/`values-en` aller Module geprüft: keine
  weitere Ressource mit Verb in fester Mehrzahl hinter einem Zähler.
- **Zusätzlich gefunden (Klasse abgeschlossen):** freie Texte (`text`) der Ereignis-Erzeuger, die in englischer
  Benachrichtigung und im Meldungsdetail („What happened“) deutsch blieben: Uhr („Uhr um +10 min verstellt
  (Netzzeit-Abgleich: …)“, Hochwassermarke, Dauern „2 Tage 4 h“), Offline („Gerät seit mindestens 15 Minuten
  offline“), SIM („SIM aus Slot 1 bei gesperrtem Gerät entnommen“), abgesicherter Modus (Zusatz „– trotz Richtlinie
  ‚abgesicherten Modus sperren‘ (Soll-Abweichung)“, „N Gerätestarts ohne Vigil …“, „Gerät war vermutlich …“),
  Tracker-Kategorien in der Liste „AppsFlyer (Profilbildung), …“ (je Eintrag übersetzt) und der Signaturname „Google
  Werbe-ID“ (auch auf der Tracker-Detailseite). 23 neue Vorlagen (`km_dt_*`, `km_uhr_*`, `km_dauer_*`,
  `km_offline_seit`, `km_sim_entnommen`, `km_tx_safe_*`, `km_geraetestart*`, `km_tr_werbe_id`), dazu 4 Einzahl-Ressourcen
  (`KERNEINZAHL`: „1 day“, „1 day 4 h“, „1 minute“, „1 device start“).
- **Optional „1 Fehlversuche“/„1 Minuten“ in der deutschen Anzeige: bewusst nicht geändert.** Die deutsche Anzeige ist
  wörtlich der Kern-Text (Protokoll-Beleg; `KernuebersetzungDeutschTest` sichert das für jede Meldung). Eine saubere
  Korrektur hieße entweder den Erzeuger in `:kern` ändern (neuer Protokolltext) oder die deutsche Oberfläche durch die
  Übersetzung schicken (deutsche `…_1`-Ressourcen ≠ Vorlage) – beides gegen die Regel dieses Durchgangs. Praktisch
  erreichbar ist nur „Erfolgreich entsperrt nach 1 Fehlversuchen“ (Zustandszeile); „1 Minuten“ nicht (Offline-Schwellen
  15/30/60/120 min).
- **Kern-Texte unverändert:** keine Änderung an `:kern` (Protokoll, Entprell-Schlüssel und Merkmale gleich, keine
  Doppelmeldung).
- **Neue Schutztests** (`ui/…/NachtestFuenfTest.kt`, `Erzeugerproben`: freie Texte jedes Erzeugers über die
  öffentlichen Erzeuger selbst – `DatentraegerWaechter.ereignisse`, `UhrBewerter`/`UhrWaechter.ereignis`,
  `DisplaysperreBewerter`/`DisplaysperreWaechter.ereignisse`, `Trackerscan.beschreibung` über alle Signaturen,
  `AuswegBewerter` über alle Mängel-Kombinationen – sonst Konstanten bzw. wörtliche Form; dazu jede Ereignisart ohne
  freien Text): `NachtestFuenfAuswegTest` – die gemeldete Benachrichtigung; jede Mängel-Kombination in
  Benachrichtigung und Wochenbericht (Zustand, Hinweis), deutsch wörtlich; jede Zustands-/Ausfallzeile der Wächter mit
  einem „; “-Partner. `NachtestFuenfErzeugerTest` – die gemeldete Zeile; jeder Erzeuger-Text in Benachrichtigung
  (Titel, Text, „What to do“, Detail) und Meldungsdetail (Text, Einzelheiten), deutsch wörtlich `Meldetexte`; jede Art,
  deren Text einen freien Wert zeigt, hat eine Erzeuger-Probe; jede Wochenbericht-Zeile (Ereignisse je Art, Hinweise
  jeder Art mit **jeder** Wächter-Quelle, Entprellt, Zustand, Ausfall) mit erweiterter Wortliste.
  `NachtestFuenfKongruenzTest` – Tracker-Bilanz 0/1/2 en/de; kein Verb in fester Mehrzahl hinter einer 1 („1 … contain“,
  „von 1 … enthalten“) in allen Ressourcen aller Module und allen Kern-Vorlagen. Die ersten Läufe der neuen Tests
  fanden die zusätzlichen Stellen oben (u. a. „Security log: USB-/Wechseldatenträger mounted“ und Hinweiszeilen, deren
  Wächter-Quelle die ganze-Zeile-Vorlage verfälschte).
- Version **1.0.9 (vc 31)**, Update-Probe 1.0.9-probe (vc 32).

## 1.0.8 – Befunde Emulator-Nachtest 4 24.10.2026 (F-1…F-3) behoben, Einzahl überall, Trenner-Listen und ein Etikett (versionCode 30) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Nachtest 4 (1.0.7)“ (API 35). Am Emulator **noch
nicht** nachgeprüft; Prüfanweisungen am Ende des Berichts (Abschnitt „Umsetzung in 1.0.8“).

- **F-1 Englische UI-Texte mit fester Mehrzahl bei 1 (niedrig).**
  **Befund:** „State: 1 apps from unknown sources“, „State: no known trackers (1 apps)“ (Wächter-Liste und -Detail),
  dieselbe Bauart in weiteren Ressourcen. **Ursache:** E-2 (1.0.7) hatte nur die Kern-Vorlagen (`KERNEINZAHL`)
  erfasst; die UI-Ressourcen mit `%1$d <Wort>` waren gewöhnliche `<string>` mit fester Mehrzahl. **Fix (vollständig,
  alle Module, `values` und `values-en`):** 27 Ressourcen sind jetzt `<plurals>` (one/other, englisch und deutsch –
  „1 App fremder Herkunft“, „intakt (1 Zeile)“, „1 Meldung, davon …“, „1 prüfbarer Ausstieg“): `vigil_pin_ziffern`
  (`:design`), `einf_stufe_ergebnis`, `au_besitz_gesetzt`, `au_schwelle_wert`, `np_aufbewahrung`, `ec_hinweis`,
  `ex_offen_wert`, `ex_bytes`, `ex_k_intakt`, `ex_archiv_wert`, `w_zustand_installer_wechsel`,
  `w_zustand_installer_fremd`, `ln_name_hinweis`, `nv_lernphase_offen`, `nv_grundlinie_erklaerung`, `suche_anzahl`,
  `anzeige_zaehler`, `w_zustand_tracker`, `w_zustand_tracker_keine`, `w_zustand_tracker_ungeprueft`, `w_tk_quelle`,
  `ue_export_alt`, `w_geprueft`, `w_zustand_auswege_ok`, `w_zustand_auswege_rot`, `m_anzahl`, `ki_urteil_erlaubt`.
  Drei Texte mit zwei Zählwörtern sind Rahmen mit eigenen Plural-Teilen (5 neue `<plurals>`): `np_zahl` („1 event in
  1 entry“, `np_ereignisse`/`np_zeilen`), `anzeige_zaehler_zeilen` (`anzeige_zaehler` + `anzeige_zaehler_zeilenteil`),
  `w_tk_bilanz` (`w_tk_nutzerapps`/`w_tk_signaturen`). Zusammen 32 neue Plural-Ressourcen; Aufrufe über
  `pluralStringResource`, `Waechterzustand.gezaehlt` (Zustand mit Plural-Ressource), `mehrzahlMenge` für
  `Long`-Zähler (Byte, Zeilen). Die Meldetexte „%1$s failed attempts in a row“/„… for %1$s minutes“ (Werte als Text
  aus der Nutzlast) bekommen wie die Kern-Vorlagen eine Einzahl-Ressource `…_1` (deutsch wörtlich der Kern-Text).
  `KERNEINZAHL` geprüft: keine Lücke (jede Kern-Vorlage mit `%n$s <Wort>s` hat ihre Einzahl; übrig nur Verben und
  Etiketten wie „signatures:“).
- **F-2 Wochenbericht englisch „Ereignisse: 75 (Gefahr 4 · Warnung 39 · Hinweis 32)“ deutsch (niedrig, Rückschritt aus
  1.0.7).** **Ursache:** die E-1-Regel in `Kernuebersetzung` („ein Wert reicht nie über ‚ · ‘“) verwarf den Treffer von
  „Ereignisse: {} ({})“, weil der zweite Wert die Stufen-Liste mit „ · “ ist; Teil für Teil („Ereignisse: 75 (Gefahr 4“
  …) passte keine Vorlage. **Fix:** ein Wert darf den Trenner enthalten, wenn er **als Ganzes** eine Vorlage ist, die
  selbst mit „ · “ trennt (`geschlossen`: „Gefahr {} · Warnung {} · Hinweis {}“, „Kiosk gestartet: {} · beendet: {}“) –
  die ganze Zeile geht so vor die Teile. E-1 bleibt: „Paket p · Quelle: …“ wird weiter getrennt (der Rest ist keine
  Trenner-Vorlage).
- **F-3 Benachrichtigung „Detail: Details: …“ (sehr niedrig).** **Ursache:** `Benachrichtigungstexte.detail`
  beschriftete das Nutzlast-Feld `detail` mit „Details“, die Zeile trägt aber schon „Detail:“ (`melder_detail`).
  **Fix:** die Einzelheiten stehen ohne eigenes Etikett (wie im deutschen Kern-Detail): Konto „Detail: com.google (…)“,
  USB „Detail: USB data connection while the device is locked …“, Sicherheitsprotokoll „Detail: Log tag: … ·
  Administrator: …“, App „Detail: Package: … · Source: …“. Deutsch unverändert (wörtlich der Kern-Text).
- **Beobachtungen aus Nachtest 4:** (1) „Was tun“ der Installer-Meldung verwies auf „Watchdogs → Installer origin“, der
  Wächter heißt englisch „Installer source“ (wie der Meldungstitel) – Hinweis angeglichen. (2) Wochenbericht/Bootspur
  englisch „Restart (boot count 10 → 11): …“ statt „Restart BOOT_COUNT 10 → 11“; deutsch bleibt der Kern-Text
  („Neustart BOOT_COUNT …“, Protokoll). (3)/(4) Debug-Einspeisungen, (5) Liste der Meldungen zeigt Ausfälle/Tracker
  bewusst nicht (Ausfall = Wächter-Gesundheit, Tracker = HINWEIS) – keine Änderung.
- **Kern-Texte unverändert:** keine Änderung an `:kern` (Protokoll, Entprell-Schlüssel und Merkmale gleich, keine
  Doppelmeldung).
- **Neue Schutztests** (`ui/…/NachtestVierTest.kt`): `NachtestVierEinzahlTest` – generisch über **alle** `values-en`
  aller Module kein `%n$d|s <Wort>s` außerhalb von `<plurals>` (Ausnahmen: Einzahl-Ressource `…_1`, die Verben
  „contains“/„carries“), jede Kern-Einzahl `…_1` steht in `KERNEINZAHL`; jede Ressource mit einer 1 gerendert: englisch
  keine Mehrzahl hinter der 1, jede Plural-Ressource deutsch ohne Mehrzahl hinter der 1; die gemeldeten Stellen
  (Installer-Herkunft mit einer App über `Herkunftsanzeige.installerZustand`, Tracker, Meldungen, Export, Bilanz) und
  die Meldetexte mit Zähler. `NachtestVierTrennerTest` – die gemeldete Zeile; jede Vorlage mit jeder Trenner-Vorlage
  als Wert (am Ende bzw. in Klammern) ohne deutsches Bruchstück; jede Zeile des Wochenberichts, wie `Berichtsformen`
  sie aus typischen Werten erzeugt (vier Varianten: Kette intakt/gebrochen/Abbruch/unprüfbar, Export nie/0/1/45 Tage,
  Kiosk an/aus/unlesbar, mit/ohne Ausfall), mit strenger Wortliste – ohne den Fix rot (geprüft).
  `NachtestVierDetailTest` – kein „Details:“/„Einzelheiten:“ im Detail jeder Meldungsart, de und en. Die allgemeine
  Wortliste `DEUTSCH` kennt jetzt „Ereignisse|Gefahr|Warnung|Hinweis“ (der Korpus enthielt die Zeile, schlug aber nicht
  an); E-1-Erwartung der Benachrichtigung ohne „Details:“.
- Version **1.0.8 (vc 30)**, Update-Probe 1.0.8-probe (vc 31).

## 1.0.7 – Befunde Emulator-Nachtest 3 24.10.2026 (E-1, E-2) behoben, Einzelheiten und Zahlen übersetzt (versionCode 29) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Nachtest 3 (1.0.6)“ (API 35). Am Emulator **noch
nicht** nachgeprüft; Prüfanweisungen am Ende des Berichts (Abschnitt „Umsetzung in 1.0.7“).

- **E-1 Meldung „Suspicious app“/„Auffällige App“: Einzelheiten mit deutschen Wörtern, Enum-Namen und doppeltem
  Paket (niedrig).**
  **Befund:** englisch `Detail: Package: … · Details: Package … · Quelle keine (sideload) · Befunde SIDELOAD, OVERLAY,
  INSTALLIEREN`, deutsch ebenso Enum-Namen; Titel „Suspicious app“, Art „Type: Conspicuous app“. **Ursache:** nicht
  `Installerherkunft`, sondern die App-Prüfung (`kern/waechter/Appwaechter.AppPruefungWaechter.ereignis`) schrieb in
  die Nutzlast `detail` das Paket (das `Meldetexte` aus `paket` noch einmal davorsetzt), die Quelle als
  `quelle.name.lowercase()` und die Befunde als `it.name`; die Übersetzung fand für den ganzen Text nur „Paket {}“ (der
  Platzhalter schluckte alle folgenden Teile). Dieselbe Doppelung bei Installer-Herkunft und Tracker-Scan.
  **Fix:** `Appdetail.text` schreibt Klartext ohne Paket – `Quelle: kein Installer (von Hand installiert) · Befunde:
  ohne App-Store, Über anderen Apps einblenden, …` (`Appquelle.text`, `Appbefund.kurz`; englisch „Source: no installer
  (installed manually) · Findings: no app store, Display over other apps, …“). Gespeicherte Zeilen der Altform bleiben
  im Protokoll unverändert (Hash-Kette) und werden beim **Anzeigen** umgesetzt: `Meldetexte.einzelheiten`/
  `anzeigeNutzlast` (Altform → `Appdetail.lesbar`, wiederholtes „Paket …“ entfällt) für Benachrichtigung, Meldungsdetail
  und Langtext, de und en. Installer-Herkunft und Tracker-Scan schreiben das Paket nicht mehr ins Detail.
  `Kernuebersetzung`: ein Wert reicht nie über den Trenner „ · “ (außer die Vorlage trennt selbst damit), sonst wird
  Teil für Teil übersetzt; Listen-Vorlagen (`KERNLISTEN`) übersetzen je Eintrag. Art „Conspicuous app“ → „Suspicious
  app“ (`ea_app_auffaellig`), dazu „suspicious“ für auffällige Apps überall in `values-en`.
  **Duplikate:** Entprell-Schlüssel und Benachrichtigungsnummer hängen an Art, `paket` und `befund` (`Appbefund.text`,
  unverändert), das gemeldete Merkmal der App-Prüfung an den Enum-Namen in der Grundlinie (unverändert) – `detail`
  geht in keines davon ein. Eine schon gemeldete App wird nach dem Update nicht erneut gemeldet, eine offene
  Benachrichtigung behält ihre Nummer; nur der Text künftiger Meldungen ändert sich (deutsch: „Detail: Paket p ·
  Quelle: … · Befunde: …“ statt „Paket p · Paket p · Quelle … · Befunde SIDELOAD …“).
- **E-2 Wochenbericht „1 guards failed“, Abschnitt „Guards“ (sehr niedrig).**
  **Fix:** englisch „%1$s watchdogs failed“, Abschnitt „Watchdogs“; Einzahl über den neuen Mechanismus der
  Kern-Vorlagen `KERNEINZAHL` (Vorlage → Stelle des Zählers und Einzahl-Ressource `…_1`; deutsch wörtlich die Vorlage,
  der Kern-Text bleibt) – „1 watchdog failed“. Deutsch „1 Wächter ausgefallen“ passt (Einzahl = Mehrzahl), unverändert.
- **Dieselben Klassen anderswo (mitbehoben):**
  (a) Einzelheiten mit deutschen Beschriftungen in englischer Oberfläche: Installer-Herkunft („angestoßen von“,
  „Ursprung“), Tracker („Signaturen“), Sicherheitsprotokoll („Richtlinie: … · Android-Schlüssel: …, Verwaltung: …“,
  „keine Vigil-Richtlinie“), USB bei Sperre (beide Texte) – 16 neue Vorlagen `km_d_*`. Enum-Namen in Einzelheiten nur
  bei der App-Prüfung.
  (b) 32 weitere englische Zahlen-Vorlagen mit falscher Mehrzahl bei 1 („1 accounts“, „1 days old“, „Last export: 1
  days ago“, „1 times in 24 hours“, „1 bytes“, „1 failed attempts“ …) bekommen eine Einzahl; drei Vorlagen mit mehreren
  Zählern sind englisch zahlneutral gefasst („Apps with trackers: 1 (signatures: 2), user apps: 3“, „entries 1, alarms
  2“).
  (c) `values-en` einheitlich „watchdog“ (Rollenverlust, „Watchdog idle“, Fehlversuchs-Wächter, Berechtigungs- und
  Standard-Apps-Wächter, „Watchdogs → Installer origin/Bluetooth pairing“, Checkliste; „guards every loosening“ →
  „protects“) und „suspicious“ für auffällige Apps (Filter, Status, Wächter-Beschreibung), „notable“ für auffällige
  Prozessenden/Einträge; Seitentitel „Security Log“ → „Security log“ (Beobachtung 5).
- **Beobachtungen aus Nachtest 3:** (1) Titel der Debug-Export-Erinnerung „Protokoll exportieren (Debug)“ übersetzt
  („Export log (debug)“). (2) Öffentliche Fassung (Sperrbildschirm) der Bericht-Kanal-Meldungen jetzt „Vigil: Bericht“/
  „Vigil: Report“ statt „Warnung“ (Gefahr/Warnung unverändert). (3)/(4) Android-Verhalten, keine Änderung.
- **Neue Schutztests:** `KernuebersetzungKlassenTest` „E-1 Einzelheiten jeder Meldungsart“ (Einzelheiten wie die
  Erzeuger sie schreiben, heutige Form und Altform, für App-Prüfung, Installer-Herkunft, Tracker, Sicherheitsprotokoll,
  Displaysperre, USB, Datenträger: Benachrichtigung, Seite und Kern-Detail ohne `[A-Z_]{4,}`-Enum-Namen, Paket höchstens
  einmal, englisch ohne deutsche Reste), „E-1 Klasse“ (kein Erzeuger in `:kern`/`:laufzeit`/`:waechter`/`:app` baut
  `.name`/`{ it.name }`/`toString()` in `detail` ein), „E-2 Zahlen-Vorlagen“ (jede Vorlage mit einer 1 an jeder Stelle:
  englisch keine Mehrzahl hinter der 1), „E-2 Begriffe“ (kein „guard(s)“/„conspicuous“ in `values-en`);
  `KernuebersetzungDeutschTest` „E-1 deutsche Einzelheiten“ (Altform → Klartext, Schlüssel ohne Detail) und „E-2
  Einzahl-Ressourcen“ (deutsch wörtlich die Vorlage); `NachtestSeitenEnglischTest` „E-1 Meldungsdetail“ (Art =
  Titel, Paket einmal, kein Enum-Name, für Altform und heutige Form); `AppWaechterTest` „E-1 Einzelheiten“ (Klartext,
  Altform, Entprell-Schlüssel gleich); `MelderTest` öffentliche Titel je Kanal.
- Version **1.0.7 (vc 29)**, Update-Probe 1.0.7-probe (vc 30).

## 1.0.6 – Befunde Emulator-Nachtest 2 24.10.2026 (D-1…D-3) behoben, Benachrichtigungen in der App-Sprache (versionCode 28) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md`, Abschnitt „Nachtest 2 (1.0.5)“ (API 35). Am Emulator **noch
nicht** nachgeprüft; Prüfanweisungen am Ende des Berichts (Abschnitt „Umsetzung in 1.0.6“).

- **D-1 Benachrichtigungen in englischer Oberfläche deutsch (niedrig).**
  **Befund:** App-Sprache `en`: `android.title=Schutz weicht vom Soll ab`, `android.text=Richtlinien waren nicht wie
  eingestellt – repariert.`, ebenso „Unerwarteter Neustart“ samt „… – 10-mal in 24 Stunden“; das Meldungsdetail
  derselben Meldung war englisch. **Ursache:** der Melder (`laufzeit/melder/Melder`) postete Titel, Text und Langtext
  direkt aus `:kern` (`Meldetexte.fuer`, `Mitteilung.titel/text/lang`, Ausfall- und Berichtstexte, Knöpfe „Ansehen“/
  „Freigeben“) – die Anzeige-Übersetzung aus 1.0.4/1.0.5 lag nur in den Compose-Seiten von `:ui`; dazu „Was tun:“/
  „Detail:“ im Langtext fest deutsch. **Fix:** neuer Port `laufzeit/melder/Benachrichtigungssprache` – `:app`
  (`Meldungssprache`) reicht die Übersetzung von `:ui` hinein (`ui/waechter/Benachrichtigungstexte`: Titel über
  `Kerntexte.meldetitel`, „Was ist passiert“/„Was tun“ über `Meldetextlokal`, Detail beschriftet wie die Detaildaten
  der Seite Meldungen, freie Texte über `Kernuebersetzung`) – derselbe Weg wie die Oberfläche, ohne Compose, `:laufzeit`
  kennt `:ui` weiterhin nicht (`pruefeModulgraph`). Der Kontext ist `Sprachkontext.fuer` (eigene App-Sprache über
  `LocaleManager`, sonst Systemsprache), auch für die öffentliche Fassung und die Kanalnamen; nach einem Sprachwechsel
  benennt `VigilApplication.onConfigurationChanged` die Kanäle neu (auf dem Strang). „Was tun: …“/„Detail: …“ aus
  `strings_melder.xml` (de wörtlich wie `Meldetext.lang`). Deutsch bleibt jede Meldung **wörtlich** der Kern-Text; die
  Nummer je Sache hängt weiter am deutschen Kern-Text (ein Sprachwechsel erzeugt keine Doppelmeldung).
  **Beifang derselben Klasse:** 50 neue Vorlagen (`KERNMUSTER`, `km_bn_*`) für Mitteilungen (Zero-Trust, Rechte
  entzogen, Patchstand, DNS-Wächter, Rollenverlust, neuer Nutzer, Selbstprüfung, Prozessende, Auswege, Bootregeln),
  Berichtstitel (Wochenbericht, Export, Update) und Ausfälle außerhalb von `:kern` (DNS-Merker, Kiosk); rohe
  Ereignisart-Namen in der Sammelmeldung („Gefahrenmeldungen zusammengefasst … (ADB_AN)“) werden zum Anzeigenamen
  (auch deutsch).
- **D-2 Sicherheitsprotokoll-Seite: roher Tag „· ADB_SHELL_CMD“ je Eintrag (niedrig).**
  **Entscheidung:** aus der Kurzzeile **entfernt** (der übersetzte Titel sagt dasselbe), aber nicht verworfen: im
  aufgeklappten Detail steht er beschriftet als technische Kennung „Android-Kennung: TAG_ADB_SHELL_CMD (210002)“ /
  „Android identifier: …“ – Name und Nummer der Konstante aus `android.app.admin.SecurityLog`, für den Abgleich mit
  Exporten, `dpm`-Ausgaben und der Android-Dokumentation. Jeder Eintrag mit bekanntem Tag ist damit aufklappbar.
  **Fix:** `ui/protokoll/SicherheitsprotokollSeite.Zeile`, `strings_apps.xml` (`sp_kennung`). **Beifang:** die Art im
  Netzprotokoll (Experte) zeigte roh `dns`/`connect` – jetzt „DNS“/„Verbindung“ („Connection“).
- **D-3 Info: Keystore-Stufe roh `SOFTWARE` (sehr niedrig).**
  **Fix (`ui/einstellungen/InfoSeite.keystoreStufeText`, `strings_betrieb.xml`):** vollständiges `when` über
  `Schluesselstufe` – „Software“, „TEE (vertrauenswürdige Ausführungsumgebung)“/„TEE (trusted execution environment)“,
  „StrongBox (Sicherheitschip)“/„StrongBox (security chip)“, „unbekannt (Stufe n)“/„unknown (level n)“ für
  `UNBEKANNT(n)`; im Satz „nicht attestierbar (Stufe …)“ der Seiten Info und Export der Kurzname („TEE“, „StrongBox“ statt `STRONGBOX`).
- **Suche nach weiteren Stellen derselben Klassen:** kein Vordergrunddienst, keine weitere Stelle mit
  `setContentTitle`/`NotificationChannel(`; Toasts kommen aus Ressourcen; die Support-Meldung folgt schon der
  Systemsprache (N1). Rohe `.name`/`toString()` in der Oberfläche: außer D-2/D-3 und der Netzprotokoll-Art nur bewusste
  Kennungen (Prüfcode-Kennung unter dem übersetzten Urteil im PIN-Dialog, Prüfregel-Kennungen `L1_TRIO` … auf der Seite
  einer Richtlinie, Seite Protokoll bewusst deutsch) – unverändert.
- **Neue Schutztests:** `KernuebersetzungKlassenTest` „D-1 Benachrichtigung jeder Meldungsart“ (jede `Ereignisart` mit
  fünf Nutzlast-Varianten, Titel/Text/Was tun/Detail englisch) und „D-1 Mitteilungen, Berichte und Ausfälle der
  Erzeuger-Quelltexte“ (liest **jeden** `Mitteilung(…)`-, `berichten(…)`- und `gefahrMelden(…)`-Aufruf sowie
  `ausfall(Waechter.X, "…")`/`fehler("…")` in `:kern`, `:laufzeit`, `:waechter`, `:app`; jeder Text braucht eine
  Übersetzung, nicht nur „kein deutsches Wort“); `KernuebersetzungDeutschTest` „D-1 deutsche Benachrichtigung“
  (wörtlich der Kern-Text); `NachtestSeitenEnglischTest` „D-2“ (kein Tag in der Zeile, Kennung im Detail) und „D-3“
  (alle Stufen, kein Enum-Name); `MelderTest` (Texte durch den Port, deutscher Langtext = `Meldetext.lang`, Sache am
  Kern-Text); `:app/MeldungsspracheTest` Ende zu Ende: der Melder wie in `Dienste` postet englisch Titel, Text,
  Langtext, Knopf, Ausfall, Bericht und Kanalnamen ohne deutschen Rest, deutsch wörtlich.
- **Hinweis aus Nachtest 2 – `adb reboot` als WARNUNG mit Benachrichtigung:** gewollte Eskalation (mehr als 3
  unerwartete Neustarts in 24 h), keine Änderung.
- Roborazzi: `sicherheitsprotokoll_hell/_dunkel` (Kurzzeile ohne Tag) und `info_betrieb_hell/_dunkel`
  („TEE (vertrauenswürdige Ausführungsumgebung)“) neu aufgenommen und angesehen; sonst unverändert.
- `LokalisierungTest` (Sicherheitsprotokoll): jede Zeile mit bekanntem Tag ist jetzt aufklappbar (Android-Kennung) –
  Erwartung angepasst.
- Version **1.0.6 (vc 28)**, Update-Probe 1.0.6-probe (vc 29).

## 1.0.5 – Befunde Emulator-Nachtest 24.10.2026 (C-1…C-5) behoben, App-Revision im Pflichtlauf vor dem Commit (versionCode 27) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-24.md` (Nachtest 1.0.4, API 35). Am Emulator **noch nicht** nachgeprüft;
Prüfanweisungen am Ende des Berichts (Abschnitt „Umsetzung in 1.0.5“).

- **C-1 Autozeitwache verwarf einen gedrosselten Auslöser (niedrig, mit Wirkung).**
  **Befund:** „Uhrzeit automatisch einstellen“ aus → Reparatur nach ≤ 1 s → innerhalb der Sekunde danach wieder aus:
  Logcat „automatische Zeit aus – Abgleich lief eben erst“, `auto_time=0` blieb bis zum nächsten Auslöser (Abgleich,
  6-h-Lauf). **Ursache:** die Drossel „höchstens ein Abgleich je Sekunde“ verwarf den Auslöser ohne Nachlauf.
  **Fix (`laufzeit/takt/Autozeitwache`, `:app/Dienste`):** ein in die Pause gefallener Auslöser plant **einen**
  Nachlauf zum Ende der Pause (`nachholen` = `Handler.postDelayed` + `Strang.einreihen`, wie `Dnswaechter`/
  `Einrichtung`); der Nachlauf liest Wert und Soll neu und gleicht nur ab, wenn `auto_time` dann noch „aus“ ist und im
  Soll steht. Weitere Auslöser in der Pause fallen in den offenen Nachlauf, der Nachlauf plant ohne neuen Auslöser
  keinen weiteren – weiterhin höchstens ein Abgleich je Sekunde, keine Schleife (auch wenn die Reparatur scheitert),
  kein Dauerfeuer. Logzeilen „…, Nachlauf in n ms“ / „Nachlauf: automatische Zeit aus, im Soll – Soll-Abgleich: …“.
  Test `AutozeitwacheTest` (Nachlauf stellt her, nur ein Nachlauf je Pause, Nachlauf ohne Grund läuft nicht, Reparatur
  scheitert ⇒ ein Nachlauf, keine Schleife).
- **C-2 Grundlinien Standard-Apps und Kennungen in englischer Oberfläche (niedrig).**
  **Ursache:** `Grundlinientexte` übersetzte nur Einträge **ohne** Namen; die Grundlinien führen aber Namen (App-Name
  bzw. Merkmal der Kennung), und die Zeile darunter zeigte den rohen Schlüssel (`Assistent=com.google…`,
  `bluetooth_name`). **Fix (`ui/waechter/Grundlinientexte.unterzeile`, `WaechterSeite`):** Standard-Apps: Name der App,
  darunter „Rolle: Paket“ mit übersetzter Rolle („Assistant: com.google…“); Kennungen: übersetzter Name der Kennung
  („Bluetooth name“), darunter der Wert über `Kennungen.anzeige` und die Kern-Übersetzung (Prüfwert, „not set“,
  „automatic“ …). Gilt auch deutsch (vorher Prüfwert über rohem Schlüssel).
- **C-3 Wächter-Detail Sicherheitsprotokoll: „Sicherheitsprotokoll: ADB-Shell genutzt …“ deutsch (niedrig).**
  **Ursache:** `SICHERHEITSPROTOKOLL` hat keinen festen Meldungstitel (der Text kommt vom Erzeuger); `Lokaltext.oder`
  fiel dann auf den deutschen Kern-Titel zurück, ohne ihn zu übersetzen (im Wochenbericht lief er über `Berichttexte`).
  **Fix (`ui/gemeinsam/Kerntexte.oder`):** der Rückfall geht durch `kernText` (Vorlage „Sicherheitsprotokoll: {}“ gab es
  schon) – Wächter-Detail und Meldungsliste/-detail. Beifang derselben Klasse: der Name im Titel „Kennung geändert: …“
  ist selbst ein Kern-Text („Bluetooth-Name“) und wird jetzt mit übersetzt (`Lokaltext.argKern`; App-Namen nie);
  Vorlagen „Auffälligkeit“, „Gerätekennung“ (Rückfälle der Meldetitel) neu.
- **C-4 Meldungsdetail: Rohwerte „type: UNERWARTETER_NEUSTART“, Schlüssel „reparatur“ (niedrig).**
  **Fix (`ui/waechter/Detailfelder`, `MeldungenSeite.MeldungDetail`, `strings_waechter.xml` de/en):** die Art mit ihrem
  Anzeigenamen (`Reaktionstexte.art`: „Type: Unexpected restart“ / „Art: Unerwarteter Neustart“), Beschriftungen groß
  („Source“/„Quelle“, „Time“/„Zeit“), jedes bekannte Nutzlast-Feld mit Beschriftung in beiden Sprachen („Repair“/
  „Reparatur“, „Policies“/„Richtlinien“, „Package“/„Paket“ …, 20 Felder), Werte wie bisher übersetzt; ein unbekannter
  Schlüssel bleibt als Rohkennung (nie ein falscher Text).
- **C-5 Info: Build-Typ „r8test (R8-Prüfbau …)“ deutsch (niedrig, nur Prüfbau).**
  **Fix (`:app/Bedienung`, `ui/einstellungen/InfoSeite.buildtypText`, `strings_kachel.xml`):** `:app` liefert nur
  `BuildConfig.BUILD_TYPE`; die Seite nennt `r8test` und `updateProbe` mit Warnhinweis in der Sprache der Oberfläche
  („r8test (R8 test build, debug-signed – never distribute)“, „updateProbe (update probe, …)“), `debug`/`release`
  bleiben der Name. Das nur dafür vorhandene `BuildConfig.R8TEST` und `R8TEST_HINWEIS` entfallen.
- **Neue Fälle dieser Klassen verhindert `KernuebersetzungTest`** (zwei neue Klassen): `KernuebersetzungKlassenTest`
  liest die Erzeuger-Quelltexte – jeder Meldungstitel ohne festen Titel und **jeder** Text aus
  `kern/waechter/Sicherheitsprotokoll.kt` englisch ohne deutschen Rest, jede Rolle aus `StandardAppsLeser.ROLLEN` mit
  Übersetzung, jede Kennung samt Werten, und **jeder Nutzlast-Schlüssel** der Ereignis-Erzeuger (`:kern`, `:laufzeit`,
  `:waechter`, `:app`) mit Beschriftung in `Detailfelder`; `NachtestSeitenEnglischTest` rendert Wächter-Detail
  (Standard-Apps, Kennungen, Sicherheitsprotokoll), Meldungsdetail (`UNERWARTETER_NEUSTART`, `SOLL_ABWEICHUNG`) und
  Info (`r8test`, `updateProbe`, `debug`, `release`) englisch und prüft **jeden** Text der Seite auf deutsche Reste,
  Enum-Namen und rohe Schlüssel.
- **Hinweis (a) – `adb reboot` als „unerwarteter Neustart“: bewusst so, kein Fix.** #37 wertet einen Neustart als
  unerwartet, wenn weder die Shutdown-Marke (`ACTION_SHUTDOWN`) noch `TAG_OS_SHUTDOWN` in der Gegenprobe des
  Sicherheitsprotokolls ihn belegt (Plan #35/#37, Konzept „nur Hinweis im Wochenbericht“, `BootspurBewerter`).
  `adb reboot` setzt `sys.powerctl` direkt bei init – das Framework fährt nicht herunter, es gibt kein
  `ACTION_SHUTDOWN`; für Vigil ist das von einem Absturz oder erzwungenen Neustart nicht zu unterscheiden (der Text
  nennt „erzwungener Neustart“ ausdrücklich). Stufe HINWEIS (keine Benachrichtigung, nur Protokoll, Wochenbericht,
  Wächter-Detail), WARNUNG erst ab mehr als 3 solchen Neustarts in 24 h. Ein geordneter Neustart über das Framework
  (`adb shell svc power reboot`, Ein/Aus-Menü) setzt die Marke und heißt „sauber heruntergefahren“ (Prüfanweisung im
  Bericht). Eine Ausnahme für `adb reboot` wäre eine Lücke: dieselbe Spur hinterlässt ein Angreifer mit ADB-Zugang.
- **Hinweis (b) – Info zeigte „<vorheriger Commit>-dirty“: gelöst über den Baum (Gate unverändert).** Der Pflichtlauf
  im pre-commit-Hook baut, bevor der Commit existiert; HEAD ist der Vorgänger, die Änderungen liegen im Index. Den
  Commit-Hash kann der Bau nicht kennen (er hängt an Zeit und Nachricht), den Inhalt aber schon: stimmen die getrackten
  Dateien des Arbeitsbaums mit dem Index überein (`git diff --quiet`), heißt der Stand jetzt
  **„<HEAD>+baum:<Baum, 10 Stellen>“** (`git write-tree`, `app/build.gradle.kts`); nach dem Commit ist das
  `git log -1 --format=%t`. Liegt etwas nicht im Index, bleibt „-dirty“; ein sauberer Bau zeigt wie bisher den Commit.
  `tools/pruefen.sh` nennt die App-Revision in der Schlusszeile. Ein zweiter Bau nach dem Commit (post-commit) hätte die
  Bauzeit verdoppelt und die geprüften APKs ersetzt – verworfen.
- Roborazzi: keine Referenz neu aufgenommen (keine Referenz zeigt Grundlinie Standard-Apps/Kennungen, Meldungsdetail
  oder einen Prüfbau-Build-Typ).
- Version **1.0.5 (vc 27)**, Update-Probe 1.0.5-probe (vc 28).

## 1.0.4 – Befunde Emulatortest 23.10.2026 (B-1…B-10) behoben, Compilerwarnungen bereinigt (versionCode 26) – 24.10.2026

Grundlage: `docs/GERAETETEST-EMULATOR-2026-10-23.md` (Runde 1 + 2, API 35, 4 Kerne/6 GB). Am Emulator **noch nicht**
nachgeprüft; Prüfanweisungen am Ende des Berichts (Abschnitt „Umsetzung in 1.0.4“).

- **B-4 Ergebnis-Band zählte Gescheitertes als angewendet (mittel).**
  **Befund:** „Applied steps: N · not confirmed: M“ zählte `schritte.size`, also auch `FEHLER`, `NICHT_UNTERSTUETZT`
  und `NICHT_AUSGEFUEHRT` (Quad9: #346 `FEHLER private_dns_enforced`, Band „1 · 0“; FRP: #303 `NICHT_UNTERSTUETZT`).
  Die Seite Maßnahmenwerte zeigte danach weiter den neuen Wert (`dns.quad9.net`), am Gerät galt `dns.google`.
  **Fix (`ui/gemeinsam/Ergebnisband` mit `Schrittzaehlung`, `WerteSeite`, `RichtlinieSeite`, `SchutzSeite`,
  `EinstellungenViewModel.abschlussmeldung`):** „Angewendet“ zählt nur `GESETZT`/`NUR_SOLL`, dazu – nur wenn vorhanden –
  „gescheitert: n“, „auf diesem Gerät nicht unterstützt: n“, „nicht ausgeführt: n“ (Fehlerfarbe) und bei einem
  Teilabbruch der Satz, dass die übrigen Schritte nicht liefen. Lehnt Android den Wert ab (Schritt gescheitert oder
  deshalb nicht ausgeführt), nimmt die Seite den gespeicherten Wert zurück („Android hat den Wert nicht übernommen –
  der bisherige Wert gilt weiter“), nicht unterstützt ⇒ „Gespeichert – auf diesem Gerät nicht unterstützt“.
  **Beifang Teilabbruch (#347/#348) bewusst so gelassen:** „der erste Fehler beim Setzen bricht ab (Teilabbruch, Rest
  ‚nicht ausgeführt‘)“ ist der dokumentierte Ablauf des einen Änderungspfads (`kern/aenderung/Aenderungen.kt`
  Schritt 8, Konzept §4.4, Warden `Aenderungen`); die offenen IDs bleiben im Soll „offen“ und der Soll-Abgleich holt sie
  nach. Ein Weiterlaufen nach einem gescheiterten DPM-Aufruf würde einen unbekannten Gerätezustand weiter verändern.
  Neu ist nur, dass die Oberfläche das ehrlich sagt. Tests `ErgebnisbandTest`, `EinstellungenTest` (B-4).
- **B-5 „Automatische Zeit erzwingen“ sperrte den Schalter auf API 35 nicht (mittel).**
  **Befund:** Emulator API 35: „Set time automatically“ blieb bedienbar, ein Tipp setzte `auto_time=0`, erst der
  nächste Abgleich (6-h-Takt) stellte 1 wieder her. **Ursache:** `setAutoTimeEnabled(admin, true)` schreibt auf API 35
  nur `Settings.Global.AUTO_TIME`; die einzige API-35-Sperre ist `setAutoTimeRequired(admin, true)`, und die legt die
  Policy-Engine (ab API 34) als Nutzer-Restriktion `no_config_date_time` ab – das ist die eigene Katalog-ID
  `config_date_time` („Datum und Uhrzeit sperren“, L8, sperrt auch die Zeitzone). Beleg: nach „auto_time aus“
  (`setAutoTimeRequired(false)`) kam der Rückruf `userRestriction_no_config_date_time aufgehoben` (#367).
  **Entscheidung:** keine echte Sperre über `setAutoTimeRequired(true)` – zwei IDs auf einem Schlüssel (das „aus“ der
  einen höbe die andere auf) und eine stille Sperre der Zeitzone wären eine Verschlechterung. Stattdessen **sofortige
  Wiederherstellung**: **Fix (`laufzeit/takt/Autozeitwache`, `laufzeit/anker/Anker`, Signal `AUTO_ZEIT`, `:app/Dienste`):**
  Der Anker beobachtet `Settings.Global.AUTO_TIME`; liest der Wert „aus“ und steht `auto_time` im Soll, stößt die
  Wache sofort den Soll-Abgleich an (Herkunft ABGLEICH, `SOLL_ABWEICHUNG` wie jede Reparatur; ≤ 1 Lauf je Sekunde, keine
  Schleife möglich: nach der Reparatur liest der Wert „an“). Ab API 36 sperrt `setAutoTimePolicy` den Schalter weiter
  selbst (unverändert). **Ehrlicher Hinweis** im Richtlinientext von `auto_time` (de/en): auf Android 15 bedienbar, Vigil
  schaltet sofort zurück, ganz sperren mit „Datum und Uhrzeit sperren“. Zusätzlich (`geraet/AndroidDpmZugriff.ZeitSchalter`):
  steht `config_date_time` im Soll, wird die gemeinsame Restriktion nach `setAutoTimeRequired(false)` sofort wieder
  gesetzt. API-Herkunft im Katalog jetzt „setAutoTimePolicy (API 36) bzw. setAutoTimeEnabled (API 35)“.
  **Am Core-M6 prüfen** (ROM-Eigenheit laut `GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md`: dort schrieb der Schalter
  `auto_time` gar nicht). Test `AutozeitwacheTest`.
- **B-6 Echo eigener Änderungen als „Android meldet: Richtlinie … aufgehoben“ (niedrig, N-1-Klasse).**
  **Fix (`geraet/LockTask` mit `vermerken`, `geraet/AndroidDpmZugriff.ZeitSchalter`, `:app/Dienste`):** vor
  `setLockTaskPackages` (setzen und freigeben) wird `lockTask`, vor `addPersistentPreferredActivity`/
  `clearPackagePersistentPreferredActivities` `persistentPreferredActivity` und vor `setAutoTimeRequired(false)` (bzw. dem
  Wiedersetzen von `config_date_time`) `userRestriction_no_config_date_time` vermerkt (`EigeneRichtlinien`, 30 s).
  Test `KameraVermerkTest` (Kiosk aus).
- **B-9 Maßnahmenwerte kannten „Richtlinie an“ nur aus der eigenen Sicht (niedrig).**
  **Fix (`EinstellungenViewModel.fertig`):** ob der neue Wert als Auftrag gesetzt wird, entscheidet der Soll **nach** der
  PIN, frisch gelesen (`einstellungslage().soll`), nicht der beim Öffnen der Seite. Test `EinstellungenTest` (B-9).
- **B-10 FRP-Konto entfernen verlangte zwei PIN-Abfragen (niedrig).**
  **Ursache:** das letzte Konto zu entfernen macht `frp_policy` zur Lockerung; der Pfad verlangte nach der PIN der
  Wertänderung (`mitPin`) einen eigenen Nachweis. **Fix (`Nachweisfluss.ausfuehren(vorabNachweis)`,
  `EinstellungenViewModel`):** der Auftrag einer Wertänderung holt seinen Nachweis einmal ohne Dialog aus der eben in
  **diesem Vorgang** bestandenen PIN (`FrischePin.nachweis`: ≤ 30 s, gleiche Epoche, nach Display-aus ungültig, bei
  fremdem Dienst nur Einmal-Token – E-31/E-49 unverändert); ist sie nicht mehr frisch, fragt der Dialog wie bisher.
  Test `EinstellungenTest` (B-10, auch „nicht mehr frisch ⇒ Dialog“).
- **B-1 Standortrecht: COARSE blieb „von Vigil entzogen“ (niedrig).**
  **Ursache:** `ACCESS_FINE_LOCATION` auf `DEFAULT` setzt bei Android auch `ACCESS_COARSE_LOCATION` auf `DEFAULT`.
  **Fix (`kern/aenderung/Paketpfad.mitZurueckgegeben`):** nach dem Zurückgeben werden die übrigen entzogenen Rechte des
  Pakets zurückgelesen (`getPermissionGrantState`); was nicht mehr verweigert ist, verlässt „entzogen“ und steht in
  „zurückgegeben“ (Wächter #15 entzieht es nicht erneut), Schrittzeile „– von Android mit zurückgegeben: […]“.
  Unlesbar ⇒ bleibt stehen. Erteilt wird weiterhin nie (Konsist „Sensorrechte nie GRANTED“ unverändert).
  Test `PaketpfadTest`.
- **B-2 vorinstallierte System-App „von Hand installiert“ (niedrig).**
  **Fix (`waechter/AppLeser.quelleVon`, `kern/waechter/Appquelle.SYSTEM`, `ui/schutz/AppsSeite`):** System-App
  (`FLAG_SYSTEM`/aktualisiert) ohne Installer bzw. mit Paketinstaller/adb ⇒ „vorinstalliert (System)“; ein Store-Update
  bleibt „App-Store“. Keine Befundänderung (System-Apps haben nie Befunde). Test `SystemleserTest`.
- **B-3/B-7 deutsche Texte in englischer Oberfläche (niedrig).**
  **Ursache:** `:kern`, `:waechter`, `:laufzeit`, `:app` liefern Befunde, Ausfälle, Sicherheitszeilen, Meldungs-, Info-,
  Update- und Wochenberichtstexte als deutschen Klartext; viele stehen im signierten Protokoll. **Fix
  (Anzeige-Übersetzung, Protokollformat unverändert):** `ui/gemeinsam/Kernuebersetzung` übersetzt beim **Anzeigen** –
  ganze Texte aus den Enums von `:kern` (Wächter, Meldungstitel, App-Befunde, Auswege, Regeln, Tracker,
  Sicherheitsprotokoll-Tags) und ~400 Vorlagen mit Platzhaltern (`Kernmuster.kt`, `strings_kernmuster.xml`), jeder
  Platzhalter rekursiv; Unbekanntes bleibt als Kern-Text stehen; in der deutschen Oberfläche wird nichts umgerechnet.
  Angeschlossen: Wächter-Detail (Ausfall-Grund, letzte Ereignisse mit Meldungstitel statt Enum-Name, Grundlinie über
  `Grundlinientexte` – USB-Debugging, Phasen, Rollen der Standard-Apps, Displaysperre, Kennungen –, Auswege,
  Auto-Revoke), Meldungsdetail („Was ist passiert“/„Was tun“ über `Meldetextlokal`, `strings_meldetexte.xml`;
  Beschriftungen der Detaildaten), Wochenbericht (`Berichttexte`), Info (Signatur, Selbstprüfung, Erweiterter Schutz
  = B-3, Prozessenden), Update (Regeltexte mit Werten, Start, letztes Ergebnis), Sicherheitsprotokoll-Seite (Tag-Titel),
  Urteil ohne Code (Grund), Katalog-Detail (deutsche Wörter der API-Herkunft, `Richtlinientexte.API_WOERTER`), FRP-Seite
  (Richtlinienname statt `frp_policy`). Producer-Fix: Boot-Integrität nennt die Gültigkeit als Text statt des rohen
  Enums `GUELTIG` (`daten/schluessel/Attestierung.gueltigkeitstext`). **Neue Fälle verhindert
  `KernuebersetzungTest`:** deutsche Ressource = Vorlage (wörtlich), keine Vorlage verdeckt eine spätere, Meldetexte der
  Oberfläche = `:kern/Meldetexte` je Art, und englisch **ohne deutsche Reste** für den Korpus des Emulatortests
  (`ui/src/test/resources/kerntexte/korpus.txt`, 120 Texte) und für **jede** Vorlage `u.zustand(waechter, "…")`/
  `u.ausfall(waechter, "…")` der Quelltexte in `:kern/waechter` (ein neuer Befundtext ohne Vorlage macht den Test rot).
  **Bewusst nicht übersetzt** (Rest von ENTSCHEIDUNGEN Nr. 22/23, eigener Auftrag): die Seite Protokoll (Liste und
  Detail zeigen den aufgezeichneten Beleg, `ProtokollViewModel.kurz`), Export-Prüfgründe, Vorgangs-/Schritt-/Reaktions-
  zeilen des Änderungspfads, Verweigert-Gründe der Pfade ohne Vorlage, Automatik-Zeilen in `:laufzeit`, Benachrichtigungen
  (`Meldetext.lang`). Sie fallen auf den deutschen Kern-Text zurück, nie auf einen falschen Text.
- **B-8 große Schrift + große Anzeige (niedrig).**
  **Fix (`ui/nachweis/PinFlaeche`, `design/PinZiffernblock`, `ui/start/StartSeite`):** die PIN-Fläche scrollt als Ganzes,
  wenn Kopf und Ziffernblock nicht passen (Abbrechen, Code-Weg und „PIN vergessen“ bleiben erreichbar; passt alles,
  steht der Block wie bisher unten); die Bestätigungstaste nimmt ab 150 % Schrift einen schmalen Innenrand und eine
  Untergrenze in dp (kein „Veri“); die Lage-Karte der Startseite stellt ab 150 % den Wert unter die Beschriftung (kein
  Umbruch mitten in Datum und Wort). Test `GrosseSchriftTest` (308 × 686 dp, 200 %, englisch, mit Wortbruch-Prüfung).
  Roborazzi neu: `pin_200_eng`, `pin_200_eng_unten`, `start_200_eng`; neu aufgenommen (gewollt): `start_festung_200`
  (Werte untereinander), `nachweis_pin_200` (Bestätigungstaste).
- **Hinweise aus Runde 2:**
  - **Fehlversuche der Vigil-PIN im Protokoll (`kern/sicherheit/Nachweisstelle.fehlversuch`):** je Fehlversuch an PIN
    oder Wiederherstellungscode eine Zeile SICHERHEIT „Vigil-PIN falsch (Fehlversuch n[, gesperrt für s s])“ bzw.
    „Wiederherstellungscode falsch …“ – ohne Eingabe und ohne Länge; die Notfall-PIN ist darin nicht von einer falschen
    PIN zu unterscheiden (#43); die Bremse begrenzt die Zeilen. Keine Entscheidung sprach dagegen; `PRIVACY.md`
    ergänzt. Test `NachweisstelleTest`.
  - **Wiederherstellungscode-Prüfung mit Busy-Anzeige** („PIN vergessen“: Knopf „Wird geprüft …“, Fortschrittsbalken,
    Satz „kann einige Sekunden dauern“). Test `PinAendernHinweiseTest`.
  - **„PIN vergessen?“ nur im ersten Schritt** (alte PIN bzw. Code), nicht mehr in „Neue PIN eingeben“.
  - **Abschnitt „Grund“ heißt „Allgemein“** (Einstellungen, en „General“ unverändert); Roborazzi `einstellungen_*`
    neu aufgenommen.
  - Nicht geändert: „Appearance“/„Language“ bleiben reine Anzeigen („folgt dem System“, kein Befund); nach der
    Notfall-PIN ohne Reaktion „Neustart“ bleibt die Bedienung bis zum Neustart gesperrt (E-83, gewollt).
- Version **1.0.4 (vc 26)**, Update-Probe 1.0.4-probe (vc 27).

### Compilerwarnungen bereinigt (vorher „Unveröffentlicht nach 1.0.3“)

- **Anlass:** Der Pflichtlauf meldete 73 Kotlin-Compilerwarnungen (rund 40 Stellen, Rest je Variante doppelt). Jetzt
  ohne `w:`-Meldung aus eigenem Code; kein geändertes App-Verhalten, Roborazzi-Referenzen unverändert.
- **Build (`app/build.gradle.kts`):** Zusatzquellen von `r8test` (release) und `updateProbe` (debug) über
  `directories +=` statt des veralteten `srcDir(…)`.
- **Code:** überflüssige `?.`, Null-Prüfungen und Elvis entfernt, wo der Compiler den Typ schon kennt
  (`Nachweisstelle`, `Fristpfad`, `Patchstand`, `Installierer`, `AutomatikViewModel`, `Leihnutzerdienst`,
  `HerkunftDebugBefehle`); `Netzprotokolle` mit `hostAddress.orEmpty()`; `Schluesselbeleg.lesen` nutzt eine feste
  `Json`-Instanz; `testing/Eigenschaft` mit `@OptIn(ExperimentalKotest::class)` für `seed`.
- **Bewusst genutzte veraltete Android-APIs** eng mit `@Suppress("DEPRECATION")` und Begründung markiert:
  `setAutoTimeRequired` (0.9.6-Fix `auto_time`), `DISALLOW_ADD_MANAGED_PROFILE` (C-06), `unsafeCheckOpNoThrow`
  (`AppOpsLeser`).
- **Tests:** Compose-Testregeln auf `androidx.compose.ui.test.junit4.v2` (StandardTestDispatcher) umgestellt
  (`ui`, `design`; `app` nutzte v2 schon); `AlarmeTest` liest `getType()`/`triggerAtMs` statt der veralteten Felder;
  `daten`-Tests mit `parentFile?.mkdirs()`.

## 1.0.3 – Entzogene Sensorrechte zurückgeben (versionCode 25) – 21.10.2026

- **Befund:** Hatte der Berechtigungs-Wächter (#15) oder eine Reaktion einer App Kamera, Mikrofon, Standort oder
  Körpersensoren entzogen, gab es keinen Rückweg. Vigil bot für Sensorrechte keinen „Zurückgeben“-Knopf an und verwies
  auf die Android-Einstellungen – dort ist ein von Vigil verweigertes Recht (`DENIED`, `POLICY_FIXED`) aber gesperrt.
- **Fix (E-112, `kern/waechter/Appregister`, `ui/schutz/AppsSeite`):** Sensorrechte lassen sich wie alle anderen
  entzogenen Rechte mit frischer PIN zurückgeben – einzeln in den Regeln („Zurücksetzen“) oder gesammelt
  („Rechte zurückgeben“). Zurückgeben heißt `PERMISSION_GRANT_STATE_DEFAULT`: Vigils Festlegung fällt weg, das Recht
  bleibt entzogen, bis du es selbst erteilst. **Erteilt wird weiterhin nie** (Plan §4.1, Konsist „Sensorrechte nie
  GRANTED“ unverändert). Für zurückgegebene, noch nicht erteilte Rechte zeigt die App-Seite einen Hinweis und den
  Knopf „App-Einstellungen öffnen“ (App-Info von Android); die Rechtezeile sagt „von dir zurückgegeben, nicht erteilt“.
- **Kein erneuter Entzug (`Appstand.zurueckgegeben`, `kern/waechter/Appwaechter.Berechtigungen.erledigt`):** Bisher
  entzog der Wächter #15 ein zurückgegebenes Recht einer weiter verdächtigen App beim nächsten Lauf sofort wieder
  (auch bei Nicht-Sensorrechten). Zurückgegebene Rechte stehen jetzt je Paket in `zustand/apps.json`
  (`zurueckgegeben`, Altbestand ohne Feld = leer) und sind vom Wächter ausgenommen. Wie Vertrauen und Freigabe gilt
  der Eintrag nur für das Signaturzertifikat der App (W-10) und verfällt mit der Deinstallation; ein erneuter Entzug
  desselben Rechts (Oberfläche oder Reaktion auf ein Ereignis) hebt ihn auf.
- Tests: `PaketpfadTest`, `AppWaechterTest`, `AppbindungTest`, `AppregisterTest`, `SpeicherTest`, `AppsRegelnTest`,
  `M4SeitenTest`, `M4ComposeTest`; Roborazzi `app_detail*` neu aufgenommen, neu `app_detail_zurueckgegeben`.

## 1.0.2 – Hängende Restriktionen nach Netzweg-Freigabe (Core-M6: WLAN und Mobilfunk-Einstellungen gesperrt) (versionCode 24) – 18.10.2026

- **Befund am Core-M6 (18.10.2026, 1.0.1):** WLAN ließ sich nicht einschalten, die Mobilfunk-Einstellungen öffneten
  sich nicht (Seite schloss sofort). Ursache: `no_change_wifi_state` und `no_config_mobile_networks` – das Paar, das
  die Diebstahl-Sperre nur mit Mobilfunk-Datenweg setzt – standen weiter in den geräteweiten Restriktionen, obwohl
  Vigil sie am 17.10. um 21:12 freigegeben hatte („kein Mobilfunk-Datenweg (SIM nicht bereit)“, kurz vor dem
  Herunterfahren). Die Policy-Engine führte beide als „von niemandem gesetzt“, der Nutzerdienst hatte sie über den
  Neustart hinweg wirksam; Vigil las nur `getUserRestrictions(admin)` zurück und hielt sie für aufgehoben. Am Emulator
  nie aufgetreten (ohne SIM setzt Vigil das Paar nicht). Keine fehlenden System-Apps als Ursache (Settings, Telefon,
  Telefonie, Carrier-Config, Netzstack, WLAN-Module vorhanden; 76 für Nutzer 0 deinstallierte Pakete, darunter
  `com.qualcomm.qti.ims`, stammen aus einer früheren Entrümpelung – VoLTE am Gerät prüfen).
- **Fix (`geraet/AndroidDpmZugriff`, `geraet/Laufzeitrestriktionen`):** `DpmZugriff.restriktionenWirksam()` liest die
  am Nutzer wirksamen Restriktionen (`UserManager.getUserRestrictions()`). Laufzeit-Restriktionen gelten als gesetzt,
  wenn Vigil sie setzt **oder** sie wirksam sind (ein hängender Rest gilt nicht mehr als zurückgenommen, er bleibt in
  der Besitzliste). Wirkt eine Restriktion nach `clearUserRestriction` weiter, ohne dass Vigil sie setzt, wird sie
  sofort einmal gesetzt und wieder aufgehoben (zieht den Nutzerdienst nach).
- **Bereinigung hängender Reste (`kern/aenderung/Laufzeitpfad.resteBereinigen`, Startschritt „Restriktions-Reste“
  und Boot-Abgleich):** nur Vigils eigene Laufzeit-Restriktionen ohne Katalog-ID (Diebstahl-Sperre, Netzweg-Paar,
  Mikrofon), die am Gerät wirken, von Vigil nicht gesetzt sind, in **keiner** Besitzliste stehen und nicht im Soll
  sind; Auffrischen = setzen + aufheben (wirkt nur auf den Device-Policy-Anteil, Basis-Restriktionen bleiben). Eine
  Protokollzeile nur, wenn es Reste gab; unlesbar ⇒ nichts anfassen. Am Core-M6 werden die beiden Reste damit beim
  ersten Start von 1.0.2 entfernt. Tests `RestriktionsResteTest`, `MikrofonsperreGeraetTest`.

## 1.0.1 – Befunde Emulatortest Runde 3 (N-1…N-4) behoben (versionCode 23) – 16.10.2026

### Befunde Emulatortest Runde 3 (N-1…N-4) behoben (16.10.2026)

- **N-1 Kamera-Rückruf (`geraet/AndroidDpmZugriff`):** vor `setCameraDisabled` werden **beide** Kennungen vermerkt –
  `cameraDisabled` (`CAMERA_DISABLED_POLICY`) und `userRestriction_no_camera` (so meldet die Policy-Engine ab API 34 den
  Rückruf eines Device Owners; `UserManager.DISALLOW_CAMERA` ist @hide, Schlüssel `no_camera`). Die übrigen vermerkten
  Setter haben keinen Doppelnamen (Restriktionen genau `userRestriction_<schlüssel>`, Keyguard
  `keyguardDisabledFeatures`). Test `KameraVermerkTest` (Robolectric).
- **N-2a Soll-Abgleich besitz-bewusst für rohe Restriktionen (`kern/waechter/SollAbgleich.besitzIds`,
  `:app/Dienste.eigeneLaufzeit`):** Besitzlisten führen Katalog-IDs **und** rohe Restriktionsschlüssel
  (Diebstahl-Sperre: `no_change_wifi_state` mit Mobilfunkweg). Ein Schlüssel, den auch eine Katalog-Maßnahme setzt
  (`wifi_state` ⇒ `DISALLOW_CHANGE_WIFI_STATE`), zählt jetzt als diese ID – bei stehender Sperre keine Zustandszeile
  „am Gerät an, nicht im Soll: wifi_state“ mehr. Der Befund nannte `no_config_wifi`; die tatsächlich abgebildete
  Restriktion ist `no_change_wifi_state` (`no_config_wifi` hat keine Katalog-ID). Test in `SollAbgleichTest`.
- **N-2b Boot-Eingang (`kern/automatik/Sperrautomat`, `Kamerasperre`, `Mikrofonsperre`):** seit dem Direktstart läuft
  der Boot-Eingang erst nach der ersten Entsperrung; `isKeyguardLocked` liest dann noch kurz „gesperrt“ (Keyguard im
  Abgang) und die Diebstahl-Sperre stand ~17 s. Jetzt wird ein **lesbares** „gesperrt“ beim Boot wie bei V-6 nach
  `KEYGUARD_WARTEN_MS` (10 s, `Eingang.SperrePruefen`) nachgeprüft und nur dann gesetzt; Kamera/Mikrofon setzen beim
  Boot nur noch bei **unlesbarem** Zustand sofort (fail-closed, F-06 unverändert), sonst nach der Nachprüfung. Ohne
  Keyguard-Nachprüfung (USB-Auto-Sperre) bleibt der Boot sofort. Tests `AutomatikTest`, `KamerasperreTest`,
  `MikrofonsperreTest`.
- **N-3 Schonfrist für `accessibility_ime_allowlist` (`:app/Dienste`, `laufzeit/takt/Nachlesen`):** die Eingabe-
  Freigabe steht jetzt wie `dhcp_hostname` in der Nachlese-Liste (zweimal 3 s nachlesen, in den ersten 10 Minuten nach
  dem Start ohne `SOLL_ABWEICHUNG` nachziehen, nur Zustandszeile). Die Liste bleibt bewusst eng (nur nachweislich
  verzögert rücklesbare IDs) – eine allgemeine Schonfrist verdeckte eine echte Manipulation kurz nach dem Start.
  Test `TakteUndBootTest`.
- **N-4 Anzeigepaket bei gemeinsamer UID (`waechter/GemeinsameUid.anzeigePaket`, `Paketlage.anzeigeReihenfolge`,
  `:app/Netzverkehrdienst`):** das vertretende Paket ist 1. eines, dessen Namensteil ein kennzeichnendes Wort der
  sharedUserId enthält (`android.uid.networkstack` ⇒ `com.android.networkstack`; `android`, `com`, `uid`, `shared`,
  `google` zählen nicht), 2. sonst eines mit Startsymbol, 3. sonst das alphabetisch erste. Es steht in der Paketliste
  der Zeile vorn, das Detail zeigt weiter alle. Test `GemeinsameUidTest`.

- **Emulatortest Runde 3 (4 Kerne/6 GB, API 35, Debug + r8test aus dem Release-Lauf 1.0.0) – grün**, Bericht
  `docs/GERAETETEST-EMULATOR-2026-10-16-RUNDE3.md`: B-1, B-3, B-5, B-6, B-8 behoben bestätigt (neue UID in
  `dumpsys netpolicy` gesperrt, `com.android.shell` „Protected“, „Google Play services (+1 more)“, Play-Dienste in
  1,1 s gescannt mit 5 Signaturen, Sprachzeile de/en); B-7 teilweise (8 von 9 Rückrufen unterdrückt). Regression:
  Boot-Abgleich 11/0, Direktstart-Puffer „1 abgeflossen“, r8test 41/41 Restriktionen, kein App-Log. Release-APK
  `vigil-1.0.0-vc22.apk`: `apksigner` Verifies (v3, CN=Ble1st), versionCode 22, nicht debuggable. Offene Befunde:
  **N-1 (Fehler, gering)** – vor `setCameraDisabled` wird `CAMERA_DISABLED_POLICY` vermerkt, API 35 meldet den Rückruf
  aber als `userRestriction_no_camera`, deshalb bleibt je Sperrzyklus eine Zeile „Richtlinie userRestriction_no_camera
  aufgehoben“; **N-2 (Hinweis)** – nach dem Neustart steht die Diebstahl-Sperre ~17 s (Prozessstart erst nach der
  Entsperrung), der 6-h-Lauf bei stehender Sperre meldet „am Gerät an, nicht im Soll: wifi_state“; **N-3
  (Fehler-Kandidat, alt)** – nach jedem Neustart `SOLL_ABWEICHUNG` WARNUNG für `accessibility_ime_allowlist`
  („repariert“), für `dhcp_hostname` greift die Schonfrist, für diese ID nicht; **N-4 (Hinweis)** –
  `android.uid.networkstack` erscheint als „Cell Broadcast Service (+2 more)“ (erstes Paket nach Sortierung).

## 1.0.0 – Rechte-Teilablehnung, Abhängigkeiten, Roborazzi-Gate, Feature-Runde 2 (Wächter, Kamera, Pro-App, Auswerter, Leihnutzer), Emulatortests (versionCode 22) – 16.10.2026

- **Roborazzi-Referenzbilder und Gate:** `tools/pruefen.sh` führt jetzt `verifyRoborazziDebug` aus (bisher wurde
  nur aufgenommen, nie verglichen). Dabei fielen 16 seit 0.9.7/0.9.8 veraltete Referenzen auf (Suche und Filter im
  Katalog, Pro-App-Menü, Automatik „Hotspot bei Sperre“, Einstellungen „Anzeige auf dem Sperrbildschirm“, Info
  „Datenschutz“, Protokoll „löschen“, Festung mit `trust_agents_disabled`) sowie **zwei leere Referenzen**
  (`einfuehrung_abschluss_hell`, `kachel_neustart_hell` – nur Fensterhintergrund). Ursache der leeren Bilder: im
  Klassenlauf blieb das **erste** Capture einer Seite etwa jedes zehnte Mal weiß (View gelayoutet, Compose-Inhalt
  noch nicht gezeichnet; einzeln nie, nach einer Recomposition nie). `zeichneFrame()` (`ui` Test-Helfer)
  invalidiert jetzt die Compose-View und tickt einen weiteren Frame mit Zeitfortschritt auf dem Haupt-Looper;
  Frame-Ticks allein und `pixelCopyRenderMode=hardware` halfen nicht. Alle 94 Referenzen neu aufgenommen und nach
  Durchsicht der Vergleichsbilder (nur erwartete Inhalte) übernommen; drei Klassenläufe und zwei volle Läufe ohne
  leeres Bild.
- **Pro-App-Menü, gewählte Rechte (Teilablehnung):** Lehnt Android beim Entziehen (`setPermissionGrantState`
  DENIED) oder Zurückgeben (DEFAULT) einzelne der gewählten Rechte ab, galt der Schritt bisher als „GESETZT“ und
  die Merker **aller** gewählten Rechte wurden gelöscht. Jetzt liest der Änderungspfad (`kern/aenderung/Paketpfad`)
  jedes gewählte Recht zurück (`getPermissionGrantState`): nicht im Zielzustand ⇒ ABWEICHUNG, nicht lesbar ⇒
  UNLESBAR, das Ergebnis ist nicht bestätigt, und nur belegte Rechte verlieren ihren Merker bzw. verlassen beim
  Zurückgeben die Liste „entzogen“. Bleibt ein Recht trotz DEFAULT verweigert, bleibt es in der Liste (der
  „Zurückgeben“-Knopf verschwindet nicht). Weiterhin nie `GRANTED`, Sensorrechte werden nie zurückgegeben.

- **Neue Katalog-Richtlinien aus der Feature-Recherche (N2–N21).** Zehn IDs, keine aussperr-relevant, Ist immer
  am Gerät zurückgelesen (Lesefehler ⇒ ungeprüft), Fremdrestriktionen und -bits bleiben erhalten:
  Alltag `content_capture_disabled` (N6, `DISALLOW_CONTENT_CAPTURE` + `DISALLOW_ASSIST_CONTENT`, beide nötig) und
  `backup_service_disabled` (N21, `setBackupServiceEnabled`; Ist = `isBackupServiceEnabled` gelesen `false`, beim
  Device Owner ohnehin Standard; der Sicherheitsprotokoll-Tag `BACKUP_SERVICE_TOGGLED` warnt schon bei fremder
  Verwaltung); Festung `default_apps_locked` (N2, `DISALLOW_CONFIG_DEFAULT_APPS` – der Kiosk-Startbildschirm über
  `addPersistentPreferredActivity` ist nicht betroffen), `vpn_config_locked` (N3, `DISALLOW_CONFIG_VPN`, beendet ein
  laufendes Nutzer-VPN – Hinweis im Richtlinientext, keine Prüfregel), `network_reset_locked` (N9) und
  `sim_globally_locked` (N10, nur mit eSIM-Hardware); Unterwegs `screen_capture_disabled` (N5,
  `setScreenCaptureDisabled`), `nearfield_radio_disabled` (N7: Wi-Fi Direct und UWB als Kern; NFC
  `no_near_field_communication_radio` ist flag-gebunden und wird fehlertolerant mitgesetzt, ohne die ID zu
  blockieren), `add_wifi_config_locked` (N8, befristete Lockerung F1 möglich) und
  `keyguard_secure_notifications_disabled` (N11, Keyguard-Bit `KEYGUARD_DISABLE_SECURE_NOTIFICATIONS`). Texte und
  Suchstichwörter de/en. Katalog jetzt 64 IDs (Kern 33: Alltag 18, Festung +13, Einzelschalter 2; Unterwegs 11;
  Experte unverändert 20); Maßnahmen 25 Restriktionen, 6 Keyguard-Bits, 24 DPM-Methoden, 9 App-Logik.
- **N13 Echtheit am PC:** Der Export enthält `schluessel.json` mit dem öffentlichen Schlüssel von `vigil_protokoll_sig`
  und seiner Attestierungskette (Base64-DER, im Manifest, keine Geräte-IDs – es wird nie eine ID-Attestation
  angefordert). `tools/protokoll-pruefen.kts` prüft damit offline und nur mit JDK-Mitteln: jede `sig`, die
  Export-Signatur und das Manifest; die Kette (Signaturen, gepinnte Google-Wurzeln wie in der App, Leaf =
  exportierter Schlüssel, TEE/StrongBox, Gültigkeit zum Erzeugungszeitpunkt – RKP-Zwischenzertifikate sind
  kurzlebig); als Bericht RootOfTrust und Patchlevel; optional Googles Sperrliste (`attestation-status.json` neben dem
  Export). Neuer Befund **UNBELEGT (Exit 5)**: Kette intakt, Echtheit nicht belegt (fremder Schlüssel, Software-Kette,
  fremde Wurzel, abgelaufen, gesperrt); ohne `schluessel.json` bleibt es bei INTAKT „Echtheit nicht geprüft“. Option
  `--wurzel <pem>` (Befund nennt sie „NICHT Google“). Selbsttest um 9 Fixtures mit echter Test-PKI erweitert
  (`erzeugen.py`, Python `cryptography`), neuer Test `SchluesselbelegTest`; README-Abschnitt „Protokoll offline prüfen“
  und PRIVACY.md angepasst, Konzept §5c ergänzt.
- **N18 Mikrofon bei Sperre stumm:** neuer Automatik-Wert `mikrofonBeiSperre` („Mikrofon bei Sperre stummschalten“,
  Seite Automatik, Standard aus, Ändern mit PIN, gespeichert in `werte.json`). Bei stehender Diebstahl-Sperre setzt
  Vigil zusätzlich `no_unmute_microphone` (`DISALLOW_UNMUTE_MICROPHONE`, Besitzliste der Sperre, eigener Auftrag)
  und nimmt es beim Entsperren mit der Besitzliste zurück. Während eines Anrufs (Prüfung wie C-03/05, unlesbar zählt
  wie Anruf, Klingeln eingeschlossen) wird nicht stummgeschaltet bzw. sofort freigegeben; neues Signal `AUDIOMODUS`
  (`AudioManager.OnModeChangedListener`, API 31) ⇒ `Eingang.AnrufWechsel` holt das Stummschalten nach dem Anrufende
  nach. Fehlt die Restriktion nach dem Setzen: nur Abweichung im Protokoll, kein Ausfall; scheitert die Freigabe:
  Ausfall (Warnung) und erneuter Versuch beim nächsten Lauf. Boot mit Sperre setzt fail-closed (F-06). Keine
  Katalog-ID. VoIP-Anrufe ohne `READ_PHONE_STATE` gelten nicht als Anruf (C-05) – das Mikrofon bleibt dort am
  Sperrbildschirm stumm (gewollt, sonst könnte jede App die Sperre aushebeln). Eigenschaftstest mit 600 Läufen: nie
  stumm während eines Anrufs, nie stumm bei ausgeschaltetem Wert, nach `ENTSPERRT` alles frei.
- **N1 Support-Meldung:** Tippt man auf eine von Vigil gesperrte Einstellung, zeigt Android statt „Vom Administrator
  deaktiviert“ jetzt „Gesperrt durch Vigil – lockern in Vigil › Richtlinien (PIN).“ (`setShortSupportMessage`,
  ≤ 200 Zeichen); die lange Meldung nennt die befristete Lockerung und die Wiederherstellungscodes. Text de/en in der
  Systemsprache, gesetzt beim Dienststart, im Boot-Abgleich (Schritt 9 von jetzt 10) und bei `ACTION_LOCALE_CHANGED`
  (neues Signal `SPRACHE`). Immer an, keine Katalog-ID, keine Nutzerdaten; Rücklesen nur im Log (kein fail-closed).
  Neue Datei `geraet/Supportmeldung.kt` (eigene Schnittstelle `anbringen`, nie `setzen`).
- **N16 Systemupdate-Hinweis (Patchstand-Wächter):** `onSystemUpdatePending` stößt den Wächter `PATCHSTAND` sofort an;
  der Leser fragt zusätzlich `getPendingSystemUpdate` ab. Ein wartendes Update steht als Zustand „Systemupdate wartet
  seit <Datum> (N Tage)“ im Protokoll (HINWEIS, einmal je Eingang); nach 30 Tagen mit Netzzeit-gestützter Uhr einmal
  WARNUNG samt Mitteilung. Nicht lesbarer Update-Stand: einmal Zustand, kein Ausfall. Bewertung rein in `:kern`
  (`SystemupdateBewerter`, `Kalendertag`), keine neue Ereignisart.
- **N14 Rückrufe der Policy-Engine (API 34):** `PolicyUpdateReceiver` (`RichtlinienEmpfaenger`, nur System,
  `BIND_DEVICE_ADMIN`) reiht `onPolicyChanged`/`onPolicySetResult` ein. Überstimmte, aufgehobene oder abgelehnte
  Richtlinien schreiben eine Zustandszeile des Soll-Abgleichs (nur Policy-Identifier und Grund) und stoßen den
  Soll-Abgleich sofort an; die Meldung bleibt dessen `SOLL_ABWEICHUNG`. Erfolgsrückrufe ohne Zeile; Schleifenschutz
  30 min je Richtlinie/Code, Abgleich höchstens einmal je Minute. Rückrufe liefert Android nur für Richtlinien der
  Policy-Engine (Nutzer-Restriktionen, Lock Task, Rechte, Pakete, Kamera, Keyguard, …), nicht für Settings-Schalter.
- **N12 Boot-Integrität (`:kern`/`:daten`/`:waechter`, TOFU wie GrapheneOS Auditor):** neuer Wächter
  `BOOT_INTEGRITAET`. Je Lauf (Dienststart, 6-h-Takt) eine frische Key-Attestierung über den kurzlebigen TEE-Schlüssel
  `vigil_boot_attest` mit neuer Challenge (die Kette eines bestehenden Schlüssels zeigt nur den Zustand seiner
  Erzeugung); Kette gegen die gepinnte Google-Wurzel samt Gültigkeit geprüft, Schlüssel danach gelöscht. Gelesen
  werden `RootOfTrust` (`verifiedBootKey`, `deviceLocked`, `verifiedBootState`, `verifiedBootHash`) und die drei
  Patchlevel. Der erste saubere Lauf setzt die Grundlinie `waechter/bootgrundlinie.json` (nicht im Backup, nicht im
  Export). GEFAHR bei anderem Boot-Schlüssel, entsperrtem Bootloader oder `verifiedBootState` ≠ VERIFIED; WARNUNG bei
  Patchlevel-Rückgang oder Boot-Hash-Wechsel ohne gestiegenen Patchlevel. Ein OTA schreibt die Grundlinie fort (nur
  Protokollzeile). Nicht attestierbar ⇒ Ausfall. Grundlinie übernehmen nur mit PIN (Wächter-Detail). Keine neue
  Ereignisart: Befund als ZUSTAND plus Mitteilung, Hashes nur als Prüfwert. `PRIVACY.md` um eine Zeile ergänzt.
- **N20 Gerät prüfen:** neue Seite Einstellungen › „Gerät prüfen“. Vigil liest „Passwörter anzeigen“
  (`Settings.System.TEXT_SHOW_PASSWORD`), die Entwickleroptionen (`DEVELOPMENT_SETTINGS_ENABLED`, W-12) und zur
  Übersicht USB-Debugging (verweist auf den Wächter) und meldet sie als Befund. Selbstauskunft zum Abhaken: SIM-PIN,
  Theft Detection Lock, Offline Device Lock, Identity Check, Play Protect, Wiederherstellungscodes getrennt verwahrt.
  Gespeichert werden nur Ja/Nein und ein Zeitstempel (`zustand/checkliste.json`). Je Punkt ein Erklärtext und ein
  Standard-Intent „In den Einstellungen öffnen“ (abgefangen, wenn die Seite fehlt). Die Einstellungen-Zeile erinnert
  an offene Punkte („n Punkte offen“); was nicht lesbar ist, zählt als offen.
- **MTE-Anzeige:** Info › Betrieb zeigt „Speicher-Tagging (MTE)“ (Richtlinienstatus `isMtePolicyEnforced` und
  CPU-Merkmal `mte` aus `/proc/cpuinfo`), nur lesend; keine Katalog-ID, weil der Core-M6 (QCM4490) kein MTE hat und
  `setMtePolicy` dort eine `UnsupportedOperationException` würfe (bericht C-06).
- **Werkzeuge/Umgebung:** `tools/emulator.sh` startet mit `-gpu swangle_indirect` (die anderen Modi stürzen mit
  SIGSEGV ab); Android-Emulator 36.5.11 → 37.2.12, Platform-Tools 37.0.1, Command-line Tools 12.0.

**Abhängigkeiten:** Abgleich aller Versionen gegen Maven Central, Google Maven und services.gradle.org (nur stabile
Versionen, keine
Alpha/Beta/RC). Kein fachlicher Code geändert.

| Abhängigkeit | alt | neu | Hinweis |
|---|---|---|---|
| Gradle-Wrapper | 9.7.1 | **9.8.1** | `distributionSha256Sum` und `gradle-wrapper.jar.sha256` auf die offiziellen Werte; eingebettetes Kotlin der Build-Logik 2.4.0 → 2.4.10, `kotlin-dsl` 6.7.3 → 6.7.6 |
| AGP (application/library/lint) | 9.4.0 | **9.4.1** | Patch; Lint 32.4.1 bringt keine neuen Befunde |
| Kotlin (KGP, Compose-Compiler, Serialization-Plugin) | 2.4.20 | **2.4.21** | Patch; Compose-Compiler kommt weiter aus dem Kotlin-Plugin |
| JUnit (JVM-Module) | 5.14.4 | **6.1.3** | Major der BOM, Jupiter-API unverändert (Catalog-Schlüssel `junit5*` bleiben); 767 `:kern`- und 65 Konsist-Tests grün |
| kotest-property | 6.2.5 | **6.2.6** | Patch |
| Konsist | 0.17.3 | **0.18.1** | baut auf Kotlin 2.4.21 auf (passt zu Kotlin oben); keine API-Anpassung nötig |

Unverändert, weil bereits neueste stabile Version: Compose BOM 2026.09.00 (Material 3 daraus), core-ktx 1.19.1,
activity-compose 1.13.0, lifecycle 2.11.0, fragment 1.9.1, navigation 2.10.2, work 2.12.0, biometric 1.1.0,
coroutines 1.11.0, serialization 1.11.0, JUnit 4.13.2, Robolectric 4.17 (android-all 17-robolectric-15733970-i7),
Roborazzi 1.76.0, baselineprofile/benchmark 1.5.0, profileinstaller 1.4.1, androidx.test.ext 1.3.0,
espresso 3.7.0, Spotless 8.10.4, ktlint 1.8.0. detekt bleibt 1.23.8 (2.0 nur als Alpha).

- `gradle/verification-metadata.xml` frisch erzeugt (Abschnitt 1 der Lieferketten-Doku, leere Komponentenliste als
  Start, damit Altversionen entfallen): **880 Komponenten** (vorher 883, −3), 1473 Prüfsummen (vorher 1477).
  Negativproben bestanden: verfälschte Prüfsumme von `kotlinx-serialization-json-jvm` **und** eines reinen
  Plugin-Artefakts (`com.android.tools.build:gradle:9.4.1`) brechen jeweils mit „Dependency verification failed“.
- Roborazzi: Die gerenderten Bilder sind mit alten und neuen Versionen auf demselben Quellstand pixelidentisch –
  die Abweichungen (siehe oben) stammen nicht aus dem Update.
- **Emulatortest 16.10.2026 (1 Kern, 4 GB, API 35, Debug + r8test) – grün**, Bericht
  `docs/GERAETETEST-EMULATOR-2026-10-16.md`: N1 (Support-Meldung rückgelesen), zehn neue Katalog-IDs (gesetzt und
  in `dumpsys` belegt; `sim_globally_locked` ohne eUICC NICHT_UNTERSTUETZT), N13 (`schluessel.json`, PC-Prüfung
  UNBELEGT Exit 5 bei Software-Attestierung), N18 (`no_unmute_microphone` bei Sperre gesetzt, beim Entsperren mit
  der Besitzliste zurück), N20 (Seite „Gerät prüfen“, Haken persistent, Sprung in die Systemeinstellungen), MTE-Zeile;
  r8test: Install über Debug, Neustart, Boot-Abgleich 10/0, 24 Restriktionen bleiben, kein App-Log. Befunde:
  **B-1** Die Policy-Engine sendet `DEVICE_POLICY_SET_RESULT` beim Gerätestart vor der Nutzerentsperrung; der
  N14-Empfänger ist nicht `directBootAware`, diese Boot-Rückrufe gehen verloren (Hinweis, Boot-Abgleich deckt es; im
  KDoc vermerkt). **B-2** Boot-Integrität (N12) fällt am Emulator dauerhaft aus (Software-Keystore, fail-closed) –
  positiver Nachweis nur am Core-M6. **B-3 (alt)** Wächtername in der Ausfall-Zeile der Startseite und die
  Export-Erinnerung erscheinen deutsch in englischer Oberfläche (nicht behoben).
- Debug-Receiver `AutomatikDebugReceiver automatik_werte`: neue Extras `--ez hotspot` und `--ez mikrofon`.

**Feature-Runde 2 (16.10.2026, Branches `f/waechter`, `f/automatik`, `f/proapp`, `f/auswerter`, `f/nutzer`, in `main`
gemergt; Emulatortest offen, Testschritte je Teil in `docs/changelog-teile/<name>.md` Abschnitt 3, offene
Entscheidungen gesammelt in `docs/changelog-teile/ENTSCHEIDUNGEN.md`):**

- **Ereignisarten 30 → 34, ausdrücklich beauftragt:** neu `INSTALLER_AUFFAELLIG`, `BLUETOOTH_KOPPLUNG`, `TRACKER_NEU`
  (`f/waechter`) und `LEIHNUTZER` (`f/nutzer`). KONZEPT §6.5 („keine neue Ereignisart ohne Nutzerentscheidung“)
  verlangt dafür eine Nutzerentscheidung – der Nutzerauftrag vom 16.10.2026 gilt als diese. Konsist-Zähler
  `ANZAHL_EREIGNISARTEN`/`ANZAHL_ARTEN` = 34 (`ArchitekturTest`), exhaustive `when` (Meldetexte, Kerntexte,
  Reaktionstexte, Reaktionstabelle, Simulator) beim Merge beider Seiten nachgezogen. Die Aufzählung `Waechter`
  (`kern/waechter/Waechter.kt`) wächst um drei auf **45** Einträge (`INSTALLER_HERKUNFT`, `BLUETOOTH_KOPPLUNG`,
  `TRACKER_SCAN`).

**Wächter (`f/waechter`):**

- **Neue Ereignisarten der Wächter:** `INSTALLER_AUFFAELLIG` (Standard WARNUNG, Pflicht `paket` + `befund`),
  `BLUETOOTH_KOPPLUNG` (WARNUNG, Pflicht `richtung` + `kennung`) und `TRACKER_NEU` (HINWEIS, Pflicht `paket`, fein
  nach `befund`). Erlaubte Reaktionen: Installer/Tracker wie App-Arten (`MIT_PAKET`), Bluetooth voll; Standard bei
  allen dreien **nur Melden**. Meldetexte (de/en), Reaktionstexte und Simulator-Fälle (`SimulatorHerkunft`)
  nachgezogen.
- **Wächter „Installer-Herkunft“ (`INSTALLER_HERKUNFT`):** Der eine App-Leser der App-Wächter liest jetzt zusätzlich
  `InstallSourceInfo` (installierend, anstoßend, Ursprung), `lastUpdateTime` und die APK-Pfade. Positivliste:
  `org.fdroid.fdroid`, `org.fdroid.basic`, `com.looker.droidify`, `com.machiav3lli.fdroid`, `dev.imranr.obtainium`,
  `com.aurora.store`, `com.android.vending` und Vigil selbst. Je Nutzer-App merkt sich die Grundlinie den
  Installer beim ersten Sehen (`waechter/grundlinien.json`, Merkmal `g=|a=|u=|j=|b=|m=` je Paket). Fremde Herkunft
  (auch `null`/Paketinstaller/adb) ist ein **Hinweis**, ein **Wechsel** des Installers gegenüber der Grundlinie eine
  **Warnung**; ein weiterer Wechsel meldet erneut, Abwarten löscht den Befund nicht. „Als bekannt bestätigen“ je App
  nur mit **frischer PIN** (`Dienste.eintragBestaetigen` → `Nachweisstelle.mitPin` → `Waechterlauf.bestaetigen`).
  System-Apps und Vigil selbst sind ausgenommen. Auslöser: Paket neu/ersetzt/entfernt und der 6-h-Lauf.
- **Wächter „Bluetooth-Kopplung“ (`BLUETOOTH_KOPPLUNG`):** liest `BluetoothAdapter.getBondedDevices()` (Recht
  `BLUETOOTH_CONNECT`, das Vigil sich als Device Owner ohnehin selbst gewährt, E-67 – kein neues Recht). Gespeichert
  wird **nie** Adresse oder Name, nur ein gesalzener Prüfwert (`Pruefsalz`, 16 Hex) je Gerät; Anzeige und Meldung
  nennen nur die 8-stellige Kurzkennung. Neu gekoppelt ⇒ Warnung, entkoppelt ⇒ Hinweis; Bluetooth aus ⇒ kein
  Vergleich, Grundlinie bleibt. Ohne Recht ⇒ Ausfall, nie „leer“. „Grundlinie übernehmen“ mit PIN. Sofort-Auslöser:
  `BluetoothDevice.ACTION_BOND_STATE_CHANGED` im Prozessanker (Signal `BLUETOOTH_KOPPLUNG` ohne Gerätedaten), dazu
  der 6-h-Lauf.
- **Wächter „Tracker-Scan“ (`TRACKER_SCAN`):** eigene Signaturliste (`kern/waechter/Trackersignaturen.kt`, 97
  allgemein bekannte SDK-Paketpräfixe in sechs Kategorien: Analyse, Werbung, Absturzberichte, Profilbildung,
  Standort, Identifikation; keine Exodus-Daten, keine Online-Liste). Ein reiner DEX-Leser in `:kern`
  (`Dexleser`, liest nur Kopf, `string_ids` und `type_ids`, streamend, mit Grenzprüfungen; kaputte Dateien ⇒
  `Dexfehler`) wertet jede `classes*.dex` der Basis- und Split-APKs aus (`:waechter/ApkTrackerScanner`, `ZipFile`,
  nichts wird entpackt). Zwischenspeicher je Paket (`lastUpdateTime` + Signaturdigest) in
  `waechter/grundlinien.json` – gescannt werden nur neue oder geänderte Apps. Zeitbudget **10 s je Lauf** auf dem
  Strang (erste App bis 30 s), Rest bleibt „ausstehend“ und wird eine Minute später fortgesetzt. Über 150 MB,
  Zeitlimit oder unlesbar ⇒ „nicht geprüft“, nie „ohne Tracker“. Die Erstinventur erzeugt **keine** Ereignisse;
  ein Ereignis `TRACKER_NEU` (Hinweis) gibt es nur, wenn eine Neuinstallation oder ein Update **neue** Signaturen
  bringt. Die Zusammenfassung („n Apps mit Trackern (m Signaturen) …“) steht als Wächter-Zustand, wenn sie sich
  ändert. Standard nur Nutzer-Apps.
- **Wächter-Seite:** die drei Wächter stehen im Abschnitt K-B; eigene Detailansichten statt der Rohgrundlinie
  (Installer: offene Apps mit „Als bekannt bestätigen (mit PIN)“ und alle Apps mit Installer; Bluetooth: Anzahl
  und Kurzkennungen; Tracker: Bilanz, Apps mit Tracker-Namen und Kategorien, nicht geprüfte Apps, Quelle der
  Liste). Zustand: offener Installer-Wechsel = Warnung, nur fremde Herkunft = Hinweis; Apps mit Trackern = Hinweis.
  Texte de/en in `strings_installer.xml`, `strings_bluetooth.xml`, `strings_tracker.xml`. Neue
  Roborazzi-Referenzen `waechter_installer`, `waechter_bluetooth`, `waechter_tracker` (hell/dunkel).
- **Debug-Befehle** (`WaechterDebugReceiver`, neu `HerkunftDebugBefehle`): `grundlinie_zuruecksetzen --es id <W>`,
  `installer_bestaetigen --es paket <p>` (ohne PIN, Debug), `tracker_scan --es paket <p>`, `tracker_bilanz`,
  `bt_lesen`, `simulieren --es art <ART>`.

**Automatik (`f/automatik`):**

- **Kamera bei Sperre abschalten (Automatik, Zugabe zur Diebstahl-Sperre):** neuer Automatik-Wert
  `kameraBeiSperre` (Standard aus, Seite Automatik → Diebstahl-Sperre, Ändern mit PIN wie „Mikrofon bei Sperre“,
  gespeichert in `werte.json`; ältere Dateien ohne Feld ⇒ aus). Solange die Diebstahl-Sperre steht (Display aus bei
  gesperrtem Gerät, nach der Keyguard-Nachprüfung, Boot fail-closed), schaltet Vigil die Kamera global ab
  (`setCameraDisabled`) und beim Entsperren wieder an (`kern/automatik/Kamerasperre`). Ziel ist die Katalog-ID
  `camera_dpm` als **Laufzeitwirkung** mit Besitzer Diebstahl-Sperre – der Soll ändert sich nie. Steht `camera_dpm`
  („Kamera sperren“) im Soll, erzeugt der Automat keinen Befehl, und der Laufzeitpfad nimmt die Soll-Kamera nie
  zurück (er gibt höchstens den Besitz ab). Der Soll-Abgleich (6-h-Lauf, Boot-Abgleich) bewertet besitz-bewusst wie
  bei `usb_file_transfer` der USB-Auto-Sperre: die temporär abgeschaltete Kamera ist weder „zuviel“ noch abweichend,
  und der Abgleich schaltet ohnehin nur Soll-IDs ein. Fehlerbild wie beim Mikrofon: ein nicht wirksames Abschalten
  ist nur eine Abweichungszeile im Protokoll, ein gescheitertes Wiedereinschalten ein Ausfall (Warnung) und wird im
  nächsten Lauf (Display an/aus, Nachprüfung, 6-h-Takt) wiederholt. Kein Anruf-Bezug: Videotelefonie am
  Sperrbildschirm ist kein Ziel (dokumentiert im Hinweistext). Eigenschaftstest (600 Folgen): nie aktiv bei Wert aus,
  nach `ENTSPERRT` frei, nie Rücknahme/Besitz bei `camera_dpm` im Soll. Debug: `automatik_werte --ez kamera true`.

**Pro-App-Menü (`f/proapp`):**

- **Pro-App-Menü, Mobilfunkdaten je App sperren:** Neuer Abschnitt „Mobilfunkdaten“ auf der Detailseite jeder App
  (`setMeteredDataDisabledPackages`, API 28, Device Owner): die App bekommt auf gemessenen Netzen (Mobilfunk,
  als gebührenpflichtig markiertes WLAN) kein Netz, im Heim-WLAN weiter. Sperren ist eine Verschärfung (ohne PIN,
  Prüfstelle L3 wie beim Pausieren), Freigeben eine Lockerung (frischer Nachweis, nur Oberfläche). Weil Android die
  ganze Liste ersetzt, liest der Pfad zuerst `getMeteredDataDisabledPackages`, bildet Vereinigung/Differenz
  (Fremdeinträge bleiben) und schreibt dann vollständig; ist die Liste nicht lesbar, schreibt er nichts (FEHLER).
  Rücklesen je Paket: nicht in der Liste ⇒ ABWEICHUNG, von Android im Rückgabewert abgelehnt ⇒ ABWEICHUNG, nicht
  lesbar ⇒ UNLESBAR; der Merker (`paket#MOBILDATEN`) bleibt dann stehen. Soll in `apps.json`
  (`mobildatenGesperrt`); der App-Abgleich (Dienststart, 6 h, Paket-Signale) setzt eine verlorene Sperre über
  den Pfad nach (Herkunft REAKTION, `SOLL_ABWEICHUNG`), zieht bei Merker nach und lockert nie. Deinstallation
  ⇒ Eintrag verlässt das Soll (wie Pausieren).
- **Pro-App-Menü, Browser härten:** Bei neun Chromium-Browsern (`com.android.chrome`, `org.chromium.chrome`,
  `app.vanadium.browser`, `org.bromite.bromite`, `org.cromite.cromite`, `com.brave.browser`,
  `com.vivaldi.browser`, `com.kiwibrowser.browser`, `com.microsoft.emmx`) setzt „Browser härten“ ein **festes**
  Chrome-Enterprise-Policy-Profil als App-Restriktion (`setApplicationRestrictions`): Passwortspeicher, Autofill
  (Adressen, Karten), Browser-Anmeldung (`BrowserSignin=0`), Sync, Nutzungsstatistik, URL-Datenerhebung,
  Suchvorschläge, Werbung aus; `HttpsOnlyMode=force_enabled`, `DnsOverHttpsMode=automatic`,
  `BlockThirdPartyCookies`, `SitePerProcessAndroid`, Standort „nachfragen“ (3), Benachrichtigungen blockiert (2),
  Entwicklertools und Remote-Debugging aus. Edge bekommt nur die gemeinsamen Schlüssel. Bewusst nicht gesetzt:
  Inkognito, Safe Browsing, Übersetzen, PDF, WebRTC-IP-Handling (Begründung in `kern/waechter/Browserhaertung`).
  Fremde Schlüssel im Bündel bleiben beim Härten und Zurücknehmen erhalten; besteht das Bündel nur aus Vigils
  Schlüsseln, ist es nach dem Zurücknehmen leer. Rücklesen Schlüssel für Schlüssel (`getApplicationRestrictions`);
  abweichende Policy-Namen stehen in der Schrittzeile. Soll `browserGehaertet`, Abgleich und Deinstallation wie
  bei den Mobilfunkdaten. Die Werte-↔-Bundle-Übersetzung (`geraet/Browserbuendel`) schreibt nie ein halb
  übersetztes Bündel (unbekannte Typen ⇒ `Fremdwert` ⇒ FEHLER vor dem Setzen).
- **Pro-App-Menü, System-Apps pausierbar:** Die Apps-Liste enthält jetzt auch vorinstallierte System-Apps,
  gekennzeichnet („System-App“) und standardmäßig ausgeblendet – neuer Filter-Chip „System“; unter „Pausiert“ und
  „Abweichung“ erscheinen sie immer (kein Eingriff bleibt unsichtbar). System-Apps lassen sich pausieren (Hinweis
  „System-App – Pausieren kann Gerätefunktionen stören; Notruf-, Telefonie- und Systempakete sind geschützt.“), ihre
  Mobilfunkdaten sperren und – bei Chromium – härten; die Prüfstelle L3 bleibt unverändert die Schutzliste
  (Einstellungen, SystemUI, Telefonie, GMS, Launcher, Dialer, Tastatur, Installer, Notfallpakete, Vigil). **Rechte
  verweigern bietet die Seite für System-Apps nicht an** (zurückgeben schon). Lehnt Android das Pausieren ab
  (Rückgabe von `setPackagesSuspended`), steht in der Schrittzeile „– von Android abgelehnt“ (Ergebnis FEHLER,
  Merker bleibt). Die App-Prüfung ignoriert System-Apps weiter (keine Befunde).
- **Debug:** `AenderungDebugReceiver` kennt `mobildaten`, `browser`, `proapp_lesen` (`--es paket`, `--ez ziel`).

**Auswerter (`f/auswerter`, kein neuer Wächter, keine neue Ereignisart):**

- **Auswerter „Netzverkehr“ (Domains je App):** Jeder vom Netzprotokoll (#58, `network_logging`) abgeholte Stapel
  geht zusätzlich an `kern/auswertung/Netzverkehr` und wird in `waechter/netzverkehr.json`
  (`:daten/NetzverkehrSpeicher`) gezählt: je App die angefragten Hostnamen (`DnsEvent.hostname`, vereinheitlicht)
  mit erstmals/zuletzt/Anzahl, dazu je Tag nur die **Zahl** der Verbindungen ohne DNS-Namen – `:geraet/Netzprotokolle`
  vergleicht die Zieladresse einer `ConnectEvent` im Speicher mit den DNS-Antworten **desselben Stapels**
  (neues Feld `Netzeintrag.ohneName`, Loopback zählt nicht); Adressen und Ports landen nicht in der Auswertung.
  Fenster statt Löschfunktion: jedes Schreiben beschneidet auf 30 Tage (nach `zuletzt`), 300 Domains je App, 150
  Apps; der 6-h-Lauf (`Netzverkehrdienst.pflegen`) wendet das Fenster auch ohne neuen Stapel an.
  **Grundlinie:** Knopf „Grundlinie jetzt festlegen“ (frische PIN) friert die Domains je App ein, danach ist jede
  weitere Domain „neu seit Grundlinie“ und wird je Stapel gezählt; ohne Grundlinie lernt der Auswerter 7 Tage ab dem
  ersten Stapel und legt sie dann selbst fest (Zeitpunkt entscheidet, nicht der Lauf). **Schalter „Domains
  aufzeichnen“** (Standard: an, solange `network_logging` im Soll ist; unlesbares Soll ⇒ aus; Umschalten nur mit
  PIN; Zeile SICHERHEIT ohne Domains). Seite „Netzverkehr“: App-Liste (Name, Domains, davon neu, Verbindungen ohne
  Namen), Detail je App (zuletzt gesehen zuerst, Markierung „neu“, Filter „Nur neue“), Hinweise zu den Grenzen.
  Kein Ereignis je Domain, keine Domain im Log/Protokoll. **Datenschutz:** `netzverkehr.json` ist nicht im Export
  (Konsist `AuswerterRegelnTest`), nicht im Backup und wird mit „Protokoll löschen“ (E-108) zusammen mit dem
  Netzprotokoll entfernt. Die 30 Tage gehen über die 7 Tage von E-14 hinaus – neue Invariante **E-14a**, vom Autor am
  16.10.2026 beschlossen (Entscheidung 2 in `docs/changelog-teile/ENTSCHEIDUNGEN.md`).
- **Entsperr-Chronik:** Die Ablage des Wächters `SICHERHEITSPROTOKOLL` ist in `Dienste` mit
  `Entsperrdienst.ablage(...)` umhüllt – alles, was der Wächter sichert (laufend und vor dem Neustart), geht auch an
  `kern/auswertung/Entsperrchronik`: `KEYGUARD_DISMISSED` = entsperrt, `KEYGUARD_DISMISS_AUTH_ATTEMPT` = Versuch
  ok/fehlgeschlagen mit Methode, `KEYGUARD_SECURED` = gesperrt. Methode laut SDK-Doku `SecurityLog`
  (compileSdk 37): Feld [1] **1 = starke Methode (PIN/Muster/Passwort), 0 = sonst (Biometrie)** – nicht „2 =
  Biometrie“; `KEYGUARD_DISMISSED` übernimmt die Methode eines erfolgreichen Versuchs ≤ 10 s davor. Speicher
  `waechter/entsperrungen.json` (`:daten/EntsperrSpeicher`), Fenster 30 Tage / 3 000 Einträge, Doppelte fallen weg.
  Seite „Entsperr-Chronik“: Tagesübersicht (Datum, Entsperrungen, Fehlversuche, erste/letzte Entsperrung, davon
  nachts 23–6 Uhr Ortszeit als Badge), Detail je Tag als Liste; Hinweis „braucht `security_logging`, vor dem
  Einschalten keine Daten“.
- **Debug:** neuer `AuswerterDebugReceiver` (nur `src/debug`, DUMP): `netzverkehr_einspeisen`,
  `netzverkehr_grundlinie`, `netzverkehr_pflegen`, `netzverkehr_stand`, `entsperr_einspeisen`, `entsperr_stand`.
- **Tests:** `:kern` `NetzverkehrTest` (11, inkl. Eigenschaft Obergrenzen/Fenster), `EntsperrchronikTest` (5);
  `:daten` `AuswerterSpeicherTest` (4: Roundtrip, keine Adresse/Port in der Datei, Fenster, unlesbar heilt, nicht im
  Export, „Protokoll löschen“); `:ui` `AuswerterComposeTest` (7, u. a. Grundlinie nur mit PIN gegen echte
  `Nachweisstelle`), Roborazzi `netzverkehr`, `netzverkehr_app`, `entsperrchronik`, `entsperr_tag` hell/dunkel (neu,
  feste Zone Europe/Berlin); Konsist `AuswerterRegelnTest` (3: Aufbewahrung ≤ 30 als Konstante, Speicher nur durch
  das Fenster, Export kennt beide Dateien nicht).

**Nutzer/Leihnutzer (`f/nutzer`):**

- **Leihnutzer (ephemerer Nebennutzer für Grenze, Werkstatt, Verleihen):** Neue Seite *Einstellungen › Leihnutzer*
  und QS-Kachel „Leihnutzer“. Mit frischer PIN (`Nachweisstelle.mitPin`) legt Vigil als Device Owner einen leeren
  Nutzer an (`createAndManageUser` mit genau `MAKE_USER_EPHEMERAL | SKIP_SETUP_WIZARD`, Name frei, Vorgabe „Gast“,
  höchstens 40 Zeichen, einzeilig) und wechselt hinein (`switchUser`). Android verwirft ihn samt Daten beim
  Abmelden, beim Wechsel zurück und spätestens beim nächsten Neustart; Vigil ruft nie `removeUser` auf (Konsist
  „kein Löschcode“ erfasst jetzt auch `removeUser`). Ein vorhandener eigener Leihnutzer wird nicht verdoppelt –
  der Knopf wechselt dann nur hinein. Fail-closed mit „Nicht möglich – Vigil änderte nichts: …“: Lage unlesbar,
  nicht im Hauptnutzer, kein Device Owner, Gerät ohne Mehrnutzer, Kiosk aktiv, `no_user_switch` (sonst fehlte der
  Rückweg), ein anderer (fremder) Nebennutzer existiert, Nutzerlimit (von Android beim Anlegen gemeldet,
  `USER_OPERATION_ERROR_MAX_USERS`), Name ungültig, Android lehnt ab. `add_user` im Soll hindert nicht (der Device
  Owner legt an der Restriktion vorbei an, AOSP `createUserEvenWhenDisallowed`); Vigil hebt nie eine Restriktion
  auf. Regeln in `kern/nutzer/Leihnutzer.kt` (`Leihnutzerregel`, `Leihnutzerstart`), Systemaufrufe nur in
  `:geraet/Leihnutzer.kt`.
- **Grundschutz im Leihnutzer:** Startet Vigil im Nebennutzer (dort Profile Owner), setzt es lokal und idempotent
  genau `no_install_unknown_sources`, `no_debugging_features`, `no_config_credentials` – sonst nichts. Im
  Nebennutzer laufen keine Dienste, Wächter, Takte, Alarme oder Boot-Abgleiche (`LaufzeitWirt.betrieb = false`),
  alle Kacheln sind „nicht verfügbar“, die App zeigt nur die Seite „Das ist ein Leihnutzer“ mit Rückweg-Hinweis.
- **Neue Ereignisart `LEIHNUTZER`** (Hinweis, Pflichtfeld `schritt` = `angelegt`/`gestartet`, nie der Name):
  Reaktion nur `MELDEN` (in `AUSNAHMEN_GRUNDMENGE` – eine Reaktion während des Nutzerwechsels würde den
  Hauptnutzer ändern), Meldetitel „Leihnutzer angelegt“/„Leihnutzer gestartet“ (de/en). `onUserAdded` (W-11)
  meldet den eigenen, binnen 2 Minuten mit PIN angelegten Leihnutzer nur als Protokollzeile statt GEFAHR.

**Befunde des Emulatortests 16.10.2026:**

- **N14 Befund B-1 behoben (Direct Boot, `f/automatik`):** Die Policy-Engine sendet
  `DEVICE_POLICY_SET_RESULT`/`…_CHANGED` beim Gerätestart **vor** der Nutzerentsperrung; der `RichtlinienEmpfaenger`
  war nicht `directBootAware`, die Rückrufe gingen verloren. Jetzt ist er `directBootAware`; im Direktstart
  (`UserManager.isUserUnlocked == false`, unlesbar zählt als gesperrt) schreibt er den Rückruf – nur
  Policy-Identifier, Ergebniscode, Art und Zeitstempel, nie Zusatzangaben oder Zielnutzer – in einen Puffer im
  Device-Protected-Speicher (`richtlinien_direktstart.json`, `:daten/Richtlinienpuffer`, höchstens 50 Einträge, die
  ältesten fallen weg und werden gezählt). Kein CE-Zugriff, kein Strang, keine Laufzeit im Direktstart: auch
  `VigilApplication` verschiebt ihren Start bis `ACTION_USER_UNLOCKED` (`laufzeit/anker/Direktstart`). Nach der
  Entsperrung leert der neue Boot-Schritt „Richtlinien-Rückrufe aus dem Direktstart“ (Auslöser `BOOT_COMPLETED`,
  direkt nach dem Soll-Abgleich) den Puffer und gibt die Einträge mit ihren ursprünglichen Zeitstempeln als normale
  Signale `RICHTLINIE` an den `Richtlinienrueckruf` (Zustandszeile bei Fehler/Überstimmung, sofortiger
  Soll-Abgleich). Bei entsperrtem Gerät bleibt der bisherige Weg (direkt einreihen). Neue Konsist-Regeln: der
  Richtlinien-Empfänger reiht nur ein oder puffert (Sperrzustand vor jedem Zugriff auf die Application), er ist die
  einzige `directBootAware`-Komponente der Projekt-Manifeste, und `VigilApplication.onCreate` greift vor der
  Entsperrung auf nichts zu.
- **B-3 teilweise behoben, englische Oberfläche (`f/nutzer`):** Die Startseite zeigte ausgefallene Wächter, die
  Exporterinnerung und „nur n prüfbar“ (Auswege) auf Deutsch, weil Kern-Strings durchgereicht wurden. Jetzt liefert
  die Bedienung `Waechter`-Werte bzw. ein strukturiertes `Exporthinweis` (keiner/nie/alt/voll/voll-unbekannt) und
  die UI übersetzt (`Kerntexte.waechter`, `exporthinweisText`, `ue_ausweg_nur`); ebenso der Hinweis auf der
  Export-Seite. Weitere deutsche Kern-Texte in englischer Oberfläche (Signaturstatus, Exportprüfungs-Gründe,
  Gesundheits-Ausfälle, Wochenbericht u. a.) bleiben offen – Liste in `docs/changelog-teile/nutzer.md` Abschnitt 6.
- **Emulatortest Runde 2 (16.10.2026, 1 Kern/4 GB, API 35, Debug + r8test) – grün mit Befunden**, Bericht
  `docs/GERAETETEST-EMULATOR-2026-10-16-RUNDE2.md`: Kamera bei Sperre (Sperre/Rücknahme, `camera_dpm` im Soll ohne
  Rücknahme), Direct-Boot-Puffer B-1 (0× „Couldn't find any receivers“, Boot-Schritt „1 abgeflossen“), Mobilfunkdaten je
  App (`dumpsys netpolicy`, L3-Verweigerung), Browser härten (Setzen/Zurücknehmen in `chrome://policy`), System-Apps
  pausieren (YouTube pausiert, Settings geschützt, überlebt `uninstall-system-updates`), Netzverkehr (synthetisch und
  echt, `dpm force-network-logs` funktioniert, Export ohne Domains), Entsperr-Chronik, Leihnutzer (EPHEMERAL,
  Grundschutz 3/3, Rückkehr), Installer-Herkunft (Wechsel ⇒ WARNUNG), Bluetooth (Emulator: Adapter an, 0 Geräte),
  Tracker-Scan (YouTube: 3 Signaturen), Boot-Abgleich 11/0, r8test (Install über Debug, Reboot, 41/41 Restriktionen,
  kein App-Log). Befunde: **B-4 behoben** – die Leihnutzer-Kachel trug nur `NEW_TASK`, bei laufender App verwarf Android
  den Intent („current task has been brought to the front“), jetzt wie der Melder `CLEAR_TOP | SINGLE_TOP`; **B-2** –
  Chrome 124 kennt `DefaultNotificationsSetting`, `DeveloperToolsAvailability`, `PromotionsEnabled`,
  `RemoteDebuggingAllowed` nicht („Unknown policy“), `DefaultNotificationsSetting` in `AM_GERAET_ZU_PRUEFEN`
  aufgenommen; **B-1 (gering)** – eine mobilfunkgesperrte App verliert die Sperre nach Deinstallation + Neuinstallation
  (Android bindet die Sperre an die alte UID, Vigil nimmt die App aus dem Soll; inzwischen behoben, siehe „Befunde
  Emulatortest Runde 2 behoben“); Hinweise:
  `com.android.shell` nicht in L3 (pausierbar), gemeinsame UIDs erscheinen als `com.google.uid.shared:<uid>`, Chrome ohne
  Tracker-Signaturen, Play-Dienste übersprungen (`ZuGross`), nach ENTSPERRT 9 ZUSTAND-Zeilen „Richtlinie … aufgehoben“
  (Rauschen), Sprache-Zeile zeigt „German“ bei englischer Oberfläche. Emulator-Grenzen: Leihnutzer-Oberfläche (Nutzer 10)
  nicht lesbar, gemessenes WLAN nicht simulierbar, Boot-Integrität Ausfall erwartet.

### Befunde Emulatortest Runde 2 behoben (16.10.2026)

- **B-1 Mobilfunkdaten-Sperre nach Neuinstallation (Fehler, behoben):** Android hält den Paketnamen in
  `getMeteredDataDisabledPackages`, sperrt aber nur die alte UID. Jetzt (verschärfend, ohne PIN): (a) das Soll
  `Appstand.mobildatenGesperrt` bleibt bei Deinstallation stehen (`Appbindung.pflegen`/`vergessen`; Aufheben bleibt
  die Lockerung mit PIN im Pro-App-Menü); (b) `PACKAGE_ADDED`/`PACKAGE_REPLACED` eines Pakets im Mobildaten-Soll
  ruft vor den Wächtern `Waechterbereich.paketInstalliert` ⇒ `Dienste.mobildatenErneuern` ⇒ Änderungspfad
  `Auftrag.Mobildaten(…, erneuern = true)`, Herkunft Reaktion, L3 wie sonst: der Paketpfad schreibt die Liste erst
  **ohne** und dann **mit** dem Paket (Android ordnet Namen nur beim Schreiben einer UID zu), Schrittzeile
  „Mobilfunkdaten sperren (neu installiert)“; (c) Rücklesen und der App-Abgleich bleiben wie gehabt (fehlt der Name
  nach der Neuinstallation ganz, setzt der Abgleich ihn nach). Entscheidung 16 entsprechend aktualisiert.
- **B-3 `com.android.shell` in L3:** das adb-Shell-Paket ließ sich pausieren (Android lehnt nicht ab) – ein
  Aussperr-Risiko für adb und Fehlerberichte. `L03Pakete.SYSTEM_PAKETE` um `com.android.shell` erweitert (wie die
  Telefonie-Pakete aus C-08 eine Vigil-Ergänzung; die Warden-Vektoren `l3_l4.json` enthalten das Paket nicht und
  bleiben unverändert grün). Folge für den Test „von Android abgelehnt“: dafür braucht es jetzt ein anderes nicht
  pausierbares Paket.
- **B-5 gemeinsame UID im Netzverkehr:** Schlüssel der Form `<sharedUserId>:<uid>` (so nennt das Netzprotokoll Apps
  mit gemeinsamer UID) werden **nur zur Anzeige** aufgelöst: `:waechter/Paketlage.uidPakete` (`getPackagesForUid`,
  sortiert), `Netzverkehrlage.gemeinsam`; die Liste zeigt den App-Namen des ersten Pakets „(+n weitere)“, das Detail
  alle Pakete („Gemeinsame UID, Verkehr gilt für alle: …“). Gespeichert bleibt der UID-Name: Android ordnet den
  Verkehr der UID zu – ihn einem Paket zuzuschlagen oder je Paket zu verdoppeln wäre falsch.
- **B-7 Rauschen nach ENTSPERRT:** Der Gerätezugriff (`AndroidDpmZugriff`, Nutzer-Restriktionen, Kamera,
  Keyguard-Merkmale – Änderungs- und Laufzeitpfad gehen beide hindurch) vermerkt den Policy-Identifier vor dem
  Setzen in `laufzeit/takt/EigeneRichtlinien` (Laufuhr, 30 s Frist, höchstens 200 Vermerke). Der N14-Rückruf
  (`Richtlinienrueckruf`, auf dem Strang – der Empfänger reiht weiter nur ein) schreibt für „aufgehoben“ zu einer
  eigenen Änderung in der Frist keine Zustandszeile und stößt keinen Abgleich an, er zählt nur
  (`eigeneUnterdrueckt`, Logzeile). Fremde Aufhebungen, Konflikte und Ablehnungen (auch bei eigener Änderung – dann
  gilt Vigils Wert nicht) bleiben wie bisher sichtbar.
- **B-8 Sprache-Zeile:** Ursache war die englische Übersetzung des festen Werts („German“). Vigil hat keine eigene
  App-Sprache (keine `localeConfig`, kein `setApplicationLocales`), die Oberfläche folgt dem System; wirksam ist die
  Sprache der gewählten Ressourcen. Die Zeile heißt jetzt „folgt dem System (Deutsch)“ bzw. „follows the system
  (English)“. Roborazzi `einstellungen_hell/_dunkel/_200` neu aufgenommen. Die deutschen Protokolltexte in englischer
  Oberfläche (gespeicherter Text) bleiben bekannt offen.
- **B-6 Tracker-Scan, Größengrenze:** Kriterium ist jetzt die **entpackte DEX-Gesamtgröße** (`ZipEntry.size` aus dem
  Zentralverzeichnis, ohne Entpacken) statt der APK-Größe. Der Scan springt über das Zip-Verzeichnis direkt in die
  `classes*.dex` und liest dort nur String-/Typtabelle; Ressourcen, `lib/` und `assets/` (bei den Play-Diensten der
  Großteil der 240 MB) liest er nie. Die Grenze bleibt 150 MB (DEX) statt einer Anhebung auf 300 MB APK: die Laufzeit
  hängt an den DEX-Bytes, der Speicher an den vom `Dexleser` begrenzten Tabellen, und das Zeitbudget (erste App 30 s,
  sonst Zeitende ⇒ „nicht geprüft“) schützt den Strang ohnehin. Unbekannte Eintragsgröße zählt als „zu groß“
  (fail-closed). Hilfetext angepasst („mehr als 150 MB Code (DEX)“), Roborazzi `waechter_tracker_*` neu aufgenommen.
  Ob die Play-Dienste am Core-M6 im Budget durchlaufen, ist dort zu prüfen.
- **Tests:** `PaketpfadMobilBrowserTest` (erneuern ⇒ zwei Schreibvorgänge ohne/mit Paket, ohne erneuern einer),
  `AppAbgleichMobilBrowserTest` (Soll bleibt nach Deinstallation, Neuinstallation ⇒ nachgesetzt),
  `WaechterbereichTest` (Paket-neu/-ersetzt-Signal), `PruefstelleTest` (L3 schützt `com.android.shell`),
  `GemeinsameUidTest` (Robolectric `setPackagesForUid`), `AuswerterComposeTest` (Anzeige „(+2 weitere)“, Detail),
  `RichtlinienrueckrufTest` (eigener Rückruf in der Frist ⇒ keine Zeile, fremder/Konflikt/nach der Frist ⇒ Zeile),
  `EinstellungenSpracheTest` (de/en), `ApkTrackerScannerTest` (große Nicht-DEX-Einträge zählen nicht).

## 0.9.8 – Bericht-Umsetzung (Policies, Wächter, Funk/Sperre), Kiosk K-01…K-06, Pro-App-Menü, Richtliniensuche, F1–F3, Emulator-Befunde BF-01…BF-11 (versionCode 21) – 13.10.2026

- **Emulator-Gerätetest 2026-10-13 (BF-01…BF-11):**
  - **BF-02:** `organization_name` ist am Device Owner nicht mehr dauerhaft „offen“: verweigert Android das Rücklesen
    (`getOrganizationName` ⇒ `SecurityException`), gilt die Maßnahme über Schreiberfolg und Merker als bestätigt;
    die Meldung „Gespeichert, aber noch nicht wirksam“ entfällt.
  - **BF-04:** Der Boot-Abgleich ohne Device Owner (frische Provisionierung) ist „wartet“ statt Ausfall und läuft
    nach, sobald die Geräteverwaltung bereit ist; ein stehender Boot-Ausfall wird bei „Jetzt prüfen“ nachgeprüft
    und räumt sich beim Erfolg ab.
  - **BF-01:** Eine offene Soll-ID, die das Gerät inzwischen rückgelesen wie gewollt hat, wird vom Änderungspfad und
    vom Soll-Abgleich bestätigt (`soll.offen` wird bereinigt).
  - **BF-03:** Die Richtlinien-Detailseite liest nach „Jetzt wieder einschalten“ (Fristaktion) Soll und Ist neu.
  - **BF-05:** Stichwörter werden nur am Wortanfang gefunden („adb“ trifft nicht mehr „adblock“).
  - **BF-06:** Hilfetext der Rechte-Zeile korrigiert (entzogene Sensorrechte gibt Vigil nie zurück).
  - **BF-07:** Deinstallation vergisst Freigabe, Vertrauen, Pausierung, entzogene Rechte und Merker der App sofort
    (`Appbindung.vergessen`, Signal `PAKET_ENTFERNT`).
  - **BF-08:** Zero-Trust einzeln eingeschaltet stößt sofort einen Gesamtlauf an (Grundlinie ohne Zeitfenster).
  - **BF-09:** Leerer Navigationsstapel führt zurück auf die Startseite statt auf eine leere Oberfläche.
  - **BF-10:** „ab M4“/„from M6“ aus den Richtlinientexten entfernt (de/en), Test gegen Meilenstein-Reste.
  - **BF-11:** Kein Codefehler (Selbstschutz); Absturzschleife über Kern-Tests K-06 und Debug-Befehl `wachhund_test`.

- **F3: Patchstand-Wächter (`PATCHSTAND`).** Liest `Build.VERSION.SECURITY_PATCH` (Leser `:waechter`, Bewerter in
  `:kern`) beim Dienststart und im 6-h-Lauf: älter als 120 Tage ⇒ HINWEIS, älter als 240 Tage ⇒ WARNUNG (nur mit
  gestützter Zeit, sonst bleibt es HINWEIS; Hochwassermarke der Uhr verhindert „Patch wirkt jünger“). Ein nicht
  lesbares oder ungültiges Datum ist ein Ausfall (W-07), nie ein Erfolg. Keine neue Ereignisart: Befund als Zustand,
  WARNUNG zusätzlich als Mitteilung.
- **F1: befristete Lockerung.** Im Dialog der Richtlinienseite wählbar: 15 min, 1 h, 4 h, 24 h oder dauerhaft (wie
  bisher). Der Merker (`fristen.json`, nur IDs und Zeiten) steht vor der Lockerung; Rücknahme als Verschärfung
  (Herkunft REAKTION, durch die Prüfstelle) per WorkManager, im 6-h-Lauf, beim Boot und beim Entsperren. Nach einem
  Neustart gilt die Frist als abgelaufen. Abbrechen und Verlängern nur mit frischer PIN; Liste „Befristete
  Lockerungen“ auf der Richtlinienseite.
- **Pro-App-Menü:** `AppAbgleich` gleicht Soll und Ist der App-Regeln im App-Prüfungs-Wächter ab; Appzeilen tragen
  `geschuetzt` (Urteil der Prüfstelle L3 für `PaketeSperren`).

- **F2: Smart Lock / Trust Agents sperren.** Neue Katalog-Richtlinie `trust_agents_disabled` (Festung, Keyguard-Bit
  `KEYGUARD_DISABLE_TRUST_AGENTS`, Risiko Komfortverlust, nicht aussperr-relevant). Ein Trust Agent (vertrauenswürdiger
  Ort/Gerät, am Körper) hält das Gerät sonst ohne PIN entsperrt. Setzen/Rücklesen wie die anderen Keyguard-Bits
  (Bitfeld, Fremdbits und Biometrie bleiben erhalten). Katalog jetzt 54 IDs (Kern 27, Experte unverändert 20).

- **P-02/P-03 (Prüfstelle/Änderungspfad):** Eine Reaktion prüft das Rückbau-Trio nur noch, wenn sie es
  **vervollständigt** – ein alter Export oder 0 Codes bei schon vollständigem Trio blockiert die Schutzreaktion nicht
  mehr (Profil bleibt streng). Eine Reaktion ist kein Alles-oder-nichts mehr: verweigert die Prüfstelle einzelne IDs
  (L3/L4/L5/L8/L11), werden genau diese zurückgestellt (Schrittbericht `NICHT_AUSGEFUEHRT`, im Soll, **offen**, vom
  Abgleich nachgeholt) und der Rest läuft; bleibt nichts Wirkendes, bleibt es bei der Ablehnung.
- **P-13:** Ist die Absicherung einer Verschärfung nach dem Setzen `ABWEICHUNG`/`UNLESBAR` (L8: `auto_time` vor
  `config_date_time`), wird die abgesicherte ID nicht ausgeführt.
- **P-15:** Verschärfungen mit Vandalismus-Potenzial (`install_apps`, `uninstall_apps`, `apps_control`,
  `location_enforce`) verlangen aus der Oberfläche den frischen Nachweis (`Aenderungen.VANDALISMUS_IDS`); Kachel
  verweist auf die App.
- **P-12:** Stellt der Soll-Abgleich das Trio bei 0 Codes her, steht ein Hinweis in der Kopfzeile des Vorgangs.
- **P-01:** Die Hochwassermarke steigt ohne Netzzeit-Bestätigung höchstens um die Laufzeit (nach einem Neustart um
  Laufzeit + 24 h); „Datum vor, Neustart, zurück“ vergiftet sie nicht mehr dauerhaft.
- **P-09/P-10:** PinBremse: im selben Boot zählt nur die Laufuhr (Zurückstellen der Wanduhr lässt eine abgelaufene
  Sperre nicht aufleben); Rest-Risiko „Wanduhr vorstellen + Neustart“ bleibt und ist dokumentiert. Biometrie hebt eine
  laufende PIN-Sperre nicht mehr auf.
- **W-01:** `USB_BEI_SPERRE` wird auch bei verbundenem vertrautem AOA-Zubehör ausgelöst (nur Stufe HINWEIS statt
  GEFAHR) – die host-gesendete Kennung hebelt den Forensik-Neustart nicht mehr aus. Kehrseite: mit `forensik_schutz`
  startet das gesperrte Gerät auch beim Anstecken an ein Autoradio neu.
- **W-15:** Ein bloßer Netzverlust gibt WLAN-Schalter/Mobilfunk-Einstellungen der Diebstahl-Sperre erst nach 60 min
  frei (vorher 5 min); fehlender Mobilfunkweg (SIM, Flugmodus, Daten) wie bisher sofort, die Freigabe steht als Zeile
  im Protokoll.
- **Hotspot/Diebstahl-Sperre:** Texte korrigiert (ein laufender Hotspot wird beim Ausschalten des Displays beendet und
  nicht wiederhergestellt; „ab M5“ entfernt). V-6: Display aus ohne bestätigte Displaysperre prüft nach 10 s erneut
  (`Eingang.SperrePruefen`) statt sofort zu sperren; unlesbar bleibt fail-closed. V-2: neuer Automatik-Wert
  `hotspotBeiSperre` („Hotspot bei Sperre nicht beenden“, Seite Automatik, mit PIN): die Diebstahl-Sperre setzt dann
  `no_config_tethering` nicht. F-06: Boot mit unlesbarem Sperrzustand sperrt (fail-closed). F-03 dokumentiert:
  `no_config_bluetooth`/`no_config_wifi` sperren die Konfiguration, nicht die Ein/Aus-Schalter der Schnellkacheln
  (nicht am Gerät geprüft).

## 0.9.7 – Anzeige auf dem Sperrbildschirm (Offen 22), DNS-Wächter `bootZaehler` (versionCode 20) – 13.10.2026

- **Neu: Organisationsname und eigener Sperrbildschirm-Text einstellbar** (Einstellungen › „Anzeige auf dem
  Sperrbildschirm“). Zwei wertabhängige Katalog-Richtlinien (Experte, Standard aus; der Experte-Bereich steht damit an
  der E-10-Grenze von 20): `organization_name` (`DevicePolicyManager.setOrganizationName`; steht im
  system-gerenderten Satz „Dieses Gerät wird von <Name> verwaltet“ – der Satz selbst ist nicht änderbar, die Seite sagt
  das) und `lockscreen_info` (`setDeviceOwnerLockScreenInfo`, ersetzt den Besitzer-Text der Einstellungen). Leer =
  Systemstandard (`null`). Risiko `EMPFOHLEN`, ohne Prüfregel: kosmetisch, nie aussperrend.
- **Regeln (`:kern` `Anzeigetexte`):** Name höchstens 60, Text höchstens 200 Unicode-Zeichen und 3 Zeilen; getrimmt;
  nur druckbare Zeichen (Steuer-, Format-, Trenn-, Privat- und nicht zugewiesene Zeichen abgelehnt, Zero-Width-Joiner
  der Emoji-Sequenzen erlaubt); im Namen kein Zeilenumbruch. `Einstellwerte.mangel()` lehnt Ungültiges ab, `WerteSpeicher`
  speichert es nie und liest eine manipulierte Datei fail-closed (wirft).
- **Maßnahme (`:geraet`):** Ist = „Wunsch im Gerätemerker **und** Gerät hat genau den Soll-Wert“ (wie `auto_time` auf
  API 35) – so ist ein unberührtes Gerät bei leerem Soll-Wert nie „an“ (keine ungefragte Übernahme ins Soll). Leer und
  `null` sind am Gerät gleich. Der Soll-Abgleich (Boot, 6 h, nach App-Update) stellt einen abweichenden Wert
  wieder her. `DpmZugriff` bekommt vier Methoden (lesen/setzen je Wert), nur in `:geraet` gesetzt.
- **Änderungsregel:** Wie bei `private_dns_enforced` und den übrigen Maßnahmenwerten verlangt **jede** Wertänderung
  – auch Zurücksetzen auf Systemstandard – die frische PIN (`werteMitPin`), danach `Auftrag.Einzeln(id, true)` über den
  einen Pfad. Neu: Wird ein nicht leerer Text gespeichert, schaltet derselbe Auftrag die ID ein (Verschärfung, kein
  zweiter Nachweis); Zurücksetzen lässt die ID im Soll (Systemstandard wird erzwungen) – das Ausschalten ist die
  Lockerung im Katalog (mit Nachweis wie bisher).
- **Datenschutz:** Der Text ist Nutzerdaten. Klartext nur in `zustand/werte.json` (intern, nicht im Backup, nicht im
  Export); Protokoll, Log und `toString` von `Einstellwerte`/`Massnahmenwerte` kennen nur „Länge n ‹Prüfwert›“
  (SHA-256, 16 Hex-Zeichen, Muster E-105…E-110). `PRIVACY.md` ergänzt; die Seite warnt, dass der Text auf dem
  gesperrten Gerät für jeden sichtbar ist.
- **Oberfläche:** Neue Seite `ui.einstellungen.AnzeigeSeite` (Route `Anzeige`, `Seite.ANZEIGE`, Zeile in den
  Einstellungen, Link aus dem Richtlinien-Detail): zwei Felder mit Zeichenzähler (Text auch Zeilen), Speichern und
  Zurücksetzen (mit PIN), Vorschau mit gekennzeichnetem Systemsatz, Zustand je Feld, Fehlerzustände (kein Device
  Owner, Gerät hat den Wert nicht übernommen, nicht lesbar); Beschriftungen, Überschriften, Live-Region; `values` und
  `values-en`; Referenzbild `anzeige_hell/dunkel.png`.
- **DNS-Wächter:** `Dnswaechter` bekommt den Boot-Zähler (`bootZaehler = zugriff::bootZaehler`) – der
  Rollback-Merker erkennt „derselbe Boot“ jetzt auch im Wächter (bisher nur in der Maßnahme).
- **Debug (nur `app/src/debug`):** `anzeige_setzen` und `anzeige_lesen` im `ExportDebugReceiver` (DUMP); Ausgabe nur
  als Länge und Prüfwert.
- **Tests:** `AnzeigetexteTest` (Grenzfälle Länge, Steuerzeichen, Zeilen, Emoji, Vermerk), `KatalogTest`
  (20 Experte, neue IDs), `MassnahmenTest` (53 Maßnahmen, Wert/leer/Merker/Abgleich/Fehler), `WerteSpeicherTest`
  (Altdatei, ungültig), `AnzeigeTest`/`AnzeigeEnglischTest` (ViewModel, Seite, Fehlerzustände, Barrierefreiheit).
  Die eingefrorenen Warden-Vektoren und ihre Prüfsumme sind unverändert – die IDs sind Vigil-eigen.
- **Version 0.9.7 (versionCode 20; Update-Probe 0.9.7-probe, vc 21).**

## Teil von 0.9.7 – Befundbereinigung `:daten`, Werkzeuge, Doku – 13.10.2026 (zuvor „Unveröffentlicht nach 0.9.6“)

- **`:daten` – „Protokoll löschen“ (E-108) löscht jetzt auch das Netzprotokoll:** `NetzprotokollSpeicher.loeschen()`
  (Datei + liegengebliebene Temp-Datei, idempotent); `DatenProtokoll.loeschen()` ruft es über den neuen optionalen
  Konstruktorparameter `beimLoeschen` **vor** dem Löschen der Kette auf (`Daten` verdrahtet es). Scheitert das
  Löschen des Netzprotokolls, bleibt die Kette und der Aufruf meldet den Fehler. Tests in
  `NetzprotokollSpeicherTest` und `ProtokollDateiTest`. `PRIVACY.md` entsprechend (Stand 0.9.6).
- **`:daten` – Attestierung (V-02-Nachtrag):** `Attestierungspruefung.befund(…, jetztMs)` prüft zusätzlich die
  Zertifikatsgültigkeit (`notBefore`/`notAfter`, ein Tag Toleranz für eine nachgehende Uhr) und liest
  `verifiedBootState` aus dem `RootOfTrust` der Key-Description (Info, **nicht blockierend**); abgelaufene oder noch
  nicht gültige Ketten gelten als „nicht attestiert“, nie als Absturz. Der Wert steht im `Attestierungseintrag`
  (`verifiedBootState`, additiv, ohne Migration). `pruefen(kette, challenge)` ohne Zeitpunkt bleibt unverändert.
  Neue Tests: `AttestierungsbefundTest` (Test-PKI mit RootOfTrust), `AttestierungsablageTest`.
- **`tools/protokoll-pruefen.kts/.sh`:** auf das aktuelle Zeilenformat umgestellt (`sig` ECDSA, `mac` weiter für
  Alt-Ketten; Hash über Rumpf + Auth-Feld wie `Kette.hash`), Schlüsselwechsel-Vermerk und Archiv-Hinweise; die
  Zeilen-/Feldprüfung folgt `Kette.lesen`. Das Shell-Skript liest die Laufzeit-Versionen aus dem POM des Compilers
  statt fester Pfade, wählt eine vollständig gecachte Kotlin-Version und meldet fehlende Jars klar; ein Lauf ohne
  Befund endet nie mit Exit 0. Neu: `tools/testdaten/protokoll/` (Fixtures, `erzeugen.py`) und
  `tools/protokoll-pruefen-selbsttest.sh`.
- **Build:** ktlint-Version nur noch im Catalog (`build-logic/konvention/build.gradle.kts` liest sie dort);
  `androidCompileSdk`/`androidMinSdk`/`androidTargetSdk` im Catalog, von den Convention-Plugins, `:testapk` und
  `:benchmark` gelesen. `tools/pruefen.sh`: `git rev-parse` fehlertolerant ohne Git-Repo.
- **Doku:** `docs/LIEFERKETTE-VERIFIZIERUNG.md` (Prozess für `gradle/verification-metadata.xml`);
  `gradle/verification-metadata.xml` erzeugt (SHA-256, 883 Komponenten; strikte Prüfung, Negativprobe bestanden); README (12 Module, Protokollprüfung); CHANGELOG-Abschnitte 0.9.4/0.9.5 aus STAND ergänzt;
  `docs/STAND.md`: Kurzstatus, E-9-Widerspruch markiert; Test-PINs in Berichten durch `[Test-PIN]` ersetzt.

## 0.9.6 – API-35-Fix `auto_time`, NTP pausiert, Organisationsname-Recherche (versionCode 19) – 11.10.2026

- **API-35-Fix `auto_time` (Befund mittel, M8-D6):** `ZeitSchalter.schalten` war beim Abschalten eine
  No-Op – `setAutoTimeEnabled(admin, true)` sperrte den Schalter „Automatische Einstellung“ in den
  Datumseinstellungen dauerhaft (ab API 35). Jetzt: aus = `setAutoTimeRequired(admin, false)`
  (Sperre aufheben, automatische Zeit bleibt an). API 36+ unverändert.
- **Gerätetests grün (docs/GERAETETEST-VIGIL-AUTOTIME-API35-2026-10-11.md):** Core-M6 (API 35,
  Crosscall-ROM): vc 19 installiert (DO erhalten, Boot-Abgleich 9/0), Fix-Zyklus an/aus AUSGEFUEHRT,
  Schalter entsperrt, Force-Test `settings put global auto_time 0` hält, Abgleich 16 IDs grün.
  Emulator (stock AOSP API 35): Zyklus an/aus AUSGEFUEHRT, UI schreibt `auto_time` 1→0→1,
  `ruecklesen auto_time` loggt, Abgleich 14 IDs grün, 0 ANR/0 Absturz. Befunde dokumentiert:
  B1 (M6-ROM: UI-Toggle schreibt den Global-Wert nicht), B2 (M6: `ruecklesen auto_time` schweigt),
  B3 (M6: 10-s-Bildschirm-Timeout, `svc power stayon` wirkungslos) – alle ROM-seitig, nicht Vigil.
- **NTP pausiert (Nutzer-Entscheidung):** Offen 21 ruht bis Android 16 auf dem Core-M6. Verifiziert:
  kein NTP-Code im Repo, keine Aufrufstelle; `ntp_server` auf dem M6 leer. In STAND.md auskommentiert.
- **Organisationsname-Recherche (Offen 22):** `DevicePolicyManager.setOrganizationName` (API 24, nur
  Device-Owner) kann den Organisationsnamen ändern, den der Sperrbildschirm anzeigt (ohne Namen:
  AOSP-Default „Dieses Gerät gehört deiner Organisation“). Systemseitig persistent; Umsetzung als
  Wert-Richtlinie + UI-Feld + Wächter offen.
- **Appbewertung (docs/BERICHT-APPBEWERTUNG-2026-10-11.md):** Alltag/Langzeittest GRÜN,
  Sicherheit GRÜN (0 ANR/0 Absturz, Boot-Abgleich nach Update 9/0, E-34 persistent, E-77, NEUSTART_BFU
  live, E-29 fail-closed, Selbstupdate, r8-Test, API-35-Fix; gelb: TalkBack echt, Kiosk-Notruf,
  Boot-Spur M6).
- **E-9 Release-Signatur erstmals genutzt:** Release-Key außerhalb des Repos
  (`~/.vigil-keys/keystore.properties` + `vigil-release.p12`), Fingerabdruck-SHA-256 in
  `tools/release-fingerprint.txt` hinterlegt (E-98). Erster Bau: `tools/release.sh` – Gate grün,
  assembleRelease, apksigner Schema v3 (+v2), Verify gegen den Fingerprint, apkanalyzer-Prüfung.
- Update-Probe jetzt 0.9.6-probe (vc 20).

## 0.9.5 – Tiefer Bugfind: H1, M1–M7, N1–N24 (versionCode 18) – 11.10.2026

Quelle: `docs/STAND.md` (Abschnitt „Tiefer Bugfind“), Bericht `docs/BERICHT-BUGFIND-2026-10-10.md`.

- **Alle 32 Befunde umgesetzt** (Nutzer-Go). **H1:** Notfall-Sperre nicht mehr über den
  Wiederherstellungscode-Pfad umgehbar. **M1:** „Protokoll löschen“ braucht eine frische PIN im selben Vorgang
  (`Nachweisfluss.mitPin` → `protokollLoeschenMitPin`). **M2:** Melder meldet einen stummgeschalteten GEFAHR-Kanal
  als Fehler. **M3:** Dnswaechter persistiert den Vor-Zustand (kein Privacy-Downgrade nach Prozesstod).
  **M4:** Protokoll-Archivierung/-Löschung crash-atomar (`.uebergang`-Marker, Heilung beim Start). **M5:** die
  Regelkürzung löscht den Manipulationsbeweis nicht mehr (Kürzung wird bei Kettenbruch verweigert). **M6:**
  PinBremse setzt abgelaufene Sperren nach Neustart nicht in voller Länge neu. **M7:** Wiederherstellungscodes
  verraten die Zahl der übrigen Codes nicht mehr.
- **N1–N24** (kleinere Befunde, u. a.): `selbstupdateOffen` fail-closed (`null`); Update-Dedup vergleicht `wandMs`
  mit; DNS-Loop-Guard über `laufMs`/Boot; Boot-Fallback fail-closed und nicht auf dem Hauptfaden; Notification-IDs
  sequentiell (N7); `kopf()` unterscheidet `null` von leer (N18, Fehler `ProtokollKopfFehlt`); Netzprotokoll mit
  Zukunfts-Obergrenze (N19); nur eine echte Schreibbestätigung zählt als „gelandet“ (N20); `pruefen()` liest Zeilen
  + Kopf in einem Lock (N22); dir-fsync + `@Synchronized` für Netz- und Sicherheitsprotokoll-Speicher (N23);
  `notfallAktiv()` fail-closed bei unlesbarem BOOT_COUNT (N24). Einzelheiten: STAND.md.
- **Regressionstests:** je Befund mindestens ein Unit-Test, neue Datei `AutomatikAusfuehrerTest.kt`,
  Warden-Vektoren/Arbitraries an die `selbstupdateOffen`-Domain (`null`) angepasst.
- **Gate grün** (`tools/pruefen.sh`); r8test-APK sauber (debuggable=false, keine Debug-/Simulator-Klasse).
- **Emulator-Live-Test grün** (`docs/GERAETETEST-VIGIL-BUGFIND-2026-10-11.md`): M5, N18, M4, N7, M6 (echter
  Reboot), H1, Seclog-Alarm. **Core-M6-Live-Test grün:** E-45-Live-Nachweis (Ausweg-Migration,
  `vigil_protokoll_sig` Stufe TEE, ATTESTIERT, signierter Export INTAKT mit `signatur=GUELTIG`, alte HMAC-Kette
  mit 72 Zeilen archiviert und intakt).

## 0.9.4 – E-111: Prüfmechanismus für Privates DNS; Emulator-Test „Nie am Emulator setzen“ (versionCode 17) – 10./11.10.2026

Quelle: `docs/STAND.md` (M8 Durchlauf 5 und 6), `docs/GERAETETEST-VIGIL-111-2026-10-10.md`,
`docs/GERAETETEST-VIGIL-M8-D6-2026-10-11.md`. (versionCode 17 abgeleitet aus Update-Probe 0.9.4-probe = vc 18.)

- **E-111 – Prüfmechanismus für wertabhängige Richtlinien (zuerst `private_dns_enforced`):** (1) Setzzeit-Prüfung
  durch die DPM-API (`PRIVATE_DNS_SET_NO_ERROR`, nie auf dem Hauptfaden); (2) **DNS-Wächter #68**
  (`laufzeit/takt/Dnswaechter`, Wächter `DNS_GESUNDHEIT`): Prüfung des aktiven Netzes über
  `NET_CAPABILITY_VALIDATED`, bei kaputtem DNS **automatisches Zurücksetzen** auf den vorherigen Zustand mit
  Protokollzeile und WARNUNG; (3) **Loop-Schutz:** Rollback-Merker `dns_rollback:<host>:<wandMs>` (24 h), fristnahes
  erneutes Setzen desselben Hosts wird verweigert. Nur der eigene Anbieter wird beobachtet.
- **Oberfläche:** DNS-Dialog als Anbieterliste (Quad9, Cloudflare, Google, AdGuard, Mullvad, NextDNS) plus „Eigene
  Adresse“; Hinweistext de/en; Wächter-Seite `DNS_GESUNDHEIT` unter „Abläufe“.
- **Befund und Fix:** Die DPM-API prüft den Anbieter im App-Prozess (TLS-Handshake auf 853); Vigil deklarierte
  kein `INTERNET`, damit war `private_dns_enforced` unwirksam. `INTERNET` ist jetzt in
  `:geraet/AndroidManifest.xml` deklariert – nur für diese Prüfung, Vigil-eigener Code baut keine Verbindung auf.
- **Tests:** `ModellTest`, `MassnahmenTest`, `DnswaechterTest` (9 Fälle), `WerteDnsTest` (4 Fälle);
  `tools/pruefen.sh` grün. Live am Emulator belegt (bogus-Host abgelehnt, Quad9 validiert, Watchdog-Rollback,
  Loop-Schutz).
- **M8 Durchlauf 6 (11.10.2026):** alle 10 „Nie am Emulator setzen“-Richtlinien live am Emulator getestet –
  10/10 grün, keine Code-Fehler; Live-Befunde u. a. `debugging` zerstört adb am Emulator, `self_protection`
  tötet den Prozess nicht. **Konsistenz-Fix:** `NIE_AM_EMULATOR` enthielt noch `private_dns_enforced` (seit E-111
  erlaubt) – aus der Liste entfernt (nur Debug-Befehl `stufe`).
- Update-Probe jetzt 0.9.4-probe (vc 18).

## 0.9.3 – E-45: Signaturen statt HMAC (versionCode 16) – 10.10.2026

- **E-45 umgesetzt (Nutzer-Go): Signaturen statt HMAC.** Der Protokollschlüssel ist jetzt ein
  ECDSA-P-256-Schlüsselpaar `vigil_protokoll_sig` (Keystore, SIGN|VERIFY, ohne Nutzer-Authentifizierung,
  mit Attestierungs-Challenge wie V-02). Auf dem Core-M6 attestiert das Paar gegen die gepinnte
  Google-Wurzel – der E-45-Mangel („nicht attestierbar“, damals: HMAC-Schlüssel ohne Kette) ist nach
  der Migration behoben. Am Emulator bleibt der Schlüssel SOFTWARE ⇒ „nicht attestierbar“ (erwartet).
- **Port:** `ProtokollSchluessel` ist `signieren(daten)` + `verifizieren(daten, sig)` – verify-basiert,
  nie byte-verglichen (ECDSA ist nicht deterministisch). `Kettenzeile` trägt `sig` (Base64); das alte
  `mac`-Feld bleibt **nur lesbar** für archivierte Ketten (E-38/E-45), `Kette.hash` deckt
  `sig ?: mac` ab, das Rumpf-Format `vigil-protokoll/1` bleibt (Verkettung der Alt-Ketten prüfbar).
  Eine Zeile mit altem HMAC ist mit dem Signaturschlüssel „nicht prüfbar“, kein Bruch.
- **Migration:** Der bestehende E-38-Ausweg (Bestätigungswort + frische PIN, Seite Export) migriert
  eine HMAC-Kette: alter HMAC-Schlüssel (`vigil_protokoll_mac`) und Signaturschlüssel werden
  gelöscht, die alte Kette unprüfbar archiviert, die neue beginnt mit dem verketteten Vermerk
  (Text unverändert, Rücklesen bleibt kompatibel). Vor der Migration meldet der Ausweg-Bewerter
  „Protokollschlüssel fehlt oder ist veraltet (E-38/E-45)“.
- **Export-Signatur-Schema:** `signatur.json` trägt `signatur` (ECDSA, Base64) statt `mac`,
  Verfahren `ECDSA-P256-SHA256`, Schlüssel `vigil_protokoll_sig`; ZIP-Format bleibt
  `vigil-export/1`. Alte HMAC-Exporte werden als „Signatur passt nicht (alter Schlüssel)“
  erkannt, alte unsignierte als „nicht prüfbar“. `Exportbefund.mitMac` heißt `mitSignatur`.
- **Strings:** Ausweg-Abschnitt, Lage/Start („fehlt oder veraltet“), de/en; `ex_ohne_mac` →
  `ex_ohne_signatur`.
- **Tests:** `FakeProtokollSchluessel` mit echte EC-Paar (signieren/verifizieren);
  `ProtokollTest` „Signatur ist verify-basiert“ + „Legacy-Zeilen bleiben lesbar und verkettet
  prüfbar“; `ExportpruefungTest` „alter HMAC-Export vor E-45“; `SchluesselauswegTest` „E-45
  Migration“ (HMAC-Kette archiviert, HMAC-Schlüssel gelöscht, neue Kette signiert);
  `SchluesselTest` ECDSA-Paar; `ProtokollEigenschaftenTest` Feld SIG.
- Update-Probe jetzt 0.9.3-probe (vc 17).

## 0.9.2 – Ausweg-Gründe präzise, Permission-Sperrung live geprüft (versionCode 15) – 10.10.2026

- **Anzeige (Core-M6):** Die Ausweg-Seite nannte „fehlt“ ohne Grund – täuschend, wo „fehlt“ eine
  Geräte-Eigenschaft ist. `Auswegbefund` trägt jetzt `gruende: Map<Ausweg, String>`; der
  Ausweg-Bewerter begründet: Biometrie „fehlt“ ⇒ „keine Klasse-3-Biometrie auf diesem Gerät“
  (Core-M6: Sensor vorhanden, aber `biometricStrength` 15 = WEAK/Klasse 1), Displaysperre-Notweg
  „fehlt“ ⇒ „nur bei beschädigtem PIN-Speicher“ (PIN-Speicher intakt). Die Wächter-Seite hängt den
  Grund an die Zustandszeile. Neuer Test `Anzeige-Gruende …` in `AuswegBewerterTest`.
- **Live-Prüfung Berechtigungs-Wächter #15 (`permission_guard`) auf dem Core-M6** (belegt, dann
  zurückgesetzt): Wächter war aus (FESTUNG-Richtlinie, Stufe Alltag; „Soll aus · Gerät aus“),
  keine Dritt-Apps installiert, `apps.json` nicht angelegt, keine pausierten Pakete, keine
  DPM-Denials. Mit Test-App `de.ble1st.test.fremdverwaltung` (adb/Sideload, CAMERA +
  READ_CONTACTS gewährt) und eingeschaltetem Wächter löste `install -r` den Lauf aus (20:56) –
  `DevicePolicyManager.setPermissionGrantState(DENIED)` setzte beide Rechte auf `granted=false,
  POLICY_FIXED` (dumpsys), `apps.json` führt den `entzogen`-Eintrag, Protokoll #51 VORGANG →
  #52 SCHRITT GESETZT → #53 ZUSTAND „Rechte entzogen: Vigil Test Fremdverwaltung (CAMERA,
  READ_CONTACTS)“, private WARNUNG-Benachrichtigung gepostet. Nach erneutem Lauf: „281 Apps,
  0 verdächtig mit offenen gefährlichen Rechten“ (idempotent; Entzug überdauert `install -r`).
  Danach Wächter wieder ausgeschaltet (PIN) und Test-App deinstalliert – `entzogen` bleibt
  (nie erteilen), Gerät wieder im Ausgangszustand.
- Update-Probe jetzt 0.9.2-probe (vc 16).

## 0.9.1 – Attestierungsanzeige ehrlich (versionCode 14) – 10.10.2026

- **Fix (Befund Core-M6, „App zeigt Mängel“):** Info und Export leiteten die Schlüssel-Attestierung
  nur aus der Keystore-Stufe ab – auf dem Core-M6 täuschte TEE „attestiert“ vor, obwohl das Gerät für
  HMAC-Schlüssel keine Attestierungskette liefert (gemessen 10.10.2026: `getCertificateChain` leer;
  asymmetrische Schlüssel attestieren dagegen gegen die gepinnte Google-Wurzel). Beide Seiten zeigen
  jetzt den gespeicherten Datensatz aus der Attestierungsablage (`Betriebsbild.attestierung`, gefüllt
  von `Betriebsdienst.bild()`); erst ohne Datensatz (V1-Schlüssel) oder unlesbar gilt die Ableitung
  aus der Stufe wie bisher.
- **Fix:** „Nicht attestierbar“ wird stufe-präzise angezeigt: bei TEE/StrongBox „Stufe …, aber das
  Gerät liefert keine Attestierungskette“, nur bei Software „nur Software“ (neue Strings
  `info_attest_nicht_tee`/`ex_attest_nicht_tee`, de/en). Der Ausweg-Mangel E-45 nennt dieselbe
  Begründung (`AuswegBewerter`).
- Update-Probe jetzt 0.9.1-probe (vc 15).

## 0.9.0 – Datenschutz (versionCode 13) – 10.10.2026

- **P1 Datenschutzerklärung (E-109):** `PRIVACY.md` im Repo-Root (Datenarten, Speicherort, Dauer,
  Rechte, kein Netzverkehr) und ein Abschnitt „Datenschutz“ auf der Seite Info (DSGVO Art. 13,
  MASVS-PRIVACY-3).
- **P2 Kontonamen minimiert (E-105):** Der Konten-Wächter speichert und meldet nur Typ + Prüfwert
  (SHA-256, 16 Zeichen) – nie den Kontoname, auch nicht gekürzt (MASVS-PRIVACY-1). Vergleich und
  Meldestufe laufen unverändert über den Schlüssel.
- **P3 Protokoll löschen (E-108):** `JsonlProtokollDatei.loeschen()` löscht Protokoll, Kopf und
  Archiv (E-38) endgültig; `DatenProtokoll.loeschen()` stößt die Beobachter an. Neuer Knopf
  „Protokoll löschen“ mit Bestätigungsdialog auf der Protokoll-Seite, verdrahtet über
  `ProtokollAbhaengigkeiten` → `Bedienung` (DSGVO Art. 17, MASVS-PRIVACY-4). Die nächste Zeile
  beginnt eine neue Kette.
- **P4 Release-Logs gestrippt (E-110):** `app/proguard-rules.pro` mit `-assumenosideeffects` für
  `android.util.Log` – Log-Aufrufe werden in `release` und `r8test` entfernt (Android-Risk
  „Log Info Disclosure“).
- **P5 Namen nur als Prüfwert (E-106/E-107):** Kennungen (Gerätename, Bluetooth-Name) stehen nur
  noch als Prüfwert in Grundlinie und Ereignis; das Altformat „kurz#prüfwert“ wird beim Vergleich
  angeglichen – der Umstieg erzeugt kein Fehl-Ereignis (MASVS-PRIVACY-2). Die Forensik-Zeile nennt
  vertrautes USB-Zubehör nur als Prüfwert; der Klartextname bleibt nur in der app-internen
  Zubehör-Liste zur Wiedererkennung.
- Update-Probe jetzt 0.9.0-probe (vc 14).

## 0.8.4 – Anker-Fix: ENTSPERRT und SIM-Zustand (versionCode 12) – 10.10.2026

- **Fix (Befund Core-M6):** `Anker` registriert `USER_PRESENT` und `SIM_STATE_CHANGED` jetzt **exportiert**.
  Beide kommen nicht vom Systemprozess (uid 1000), sondern vom SystemUI (uid 10183) bzw. Telefon-Prozess
  (uid 1001) – einem nicht exportierten Empfänger werden sie nie zugestellt. Daher blieb das Signal
  `ENTSPERRT` aus, obwohl das System `USER_PRESENT` sendet (am Core-M6 reproduziert, per Probe-App belegt).
  Beide sind geschützte Broadcasts – nur das System darf sie senden; alle übrigen Empfänger bleiben nicht
  exportiert. Echt belegt am Core-M6: Sperren → Entsperren mit PIN ⇒ `Signal ENTSPERRT` + Ereignis +
  Zählung (`gezaehlt={… ENTSPERRT=1}`); das Sticky-`SIM_STATE_CHANGED` erreicht den Anker nun als
  Grundlinie. `SIM_STATE_CHANGED` teilt die Ursache (Telefon-Prozess); am Testgerät ohne SIM nicht live
  auslösbar – derselbe Mechanismus, per Test abgedeckt (`AnkerTest`: „nur USER_PRESENT und
  SIM_STATE_CHANGED sind exportiert registriert, alle anderen nicht“, Empfängerzahl 3 → 4).

## 0.8.3 – Bericht Verbesserungen V-01…V-17 (versionCode 11) – 10.10.2026

- **V-02 Key-Attestierung** für Protokoll- und PIN-Schlüssel: Attestation-Challenge bei der Erzeugung,
  Verifikation der Zertifikatskette gegen den Google-Root, Ablage V2; Ausweg-Bewerter um den
  Attestierungszustand erweitert („Schlüssel attestiert / nicht attestierbar“), Anzeige auf Info und Export;
  der Auswegdienst übergibt den gespeicherten Zustand.
- **V-04/V-06/V-07 API-36-Katalog-IDs:** `thread_network` (Thread/Matter-Funk sperren), `app_functions`
  (`DevicePolicyManager.setAppFunctionsPolicy`), `auto_time_zone` (eigene Zeitzonen-Richtlinie) – je Experte-ID
  mit Maßnahme und Soll-Abgleich-Test.
- **V-08 = E-103 v3-Signatur-Lineage im Selbstupdate:** Eine Rotation wird akzeptiert, wenn der installierte
  Signer in der `signingCertificateHistory` der neuen APK steht und der neue Signer dem hinterlegten
  Release-Fingerabdruck (E-98) entspricht; unbekannter Vorgänger bleibt „fremdes Zertifikat“. Die History
  wird über `:geraet/Installierer` bis zur Update-Prüfung durchgereicht; Doku in `docs/RELEASE-SCHLUESSEL.md`.
- **V-01 PBKDF2-HMAC-SHA256 auf 600 000 Iterationen** angehoben (OWASP); bestehende Hashes werden per
  `PinVerfahren.anheben` nach richtiger Eingabe neu berechnet – kein Formatwechsel.
- **V-05 Baseline-Profil + `:benchmark`:** Convention-Plugin `vigil.baselineprofile` (nur `:app`),
  `app/src/main/baseline-prof.txt` (Start, Einführung, Katalog, Wächter), `androidx.profileinstaller` im
  Catalog; Macrobenchmark-Modul für Kaltstart und „Jetzt prüfen“; `tools/pruefen.sh` prüft nur das
  Vorhandensein des Profils (kein Benchmark im Pflichtlauf).
- **V-03 `tools/protokoll-pruefen.kts`:** prüft den JSONL-Export offline ohne Schlüssel (SHA-256-Kette ab
  n=1, Kopf, Kürzungsvermerk; INTAKT/ABBRUCH/BRUCH); README-Abschnitt „Protokoll offline prüfen (V-03)“;
  Konsist-Test „Werkzeuge existieren und verweisen auf existente Dateien“.
- **V-09 Android-17-Checkliste + sw600dp-Referenz:** Checkliste targetSdk 37 in STAND abgehakt; Roborazzi-
  Referenzbilder sw600dp für Start, Katalog und Wächter (design + ui), Tests mit `de`-Qualifier gepinnt;
  Capture-Race gemildert.
- **V-10 Doze-Drift des 6-h-Takts dokumentiert** (STAND „Doze und der 6-h-Takt“); der 6-h-Worker setzt
  `setExpedited` nur bei offenem Wächter-Ausfall (Kontingent).
- **V-11 `values-en`:** englische Übersetzungen für alle 18 Strings-Dateien (inkl. Nachträge aus V-02 und
  V-04/V-06/V-07); Robolectric-Tests per Locale-Pinning auf Deutsch gehalten.
- **V-12 Spotless/ktlint:** Convention-Plugin `vigil.spotless` (Spotless 8.10.4, ktlint 1.8.0,
  `ktlint_code_style = intellij_idea`, `max_line_length = 120` wie detekt), `.editorconfig` in der Wurzel,
  `spotlessCheck` im Pflichtlauf `tools/pruefen.sh` (E-104); `spotlessApply` formatiert repo-weit.
- **V-13 pre-commit-Hook:** `tools/hooks/pre-commit` ruft `tools/pruefen.sh` (E-104 lokal verankert);
  Installation einmalig pro Klon mit `git config core.hooksPath tools/hooks` (README).
- **V-16 `runBlocking`-Brücke entfernt:** `VigilStrang.warten` ist suspend; Worker rufen die suspend-Variante.
- **V-14/V-15/V-17 Doku:** Kotlin-2.4-Idiome (Context Parameters, Explicit Backing Fields) nur für neue
  Kern-APIs – keine rückwirkende Umstellung; Konzept §1.2 Zielgröße ehrlich gefasst (`:ui`-Split
  zurückgestellt); `JsonSpeicher.kt`-KDoc – DataStore ohne fsync-Hook, Re-Check bei Library-Wechsel.
- Update-Probe jetzt 0.8.3-probe (vc 12).

## 0.8.2 – Restbefunde Emulator-Nachtest 0.8.1 (versionCode 10) – 08.10.2026

- **Protokoll** (Befund 4): Die Zeile am Ende eines Ausfalls lautet „Soll-Abgleich: wieder in Ordnung“ statt
  „Soll-Abgleich: wieder in Ordnung – wieder in Ordnung“ (Wächtername und „wieder in Ordnung“ je einmal).
- **Schalter „ADB-Sperre jetzt“** (Befund 5) in der Einführung und auf der Stufen-Seite: Der Text darunter folgt dem
  Schalter. An: USB-Debugging wird mit der Stufe gesperrt, der adb-Zugriff endet, samt Rückweg (Sperre unter „Alle
  Richtlinien“ aufheben, adb danach selbst in den Entwickleroptionen einschalten); aus: bisheriger Text.
- **`tools/emulator.sh start-neu`** (Befund 2): frischer Zustand ohne Device Owner (`-wipe-data -no-snapshot-load
  -no-snapshot-save`) mit deutlicher Warnung; verweigert bei der AVD mit dem Basis-Snapshot `vigil-do-basis` ohne
  `--ja-loeschen`. `tools/emulator-einrichten.sh --name <AVD>` legt eine zweite AVD für frische Tests an (empfohlen
  `vigil-api35-frisch`). `start`, `reset`, `snapshot-sichern`, `stop` unverändert.
- Anleitung Karte „Provisioning-Erststart“: Bildschirmschutz für Screenshots aus, PIN-Feld auf API 36 rund 63 px
  höher, Fehlerpfad „Versuch 1“ nur auf API 36 belegt.
- Update-Probe jetzt 0.8.2-probe (vc 11).

## 0.8.1 – M7-Gesamttest-Befunde (versionCode 9) – 08.10.2026

- **Kein stehender Ausfall mehr nach der Provisionierung per adb** (Befund 1): `dpm set-device-owner` aktiviert erst
  den Admin und setzt danach den Device Owner – der erste Start lief ohne Device Owner und hinterließ „Achtung –
  Wächter ausgefallen.“ (Soll-Abgleich, Benachrichtigungen). Jetzt startet Vigil Selbstgewährung, Wächter, Abgleich und
  Takte erst, wenn es Device Owner mit aktivem Admin ist („Einrichtung läuft“, Wiederholung nach wenigen Sekunden, bei
  der Admin-Aktivierung, auf „Jetzt prüfen“ und im 6-h-Takt); ohne Device Owner zählt kein Ausfall.
- **Ein Ausfall endet mit dem nächsten erfolgreichen Lauf desselben Wächters:** Soll-Abgleich, Protokollkette und
  Benachrichtigungen werden bei offenem Ausfall beim Prozessstart, im 6-h-Takt und auf „Jetzt prüfen“ sofort neu
  geprüft (Protokollzeile „wieder in Ordnung“, Startseite ohne „Achtung“); „Jetzt prüfen“ führt den Soll-Abgleich
  immer aus. Das Benachrichtigungsrecht wird beim Start vor den Wächtern selbst gewährt.
- **200 % Schrift** (Befund 2): Kiosk-Strenge-Chips brechen nicht mehr mitten im Wort; Beschriftungen auf Info und
  den Schutz-Seiten trennen mit Trennstrich und stehen ab 150 % Schrift über dem Wert.
- **Seite Update** (Befund 3c) zeigt vor der ersten Auswahl kein früheres Prüfergebnis mehr.
- Anleitung Emulatortest M7 (Befunde 3–5) angepasst; neue Testkarte „Provisioning-Erststart“ (API 35 und 36).
- Update-Probe jetzt 0.8.1-probe (vc 10).

## 0.8.0 – M7 Betriebsreife (versionCode 8) – 08.10.2026

### Durchlauf 2 – 08.10.2026 (Release-Skript, r8test, Barrierefreiheit, Android 16, FRP-Konten, E-100…E-104)

- Plan: **E-100** eine Installationssperre wird vor einem Selbstupdate nicht automatisch aufgehoben; **E-101** die
  Update-Probe trägt automatisch versionCode + 1 (jetzt 0.8.0-probe, vc 9); **E-102** Parallelarbeit (Testagenten
  `git commit -o`, Implementierung stagt erst direkt vor dem Commit); **E-104** kein CI auf GitHub – lokale Prüfung
  `tools/pruefen.sh` (Gradle-Wrapper-Prüfsumme, Pflicht-Build, Update-Probe, r8test + apkanalyzer in einem Lauf).
- **Release nur lokal** mit `tools/release.sh`: Vorbedingungen (main, sauberer Arbeitsbaum, CHANGELOG-Abschnitt,
  Release-Fingerabdruck, `keystore.properties` außerhalb des Repos), `tools/pruefen.sh`, unsignierter Release-Build,
  Signatur mit `apksigner` (Schema v3; mit Rotations-Lineage nur v3), Prüfung der Signatur und Vergleich des
  Zertifikat-Fingerabdrucks, apkanalyzer „keine Debug-/Simulator-Klassen, nicht debuggable“, Ablage `release/` mit
  SHA256SUMS und R8-Mapping, Tag mit `--tag`. Ohne Fingerabdruck oder ohne `keystore.properties` bricht sowohl das
  Skript als auch `./gradlew assembleRelease` mit klarer Meldung ab. Anleitung Schlüsselwechsel (Lineage) in
  `docs/RELEASE-SCHLUESSEL.md`.
- **Build-Typ `r8test`**: wie Release (R8, Shrink, nicht debuggable, gleiches Paket), aber debug-signiert, ohne
  Debug-Quellen – für Rauchtests per `adb install -r` über die Debug-App; `pruefeR8test` belegt mit apkanalyzer, dass
  keine Simulator-/Debug-Klasse enthalten ist. Info zeigt „r8test (R8-Prüfbau …)“.
- **Barrierefreiheit:** jede Seite wird automatisch auf Beschriftung jeder bedienbaren Fläche, 48-dp-Ziele,
  Überschrift und doppelte Fokusstellen geprüft; Statusaussagen und Banner sind Live-Regionen und werden am Stück
  vorgelesen, Karten als eine Einheit, Reihenfolge Kopf → Inhalt → Rückmeldung; Katalog: „Anzeigen/Verbergen“ der
  Experten-Richtlinien ist nur noch eine Fokusstelle; Kontrast für **alle** Farb-Tokens geprüft (Umrisslinie im dunklen
  Modus leicht aufgehellt, vorher 2,99:1); Referenzbilder bei 200 % Schrift für die zehn wichtigsten Seiten.
- **Android 16:** Seite Info zeigt „Erweiterter Schutz (Android 16): an / aus / nicht verfügbar (Android 15)“ – nur
  gelesen, Vigil folgt Änderungen, setzt ihn nie.
- **FRP-Konten** (Einstellungen → FRP-Konten): Google-Konten des Geräts zur Orientierung, Eingabe der Google-Konto-ID
  (nur Ziffern, mit Erklärung, wie man sie ermittelt), Speichern und Entfernen mit PIN; danach wirkt `frp_policy`.
- **Emulatortest M7 Dl. 1:** Commit-Stand in Info mit „-dirty“ bei ungesichertem Arbeitsbaum, Knopf „Auswege prüfen
  (Wächter)“ beim Kopf „Achtung – Auswege prüfen.“, überall deutsches Datumsformat (auch Prozessende-Mitteilung und
  Update-Ergebnis), Wächter-Detail „Selbstupdate“ zeigt die Selbstupdate-Zeilen des Protokolls.

### Durchlauf 1 – 08.10.2026 (Selbstupdate, Selbstprüfung, Prozessenden, Backup, Update/Info, E-96…E-99)

- Plan: **E-96** Biometrie zählt für den Kiosk/L2 nur mit Vigils eigenem, gültigem Biometrie-Schlüssel; **E-97**
  Wächter, Export, Meldungen und Protokoll lesen im Vordergrund nach jeder Änderung neu (wie die Startseite); **E-98**
  erwarteter Release-Fingerabdruck aus `tools/release-fingerprint.txt`; **E-99** roter Ausweg-Zustand ⇒ Startseite
  „Achtung – Auswege prüfen.“.
- **Selbstupdate aus Datei** (Einstellungen → Update): APK wählen (microSD/Downloads), Vigil kopiert sie in den eigenen
  Speicher und zeigt jede Regel im Klartext – Device Owner, keine Installationssperre, Größe ≤ 100 MiB, gültige APK,
  gleicher Paketname, **identisches Signaturzertifikat**, keine Test-Version, **neuere Version** (kein Downgrade, nicht
  gleich). „Installieren“ nur mit PIN; alle Regeln werden direkt davor erneut geprüft, der SHA-256 wird zweimal
  verglichen (Kopie und die in die Installation geschriebenen Bytes) – erst dann installiert Android ohne Dialog.
  Ergebnis als Protokollzeile, Mitteilung „Update installiert“ (Kanal `bericht`) bzw. Wächter „Selbstupdate“ rot.
  Während einer laufenden Installation verweigert die Prüfstelle jede neue Installationssperre (L7).
- **Signatur-Selbstprüfung** beim Start: Release debuggable ⇒ Gefahr, verbundener Debugger ⇒ Warnung, fremde Signatur
  ⇒ Gefahr + Startseite „Fremde Signatur“; `assembleRelease` bricht ohne hinterlegten Fingerabdruck ab.
- **Absturz-Erfassung**: frühere Prozessenden (Absturz, ANR, Speichermangel …) einmal je Ende ins Protokoll – ohne
  Stacktrace; Absturz/ANR ⇒ höchstens eine Warnung je 24 h.
- Seite **Info** vollständig: Version, Commit, Build, Signaturstatus und Fingerabdruck (gekürzt), Release-Fingerabdruck
  hinterlegt ja/nein, Backup-Dienst („aus – gut“), Keystore-Stufe, Selbstschutz (Stopp erzwingen/Deinstallieren),
  letzte Prozessenden. **Keine Platzhalter-Seite mehr.**
- **M6-Gesamttest:** Wochenbericht und Ausweg-Lage erst nach der Einführung, kein doppelter Präfix in „Hinweise der
  Woche“, eine Ausfall-Zählung im Bericht, Kiosk-Start meldet keine „Standard-App geändert“ mehr.
- Debug: `update_pruefen`, `update_installieren`, `update_stand`, `integritaet_jetzt`, `exit_gruende`, `backup_status`,
  `selbstschutz_stand`; Gradle `:app:assembleUpdateProbe` (Debug-APK mit versionCode + 1 für den Emulatortest).
- Tests: PU-1, PU-2, PI-1, E-96-Eigenschaft, Prozessenden, Datei-Roundtrips (Update-Ablage, Marken, Betrieb),
  Installierer und Ergebnis-Empfänger (Robolectric), Compose Update/Info, Konsist (PackageInstaller, commit nach Hash 2,
  keine Platzhalter, RELEASE_FINGERPRINT nur aus der Datei) – 855 Tests grün.

## 0.7.0 – M6 Kiosk, Berichte, Export (versionCode 7) – 08.10.2026

### Durchlauf 3 – 08.10.2026 (Wochenbericht, Ausweg-Bewerter, Netzprotokoll, Auto-Revoke, Befunde, E-93…E-95)

- Plan: **E-93** Export-Signatur HMAC mit dem Protokollschlüssel (ECDSA-Schlüssel und Fingerabdruck gestrichen),
  **E-94** Laufzeitwirkungen der Automaten wirken auch ohne schreibbares Protokoll (zweite Ausnahme zu E-29 neben dem
  Kiosk-Ausstieg), **E-95** Füllstand der Export-Erinnerung seit dem letzten Export bestätigt.
- **Wochenbericht** (#54): einmal je Woche eine Benachrichtigung im Kanal `bericht` (Antippen öffnet die Seite), die
  letzten 8 Berichte gespeichert. Inhalt: Ereignisse je Art und Stufe, **Hinweise der Woche** (die einzige Stelle für
  alles ohne Benachrichtigung), nur Gezähltes (Bildschirm aus/Entsperrt/Gestartet, entprellte Ereignisse,
  Laufzeitwirkungen der Automaten), Wächter-Ausfälle und -Zustände, Kette, Export, Stufe, Änderungen,
  Sicherheitszeilen, Kiosk-Nutzung. Seite **Wochenbericht** (aktueller Bericht + Verlauf, „Jetzt erstellen“ ohne PIN).
- **Ausweg-Bewerter** (#67): prüft alle 6 h, beim Start und auf „Jetzt prüfen“, ob PIN, Codes, Biometrie und
  Displaysperre-Notweg als Ausweg taugen (gezählt wie beim Kiosk), dazu Export, Protokoll schreibbar, Protokollschlüssel
  und Keystore-Stufe; zu wenig Auswege oder ein Mangel ⇒ Wächter „Auswege und Schlüssel“ rot (Zustand, kein Ausfall),
  einmal je Verschlechterung eine Warnung, Startseite „Ausweg: nur n prüfbar“.
- **Netzprotokoll** (Experte `network_logging`, Standard aus): holt die Stapel nach `onNetworkLogsAvailable` ab, nur
  Metadaten (App, Name bzw. Adresse und Port, Zeit), keine Inhalte; Einträge älter als **7 Tage** werden bei jedem Abruf
  und täglich gelöscht. Anzeige auf der Seite Sicherheitsprotokoll.
- **Auto-Revoke:** Wächter zeigt „aktiv“, „aus“ oder „nicht lesbar“ mit Erklärung und Einstellungen-Pfad.
- **M5-Gesamttest:** Rückmeldungen unten verankert (auch bei gescrollter Seite sichtbar); kein ANR mehr beim
  Prozessstart (Dienste entstehen auf dem Strang, WorkManager ohne Default-Initializer, Empfänger reihen nur ein);
  „Täglich neu starten“ aus sagt den Termin sofort ab.
- **Emulatortest M6 Dl. 1/2:** Seite Kiosk erreichbar (Wächter-Seite), Wachhund zählt nur echte Prozessstarts,
  „Wird geprüft …“ neutral, Export-Prüfung bei verändertem Inhalt ohne beruhigende Sätze, Startseite aktualisiert sich
  im Vordergrund, Export-Erinnerung erst nach der Einführung.
- Debug: `wochenbericht_jetzt`, `ausweg_test`, `ausweg_stand`, `netzprotokoll_alt_einspeisen`,
  `netzprotokoll_bereinigen`, `netzprotokoll_stand`; `kiosk_test --ez ein false --es simulation BIOMETRIE`.
- Tests: PB-W1, PA-W1, PN-L1, E-94-Eigenschaft, Datei-Roundtrips (Berichte, Netzprotokoll), Compose/Roborazzi für
  Wochenbericht, Export und ExportPruefen, Robolectric „Start/Empfänger < 100 ms“, Konsist +5 – 819 Tests grün.


### Durchlauf 2 – 08.10.2026 (signierter Export, ExportPruefen, Erinnerung #55, E-38, E-89…E-92)

- Plan: **E-89** Kiosk-Ausstieg ohne Biometrie im Pfad (Nachweisquelle im `PinNachweis`), **E-90** `KEYGUARD` in jeder
  Kiosk-Strenge, **E-91** Kiosk-Ausstieg einzige Ausnahme zu E-29, **E-92** `safe_boot` als Kiosk-Laufzeitrestriktion am
  Emulator zulässig.
- **Signierter Export** (ersetzt den einfachen Export, auch in der Einführung): `vigil-export-JJJJMMTT-HHMM.zip` mit
  Protokoll, Kopf, Lagebericht (ohne Gerätekennungen), archivierten Ketten, Manifest (SHA-256) und HMAC-Signatur mit dem
  Protokollschlüssel – beweist die Unverändertheit gegenüber diesem Gerät.
- **Export prüfen** am Gerät (nur lesen): Manifest, Signatur, Kette (Bruch mit Position und Grund), Vergleich mit dem
  heutigen Protokoll („Teil der heutigen Kette bis Laufnummer n“ / „abweichend ab n“), Archive.
- **Export-Erinnerung** (#55): Startseite, Wochenbericht-Zeile, Benachrichtigung im Kanal `bericht` einmal je Fälligkeit
  (älter als 30 Tage/nie oder > 80 % bis zur Kürzung seit dem letzten Export), 7 Tage entprellt.
- **E-38:** fehlt der Protokollschlüssel bei nicht leerem Protokoll, zeigt die Startseite „Achtung.“; die Seite Export
  legt mit Bestätigungswort und PIN einen neuen Schlüssel an, archiviert die alte Kette unprüfbar und beginnt die neue mit
  einem verketteten Vermerk.
- Seiten **Export** und **Export prüfen**; Protokoll-Seite und Einstellungen führen dorthin.
- M5-Gesamttest: Wort-Dialog ohne internen Code, „1 Tag“ statt „1 Tage“, Anleitungsvermerke.
- Debug: `export_debug`, `export_manipulieren`, `export_pruefen`, `schluessel_verlust_simulieren`, `export_erinnerung`.
- Tests: PX-1…PX-3, PE-E1, PK-1 mit Nachweisquelle, E-91, E-90, Datei-Roundtrips, Konsist +3 – 780 Tests grün.

### Durchlauf 1 – 08.10.2026 (Vigil-Kiosk #46–#48, E-87/E-88)

- Plan: **E-87** `failed_attempts_guard` bindet die Reaktion (Neustart ab der Schwelle; Zählen, Protokoll und
  Meldung immer), **E-88** Simulator-Schalter „Neustart unterdrücken“ (nur Debug, Standard an).
- **Vigil-Kiosk** (#46): `Auftrag.Kiosk(ein/aus, Strenge, Herkunft)` durch den einen Pfad (`kern/aenderung/Kioskpfad`):
  Prüfstelle **L2** (L2A PIN/Speicher, L2B Ausstiege, L2C Notruf bei STRENG, L2D fremde App immer verweigert – E-12)
  zum Ausführungszeitpunkt; ohne Dialog (Kachel, Reaktion) ist eine Rückfrage eine Verweigerung. Zustand „aktiv“ vor
  jeder Wirkung (`zustand/kiosk.json`), Lock-Task-Freigabe **nur Vigil** mit Merkmalen je Strenge (rückgelesen),
  Restriktionen `factory_reset`/`safe_boot` als Laufzeitwirkung mit Besitzer `kiosk` (nur Eigenes zurück, Soll
  bleibt), Startbildschirm-Alias nur während des Kiosks. **Beenden nur mit PIN oder Wiederherstellungscode** (keine
  Biometrie), Kachel/Reaktion beenden nie.
- **Notruf nie blockiert:** jede Strenge behält den Sperrbildschirm (`LOCK_TASK_FEATURE_KEYGUARD`, dort die
  Notruf-Taste – AOSP lässt den Notruf-Wähler im Lock Task zu); die Kiosk-Fläche hat einen Notruf-Knopf (Telefon-App
  mit 112, ohne PIN). STRENG = nur `KEYGUARD`; STANDARD = + Ein/Aus-Menü, Statusleiste, Benachrichtigungen, Home;
  SCHNELL = + Übersicht.
- `KioskActivity` (dritte Activity): heftet nur bei aktivem Kiosk und `isLockTaskPermitted` an, Zurück verschluckt,
  nicht in „Zuletzt verwendet“, sichere Fenster; Austritt ohne Nachweis (`onLockTaskModeExiting`) ⇒ sofort wieder
  angeheftet + WARNUNG. **#47 Wachhund:** 3 Prozessanker-Bindungen in 60 s bei aktivem Kiosk ⇒ Ausfall-Meldung und
  Reparatur, sonst Zustandszeile. **#48:** Boot-Schritt „Kiosk fortsetzen“ und Dienststart (Prüfstelle Kiosk-Boot;
  ohne prüfbaren Ausstieg gelöst).
- Reaktion `KIOSK_EIN` wirkt echt (nur SIM-Entnahme/Offline, nur STRENG, ohne bestätigten Notruf verweigert – E-33).
- **Kiosk-Kachel** (aus ⇒ Kiosk mit der Strenge der Seite Kiosk; an ⇒ Entschärfen-Activity mit PIN/Code), **Seite
  Kiosk** (Status, Strenge mit Erklärung und L2-Urteil, „Notruf im Kiosk geprüft“ mit PIN, Start, Kachel-Vorgabe mit
  PIN), Wächter „Kiosk“ im Abschnitt Automaten; Seite Automatik mit Schalter „Reagieren (Fehlversuchs-Schutz)“ (E-87).
- Debug: `kiosk_test`, `kiosk_notruf_bestaetigen`, `kiosk_austritt_simulieren`, `wachhund_test`, `kiosk_stand`;
  Simulator-Schalter „Neustart unterdrücken“ (E-88).
- Tests: Eigenschaften **PK-1…PK-4**, Kioskpfad/Wachhund/Austritt, Robolectric `KioskActivityTest`, Konsist +3
  (`startLockTask`/`stopLockTask` nur `KioskActivity`, Lock-Task-Setzer/Alias nur `:geraet/LockTask`, Alias nur über
  den Kiosk-Pfad) – 756 Tests grün.

## 0.6.0 – M5 Gerät in fremder Hand, Automatiken, Reaktionen (versionCode 6, 08.10.2026, Dl. 1–4)

### Durchlauf 4 – 08.10.2026 (Seiten Reaktionen und Automatik, Simulator K-C, E-85/E-86)

- Plan: E-85 fünfter Alarm `OFFLINE_PRUEFUNG` (ELAPSED, Code 4207, nur offline mit offener Schwelle, Zeitpunkt =
  nächste Schwelle, Selbstheilung), E-86 SIM-Notschalter/Offline/Funk-Auto-Aus bleiben Automatik-Einstellwerte.
- `:kern/automatik`: `Alarmart.OFFLINE_PRUEFUNG`, `Offline.naechstePruefung`, Termin-Selbstheilung kennt ihn;
  `Automatikwerte` (Unterschied, neu zu planende Termine); Diebstahl-Sperre prüft den Netzweg mit dem neuen
  Netzstand desselben Eingangs (M5-D3-Befund 2). `Laufzeitpfad`: E-78 – `usb_data_signaling` der USB-Auto-Sperre zur
  Laufzeit nur fail-closed (Option mit Wort + PIN eingeschaltet), andere Besitzer weiter „Rückfrage = Verweigerung“.
- Seite **Reaktionen** (E-13): Tabelle je Ereignisart (Klartext, Stufe, Standard/eigene Wahl), Auswahl nur aus der
  erlaubten Menge (E-81 Notfall-PIN still; Kiosk nur SIM/Offline, „wirkt ab M6“), Speichern und „Standard
  wiederherstellen“ als `Auftrag.Reaktionswahl` mit frischer PIN; Hinweis „Löschen gibt es nicht“.
- Seite **Automatik**: USB-Auto-Sperre, USB-Hardware-Option (E-78: Wort + PIN beim Einschalten, PIN beim
  Ausschalten), Zubehör (vertrauen nur AOA mit PIN – D1-3, entfernen), Diebstahl-Sperre mit Besitzlisten-Stand,
  Inaktivitäts-/täglicher Neustart mit Frist/Uhrzeit, Fehlversuch-Schwelle, Notfall-PIN einrichten/ändern/entfernen
  (zweimal, Regeln, nie gleich der Haupt-PIN), SIM-Notschalter, Offline-Schwellen, Funk-Auto-Aus, Forensik-Schutz.
  Geänderte Fristen planen ihre Termine neu (`AutomatikAusfuehrer.neuPlanen`).
- Wächter-Seite: Abschnitt „Automaten“ mit Zustand und Gesundheit (aus/ausgesetzt/läuft), „Kommt mit M5“ entfernt,
  Wege zu Reaktionen und Automatik. Startseite: Lage-Zeilen „Netzweg: WLAN-Sperre ausgesetzt“, „offline seit n min“,
  „Ausfall: ‹Wächter›“ und Aussage „Achtung – Wächter ausgefallen.“ (M5-D3-Befund 1).
- Befunde: D1-1/D3-3 Logzeile „entprellt“ (`VigilTakt`) für jedes entprellte Pipeline-Ereignis; D1-3; D2-6 eine
  PIN-Fläche für alle PIN-Dialoge und -Seiten (Ziffernblock unten an derselben Stelle); D3-4 Protokoll-Klartexte aus
  den Meldetexten (kein Enum-Name, Notfall-PIN mit Text); D3-5 Ablehnungstext der Reaktionswahl.
- Debug-Simulator: alle 30 Arten (K-C neu, Zustandswechsel nur gezählt), Schalter „gesperrt“, Notfall-PIN „stumm –
  keine Benachrichtigung erwartet“; Release ohne Simulator (`apkanalyzer`).
- Konsist: „genau fünf Alarme“, „Simulator deckt alle 30 Arten ab“.


### Durchlauf 3 – 08.10.2026 (SIM, Offline, Netzweg, Funk-Auto-Aus, Reaktionswahl; E-81…E-84)

- Plan: Entscheidungen E-81 (Notfall-PIN nur Melden stumm/Sperren/Neustart, Ausnahmeliste der Grundmenge), E-82
  (Fehlversuche über der Schwelle lösen erneut aus), E-83 (Notfall-Sperre persistent an `BOOT_COUNT`), E-84
  (Debug `ausfall_test`).
- `:kern/automatik/Netzautomaten`: SIM-Notschalter #38 (READY → ABSENT bei Sperre, einmal je Boot,
  `SIM_ENTNOMMEN_GESPERRT` mit 15-s-Abbruch-Fenster `SIM_FRIST`, Reaktion außer Melden erst nach der Frist, kein
  Löschen), Offline #39 (`OFFLINE_SEIT` je Schwelle einmal, Marke persistent), Netzweg #40 (Laufzeitwirkung von
  `wifi_state` ohne Mobilfunkweg aussetzen, Soll bleibt; Diebstahl-Sperre gibt WLAN-Schalter/Mobilfunk zurück),
  Funk-Auto-Aus #41 (Alarm `FUNK_AUS`); persistenter `Netzstand`.
- Diebstahl-Sperre mit `no_change_wifi_state` und `no_config_mobile_networks`, nur mit Mobilfunkweg.
- `:kern/aenderung/Laufzeitpfad`: Sonderfall Netzweg (Soll-IDs aussetzen/wieder wirksam, Prüfstelle wie Abgleich);
  Soll-Abgleich übergeht ausgesetzte IDs.
- `:kern/reaktion`: Reaktion nach der SIM-Frist (`frist`), `WLAN_AUS` ruht bei gesperrtem WLAN-Schalter,
  Reaktionswahl mit „Standard wiederherstellen“; `:geraet/AndroidFunk` (SIM, Netz, Mobilfunkweg, WLAN/BT;
  `setWifiEnabled`/`BluetoothAdapter.disable` als Device Owner), Reaktionen `WLAN_AUS`/`BT_AUS` echt;
  `:daten` `NetzSpeicher`, `NotfallSpeicher`, Automatik-Werte (SIM, Offline-Schwellen, Funk-Auto-Aus);
  `:laufzeit` Netz-Rückruf, Signale → Eingänge, 6-h-`Takt`, Alarme vollständig.
- Ereignisarten 30/30 mit Erzeuger; Konsist-Regel „jede Ereignisart hat einen Produktionserzeuger“ eingeschaltet,
  neu „WLAN-/BT-Schalten nur in `:geraet`“ und „Netzweg-Aufträge nur aus dem Netzweg-Automaten“.
- Debug: `sim_test`, `sim_entsperrt`, `sim_frist`, `offline_test`, `netzweg_test`, `funk_aus_jetzt`,
  `automatik_werte`, `reaktion_setzen`, `ausfall_test`; Anleitung „Emulatortest M5 Dl. 3“.
- Eigenschaften PS-1, PS-2, PO-1, PN-W1, PR-1, PF-S1 (neu, E-82), PE-Z (E-81).
- M5-D2-Befund 1 (HOCH): Notfall-PIN wird in `pin.json` gespeichert (Feld `notfall`, Datei-Rundweg-Test); Befund 2
  Fehlversuch-Text über der Schwelle; Konsist „Device-Admin-Empfänger reiht nur ein“; Anleitungen (`svc power
  reboot`, „Blocked by work policy“).

### Durchlauf 2 – 08.10.2026 (Gerät in fremder Hand #32–#37, Notfall-PIN #43; E-76…E-80)

- Plan: Entscheidungen E-76 (Laufzeitwirkungen als `Auftrag.Laufzeit` im einen Pfad, §2.4/§6.4), E-77 (Erfolg ohne
  Protokollzeile, gezählt), E-78 (USB-Hardware-Sperre: Wort + PIN beim Einschalten, Dl. 4), E-79 (täglicher Neustart
  15 min verschoben, höchstens 8), E-80 („Vertrauen entziehen“ ohne PIN).
- `:kern/waechter/Fremdhand`: Fehlversuchs-Schutz #32 (`FEHLVERSUCH` HINWEIS, genau ein `FEHLVERSUCHE_SCHWELLE`
  WARNUNG je Folge ⇒ `NEUSTART_BFU`, Zähler bootübergreifend, Schwelle in `Einstellwerte`), Displaysperre #33
  (Grundlinie = Ist auch ohne Sperre, Ereignis nur bei Verschlechterung, Soll-Abweichung mit
  `required_password_complexity`), Biometrie-Kanarienvogel #34 (`vigil_kanarie`, `BIOMETRIE_NEU` GEFAHR).
- `:kern/waechter/Bootspur`: Boot-Spur #35 (idempotent je `BOOT_COUNT`, Merker-Anlass, Shutdown-Marke,
  Vor-Neustart-Gegenprobe), abgesicherter Start #36 (`ABGESICHERTER_START`, kein Neustart, `safe_boot` im Soll ⇒
  GEFAHR), unerwarteter Neustart #37 (HINWEIS, > 3/24 h WARNUNG).
- `:kern/sicherheit`: Notfall-PIN #43 (eigener Hash, ≠ Haupt-PIN, Antwort wie „falsch“ bis zum Neustart,
  `NOTFALL_PIN` GEFAHR **stumm** über `Meldekanal.STUMM`, Standard `NEUSTART_BFU`, kein Löschen).
- `:waechter`: `SperrLeser`, `BootLeser`; `:daten`: `KanarienSchluessel`, `FehlversuchSpeicher`, Boot-Spur mit Stand,
  `PinSpeicher` mit Notfall-Hash; `:laufzeit`: Fehlversuchs-Signale, Shutdown-Marke (`goAsync`), Melder stumm.
- M4-Gesamttest-Befunde 2/3/5/6/9/11/12/13/14/15 (App-Status, sofortige Anzeige, Simulator-Stufen, gerundete
  Dauer, `:testapk`-Rechte, „läuft (ohne Grundlinie)“, Vor-Neustart-Text, PIN-Dialog ohne Layoutsprung, Anleitungen).
- `:ui`: Wächter-Abschnitt „Gerät in fremder Hand“, Startseite „Displaysperre: keine“, Meldungen ohne stumme Arten.
- Debug: `fehlversuch`, `displaysperre_test`, `biometrie_test`, `boot_spur`, `notfall_pin_setzen`.
- Konsist +1 („Melder stumm für NOTFALL_PIN“), Erzeuger 28/30 (`OFFEN` = SIM, Offline). Eigenschaften PF-S1, PD-1,
  PB-1, PB-2, PN-1.

### Durchlauf 1 – 08.10.2026 (USB, Diebstahl-Sperre, Alarme, Neustarts; E-71…E-75)

- Plan: Entscheidungen E-71 (Restriktions-Rücknahme mit Katalog-ID und Klartext), E-72 (Einmal-Schlüssel erst nach
  nicht entprellter Verarbeitung), E-73 (nie erteilte Rechte verdächtiger Apps festnageln, vertraute nie), E-74
  (nicht gesetzte Kennungen = leer), E-75 (DHCP-Boot-Frist 10 min, Core-M6).
- `:kern/automatik`: reine Zustandsautomaten USB-Auto-Sperre (#25), Zubehör-Liste (#26), USB-Wächter/Forensik (#27,
  erzeugt `USB_BEI_SPERRE`, 3 s AOA-Wartezeit, vertrautes AOA ⇒ kein Ereignis, PC nie), Diebstahl-Sperre (#29),
  Inaktivitäts- (#30, Folgeversuche bei Anruf) und täglicher Neustart (#31), Termin-Selbstheilung (#50); vier Alarme
  (Funk-Aus, SIM-Frist reserviert).
- `:kern/aenderung/Laufzeitpfad`: `Auftrag.Laufzeit` (Herkunft REAKTION) – Laufzeitwirkung mit Besitzliste (WD-04),
  Soll nie; Lockern nur aus der eigenen Besitzliste, sonst `VERWEIGERT` ohne Prüfcode; Erfolg ohne Protokollzeile.
- `:kern/reaktion`: `Reaktionen.automatikNeustart` (nur AFU, 1×/10 min, nie bei Anruf), Neustart-Merker mit Anlass.
- `:kern`: Automatik-Werte in `Einstellwerte` (Inaktivitätsfrist, Uhrzeit, USB-Hardware-Variante), Wächter-Gesundheit
  je Automat, Klartext `USB_BEI_SPERRE`; E-71/E-72/E-73 in Sicherheitsprotokoll-, Berechtigungs-Wächter und Paketpfad.
- `:laufzeit`: Alarm-Hülle (`laufzeit/alarm`, einzige `AlarmManager`-Stelle, `setAndAllowWhileIdle`, nicht
  exportierter Empfänger), `AutomatikAusfuehrer` (Verteiler, Alarme, Boot-Schritt, Dienststart, 6-h-Lauf), Anker mit
  USB-Details (konfiguriert, Zubehör-Modus, Sticky-Anfang, Kennung ohne Seriennummer).
- `:daten`: `Terminspeicher`, `Zubehoerliste`, Besitzlisten als Port; `:geraet`: `Laufzeitrestriktionen`,
  Sperrzustand (Keyguard), `Pakete.rechte` nagelt fest (E-73); `:waechter`: Kennungen „nicht gesetzt“ = leer (E-74).
- `:app`: Verdrahtung, Termine nach jedem Richtlinien-Auftrag; Debug `AutomatikDebugReceiver` (Debug-Fakt
  „gesperrt“, USB, Zubehör, Inaktivität/täglich jetzt, Alarme, Selbstheilung, Besitzliste).
- Konsist +2 (`AlarmManager` nur in `laufzeit/alarm`, `Auftrag.Laufzeit` nur aus den Automaten), Erzeuger
  `USB_BEI_SPERRE` (21/30). Tests: gesamt 666 (626 Unit + 40 Konsist, 1 abgeschaltet), neu u. a. PA-U1, PA-D1, PA-N1,
  PA-I1, PA-F1, `AlarmeTest` (Robolectric).

## 0.5.0 (versionCode 5) – 08.10.2026 – M4 Wächter gegen Schadsoftware

Zusammenfassung Durchlauf 1–4: Laufzeit-Infrastruktur (Strang, Prozessanker, Device-Admin-Rückrufe, Boot-Abgleich,
Worker-Takte 6 h/24 h/7 d, Melder mit genau drei Kanälen, SelfGrant), Soll-Abgleich #21, Kettenalarm #22,
Wächter-Gesundheit #23 (Ausfall ≠ Zustand), alle **Wächter K-B #1–#20** mit Lesern in `:waechter`, Bewertern in
`:kern` und Auslösern in `:laufzeit` (alle 20 K-B-Ereignisarten mit echtem Erzeuger), Aufträge an Apps im einen
Änderungspfad (Zero-Trust, App-Prüfung, Berechtigungs-Wächter), die Seiten **Wächter**, **Wächter-Detail**,
**Meldungen**, **Apps**, **Eingabe**, **Sicherheitsprotokoll**, der Debug-**Simulator** für jede K-B-Ereignisart (nur
Debug-Build) und das Testmodul `:testapk`. Entscheidungen E-55…E-70.

### Durchlauf 4 – 08.10.2026 (Seiten, Simulator, Befunde, E-66…E-70)

- Plan: Entscheidungen E-66 (Zero-Trust nie rückwirkend), E-67 (`BLUETOOTH_CONNECT` selbst gewährt), E-68 (keine
  Reaktionszeile „MELDEN übersprungen (Hinweis)“), E-69 (`:testapk` als 11. Modul), E-70 (Gesamtlauf nach
  Einführung und Stufenwechsel).
- `:ui`: Seiten Wächter (Zustand und Prüfung/Ausfall getrennt, „Jetzt prüfen“, M5-Wächter „kommt“), Wächter-Detail
  (Beschreibung, Grundlinie gekürzt, letzte Ereignisse, „Grundlinie übernehmen“ mit frischer PIN), Meldungen
  (ab WARNUNG, Filter, Detail, „gelesen“ nur lokal), Apps (Status/Befunde, Freigeben/Vertrauen/Rechte zurück als
  Auftrag mit frischem Nachweis, Sensorrechte ohne Knopf, Zero-Trust-Band), Eingabe (System „immer erlaubt“, Dritt
  schaltbar, L4 erklärt), Sicherheitsprotokoll (Stufe/Tag/Zeit, Filter, „vor Neustart“, „aus (nicht im Soll)“ mit Weg
  zur Richtlinie); Wege von Schutz (Apps, Eingabe) und Protokoll (Sicherheitsprotokoll); Deep-Link „Apps“;
  `Nachweisfluss.mitPinOderBiometrie` (E-55); neutrale Debug-Zusatzseite (`Zusatzseite`).
- `:app`: `Seitenlagen` (Lagen der neuen Seiten), `Gesamtlauf` (E-70), `Bedienung` für alle neuen Seiten,
  `neustartMitBiometrie` (E-55); `src/debug`: Seite „Simulator (Debug)“ (17 K-B-Arten durch die echten Bewerter,
  Grundlinien/Gesundheit unberührt), `Debugseiten` (Release: leer).
- `:kern`: E-68 in `Reaktionsplanung`; `Waechterlauf.uebernehmen(nachweis)`/`uebernehmbar`; OS_STARTUP-Text mit
  „unbekannt“ (D2-Befund 4).
- `:laufzeit`: `Nachlesen` im Soll-Abgleich (D2-Befund 6, `dhcp_hostname` nach dem Start ohne Fehlalarm),
  Boot-Schritte im Logcat und Vor-Neustart-Ergebnis als Protokollzeile (D2-Befund 5), `Waechterbereich.uebernehmbar`;
  Manifest `BLUETOOTH_CONNECT`.
- `:geraet`: `Selbstgewaehrung.bluetooth()` (E-67). `:daten`: `OberflaechenSpeicher` mit gelesenen Meldungen.
- Debug-Übernahme schreibt „Debug, ohne PIN“ (D2-Befund 7).
- Konsist +2 („Simulator nur im Debug-Build“, „Erzeuger-Regel K-B vollständig und Simulator deckt K-B ab“),
  Sensorrecht-Regel prüft auch `BLUETOOTH_SCAN`. Release (`assembleRelease`, unsigniert, R8) ohne Simulator-Klasse.
- Tests: gesamt 640 (602 Unit + 38 Konsist, 1 abgeschaltet); neu u. a. `M4SeitenTest` 12, `M4ComposeTest` 5,
  Roborazzi 7 Bilder hell/dunkel, `GesamtlaufTest` 2, Nachlesen-/Boot-/OS_STARTUP-Tests.

### Durchlauf 3 – 08.10.2026 (Wächter K-B #12–#20, E-63…E-65)

- Plan: Entscheidungen E-63 (nur Zustandswechsel werden gezählt, Wächter-Hinweise protokolliert, Wochenbericht mit
  Zählerständen), E-64 (AppOps-Beobachter nur Zugabe zur Nachholung), E-65 (Restriktion → Katalog-ID in `Dienste`).
- `:kern`: `Auftrag.Appauftrag` (`Pakete`, `Rechte`, `Vertrauen`) durch den einen Änderungspfad
  (`aenderung/Paketpfad`: Herkunft, Selbsttest, L3, frischer Nachweis bei jeder Lockerung, Kopf-/Schrittzeilen);
  Reaktionen `PAKETE_PAUSIEREN`/`RECHTE_ENTZIEHEN` über den Pfad; Ports `Paketgeraet`, `Appablage`, `Uhrablage`;
  Wächter `ZeroTrustWaechter` (#12), `AppPruefungWaechter` (#13/#14, `AppBewerter`), `BerechtigungsWaechter` (#15),
  `AutoRevokeWaechter` (#16, nur Zustand), `KennungenWaechter` (#17), `KontenWaechter` (#18), `DatentraegerWaechter`
  (#19), `UhrWaechter` + `UhrBewerter` (#20, Warden `ClockWatch` 1:1); `Mitteilung` (Meldung ohne Ereignisart mit
  Knopf), Klartexte für die neuen Arten; `Zaehlregel.ZUSTANDSWECHSEL` (E-63).
- `:waechter`: `AppLeser`, `AutoRevokeLeser`, `KennungenLeser`, `KontenLeser`, `DatentraegerLeser`, `UhrLeser`.
- `:geraet`: `Pakete` (Port `Paketgeraet`: pausieren, Rechte DENIED/DEFAULT, nie GRANTED), `DpmZugriff` um
  gefährliche Rechte erweitert, `Massnahmentabelle.idFuerRestriktion` (E-65); `DpmReaktionsgeraet` ohne Pakete.
- `:daten`: `AppSpeicher` (`zustand/apps.json`), `Hochwassermarke` mit Uhr-Bezug (Port `Uhrablage`, alte Dateien
  lesbar).
- `:laufzeit`: Anker mit Kennungs-Beobachtern, `OnAccountsUpdateListener`, `StorageVolumeCallback` (Signale `KENNUNG`,
  `KONTEN`); `Waechterbereich` mit täglichen Wächtern (#15/#16 im 24-h-Lauf) und Zero-Trust zuerst bei Paket-Signalen;
  `Melder.mitteilen` mit Knopf.
- `:app`: Verdrahtung #12–#20, Restriktionslage (E-65); Debug `app_pruefen`, `zero_trust_abgleich`, `freigeben`,
  `rechte_entziehen`, `uhr_test`, `datentraeger_test`, `konto_test`.
- Neues Modul `:testapk` (Installations-Probe `de.ble1st.vigil.testapp` mit `CAMERA`, ohne Code).
- Konsist +2 („Sensorrechte nie GRANTED“, „Pakete nur über den Änderungspfad“), Erzeuger-Regel für alle 20 K-B-Arten.
- Tests: gesamt 609 (573 Unit + 36 Konsist, 1 abgeschaltet), u. a. PZ1, PZ2, PP1, PU1.

### Durchlauf 2 – 08.10.2026 (Wächter K-B #1–#11, #24)

- Plan: Entscheidungen E-60 (HINWEIS mit Reaktion nur MELDEN wird nur gezählt), E-61 (Kettenbruch genau einmal,
  gemeinsame Marke Prozessstart/6 h), E-62 (Soll-Abgleich inkl. `dhcp_hostname`, „zu viel“ nur Zustand).
- `:kern`: `ereignis/Zaehlregel` + Zähler im Ereignisstand (E-60), `ereignis/Meldetexte` (Titel, Text, „Was tun“,
  Detail ohne Rohkennungen im Text), `waechter/` Schablone (`WaechterLeser`, `Element`, `Grundlinie(n)`,
  `MengenBewerter`, `Mengenwaechter`, `AdbWaechter`, `Waechterumgebung`), `Kettenmerkmal` (E-61), Tag → Stufe-Tabelle
  (`Sicherheitstag` 46 Tags, `SicherheitslogBewerter` = Warden `SecurityLogAlarm.einordnen` 1:1),
  `Sicherheitslogwaechter` (#9/#10), `Fremddienststand` (#24: FrischePin liest den Wächterzustand).
- `:waechter` (erstmals Code): Leser für Bedienungshilfen, Benachrichtigungszugriff, Geräteadmins, Autofill, Overlay
  und Install-Erlaubnis (AppOps), ADB, Nutzer-CA (SHA-256), Standard-Apps; nur lesend.
- `:daten`: `GrundlinienSpeicher`, `SicherheitsprotokollSpeicher`; Ereignis-Zähler bootübergreifend.
- `:geraet`: `Sicherheitsprotokolle.laufend` (`retrieveSecurityLogs`), Werte einzeln.
- `:laufzeit`: `waechter/Waechterbereich` (Signal → Wächter, Dienststart, 6-h-Lauf), Anker beobachtet zusätzlich
  `autofill_service` und AppOps `SYSTEM_ALERT_WINDOW`, Boot-Schritt wertet Vor-Neustart-Einträge aus, Melder mit
  Klartexten und Nummer je Sache und Stufe (Dl.-1-Befund 1).
- `:app`: Verdrahtung aller elf Wächter, `grundlinieUebernehmen` nur mit frischer PIN; Debug
  `WaechterDebugReceiver` (`lauf`, `grundlinie_uebernehmen`, `zustand`, `seclog_test`).
- Konsist +3 („`:waechter` setzt nie“, Leser verdrahtet, Tag-Tabelle vollständig gegen Warden-Liste), Erzeuger-Regel
  für 15 Arten (Importe zählen nicht), Ausnahme beobachteter Tag `WIPE_FAILURE`.
- Tests: gesamt 578 (544 Unit + 34 Konsist, 1 abgeschaltet), u. a. PE-Z, PW1–PW3, Tag-Tabelle, Robolectric-Leser.

### Durchlauf 1 – 08.10.2026 (Laufzeit-Infrastruktur, M3-Befunde)

- Plan: Entscheidungen E-55 (Neustart-Kachel PIN oder Biometrie), E-56 (PIN vergessen: Code zuerst, Erfolg setzt die
  Bremse zurück), E-57 (gescheiterte Kachel-Verschärfung ⇒ WARNUNG), E-58 (M3-Befunde 10/12 kein Mangel), E-59 (genau
  drei Kanäle, HINWEIS nie als Benachrichtigung, private Inhalte).
- `:laufzeit`: `VigilStrang` (`limitedParallelism(1)` + `SupervisorJob`, FIFO) statt `EinStrang`; Prozessanker
  `VigilAdminService` mit `Anker` (3 Empfänger, 4 Beobachter, An-/Abmelden), `Verteiler` (Systemereignis → Strang,
  `BILDSCHIRM_AUS`/`ENTSPERRT` als Ereignisse), `VigilAdminEmpfaenger` (DAR-Rückrufe nur einreihen); Boot-Abgleich
  (`BootEmpfaenger` → beschleunigte `BootArbeit`, 9 einzeln abgesicherte Schritte, `GESTARTET`); Worker-Takte 6 h /
  24 h / 7 d (`KEEP`); `Abgleichlauf` (Soll-Abgleich #21, Reparatur nur einschalten, `SOLL_ABWEICHUNG`);
  `Kettenwaechter` (#22: Bruch ⇒ `PROTOKOLL_BRUCH`, Abbruch Zustand, nicht prüfbar Ausfall); `melder/Kanaele` (gefahr,
  warnungen, bericht) und `melder/Melder` (privat, öffentliche Fassung ohne Details, Gruppe je Kanal, Antippen öffnet
  Meldungen bzw. Wächter-Seite). `LogMelder` entfernt.
- `:kern`: `waechter/` (Waechter, Wächter-Gesundheit mit entprellter Ausfall-Meldung und Rückkehr-Zeile,
  `SollAbgleich`-Bewerter), `ereignis/Meldekanal` + `Meldeziel`, Port `Melder` → `Meldungsport`,
  `Nachweisstelle.codeVorpruefen` (E-56).
- `:daten`: `GesundheitSpeicher`, `Bootspur`, `VorNeustartProtokoll`; Debug-Prüfung „Keystore nie auf dem Hauptfaden“.
- `:geraet`: `Sicherheitsprotokolle.vorNeustart`, `Selbstgewaehrung` (POST_NOTIFICATIONS selbst gewähren, #61),
  `Hauptfadenpruefung` (DPM, nur Debug).
- `:app`: Verdrahtung Laufzeit/Melder/Gesundheit, `VigilDeviceAdminReceiver` erbt `VigilAdminEmpfaenger`,
  `Kacheldienst` meldet gescheiterte Verschärfung (E-57), `MainActivity` öffnet das Ziel einer Benachrichtigung;
  Manifest `QUERY_ALL_PACKAGES` (E-44), `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`; Debug `LaufzeitDebugReceiver`
  (`sechs_stunden`, `boot`, `kette_pruefen`, `melder_test`, `gesundheit`, `signale`, `abweichung_simulieren`).
- M3-Befunde: 1 (Bildschirmschutz-Schalter auch für Dialoge, neu gelesen bei jedem Fortsetzen), 2 (Einstellungen →
  „PIN prüfen“ öffnet die Nachweis-Seite), 6 (Ziffernblock-Taste einzeilig mit autoSize), 7 (E-56), 8 (Klartexte
  statt Rohkennungen in Vorschau und Protokoll, „Schutzänderung“, kurzer Kachel-Untertitel), 5/9/11 (Anleitung).
- Konsist +4: Erzeuger für `GESTARTET`, `BILDSCHIRM_AUS`, `ENTSPERRT`, `SOLL_ABWEICHUNG`, `PROTOKOLL_BRUCH`
  (Rest abgeschaltet mit Liste), kein Vordergrunddienst, `NotificationChannel(` nur in `Kanaele.kt`.
- Tests: +27 (gesamt 518 Unit-Tests + 31 Konsist-Tests, 1 abgeschaltet), u. a. Eigenschaft PA1 „Abgleich erzeugt nie
  Lockerung“, Robolectric Anker an/ab, Melder/Kanäle, Boot-Abgleich trotz gescheitertem Schritt.

## 0.4.0 (versionCode 4) – M3 Bedienung Kern – 08.10.2026

**Zusammengefasst (Dl. 1–3):** Vigil ist jetzt bedienbar. Start mit Lage und „Nicht verwaltet“, Pflicht-Einführung
(PIN → Codes → Export → Stufe), Nachweis mit PIN, Wiederherstellungscode oder Class-3-Biometrie (frisch, an den Auftrag
gebunden, Sitzung ist nie Nachweis), Stufen-Seite mit exaktem Diff, Katalog und Richtlinien-Detail, Einstellungen (PIN
ändern, PIN vergessen mit Code, Codes neu, Biometrie, Maßnahmenwerte, Export, Info), Protokoll-Seite mit Kettenstatus,
Schnelleinstellungs-Kacheln USB-Übertragung und Neustart (verschärfen ohne PIN, lockern und neu starten nur mit
frischem Nachweis), sichere Fenster auf jeder Seite und in jedem Dialog. Entscheidungen E-40…E-54.

### Durchlauf 3 – 08.10.2026 (Kacheln, Entschärfen, sichere Fenster, PIN vergessen, Info)

- Plan: Entscheidungen E-51 (PIN vergessen mit Wiederherstellungscode), E-52 (fremder Wert = weicht ab, Abgleich darf
  überschreiben), E-53 (`factory_reset` am Emulator erlaubt), E-54 (FRP-Konten in M7).
- `:kern`: `aenderung/Kachelschalter` (Kachelart, Kachelstand, Antippen: aus ⇒ verschärfen mit Herkunft KACHEL ohne
  PIN, an ⇒ Entschärfen-Activity), `Reaktionen.neustartVonHand` (Anruf-Regel, Merker, Zeile REAKTION),
  `Nachweisstelle.pinMitCode` (E-51: Code gegen dieselbe Bremse, PIN und Code in einem Schreibvorgang).
- `:laufzeit/kachel`: `UsbUebertragungKachel` (TOGGLEABLE_TILE), `NeustartKachel`, Vektorsymbole,
  `BIND_QUICK_SETTINGS_TILE`; `KachelWirt`/`Kachelbedienung`.
- `:app`: `KachelEntschaerfenActivity` (nicht exportiert, nicht in „Zuletzt verwendet“, nie über der Sperre),
  `Kacheldienst`, `Fensterschutz` + `Fensterregeln.anwenden` in jeder Activity (FLAG_SECURE, Overlays aus);
  Bedienung für Kachel, PIN vergessen, Info (Build-Typ, versionCode).
- `:ui`: `KachelEntschaerfenSeite` (USB erlauben mit frischem Nachweis als OBERFLAECHE, Neustart mit frischer PIN,
  bei Anruf verweigert, bei gesperrtem Gerät nur Hinweis), `sichereDialogEigenschaften()` (SecureOn) für jeden
  Dialog, PIN vergessen in „PIN ändern“, Nachweis-Seite und PIN-Dialog, mitlaufender Countdown der Bremse, Seite Info.
- `:design`: `VigilDialog` immer SecureOn.
- Debug: `AenderungDebugReceiver kachel` (V-M3-05), `bildschirmschutz` wirkt global, `stufe` ohne `factory_reset`-Abwahl.
- Konsist +4 (Fensterregeln je Activity, SecureOn je Dialog + Regeltest, Herkunft.KACHEL nur im Kachelschalter/Pfad).
- Tests: 24 neue (gesamt 495 Unit-Tests + 27 Konsist-Tests, 1 abgeschaltet), 4 neue Roborazzi-Seiten hell/dunkel.
- `docs/STAND.md`: Emulatortest M3 (Gesamt) mit V-M3-01…07 und den Zusatzkarten aus Dl. 1–3.

### Durchlauf 2 – 08.10.2026 (Schutz, Einstellungen, Protokoll, Code-Eingabe)

- Plan: Entscheidungen E-47 (SICHERHEIT bestätigt), E-48 (ADB-Sperre jetzt), E-49 (Biometrie nur mit frischer PIN),
  E-50 (sichere Fenster überall in Dl. 3).
- `:ui` `ui.schutz`: Stufen-Seite mit exaktem Vorschau-Diff, Zusatz Unterwegs, „ADB-Sperre jetzt“ und „… jetzt setzen“,
  Einzelschalter; Katalog (26 Kern sichtbar in drei Gruppen, Zusatz, Experte eingeklappt mit Warnband) mit
  Soll/Ist-Text und Form-Punkt; Richtlinien-Detail; Klartext für alle 48 IDs.
- `:ui` `ui.einstellungen`: Einstellungen (Grund, Sicherheit, Export, Info), PIN ändern, Codes neu, Biometrie mit
  PIN, Maßnahmenwerte (Wertänderung bei aktiver ID als Auftrag über den Pfad, Rücknahme bei Ablehnung).
- `:ui` `ui.protokoll`: Protokoll-Seite mit Kettenstatus, Filter Typ/Stufe, seitenweise, Detail.
- `:ui` `ui.nachweis`: Code-Eingabe („Mit Wiederherstellungscode“) mit Hinweis „noch n Codes“ und Weg zu neuen
  Codes; `Nachweisfluss.mitPin` (frische PIN im selben Vorgang). Einführung: Schalter „ADB-Sperre jetzt“.
  Startseite: Lage-Zeilen „ADB-Sperre offen“ und Codes.
- `:kern`: `Einstellwerte`, `Nachweisstelle.mitPin`/`pinAendern`, `ProtokollDatei.letzte()`.
- `:daten`: `WerteSpeicher`, `OberflaechenSpeicher`; Protokolldatei liest je Eintrag nur das Ende, zählt Zeilen gemerkt.
- `:geraet`: Rücklesen gegen den genauen Wert (Frist, Sperrzeit, Komplexität, Update-Fenster, DNS-Anbieter,
  Eingabe-Freigabe), `DpmZugriff.dnsHost`, `Massnahmenwerte.aus`.
- `:app`: `BuildConfig.COMMIT`, Bedienung für Schutz/Einstellungen/Protokoll; Debug `stand` erweitert, `werte` neu.
- Tests: 36 neue (gesamt 471 Unit-Tests + 23 Konsist-Tests), 7 neue Roborazzi-Seiten hell/dunkel.

### Durchlauf 1 – 08.10.2026 (Start, Einführung, Nachweis, Sitzung)

- Plan: Entscheidungen E-40…E-46 (Gerätemerker als Ist, `auto_time` aus lässt die Zeit an, DHCP-Vertrag, genaue
  Werte ab M3, `QUERY_ALL_PACKAGES` in M4, Keystore `SOFTWARE` = WARNUNG in M6, einfacher Export in M3).
- `:ui`: ViewModel je Seite, Zustand als `StateFlow`, Abhängigkeits-Interfaces je Paket (`Oberflaeche`); echte
  Seiten **Start** (große Statusaussage, Lage-Karte, Bereiche, „Nicht verwaltet“ ohne Device Owner), **Einführung**
  (PIN → Codes → Export → Stufe → Abschluss, nicht überspringbar, ohne Zurück) und **Nachweis** (PIN-Dialog mit
  Ziffernblock und Bremse-Countdown, Biometrie Class 3 mit CryptoObject, Bestätigungswort, Urteil-Dialog mit Text
  und „was tun“ für alle 19 Codes). Sichere Fenster nur auf PIN-, Codes- und Nachweis-Seiten.
- `:design`: `PinZiffernblock`, `PinPunkte`.
- `:kern/sicherheit`: `Nachweisstelle` (einzige Stelle mit `FrischePin.bestaetigt()`), `PinRegeln`,
  `Bestaetigungswort` (zeitkonstant, Groß/Klein egal), Ports `PinAblage`/`BremsAblage`, `PinStand` aus `:daten`
  hierher; Eintragstyp `SICHERHEIT`.
- `:daten`: `BiometrieSchluessel` (`vigil_biometrie`), `Exporteur` (ZIP), `EinfuehrungSpeicher`, `ExportSpeicher`.
- `:laufzeit`: `Sitzungsende` (Display aus, Hintergrund ⇒ `FrischePin.verfallen()`).
- `:app`: `Bedienung` (Oberfläche über die Dienste, alles auf dem Strang), `Fensterregeln` (Release: FLAG_SECURE
  immer; Debug: abschaltbar), `MainActivity` als `FragmentActivity`, `HIDE_OVERLAY_WINDOWS`; Fakt
  `letzterExportWandMs` aus dem Exportstand.
- `app/src/debug`: `OberflaecheDebugReceiver` (`bildschirmschutz`, `export` ohne SAF-Dialog, `stand`),
  `AenderungDebugReceiver stufe` (Stufe ohne die am Emulator verbotenen IDs), `ProtokollDebugReceiver`
  `kopf_ueberspringen` und `schluessel` mit allen Schlüsseln.
- Version Catalog: `androidx.fragment` 1.9.1, `lifecycle-process`.
- Tests: 31 neue (`:kern` 10, `:ui` 20 inkl. 3 Compose-Tests und 9 Roborazzi-Seiten hell/dunkel, `:app` 1);
  gesamt 435 Unit-Tests + 23 Konsist-Tests (1 abgeschaltet).

## 0.3.0 (versionCode 3) – M2 Daten und Gerät – 08.10.2026

### Durchlauf 2 – 08.10.2026

- Plan: Entscheidungen E-36 (Nutzer-Authentifizierung nur für den Biometrie-Schlüssel, Pfeffer „nur entsperrt“),
  E-37 (Kettenbefund Abbruch = Wächterbefund ZUSTAND), E-38 (Ausweg „neuer Protokollschlüssel“ erst M6), E-39
  (DataStore aus dem Version Catalog entfernt, eigene atomare Dateien mit fsync).
- `:geraet` (neu): `DpmZugriff`/`AndroidDpmZugriff` (dünne Systemhülle, einzige SDK-Weiche: automatische Zeit ab
  API 36), `Massnahmentabelle` (48/48 Katalog-IDs: 17 Restriktionen, 4 Keyguard-Bits, 18 DPM-Methoden, 9 App-Logik
  über Gerätemerker; DHCP-Rücklesen nach Rückruf ≤ 2 s, sonst ungeprüft), `DpmGeraet` (Port `Geraet`, fail-closed
  ohne Device Owner, nie Hauptfaden), `FaktenSammler`/`Systemlage` (alle Fakten, unlesbar ⇒ `null`),
  `AndroidGeraetezustand` (AFU, Anruf über `AudioManager`, `BOOT_COUNT`), `Neustart` (einziger Weg, Anruf-Regel),
  `SperrenJetzt`, `Pakete` (`setPackagesSuspended`), `DpmReaktionsgeraet`; Manifest mit `<queries>` statt
  `QUERY_ALL_PACKAGES`.
- `:daten`: `Merkerliste` (Gerätemerker). `:laufzeit`: `EinStrang` (serieller Ausführer), `LogMelder` (bis M4).
- `:app`: `VigilApplication` + `Dienste` (Verdrahtung von Hand): beim Start `DatenStart.pruefen()` und
  Prüfstellen-Selbsttest auf dem Strang (bis bestanden keine Verschärfung am Gerät); `Aenderungen` mit
  `Pfadumgebung`, `Reaktionen`, `Ereignisse` mit `FlutschutzSpeicher`, `FrischePin`.
- `app/src/debug`: `AenderungDebugReceiver` (Debug-Knopf: `setzen`, `ruecklesen`, `fakten`, `selbsttest`,
  `abgleich`; Debug-Nachweis nur hier), `ProtokollDebugReceiver` mit der `Daten`-Instanz der App.
- Konsist: Systemsetter nur in `:geraet`, genau eine SDK-Weiche (`>= 36`, nur `:geraet`), `FrischePin.bestaetigt()`
  nie in `src/main`, `DpmGeraet` in der setzen-Positivliste.
- Tests: 24 in `:geraet`, 1 in `:daten`, 1 Verdrahtungstest in `:app` (Robolectric, `vigil.android.app` mit
  Robolectric offline); `docs/STAND.md` mit den Debug-Befehlen für V-M2-01…03.
- `:app`: versionCode 3, versionName 0.3.0.

### Durchlauf 1 – 08.10.2026

- Plan: Entscheidungen E-32 (Aktionsmenge, Neustart-Verbot), E-33 (Kiosk-Reaktion streng, fail-closed), E-34
  (Flutschutz/Entprellung bestätigt, Stand persistent), E-35 (Kette nicht prüfbar = Ausfall WARNUNG).
- `:daten` (neu): `JsonlProtokollDatei` (Zeile + fsync vor atomarem Kopf, unvollständiges Ende ergänzen/abschneiden,
  `ersetzen` atomar), `DatenProtokoll` (Regelkürzung, E-29 Kürzung vor Verweigerung), `DatenStart.pruefen()`
  (Abbruch vermerkt, Kopf nachgezogen, Bruch ⇒ `PROTOKOLL_BRUCH`, nicht prüfbar ⇒ Ausfall), Keystore-Ports
  `KeystoreProtokollSchluessel`/`KeystorePfeffer` (TEE, StrongBox nur versucht), `SicherZufall`, atomare
  JSON-Zustandsdateien mit Schemafeld `v` und Migration (Soll, Reaktionen, Neustart-Merker im DE-Speicher, PIN/Codes,
  PinBremse, Flutschutz, Uhr-Hochwassermarke, Besitzlisten), `Daten`/`DatenOrte`.
- `:kern/ereignis`: Port `Ereignisstandspeicher`; `Ereignisse` hält Entprell-/Flutschutzstand über Prozessneustarts
  (E-34).
- `app/src/debug`: `ProtokollDebugReceiver` (anhängen, prüfen, start, kürzen, schlüssel) für V-M2-01.
- Tests: 34 in `:daten` (inkl. Eigenschaften PD1/PD2 auf echten Dateien), 3 in `:kern`, Konsist-Regel „`:daten`
  ohne `:geraet`“.

## 0.2.0 (versionCode 2) – M1 Kern – 08.10.2026

### Durchlauf 3 – 08.10.2026

- Plan: Entscheidungen E-27 (Übernahme prüft wie Abgleich, Einführung danach Pflicht), E-28 (kein ungepfefferter
  Rückfall), E-29 (Protokoll nicht schreibbar ⇒ keine Änderung; M2 Kürzung, M6 Ausweg-Zustand), E-30 (PinBremse nach
  Neustart voll), E-31 (Einmal-Token bei fremdem Dienst).
- `:kern/aenderung`: `Auftrag.Uebernahme` (Ist als Soll, nur bei leerem Soll, keine Gerätewirkung, Prüfung wie
  Abgleich), `Soll.einfuehrungOffen` sperrt Verschärfungen über den Ist bis PIN, Codes und Export; Selbsttest
  fail-closed (keine Verschärfung am Gerät ohne bestandenen Selbsttest); `Auftrag.Reaktionswahl` (E-13: Tabelle nur
  Oberfläche mit frischer PIN); `Pfadumgebung` (Reaktionstabelle, Selbsttest-Stand).
- `:kern/sicherheit`: `FrischePin` bindet den Nachweis bei fremdem Dienst an den Auftrag (Einmal-Token, genau der
  Umfang, kein 30-s-Fenster).
- `:kern/ereignis`: 30 Ereignisarten (Plan §5.5) mit Standardstufe und Pflichtfeldern, `Ereignis` (serialisierbar),
  Entprellung (60 s), Flutschutz (10 je Art und Stunde, dann Zusammenfassung), `Waechterbefund` (Ausfall/Zustand,
  kein Ereignis), Pipeline `Ereignisse` (Entprellen → Flutschutz → Protokoll → Reaktion) über Port `Strang`.
- `:kern/reaktion`: 10 Aktionen ohne Löschen, Reaktionstabelle (erlaubte Menge + Standard je Art), `Belegung`,
  `Reaktionsplanung`, `Neustartregel` (nur AFU, Anruf/unlesbar ⇒ kein Neustart, 1× je 10 min auch über Neustarts),
  `Reaktionen` (Richtlinien nur über den Änderungspfad mit Herkunft REAKTION, Kiosk/Pakete erst nach L2/L3).
- `:kern/protokoll`: Kettenzeile (Laufnummer, SHA-256 des Vorgängers, HMAC-SHA256 über Port `ProtokollSchluessel`),
  Kettenkopf, Port `ProtokollDatei` (Vertrag Zeile fsync → Kopf fsync), Kettenprüfung (INTAKT/ABBRUCH/BRUCH/nicht
  prüfbar), Kopf nachziehen, Kürzung mit verkettetem Vermerk, `Protokollschreiber`.
- `:kern/bericht`: Wochenbericht (Zählung je Typ/Art/Stufe, Hinweise der Woche, Export-Alter, Ausfälle, Zustände,
  Kette). `:kern/selbsttest`: Prüfstellen-Selbsttest (21 Goldfälle, alle 19 Codes, Katalog↔Maßnahmen-Abgleich).
- Tests: 38 eigene Vigil-Vektoren (`vigil-testvektoren`: Abgleich, Übernahme, Kachel, Einmal-Token, Reaktion,
  Selbsttest), Eigenschaften PE1–PE7 und PF13 (Einmal-Token); Konsist: `neustart`/`sperrenJetzt` nur in Reaktion und
  Änderungspfad, jede Ereignisart mit Tabellenzeile, Erzeuger-Regel vorbereitet (bis M4 abgeschaltet).
- `:app`: versionCode 2, versionName 0.2.0 (Meilenstein M1).

### Durchlauf 2 – 08.10.2026

- Plan: Entscheidungen E-22 (L9/`LOESCHEN` gestrichen, 19 Codes), E-23 (Kachel nur verschärfen), E-24 (Abgleich nur
  fail-closed), E-25 (kein Einfrieren), E-26 (Funk-Auto-Aus als Automatik-Einstellung).
- `:kern`: `L9_LOESCHEN`, `L09Loeschen` und `Aenderung.loeschen` entfernt; `Anfrage.Abgleich` (L2B, L3, L4, L5,
  `FAKTEN_UNLESBAR`, keine L1-Frische); `Herkunft.nachweisPflicht`, `KACHEL` darf nicht abschwächen.
- `:kern/plan`: `Planung.planen` (Auftrag `Einzeln`/`Wahl`/`Abgleich` → Schritte mit Richtung, „nicht unterstützt“,
  Gerätebedarf; feste Reihenfolge), `Planung.einzeln`.
- `:kern/aenderung`: `Aenderungen.ausfuehren` – Herkunft, Relevanz, Prüfstelle, Bestätigung, frischer Nachweis,
  Kopfzeile vor jeder Wirkung, Soll vormerken, setzen + rücklesen, Teilabbruch, offene IDs im Soll, eine
  Schrittzeile je Schritt; `Ergebnis` (`Ausgefuehrt`, `BrauchtBestaetigung`, `BrauchtFrischePin`, `Verweigert`,
  `Abgebrochen`).
- `:kern/sicherheit`: `FrischePin` (30 s Laufuhr, Epoche, einmalig, Umfang, unmittelbarer Nachweis bei fremdem
  Dienst), `PinVerfahren`/`PinHash` (PBKDF2-HMAC-SHA256 120 000, Salz 16 Byte, Pfeffer-Port, Format `v1|…`),
  `Wiederherstellungscodes` (5 × `XXXX-XXXX`, Einmalverbrauch, zeitkonstant), `PinBremse` (4 frei, 30 s … 15 min,
  zwei Uhren, Neustart-Regel, Wanduhr-Rest gedeckelt).
- `:kern/ports`: `Geraet`, `SollSpeicher`, `Protokoll`, `Uhr`, `Pfeffer`, `Zufall`; `:testing`: Fakes dazu,
  `PfadArbs`.
- Tests: Warden-Vektoren 123/25 (L9-Löschfall ausgeschlossen), Pfad-Eigenschaften PF1–PF13, Konsist „setzen nur
  im Änderungspfad“ und „kein Modell kennt Löschen“; `:kern` erlaubt zusätzlich JDK-PBKDF2-Importe.

### Durchlauf 1 – 07.10.2026

- `:kern/modell`: `KatalogId`, `Richtlinie` (Ebene, Zuordnung, Wirkungsart, Risiko, Prüfregeln), `Stufe`/`Zusatz`/
  `Richtlinienwahl`, `Richtlinienzustand` (Soll/Ist), `Herkunft` (5, Plan §2.6), `PinNachweis` (Token ohne Inhalt in
  `toString`), `Fakten` (Feldnamen wie Warden-Vektoren), `Anfrage`, `Plan`/`Schritt`, `Urteil`
  (`Erlaubt`/`Bestaetigung`/`Verweigert`), `Pruefcode` (19 Plan-Codes + `FAKTEN_UNLESBAR`), `Pruefregel`.
- `:kern/katalog`: 48 Katalog-IDs – 26 Kern (Alltag 16, Festung +8, Einzelschalter 2), 7 Zusatz Unterwegs,
  15 Experte (≤ 20, E-10); `location_enforce` Experte (E-6), `date_time` heißt `config_date_time`.
- `:kern/profil`: Alltag ⊂ Festung, Zusatz Unterwegs additiv, Einzelschalter außerhalb; `wirksam(…)` (`frp_policy`
  nur mit FRP-Konto), Stufenwechsel als Zielzustand, Diff (erst aus, dann ein).
- `:kern/pruefstelle`: Port von Warden `pruefstelle/` (L1 Trio/ADB, L2 Kiosk, L3 Pakete, L4 Eingabe, L5 Netzweg,
  L6 Komplexität, L7 Update, L8 Uhr, L9 Löschen, L11 Freigaben), Relevanzliste, fail-closed; Vigil-Abweichungen:
  kein Import (E-7), jede fremde Kiosk-App ⇒ L2D (E-12), nur `required_password_complexity` (L6).
- `:kern/ports`: `FaktenQuelle`, `Massnahme`/`Massnahmen` mit Vollständigkeitsprüfung „jede ID genau eine Maßnahme“.
- `:testing`: Warden-Vektor-Adapter, kotest-Generatoren, `Eigenschaft.fuerAlle` (kapselt `runBlocking`), Fakes.
- Tests: 148 Warden-Vektoren eingefroren (124 anwendbar und grün, 24 begründet ausgeschlossen), alle 20 Codes
  getroffen; 15 Prüfstellen- und 5 Profil-Eigenschaften (je 2 000 Fälle); Konsist: `:kern/src/main` importiert nur
  Stdlib/kotlinx-serialization/sich selbst, Geheimnisträger überschreiben `toString`.
- `tools/emulator.sh provisionieren`: Device Owner mit Wiederholung (Befund 1 aus dem M0-Emulatortest), README-Hinweis.

## 0.1.0 (versionCode 1) – M0 Gerüst – 07.10.2026

- 10 Module nach Plan §2.1/E-15 (`:app`, `:kern`, `:geraet`, `:daten`, `:waechter`, `:laufzeit`, `:design`, `:ui`,
  `:testing`, `:pruefung-architektur`), `build-logic/` mit 6 Convention-Plugins, Version Catalog mit festgelegten
  stabilen Versionen.
- `pruefeModulgraph` (erlaubte Modulrichtungen) und Konsist-Grundregeln (Importgrenzen, kein Löschcode, keine
  Simulatoren in `main`, höchstens drei Activities, Systemplanung nur in `:laufzeit`).
- `:design`: Wald-Tokens hell/dunkel (aus Warden Stil Wald „Ruhe“), `VigilTheme` ohne dynamische Farben, Typografie,
  Formen, Abstände, 8 Grundkomponenten, eigene Status-Symbole; Kontrast-Test, Komponentenkatalog mit
  Roborazzi-Referenzbildern (hell/dunkel, 100 %/200 %).
- `:ui`: NavHost mit typsicheren Routen und Platzhaltern für alle 25 Seiten der Bildschirmliste (§3.4), Nachweis als
  Dialog-Route; Test: jede Route registriert, 200 % Schrift ohne Abschneiden.
- `device_admin.xml`: `limit-password`, `watch-login`, `force-lock`, `disable-keyguard-features`, `disable-camera`,
  `support-transfer-ownership`; kein `wipe-data` (E-8). Hülle `VigilAdminService` (DeviceAdminService) in `:laufzeit`.
- Eigenes adaptives Startsymbol mit Monochrom-Ebene (E-16).
- detekt (CLI, leere Baseline), Lint-Konfiguration, GitHub-Actions-CI, `tools/emulator.sh`,
  `tools/emulator-einrichten.sh` (AVD `vigil-api35`, Port 5556).
