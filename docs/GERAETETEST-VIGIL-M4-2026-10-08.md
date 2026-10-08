# Emulatortest Vigil M4 „Wächter gegen Schadsoftware“ (Gesamt) am 08.10.2026 – GRÜN mit 3 gelben Karten, 15 Beobachtungen (keine rote)

Gerät `emulator-5556`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64, headless), Grundlage `tools/emulator.sh reset`
(Snapshot `vigil-do-basis`; ein erster Reset wurde wiederholt, weil ich die Test-APK versehentlich vor dem Zero-Trust-Grundstand
installiert hatte). Geprüft wurde der Stand `a176af7` (Version 0.5.0 / versionCode 5) mit **Kopien** der vorhandenen Debug-APKs (nicht
gebaut; parallel arbeitete ein Opus-Agent im Repo, HEAD wanderte währenddessen auf `0b4f8a7`):

- Vigil `app-debug.apk`, SHA-256 `cdc934ef987a16dae7e7b4cc8be5da44aedcd4cccde00812cb720fdcac9c469e`; `aapt dump badging`:
  `versionCode='5' versionName='0.5.0' targetSdkVersion='37'`; auf dem Gerät `versionCode=5 minSdk=35 targetSdk=37`.
  Einstellungen/Info zeigt „Stand (Commit)“ `25ebe9ed69` (Befund 7).
- Test-APK `testapk-debug.apk` (`de.ble1st.vigil.testapp`, `CAMERA`), SHA-256
  `4778addb4f806c02e21f16905b7c5f35b6c06797afc5446776f353aeff3e620b`.

Device Owner bestätigt (`admin=de.ble1st.vigil/.VigilDeviceAdminReceiver,DeviceOwner,Affiliated`, `isOrganizationOwnedDevice=true`). Das
Warden-Gerät (5554) war nicht verbunden und wurde nicht angefasst. Test-PIN nur als ‹PIN›; Wiederherstellungscodes und
Bestätigungswörter stehen nicht in diesem Bericht (die Codes wurden nirgends notiert). Keine Screenshots, Dumps oder APKs im Repo.
Protokoll über den Debug-Export (nur im Scratchpad entpackt, jeder Export schreibt eine SICHERHEIT-Zeile). Dauer rund 50 Minuten
(09:37–10:25 Emulatorzeit). Die Uhr des Emulators wurde nicht verstellt (nur `uhr_test`/Simulator).

Start: 20 s nach `am start` leer bei `VigilFaden:E AndroidRuntime:E`; `Protokoll beim Start: Intakt(zeilen=0)`, `Prüfstellen-Selbsttest
bestanden`, `VigilAnker: Prozessanker gebunden: Empfänger/Beobachter 3/12`, `Dienststart: 16 Wächter, 1 Ereignisse`,
`Benachrichtigungsrecht selbst gewährt: true`, `Bluetooth-Recht selbst gewährt (E-67): true`; Boot-Abgleich „nach App-Update: 9 Schritte,
0 gescheitert“. **Kein Hauptfaden-Absturz im ganzen Test.**

## Ergebnis je Karte

### Teil A – Infrastruktur

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Anker gebunden (#51/#52) | grün | `VigilAnker: Prozessanker gebunden … 3/12` direkt nach Installation und nach dem Reboot; `dumpsys activity services` `hasBound=true`. (D3-Befund 9 damit belegt) |
| Signale → Ereignisse | grün mit Einschränkung | `KEYCODE_SLEEP`/`WAKEUP`: `signale` `BILDSCHIRM_AUS`, `BILDSCHIRM_AN`; **kein** `ENTSPERRT` (Befund 10); keine Protokollzeile, keine Meldung |
| Kanäle + SelfGrant (#61) | grün | `dumpsys notification`: genau `gefahr` (4), `warnungen` (3), `bericht` (2); `POST_NOTIFICATIONS`/`BLUETOOTH_CONNECT` `granted=true`, kein `BLUETOOTH_SCAN` |
| Melder | grün | GEFAHR ⇒ `kanal=gefahr gepostet=true`, WARNUNG ⇒ `warnungen`, HINWEIS ⇒ `kanal=keiner gepostet=false`; beide Meldungen stehen gleichzeitig (Dl.-1-Befund 1); `vis=PRIVATE publicVersion=Notification(…)`; Antippen ⇒ Seite Meldungen |
| V-M4-09 Soll-Abweichung repariert | grün | `abweichung_simulieren usb_file_transfer`: `am Kern vorbei aus ok ist=false`, `sechs_stunden: Soll-Abgleich abweichend=1`, `danach ist=true`; Meldung „Schutz weicht vom Soll ab … repariert“ (Kanal `warnungen`); zweiter Lauf `abweichend=0`, keine neue Meldung |
| Kettenalarm | grün | `kette_pruefen: Intakt(zeilen=154)`; `gesundheit PROTOKOLLKETTE ausfall=-` |
| Boot-Abgleich | grün | echter `adb reboot`: je Schritt `VigilTakt: Boot-Schritt …`, `Boot-Abgleich: nach Neustart: 9 Schritte, 0 gescheitert`, `Gestartet: Ereignis GESTARTET`; Protokoll #163 „Vor-Neustart-Sicherheitsprotokoll: keine (Sicherheitsprotokoll aus/nicht verfügbar)“, #164 „nach Neustart: 9 Schritte, davon 0 gescheitert“ |
| Takte geplant | grün | `dumpsys jobscheduler`: drei `androidx.work.systemjobscheduler:u0a209/1,/2,/3`-Jobs mit +5 h 24 min, +23 h 24 min, +6 d 23 h 24 min |
| Gesundheit | grün | 22 Zeilen (`SOLL_ABGLEICH`, `PROTOKOLLKETTE`, `BOOT_ABGLEICH`, `MELDER` + 18 Wächter), am Ende alle `ausfall=- seit=-` (außer Zustandstext bei `AUTO_REVOKE`) |
| M3-Befund 1 | grün | mit `bildschirmschutz an false`: Protokollzeilen-Dialog hat `fl=DIM_BEHIND SPLIT_TOUCH …` **ohne** `SECURE`, Bildschirmfoto sichtbar (mittleres Grau, nicht schwarz); danach `an true` ⇒ Fenster wieder `SECURE` |
| M3-Befund 2 / V-M3-06 | grün | Einstellungen → „PIN prüfen“ → „Mit PIN bestätigen“ ⇒ „Nachweis erbracht. Er gilt 30 Sekunden für genau diesen Vorgang.“; `stand` `frisch=true`; `KEYCODE_POWER` ⇒ `frisch=false` |
| M3-Befund 7 (E-56) | grün (nur falscher Code) | „PIN vergessen? …“ → falscher Code ⇒ „Der Code passt nicht (Fehlversuche: 2). Bitte erneut eingeben.“ vor der neuen PIN (Prüfung dauert ca. 5–8 s, Tasten solange aus); der gültige Code-Weg ist nicht belegt (Codes nicht notiert) |
| M3-Befund 6 | grün | `font_scale 2.0`, „PIN ändern“: Ziffernblock-Taste „Weiter“ einzeilig, kleinere Schrift; `font_scale 1.0` danach |
| M3-Befund 8 | grün | Stufen-Seite Festung (nicht angewendet): „Vigil fragt vor diesen Sperren nach, weil sie dich aussperren können: Tastaturen und Bedienungshilfen begrenzen, Selbstschutz von Vigil“ (Klartext); Protokollzeilen „App · ausgeführt · Apps […]: freigeben“, Kopf „Änderung“ |

### Teil B – Wächter #1–#11

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Grundlinien | grün | `zustand`: 18 Wächter-Zeilen; Protokoll #2–#20 „Grundlinie gesetzt …“; `SICHERHEITSPROTOKOLL` vor der Einführung „aus („security_logging“ nicht im Soll) – keine Auswertung“ (einmal, #11) |
| E-60 | grün | `BILDSCHIRM_AUS` im Signalzähler, `gezaehlt={BILDSCHIRM_AUS=…}` (am Ende 3), keine Protokoll-/Reaktionszeile |
| V-M4-01 Bedienungshilfe | grün (echt nur Nicht-Fremd-Zweig; fremd = Simulator) | `settings put secure enabled_accessibility_services …accessibilitymenu/.AccessibilityMenuService` ⇒ live `Signal BEDIENUNGSHILFEN`, `1 Einträge, davon 0 Dritt-Apps`, kein Ereignis; `settings delete` ⇒ Zustand „nicht mehr da: com.android.systemui.accessibility.accessibilitymenu“ (#46) |
| V-M4-02 Benachr.-Zugriff | grün | `cmd notification allow_listener com.example.fremd/.Mitleser` ⇒ `Signal`, `3 Einträge, davon 1 Dritt-Apps, neu gemeldet 1`, #47 `ZUGRIFF_NEU` GEFAHR, Meldung „Neuer Benachrichtigungszugriff“ („… kann jetzt alle Benachrichtigungen mitlesen – auch Einmal-Codes.“); Rückweg `disallow_listener` ⇒ „nicht mehr da“ (#60); Wert wie vorher |
| V-M4-03 Admin | grün | `lauf GERAETEADMINS`: `1 Einträge, davon 0 Dritt-Apps`, `bekannt=1`, kein Ereignis |
| V-M4-04 Overlay | gelb | Test-APK deklariert `SYSTEM_ALERT_WINDOW` nicht: `appops set … allow` ⇒ zwar Signal `OVERLAY_RECHT`, aber `17 Einträge, davon 0 Dritt-Apps`; Dritt-App-Zweig und `REQUEST_INSTALL_PACKAGES` nur über den Simulator (Befund 9); `appops … default` zurück |
| V-M4-05 ADB an | grün | vor der Einführung `lauf ADB`: `ereignisse=0`, `bekannt=1 gemeldet=[vor Einführung]`, Protokoll #9 `ADB_AN` **HINWEIS** (Zeile **ja**, keine Meldung; Befund 2); nach der Einführung **einmal** GEFAHR (#41/#42, Meldung „USB-Debugging ist an“, Kanal `gefahr`) – siehe E-70 |
| V-M4-06 Nutzer-CA | grün | `seclog_test TAG_CERT_AUTHORITY_INSTALLED` ⇒ `1 Alarme`, `NUTZER_CA: 0 Einträge …` direkt danach, #49 `SICHERHEITSPROTOKOLL` WARNUNG „CN=Vigil Test-CA“, Meldung Kanal `warnungen` |
| V-M4-07 Sicherheitslog-Tag | grün | `LOGGING_STOPPED` GEFAHR (Kanal `gefahr`, #51); `OS_STARTUP` `0 Alarme`, Zustand „Gerät startete mit Prüfzustand orange / dm-verity enforcing …“ (#53); `ADB_SHELL_CMD` 2× `0 Alarme` (ein echter Eintrag #44 verbrauchte „einmal je Boot“); `KEYGUARD_DISMISS_AUTH_ATTEMPT` `0 Alarme`; `USER_RESTRICTION_REMOVED` WARNUNG ohne Paketnamen im Text, Detail „Restriktion: no_sms, Verwaltung: com.fremd.verwaltung“ (#54) |
| Sicherheitsprotokoll echt | grün | nach der Einführung `lauf SICHERHEITSPROTOKOLL`: „nichts abrufbar (Ratenbegrenzung oder leer)“, `ausfall=-`; nach dem Reboot `laufend: 34 Einträge, 1 Alarme`, #158 „Gerät startete mit Prüfzustand **unbekannt** / dm-verity enforcing (System gestartet, laufend)“; Seite zeigt echte Einträge (`ADB_SHELL_CMD`, `SYNC_RECV_FILE` von meinen adb-Aufrufen) |
| Standard-App (#11) | grün (Simulator) | siehe DoD; echt am Emulator nicht auslösbar. Zusatz: `autofill_service` auf den System-Dienst Credential Manager ⇒ live Signal, `weg 1`, kein Ereignis, Zustand „nicht mehr da: Google Play services“/„Credential Manager“ (#155/#156); Wert danach zurück (GMS) |
| Übernehmen | grün | `grundlinie_uebernehmen BEDIENUNGSHILFEN` ⇒ `true`, #166 „Grundlinie übernommen (Debug, ohne PIN): 0 Einträge …“ |
| Melder (Dl.-1-Befund 1) | grün | GEFAHR und WARNUNG gleichzeitig sichtbar, Titel „Schutz weicht vom Soll ab“ |

### Teil C – Wächter #12–#20

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Grundlinien Dl. 3 | grün | 18 Zeilen; `ZERO_TRUST`/`BERECHTIGUNGEN`/`AUTO_REVOKE`/`SICHERHEITSPROTOKOLL`/`UHR` „keine Grundlinie“, `APP_PRUEFUNG bekannt=0`, `KENNUNGEN bekannt=2`, `KONTEN bekannt=0`, `DATENTRAEGER bekannt=0`; `uhr=Uhrstand(…markeMs=…)` |
| V-M4-08 a Zero-Trust an | grün | `app_allowlist_suspension` an (`AUSGEFUEHRT … GESETZT ist=true`), `zero_trust_abgleich` ⇒ `Grundlinie gesetzt (242 Pakete)`, #63 „Zero-Trust an: 242 Pakete als Grundlinie (nie rückwirkend)“ |
| V-M4-08 b Installation ⇒ pausiert | grün | `adb install` Test-APK 09:50:36.784 `Signal PAKET_NEU`, `ZERO_TRUST: 243 Apps, neu 1` **vor** `APP_PRUEFUNG … neu gemeldet 1`; `suspended=true`, `suspendingPackage=<0>android`; #64/#65 Reaktion „pausieren“, #66 Zustand „neue App pausiert“, #67 `APP_AUFFAELLIG` WARNUNG; Meldung „Neue App pausiert: Vigil-Testapp“ mit Aktion „Freigeben“ + „Auffällige App“. App-Start-Dialog „App pausiert“ nicht belegt (`monkey` ohne Dialog im uiautomator-Baum) |
| V-M4-08 c Freigeben nur mit PIN | grün (über die Seite, s. Teil D) | `suspended=false`, `apps=Appstand(freigegeben=[…testapp] …)`; Protokoll #69/#70 `BRAUCHT_FRISCHE_PIN`, #71 `AUSFUEHREN` „freigeben“, #72 Schritt `an=False` |
| #13 App-Prüfung | grün | `app_pruefen`: `quelle=SIDELOAD installer=null startsymbol=true rechte=[CAMERA] befunde=[SIDELOAD] verdaechtig=true`; `lauf APP_PRUEFUNG … neu gemeldet 0` |
| #15 Berechtigungs-Wächter | grün | `permission_guard` an; `install -r -g` ⇒ `PAKET_ERSETZT`, `BERECHTIGUNGEN: 243 Apps, 1 verdächtig mit gewährten Rechten`, `CAMERA: granted=false, flags=[USER_SET\|POLICY_FIXED\|…]`; Meldung „Rechte entzogen: Vigil-Testapp“ mit Aktion „Ansehen“ (Kanal `warnungen`); #76–#78. Gegenprobe `rechte_entziehen` Test-App `AUSGEFUEHRT … entzogen={…CAMERA}`, `com.android.settings` ⇒ `VERWEIGERT codes=[L3_KRITISCHES_PAKET]`; nie `granted=true` durch Vigil |
| #16 Auto-Revoke | grün | `lauf AUTO_REVOKE`: „nicht lesbar (Android bietet keinen öffentlichen Lesezugriff); Vigil selbst: nicht ausgenommen“, kein Ereignis, kein Ausfall |
| #17 Kennungen (E-63) | grün | `device_name` `sdk_gphone64_x86_64` → `Vigil-Test`: `Signal KENNUNG`, `KENNUNGEN: 2 lesbar, geändert 1`, #88 `KENNUNG_GEAENDERT` **HINWEIS** „Gerätename: „sd…“ → „Vi…““, keine Meldung, `gezaehlt` ohne `KENNUNG_GEAENDERT`; Wert zurück |
| V-M4-10 Konto | grün (Simulator-Pfad `konto_test`) | `hinzu=[com.google (v…@gmail.com)] [KONTO_GEAENDERT/WARNUNG]` ⇒ Meldung „Konto hinzugefügt“; `weg true` ⇒ „Konto entfernt“ (WARNUNG, `frp=false`); `KONTEN bekannt=0` unverändert |
| V-M4-11 microSD | grün | `ein true` ⇒ `[DATENTRAEGER_EIN/HINWEIS]` (#93, keine Meldung), `ein false` ⇒ `[DATENTRAEGER_AUS/HINWEIS]` (#94); mit `usb_otg` im Soll `[DATENTRAEGER_EIN/HINWEIS, SOLL_ABWEICHUNG/WARNUNG]` ⇒ Meldung „Schutz weicht vom Soll ab … Datenträger trotz Sperre eingehängt – Abgleich.“ (#97/#98); `usb_otg` aus (`ist=false imSoll=false`) |
| V-M4-12 Uhr | grün (Befund 6) | `+7200000` ⇒ `stufe=HINWEIS … Uhr um +1 h 59 min verstellt` (#102, nur Zeile); nach > 60 s `-7200000` ⇒ `WARNUNG`, Meldung „Uhr verstellt“ (#103/#104); `60000` ⇒ `stufe=null`; `zustand uhr=` Marke = reale Uhr |
| E-65 Restriktionslage | grün (Ersatzschlüssel) | `no_cellular_2g` ⇒ `0 Alarme` (Einmal-Schlüssel schon verbraucht, Befund 8); `no_install_unknown_sources_globally` (nicht im Soll) ⇒ #112 `SICHERHEITSPROTOKOLL` **HINWEIS** „Systemdienst räumte eine Restriktion beim Gerätestart ab – nicht im Soll“, keine Meldung |
| Tageslauf | grün | `sechs_stunden`: `Soll-Abgleich abweichend=0 unlesbar=0; Kette Intakt; Wächter 16 gelaufen, 0 Ereignisse, 0 Ausfall; Termine: ab M5`; 24-h-Lauf `BERECHTIGUNGEN aus (permission_guard nicht im Soll), AUTO_REVOKE …` |
| Gesundheit | grün | s. Teil A, 22 Zeilen ohne Ausfall |

### Teil D – Seiten, Simulator, Deep-Link, Befunde

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Wächter-Seite (Zustand ≠ Ausfall) | grün | Abschnitte „Wächter gegen Schadsoftware“ (18 Zeilen), „Abläufe“ (4: Soll-Abgleich, Protokollkette, Boot-Abgleich, Benachrichtigungen), „Kommt mit M5“ (7 Zeilen „… – kommt“); je Zeile Badge „Zustand: …“ (Symbol + Wort) und **darunter** „Prüfung: zuletzt … · letzter Erfolg …“; Zero-Trust/Berechtigungs-Wächter „aus (nicht im Soll)“, ADB „2 gemeldet, nicht übernommen“, Uhr/Sicherheitsprotokoll/Rechte ungenutzter Apps „noch keine Grundlinie“ (Befund 11) |
| Ausfall sichtbar | **gelb** | nicht auslösbar: `appops set … POST_NOTIFICATION ignore` bleibt `allow`, `melder_test` `gepostet=true`, `gesundheit MELDER ausfall=-`; `pm revoke POST_NOTIFICATIONS` wirkte (Prozess neu gestartet), aber Vigil gewährte sich das Recht binnen 1,4 s selbst zurück (Selbstheilung, `granted=true`) – kein Ausfall (Befund 1). Rückbezug auf `M4ComposeTest` „Ausfall getrennt vom Zustand“ |
| Jetzt prüfen (E-70-Weg) | grün | „16 Wächter geprüft.“; Log `Gesamtlauf (Jetzt prüfen): 16 Wächter, 0 Ereignisse, 0 Ausfall`; Prüfzeilen mit neuer Uhrzeit |
| Wächter-Detail + Übernehmen | grün | „Benachrichtigungszugriff“: Beschreibung, „1 gemeldet, nicht übernommen“, Grundlinie mit „com.example.fremd – gemeldet“, „Letzte Ereignisse“ mit `ZUGRIFF_NEU`, eigener „Jetzt prüfen“-Knopf; „Grundlinie übernehmen (mit PIN)“ ⇒ PIN-Dialog ohne Code-Umschalter und ohne Biometrie (nur Link „PIN vergessen? …“); falsche PIN ⇒ „Falsche PIN (Fehlversuche: 1).“; ‹PIN› ⇒ „Grundlinie übernommen.“, „in Ordnung (3 bekannt)“, #58 „Grundlinie übernommen (mit PIN): 3 Einträge, davon 1 Dritt-Apps“. USB-Debugging-Detail: kein Übernehmen-Knopf |
| Meldungen | grün | „9 Meldungen, davon 9 ungelesen“ (später 25/16), „Neu: …“, neueste zuerst, Filter Alle/Gefahr/Warnung (je Filter korrekt), Detail-Dialog „Was ist passiert / Was tun / Detaildaten“ (art, quelle, zeit, tag, text, herkunft) mit „Verstanden“; „Alle als gelesen markieren“ ⇒ „davon 0 ungelesen“ |
| Apps + Freigeben | grün | Seite „Apps – Dritt-Apps (1)“, Zeile „Vigil-Testapp“ „pausiert“ + „wurde ohne App-Store installiert“, kein Zero-Trust-Band (im Soll); Detail: „von Hand installiert“, Befunde, „CAMERA – angefordert“; „Freigeben (mit PIN)“ ⇒ PIN-Dialog, „Abbrechen“ ⇒ „Nichts geändert.“; ‹PIN› ⇒ „Ausgeführt.“, `suspended=false` (Befund 3: Status danach „auffällig“) |
| Apps: Vertrauen + Rechte zurück | grün | nach #15: „CAMERA – von Vigil entzogen“, **kein** Knopf „Rechte zurückgeben“, Hinweis „Entzogene Sensorrechte (CAMERA) gibt Vigil nie zurück. Erteile sie bei Bedarf selbst …“; „Vertrauen geben (mit PIN)“ ⇒ ‹PIN› ⇒ „vertraut“, `apps=Appstand(… vertraut=[…testapp] …)` (Anzeige erst nach ca. 3–8 s aktualisiert, Befund 5); „Vertrauen entziehen (mit PIN)“ lief **ohne PIN-Abfrage** (Befund 4) |
| Eingabe | grün | Text „… ist aus. Die Liste wirkt, sobald du die Begrenzung einschaltest (Festung).“; Tastaturen Gboard, Google Voice Typing; Bedienungshilfen Accessibility Menu, TalkBack; alle „System – immer erlaubt“, Schalter ausgegraut (`enabled=false checked=true`), Tippen ohne Wirkung |
| Sicherheitsprotokoll | grün | vorher-Fall am Emulator nur über `security_logging aus` (Seite erst nach der Einführung erreichbar): Band „Sicherheitsprotokoll aus (nicht im Soll). Android sammelt keine Sicherheitsereignisse für Vigil …“ mit Knopf „Zur Richtlinie ‚Sicherheitsprotokoll‘“ ⇒ Richtlinie `security_logging` (Einschalten ⇒ `Soll an · Gerät an`); mit Soll an kein Band, Liste neueste zuerst mit Badges Warnung/Hinweis/Gefahr, Titel („Restriktion deaktiviert“, „Sicherheitsprotokoll deaktiviert“ …), Filter (Gefahr ⇒ 1 von 1), Eintrag antippen zeigt Daten; „vor Neustart“-Einträge am Emulator keine |
| Deep-Link | grün (2 von 3 Zielen) | Schattenvorhang (`cmd statusbar expand-notifications` + `uiautomator` + `input tap`): „Neue App pausiert: Vigil-Testapp“ ⇒ Seite **Apps**; „Rechte entzogen“ Aktion „Ansehen“ ⇒ **Apps** (bei laufender App, `onNewIntent`, Seite über dem vorherigen Stapel); „Protokollkette gebrochen“ (GEFAHR) ⇒ **Meldungen**. Ausfall-Meldung ⇒ Wächter-Detail: nicht belegt (kein Ausfall auslösbar); Aktion „Freigeben“ selbst nicht getippt |
| E-70 Gesamtlauf nach Einführung | grün | „Einführung abschließen“ 09:43:20; **7 s später** `VigilWaechter: ADB: adb=true entwickler=false einfuehrung=true` und `Vigil: Gesamtlauf (Einführung abgeschlossen): 16 Wächter, 1 Ereignisse, 0 Ausfall`, #41/#42 `ADB_AN` GEFAHR + Meldung „USB-Debugging ist an“ – ohne weiteren Auslöser. Stufenwechsel-Lauf nicht geprüft (Festung nicht angewendet) |
| D2-Befund 6 dhcp nach Neustart | grün | echter `reboot`; `Boot-Schritt Soll-Abgleich` dauerte 6 s (2× Nachlesen); #160/#161 Abgleich `dhcp_hostname` `GESETZT`, #162 Zustand „kurz nach dem Start „aus“ gelesen (Rücklesen asynchron), ohne Meldung nachgezogen: dhcp_hostname“, **kein** `SOLL_ABWEICHUNG`, keine Meldung „Schutz weicht vom Soll ab“; `ruecklesen dhcp_hostname ist=true imSoll=true` |
| D2-Befund 4/5 | grün | #158 „Gerät startete mit Prüfzustand unbekannt / dm-verity enforcing …“ (ein Leerzeichen); #163 Zustand „Vor-Neustart-Sicherheitsprotokoll: keine (Sicherheitsprotokoll aus/nicht verfügbar)“ |
| Debug-Übernahme „ohne PIN“ | grün | #166 „Grundlinie übernommen (Debug, ohne PIN)“ |
| E-55 Neustart-Kachel | grün (nur Dialog) | `kachel neustart oeffnen true`: Seite „Gerät neu starten“ mit BFU-Erklärung, „Jetzt neu starten (mit PIN)“ ⇒ PIN-Dialog ohne Code-Umschalter, ohne Biometrie, ohne „PIN vergessen?“; „Abbrechen“ zweimal, kein Neustart. Biometrie-Weg per Unit-Test |
| 200 % Schrift (2 Seiten) | grün | Wächter (Badges umbrechen „Zustand: in Ordnung (0 / bekannt)“) und Meldungen (Titel umbrechen) lesbar, nichts abgeschnitten, scrollbar; zusätzlich „PIN ändern“ (M3-Befund 6 behoben) |
| Simulator (17 Karten) | grün | Seite „Simulator (Debug)“ unter Einstellungen; alle 17 Knöpfe, Ergebnis im Log `simulator <ART> (Standard …, Kanal …)` + Protokoll + Meldung (s. DoD); Beschriftungen teils abweichend (Befund 6) |

## DoD-Tabelle je K-B-Ereignisart (20)

Kanal laut `dumpsys notification --noredact`, Protokollzeile laut E-63 (HINWEIS der Wächter: Zeile **ja**, Meldung **nein**; nur die drei
Zustandswechsel werden **gezählt**). Jede Gefahr-/Warnung-Meldung hat eine Reaktionszeile „MELDEN – ausgeführt“, HINWEIS keine (E-68).
Deep-Link: Meldungen, wenn nichts anderes steht (3 Meldungen angetippt, s. Teil D).

| Nr. | Art | Auslösung | Stufe / Kanal | Protokollzeile (Nr.) | Meldung (Titel) | Urteil |
|---|---|---|---|---|---|---|
| 1 | `BEDIENUNGSHILFE_NEU` | Simulator (echt nur Nicht-Fremd-Zweig: live, kein Ereignis) | GEFAHR / `gefahr` | ja (#119/#120) | „Neue Bedienungshilfe aktiv“ | grün |
| 2 | `ZUGRIFF_NEU` | **echt** (`allow_listener`) + Simulator | GEFAHR / `gefahr` | ja (#47/#48; #121/#122) | „Neuer Benachrichtigungszugriff“ | grün |
| 3 | `GERAETEADMIN_NEU` | Simulator | GEFAHR / `gefahr` | ja (#123/#124) | „Neuer Geräteadministrator“ | grün |
| 4 | `AUTOFILL_NEU` | Simulator (echt: System-Dienst ⇒ live Signal, kein Ereignis) | WARNUNG / `warnungen` | ja (#125/#126) | „Autofill-Dienst gewechselt“ | grün |
| 5 | `OVERLAY_NEU` | Simulator (echt am Emulator nicht, Befund 9) | WARNUNG / `warnungen` | ja (#127/#128) | „Neues Overlay-Recht“ | grün |
| 6 | `APP_AUFFAELLIG` | **echt** (Test-APK, Sideload) + Simulator (Install-Erlaubnis) | WARNUNG / `warnungen` | ja (#67/#68; #129/#130) | „Auffällige App: …“ | grün |
| 7 | `ADB_AN` | **echt** (Einführung, E-70) + Simulator | vor Einführung HINWEIS, nach Einführung GEFAHR / `gefahr` | ja (#9 HINWEIS ohne Meldung; #41/#42; #132/#133) | „USB-Debugging ist an“ | grün |
| 8 | `NUTZER_CA_NEU` | Simulator (`seclog_test` CA ⇒ `SICHERHEITSPROTOKOLL`/WARNUNG) | GEFAHR / `gefahr` | ja (#134/#135) | „Neues Nutzer-Zertifikat“ („CN=Vigil Simulator-CA“) | grün |
| 9 | `SICHERHEITSPROTOKOLL` | **echt** (`ADB_SHELL_CMD` HINWEIS #44, #159), `seclog_test` (LOGGING_STOPPED, USER_RESTRICTION_REMOVED), Simulator | GEFAHR / `gefahr` bzw. WARNUNG / `warnungen` bzw. HINWEIS / keiner | ja (#51/#52, #54/#55, #136/#137, #112 HINWEIS) | „Sicherheitsprotokoll: …“ | grün |
| 10 | `STANDARD_APP_GEAENDERT` | Simulator | WARNUNG / `warnungen` | ja (#138/#139) | „Standard-App geändert“ („Neue Standard-App für Browser: „Vigil-Simulator““) | grün |
| 11 | `KENNUNG_GEAENDERT` | **echt** (`device_name`) + Simulator | HINWEIS / keiner | ja (#88, #140), keine Reaktionszeile, nicht gezählt | keine | grün |
| 12 | `KONTO_GEAENDERT` | Simulator (`konto_test`, Simulator-Knopf) | WARNUNG / `warnungen` (kein `frp_policy`) | ja (#89–#92, #141/#142) | „Konto hinzugefügt“ / „Konto entfernt“ | grün |
| 13 | `DATENTRAEGER_EIN` | Simulator (`datentraeger_test`, Knopf) | HINWEIS / keiner | ja (#93, #143) | keine (mit `usb_otg` zusätzlich `SOLL_ABWEICHUNG`) | grün |
| 14 | `DATENTRAEGER_AUS` | Simulator | HINWEIS / keiner | ja (#94, #144) | keine | grün |
| 15 | `UHR_VERSTELLT` | Simulator (−2 h; +2 h ⇒ HINWEIS) | WARNUNG / `warnungen` (+2 h: HINWEIS) | ja (#103/#104, #145/#146; #102 HINWEIS) | „Uhr verstellt“ | grün (Befund 6) |
| 16 | `SOLL_ABWEICHUNG` | **echt** (`abweichung_simulieren`, repariert), Datenträger-Ableitung, Simulator | WARNUNG / `warnungen` | ja (#97/#98, #148/#149; Reparatur #152–#154) | „Schutz weicht vom Soll ab“ | grün |
| 17 | `PROTOKOLL_BRUCH` | Simulator (synthetischer Befund; echte Kette `Intakt(zeilen=154)`) | GEFAHR / `gefahr` | ja (#150/#151) | „Protokollkette gebrochen“ ⇒ Deep-Link **Meldungen** ✓ | grün |
| 18 | `BILDSCHIRM_AUS` | **echt** (`KEYCODE_SLEEP`) | HINWEIS, nur gezählt (`gezaehlt={BILDSCHIRM_AUS=3,…}`) | keine Zeile | keine | grün |
| 19 | `ENTSPERRT` | am Emulator nicht auslösbar (kein Keyguard, `USER_PRESENT` bleibt aus; Befund 10) | HINWEIS, nur gezählt | – | – | **gelb** |
| 20 | `GESTARTET` | **echt** (`adb reboot`) | HINWEIS, nur gezählt (`gezaehlt={…, GESTARTET=1}`, Boot-Schritt „Gestartet: Ereignis GESTARTET“) | keine Zeile | keine | grün |

Ergebnis: **19 grün, 1 gelb, 0 rot**. Echt ausgelöst: Nr. 2, 6, 7, 9 (nur Hinweis-Zweig), 11, 16, 18, 20; der Rest über Simulator bzw.
Debug-Befehle durch den echten Bewerter und die echte Pipeline.

## Beobachtungen zu Bedienung und Design

- Seiten Wächter, Meldungen, Apps, Eingabe, Sicherheitsprotokoll: durchgängig Wald-Akzent für Bedienelemente und Abschnittstitel;
  Zustandsbadges tragen **Symbol und Wort** (nie nur Farbe: Haken „in Ordnung“, Dreieck „Warnung“, Schild „Gefahr“, „i“ „Hinweis“).
- Wächter-Seite: die getrennten Zeilen „Zustand: …“ und „Prüfung: …“ sind klar und der Einleitungssatz erklärt den Unterschied;
  mit 200 % Schrift bleibt alles lesbar, die Badges laufen zweizeilig.
- Meldungen/Meldungs-Dialog: verständliche Sätze („Was ist passiert / Was tun“); „Neu:“ ist ein guter Marker. „Detaildaten“ zeigen
  Rohfelder (art, quelle, tag) – für Experten passend.
- Eingabe: ausgegraute Schalter mit Badge „System – immer erlaubt“ sind eindeutig; Hinweistext zur Begrenzung gut.
- PIN-Dialog: nach einer falschen PIN verlor ich einmal die erste Ziffer des Folgeversuchs („5 Ziffern eingegeben“, Befund 14).
- Einführung Schritt 4: unter „ADB-Sperre jetzt“ steht bei **eingeschaltetem** Schalter nur der Text „Aus: USB-Debugging bleibt vorerst
  erlaubt …“ (beschreibt den ausgeschalteten Zustand, wirkt bei „an“ widersprüchlich).
- Wächter-Detail eines nicht übernommenen Wächters (ADB) listet „nach Einführung – gemeldet“, „vor Einführung – gemeldet“, „adb“ als
  Grundlinie; die Meldungs-Marker sind für Laien kryptisch.
- Rückstapel: nach Deep-Link „Ansehen“ liegt Apps über Wächter-Detail; zurück führt über die vorherigen Seiten (nachvollziehbar).

## Befunde für Opus

| Nr. | Schwere | Befund |
|---|---|---|
| 1 | Hinweis (Testweg) | Karte „Ausfall sichtbar“ am Emulator nicht belegbar: `appops set de.ble1st.vigil POST_NOTIFICATION ignore` ändert nichts (`allow`); `pm revoke … POST_NOTIFICATIONS` startet den Prozess neu, Vigil gewährt sich das Recht binnen 1,4 s selbst (Selbstheilung, Log `Benachrichtigungsrecht selbst gewährt: true`) und **verliert dabei die aktiven Meldungen** (Schattenvorhang danach leer bis auf neue). Wächter-Ausfall-Badge, Ausfall-Meldung und Deep-Link ⇒ Wächter-Detail bleiben nur per `M4ComposeTest` belegt. Vorschlag: Debug-Befehl, der einen Wächter-Ausfall provoziert |
| 2 | niedrig (Anleitung) | V-M4-05: vor der Einführung steht `ADB_AN` als HINWEIS **mit** Protokollzeile (#9, E-63), `gezaehlt` bleibt `{}` (gezählt werden nur BILDSCHIRM_AUS/ENTSPERRT/GESTARTET). Anleitung („nur gezählt, keine Zeile“) auf E-63 angleichen |
| 3 | niedrig (UI) | Nach „Freigeben“ zeigt die App-Detailseite den Status **„auffällig“** statt „freigegeben“ (Anleitung erwartet „freigegeben“; die Freigabe steht nur in `apps=…freigegeben`, bei „vertraut“ erscheint „vertraut“). Freigabe ist so nicht erkennbar |
| 4 | niedrig (Entscheidung) | „Vertrauen entziehen (mit PIN)“ lief **ohne** PIN-Abfrage (#82 `AUSFUEHREN`, kein `BRAUCHT_FRISCHE_PIN`; Verschärfung). Knopf-Beschriftung und Anleitung sagen „mit PIN“ – entweder Beschriftung anpassen oder gewollt dokumentieren |
| 5 | niedrig (UI) | Nach „Ausgeführt.“ zeigt die Detailseite Status und Knopf erst nach ca. 3–8 s neu („Vertrauen geben“ blieb stehen, obwohl `vertraut=[…]`); bei schneller Folgebedienung verführt das zu Fehlbedienung |
| 6 | niedrig (Debug) | `uhr_test`/Simulator `UHR_VERSTELLT` schreiben die **synthetische Wanduhrzeit** (±2 h) in die Kettenzeile (#102 11:56, #103 07:58, #145 08:08 neben 10:0x) – Zeitleiste im Protokoll wirkt gesprungen; Text „+1 h 59 min“ statt „+2 h“ (`sprung=7199999`). Simulator-Beschriftungen weichen von der tatsächlichen Stufe ab: `UHR_VERSTELLT (HINWEIS)` liefert −2 h WARNUNG, `SICHERHEITSPROTOKOLL (WARNUNG)` liefert LOGGING_STOPPED GEFAHR / Kanal `gefahr` (Log „Standard WARNUNG, Kanal warnungen“) |
| 7 | Hinweis | Einstellungen/Info: „Stand (Commit)“ `25ebe9ed69`, Repo-HEAD zur Testzeit `a176af7` (Versions-Commit), Version 0.5.0 (5) steckt aber drin – wie M3-Befund 9; Stempel eine Stufe älter oder „dirty“-Bau, klären |
| 8 | niedrig (Anleitung) | E-65: Einmal-Schlüssel `sys:<boot>:<Schlüssel>` wird auch bei Entprellung verbraucht (D3-Befund 5): `no_cellular_2g` direkt nach einem anderen `USER_RESTRICTION_REMOVED`-Aufruf ⇒ `0 Alarme`, Ersatz `no_install_unknown_sources_globally` ⇒ HINWEIS wie erwartet. Anleitung: erst nach > 60 s und je Schlüssel nur einmal je Boot |
| 9 | niedrig (Testbarkeit) | Test-APK deklariert weder `SYSTEM_ALERT_WINDOW` noch `REQUEST_INSTALL_PACKAGES`: der Dritt-App-Zweig von OVERLAY/INSTALL_ERLAUBNIS ist nur über den Simulator auslösbar (`appops … allow` ⇒ `0 Dritt-Apps`). Beide Rechte in `:testapk` ergänzen würde V-M4-04 echt machen |
| 10 | Hinweis | `ENTSPERRT` am Emulator nicht auslösbar (kein Keyguard, `USER_PRESENT` kommt nicht, auch nicht nach `wm dismiss-keyguard`); Zählweg per Unit-Test bzw. am Core-M6 |
| 11 | niedrig (Texte) | Wächter-Seite meldet „noch keine Grundlinie“ für Wächter ohne Mengen-Grundlinie, die trotzdem laufen (Uhr: Marke gesetzt, Sicherheitsprotokoll nach der Einführung „laufend“, Rechte ungenutzter Apps „nicht lesbar“); „nicht anwendbar“ bzw. der eigene Zustandstext wäre klarer |
| 12 | niedrig (Text) | Boot-Zeile „Vor-Neustart-Sicherheitsprotokoll: keine (Sicherheitsprotokoll aus/nicht verfügbar)“ erscheint, obwohl `security_logging` im Soll und an ist (am Emulator liefert Android keine Vor-Neustart-Einträge); „aus/nicht verfügbar“ vermischt beides |
| 13 | niedrig (Anleitung) | Einführung: Schritt 3 (Export) entfällt, wenn zuvor der Debug-`export` lief (`letzterExportWandMs` gesetzt) – es folgt direkt „Schritt 4 von 5“. In der Anleitung vermerken oder den Debug-Export vor der Einführung vermeiden |
| 14 | niedrig (UI) | PIN-Dialog (Wächter-Detail): nach „Falsche PIN (Fehlversuche: 1).“ fehlte beim nächsten Eintippen eine Ziffer (nur einmal gesehen, vermutlich Layoutsprung wie M3 „Ziffernblock“); mit Löschen und Neueingabe unauffällig |
| 15 | Hinweis | HEAD und Arbeitsbaum des Repos änderten sich während des Tests (Opus-Agent, `0b4f8a7`, viele `M`-Dateien); getestet wurde ausschließlich die Kopie `vigil-m4-app-debug.apk` von `a176af7`. Nicht belegt außerdem: App-Start-Dialog der pausierten Test-App, PIN-vergessen mit gültigem Code (Codes nicht notiert), Stufenwechsel-Gesamtlauf, Neustart-Kachel mit ‹PIN› |

## Nach dem Test

- Zurückgesetzt: `app_allowlist_suspension` aus, `permission_guard` aus, `usb_otg` aus, `security_logging` wieder an (Soll Alltag),
  `device_name` `sdk_gphone64_x86_64`, `enabled_notification_listeners` wie vorher, `enabled_accessibility_services` `null`,
  `autofill_service` GMS, `appops` Vigil `POST_NOTIFICATION` `allow` und Test-APK `SYSTEM_ALERT_WINDOW` `default`, `font_scale 1.0`,
  `bildschirmschutz an true`.
- `dumpsys device_policy | grep -A8 "Global Policies"`: **nicht leer**, die Restriktionen der Stufe **Alltag** (über die
  Einführung gesetzt, ADB-Sperre aus) bleiben stehen: `no_add_user`, `no_bluetooth_sharing`, `no_config_credentials`,
  `no_content_suggestions`, `no_factory_reset`, `no_install_unknown_sources`, `no_usb_file_transfer`; `disabledKeyguardFeatures=8`,
  `mPasswordComplexity=0`. Sie verschwinden mit dem nächsten `tools/emulator.sh reset` (es wurde **kein** Snapshot gesichert).
- Test-App `de.ble1st.vigil.testapp` bleibt installiert (`pm uninstall` verboten): freigegeben, `suspended=false`, `CAMERA
  granted=false` mit `POLICY_FIXED`.
- Crash-Puffer `logcat -d -b crash` 0 Zeilen (nach dem Reboot); vor dem Reboot hatte der mitgeschriebene Filter
  `VigilFaden:E AndroidRuntime:E` 0 Treffer; `logcat -d | grep -iE "FATAL|ANR in|VigilFaden"` leer (keine fremden SystemUI-ANRs).
  Kette durchgehend intakt (`Intakt(zeilen=154)` vor dem Reboot, `Intakt(zeilen=156) → Intakt(zeilen=156)` beim Start danach).
- Nichts aus „Nie am Emulator setzen“, kein `pm uninstall`/`pm clear`/`rm`/`dpm`/`locksettings`/`bmgr`/Werksreset, kein
  Notruf/Dialer, kein `adb_enabled 0`, keine Uhrverstellung, nichts an Warden, nicht gebaut. Verweigerte Aktionen: `cmd notification
  set_notifications_enabled_for_package` (unbekannter Befehl, nicht wiederholt). Gerät auf HOME, Emulator mit `tools/emulator.sh stop`
  beendet, kein Snapshot.
