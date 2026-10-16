# Emulatortest Vigil 0.9.8+ Feature-Runde 2 (Automatik, Pro-App, Auswerter, Leihnutzer, Wächter) + r8test am 16.10.2026 – GRÜN mit Befunden (kein Absturz)

Auftrag: `/home/gerd/vigil-work/TESTER-AUFTRAG.md`. Geprüft wurden die Emulatortest-Abschnitte 3 aus
`docs/changelog-teile/{automatik,proapp,auswerter,nutzer,waechter}.md`, dazu Regression und r8test. Kein Code geändert,
kein Gradle, kein Commit.

## Umgebung
- `emulator-5554`, AVD `vigil-api35` (API 35 `google_apis` x86_64), headless `-gpu swangle_indirect -cores 1 -memory 4096
  -no-snapshot-load -no-audio -no-boot-anim`; `config.ini` auf `hw.cpu.ncore = 1`, `hw.ramSize = 4096M` (Sicherung
  `config.ini.bak-test2`, am Ende zurückkopiert: `ncore = 2`, `ramSize = 2048M`). Im Gast: `nproc` = 1, `free -m` 3920 MB.
- Device Owner `de.ble1st.vigil/.VigilDeviceAdminReceiver`, Stufe FESTUNG, PIN 4829173. Für den Direct-Boot-Test wurde
  vorübergehend `locksettings set-pin 1234` gesetzt (am Ende `clear`). Chrome 124.0.6367.219 (Systemimage).
- Zusatzwerkzeug: Chrome-DevTools über `adb forward tcp:9222 localabstract:chrome_devtools_remote` + eigener
  WebSocket-Client (Scratch) zum Lesen von `chrome://policy`, weil uiautomator keine Web-Inhalte sieht.
- Das Gerät hat FLAG_SECURE-Oberflächen; Bedienung per `uiautomator dump` + `input`. Nutzer 10 (Leihnutzer) ist für
  uiautomator nicht lesbar (`null root node`), `screencap` liefert Schwarz.

| APK | SHA-256 | Paket / Version |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `4d182bda71d1384f14160c151c1f7aa0113cd3db2a8ea99c13fc5f0396b55410` | `de.ble1st.vigil` 21 / 0.9.8 |
| `app/build/outputs/apk/r8test/app-r8test.apk` | `ab28e0fae301168214c71377b0b8c13bb30a28e3db06520d7577dce21e4eb84d` | `de.ble1st.vigil` 21 / 0.9.8 (R8) |

(Hashes per `sha256sum` vor dem Test geprüft, identisch mit dem Auftrag.)

## Ergebnis je Prüfung (Debug-APK)

### 1. Kamera bei Sperre, Direct-Boot-Puffer (automatik.md)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| A1 `automatik_werte --ez kamera true` | grün | `automatik_werte (Debug, ohne PIN): Success(kotlin.Unit) … mikrofonBeiSperre=true, kameraBeiSperre=true` |
| A2 `signal BILDSCHIRM_AUS --ez gesperrt true` | grün | Befehl `diebstahl_sperre setzen [camera_dpm]: AUSGEFUEHRT`, `besitzliste: {diebstahl_sperre=[camera_dpm, no_airplane_mode, …, no_unmute_microphone]}`; `dumpsys device_policy` zeigt `disable-camera` + `userRestriction_no_camera`; `ruecklesen camera_dpm: ist=true … imSoll=false`; Kamera-App (`STILL_IMAGE_CAMERA`) → Dialog „Camera error – Can't connect to the camera." (Kamera sperrt) |
| A3 `ENTSPERRT` | grün | `diebstahl_sperre zurücknehmen [camera_dpm, …]: AUSGEFUEHRT besitz=[]`, `besitzliste: {}`, `ruecklesen camera_dpm: ist=false` |
| A4 Soll-Kamera (`setzen camera_dpm ziel true`) | grün | Bei AUS kein Befehl mit `camera_dpm` (0 Treffer, 3 Befehle), nach ENTSPERRT `ist=true imSoll=true`; danach mit zweitem Versuch (frische PIN) wieder aus |
| A5 `abgleich` bei stehender Sperre | grün | Vorgang `abgleich … AUSFUEHREN … schritte=[]`; Protokoll `NICHTS_ZU_TUN`, keine `SOLL_ABWEICHUNG`, keine Zeile „am Gerät an, nicht im Soll“; Kamera bleibt `ist=true` bis ENTSPERRT |
| A6 UI Schalter | grün | Seite Wächter › Automation: „Turn off the camera when locked“ unter „Mute the microphone when locked“; Umschalten fragt PIN; Protokoll #157/#158 `Automatik-Einstellungen geändert: [Kamera bei Sperre abschalten aus]` / `… an` |
| B1/B2 Direct Boot, Reboot 1 vor Entsperren | grün | `logcat -b all`: 0× „Couldn't find any receivers“; `VigilDirektstart: Prozess im Direktstart: Start bis zur Entsperrung verschoben`; `VigilRichtlinie: Direktstart: Rückruf ergebnis securityLogging (0) gepuffert: true`; `logcat -b crash` leer; `su 0 cat /data/user_de/0/de.ble1st.vigil/files/richtlinien_direktstart.json` → `{"eintraege":[{"art":"ergebnis","richtlinie":"securityLogging","code":0,…}],"verworfen":0,"v":1}` |
| B3 nach Entsperren (PIN 1234) | grün | `VigilDirektstart: Nutzer entsperrt: Prozessstart nachgeholt`; `VigilSignal: Signal RICHTLINIE {art=ergebnis, richtlinie=securityLogging, code=0, direktstart=ja}`; `Boot-Schritt Richtlinien-Rückrufe aus dem Direktstart: 1 abgeflossen, davon 0 nicht „gesetzt“`; Datei danach `{"eintraege":[],"verworfen":0,"v":1}`; Boot-Abgleich „11 Schritte, 0 gescheitert“; zweiter Neustart identisch (1 abgeflossen) |
| B4 Regression nach Direktstart | grün | `Protokoll beim Start: Intakt(zeilen=160) → Intakt(zeilen=160)`, Startseite normal, Debug-Befehle funktionieren |

Hinweis: API 35 sendet im Direktstart nur **einen** Rückruf (`securityLogging`, Code 0), nicht je Restriktion.

### 2. Pro-App-Menü (proapp.md)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| A1 Mobilfunkdaten sperren | grün | `mobildaten [de.ble1st.vigil.testapp] versuch=1: AUSGEFUEHRT bestaetigt=true`, `proapp_lesen mobildatenListe=[…]`, `soll mobildatenGesperrt=[…] offen=[]` |
| A2 Wirkung am System | grün | `dumpsys device_policy`: `meteredDisabledPackages=[de.ble1st.vigil.testapp]`; `dumpsys netpolicy`: „Admin restricted uids for metered data: u0: {10210}“ (UID der App) |
| A3 gemessenes WLAN simulieren | nicht prüfbar (Emulator-Grenze) | `cmd netpolicy set metered-network 'AndroidWifi;none' true` ohne Wirkung (`list wifi-networks true` leer, Netz bleibt `NOT_METERED`); Testapp war zudem durch Zero Trust pausiert |
| A4 Fremdeintrag | grün | Chrome sperren → Liste `[com.android.chrome, testapp]`; Testapp freigeben: `versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT`, Liste `[com.android.chrome]` bleibt |
| A5 Deinstallation/Neuinstallation | **Befund B-1** | `pm uninstall` → Soll vergisst App, DPM-Liste behält Namen; nach Neuinstallation neue UID nicht gesperrt (s. B-1) |
| A6 Vigil selbst | grün | `mobildaten [de.ble1st.vigil]: VERWEIGERT codes=[L3_KRITISCHES_PAKET]` |
| B1 Chrome härten | grün | `browser [com.android.chrome]: AUSGEFUEHRT bestaetigt=true`; `gehaertet=true abweichend=[]`, 17 Schlüssel (`AutofillAddressEnabled=false, … HttpsOnlyMode=force_enabled, DnsOverHttpsMode=automatic, … SyncDisabled=true`) |
| B2 `chrome://policy` | teils (**B-2**) | Chrome-FRE: „Your browser is managed by your organization“. Policy-Seite per DevTools gelesen: 12 Policies Status **OK** (u. a. `HttpsOnlyMode`, `DnsOverHttpsMode`, `PasswordManagerEnabled`, `BlockThirdPartyCookies`, `BrowserSignin`, `DefaultGeolocationSetting`), `SyncDisabled` „Unreleased“, vier **Error „Unknown policy.“**: `DefaultNotificationsSetting`, `DeveloperToolsAvailability`, `PromotionsEnabled`, `RemoteDebuggingAllowed` (Quelle jeweils „Platform“, „Mandatory“) |
| B3 Zurücknehmen | grün | `versuch=1: BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT`, `restriktionen={}`; neuer Chrome-Tab `chrome://policy`: alle 194 Zeilen „Not set.“ |
| B4 nicht unterstützt | nicht einzeln geprüft | (Unit-Test deckt ab) |
| B5 UI | grün | Apps › System › Chrome: Abschnitte „Mobile data“ („Block mobile data“) und „Harden browser“ (Hinweistext „Only works with Chromium browsers …“) |
| C1 Filter | grün | Ohne Filter nur „Third-party apps (1)“; Chip „System“: „System apps (241)“ mit Kennzeichen „System app“; Suche „YouTube“ liefert 2 |
| C2 YouTube pausieren | grün | Detailseite zeigt Hinweis „System app – suspending it can disrupt device functions; …“; „Suspend“ → `dumpsys package com.google.android.youtube`: `suspended=true`; `suspendedPackages=[com.google.android.youtube, …]`; Rücksetzen mit PIN (`Reset (with PIN)`) → nicht mehr suspendiert |
| C3 Settings | grün | Detail `com.android.settings`: „Protected: Vigil never suspends or restricts this app …“, kein Suspend-Knopf. System-App-Detail zeigt bei Rechten nur Default/Inherited, kein „Verweigern“ |
| C4 Android-Ablehnung | nicht reproduzierbar (**B-3**) | `com.android.shell` ließ sich pausieren, Android lehnte **nicht** ab (`suspended=true`, `suspendedPackages=[…, com.android.shell, …]`) |
| C5 Update-Deinstallation | grün | `pm uninstall-system-updates com.google.android.youtube` → Success, Version 19.17.42, weiter `suspended=true`; `lauf APP_PRUEFUNG: … Abgleich: 3 geprüft, 0 erneut gesetzt, 0 nachgezogen`; `apps.json` behält `pausiert` |

### 3. Auswerter: Netzverkehr, Entsperr-Chronik (auswerter.md)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| NV1 ohne `network_logging` | grün | UI „Network log is off“ + Knopf „Go to the policy …“ (führt zur Richtlinie, „Turn on“ setzt `network_logging` Soll+Gerät an); Schalter „Record domains“ aus; Einspeisen → `Netzverkehr: Aufzeichnung aus` |
| NV2 mit Richtlinie | grün | `1 Apps, 0 neue Domains im Stapel`; Seite „Chrome · 2 domains“, „Learning phase until 23.10.2026, 20:53“ |
| NV3 ohne Namen | grün | Detail „3 connections without a DNS name (addresses not stored)“ |
| NV4 Grundlinie | grün | `netzverkehr_grundlinie: true`; Protokoll #266 `Netzverkehr: Grundlinie festgelegt (Debug, 2 Domains in 1 Apps)` |
| NV5 neue Domain | grün | `1 neue Domains im Stapel`; UI „New since baseline: 1 domain in 1 app.“, „Last batch (…): 1 new domain.“, „3 domains · 1 new · 3 connections without a name“ |
| NV6 Lernphase/auto Grundlinie | grün | nach „Delete log“: Einspeisen `vor_tagen 8`, `netzverkehr_pflegen`: `grundlinie=…, vonHand=false`; UI „Baseline of 15.10.2026, 21:02, set automatically after the learning phase.“ (Logtext enthält nicht den Zusatz „Grundlinie automatisch gesetzt“, Zustand korrekt) |
| NV7 Fenster 31 Tage | grün | `uralt.example`/x.y nicht aufgenommen: `bytes` und `domains` unverändert (478 → 478) |
| NV8 Schalter aus (PIN) | grün | Banner „Recording off“, Protokoll #267 `Netzverkehr: Domains aufzeichnen aus`, Einspeisen → `Aufzeichnung aus`; wieder an (#268) |
| NV9 Datenschutz | grün | Debug-Export enthält nur `kopf.json, lagebericht.json, protokoll.jsonl, schluessel.json, manifest.json, signatur.json`; `grep -c neu.example`/`yy.example` = 0. „Delete log“ (PIN): `waechter/netzverkehr.json` und `netzprotokoll.jsonl` weg, `entsperrungen.json` bleibt (laut Doku Entscheidung 167) |
| Echt 1–3 | grün | `adb shell dpm force-network-logs` existiert → `Success` (keine Drosselung). Nach `VIEW https://example.org`: `VigilSignal: Signal NETZPROTOKOLL {anzahl=5, token=1}`, `Netzprotokoll: 5 Ereignisse aus Stapel 1 übernommen, jetzt 4 Einträge; Netzverkehr: 2 Apps, 1 neue Domains im Stapel`. `netzverkehr.json`: Chrome `example.org` n=4, GMS `safebrowsing.googleapis.com`. UI zeigt die GMS-Zeile als `com.google.uid.shared:10144` (**B-5**) |
| EC1 ohne `security_logging` | grün | `setzen security_logging ziel false` (2 Versuche) → Banner „Security log is off“ + Knopf „To the policy …“ (danach wieder an) |
| EC2 Einspeisen | grün | `entsperr_einspeisen 11 Einträge: … jetzt 15 gespeichert`; Tag 16.10. `entsperrungen=4 fehl=2` (3 eingespeist + 1 echte), UI „2 failed attempts“, „4 unlocks · first 20:35, last 20:56“ |
| EC3 nachts/Biometrie | grün | Vortage mit „2 at night“, „2 unlocks · first 23:30, last 23:50“, Detail „23:30:00 · Unlocked – Biometrics“, Badge „at night“ (beide Einträge liegen im Nachtfenster, anders als im Doku-Beispiel „1 nachts“ – Doku-Annahme, kein Fehler) |
| EC4 `entsperr_stand` | grün | je Tag `entsperrungen/fehl/nachts` plausibel |
| EC5 echt | grün | Display aus/an, falsche PIN, richtige PIN, `dpm force-security-logs` → `Success`; `entsperrungen.json`: `GESPERRT`, `VERSUCH_FEHLGESCHLAGEN (PIN)`, `VERSUCH_OK`, `ENTSPERRT (PIN)`; `entsperr_stand`: `entsperrungen=7 fehl=3` (mein erster Versuch mit zu früher Eingabe zählte korrekt nicht) |

### 4. Leihnutzer (nutzer.md)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| 1 `pm list users` vor | grün | nur `UserInfo{0:Owner:4c13} running` |
| 2 Seite, Start mit PIN | grün | „No guest user“, Name „Gast“, Knopf „Start guest user (with PIN)“; PIN → Wechsel |
| 3 danach | grün | `UserInfo{10:Gast:2500} running`, Flags `9472 (EPHEMERAL|EPHEMERAL_ON_CREATE|FULL)`, `am get-current-user` = 10 |
| 4 Grundschutz im Leihnutzer | grün (teils) | `dumpsys user`: Nutzer 10 mit `no_install_unknown_sources`, `no_debugging_features`, `no_config_credentials`; `VigilLeihnutzer: Leihnutzer (Prozessstart): Grundschutz: 3/3 gesetzt` (und `onEnabled`). Die Gastseite „Das ist ein Leihnutzer“ selbst nicht gelesen (**Emulator-Grenze**: uiautomator `null root node`, Screenshot schwarz, Shell darf `--user 10` nicht) |
| 5 Rückkehr | grün | `am switch-user 0` → Hauptnutzer (Sperrbildschirm); Nutzer 10 zunächst noch gelistet (Flags 2550, nicht running), nach ca. 30 s von selbst entfernt (`pm list users` nur Nutzer 0), `am stop-user 10` danach nicht nötig |
| 6 Protokoll | grün | #1/#2 `LEIHNUTZER` (angelegt, gestartet), #3 `Vigil hat den Leihnutzer angelegt (2 Nutzer auf dem Gerät).`, keine GEFAHR „Nutzer hinzugefügt“ |
| 7 fail-closed | nicht prüfbar (Emulator-Grenze) | `pm create-user Fremd` → „Cannot add user: no_add_user is enabled“ (Soll blockt auch die Shell) |
| 8 QS-Kachel | **Befund B-4** | `settings get secure sysui_qs_tiles` enthält `custom(…LeihnutzerKachel)`, Kachel „Guest user, with PIN“ in den Schnelleinstellungen sichtbar; Antippen bringt Vigil nach vorn, aber nicht auf die Seite „Guest user“ |
| 9 B-3 englische UI | grün | Startseite mit ausgefallenem Wächter: „Failure / Attention – a watchdog failed.“, Zeile „Failure … Boot integrity“ (kein „Boot-Integrität“ mehr); Seite „Guest user“ und Einstellungen vollständig englisch; Exporterinnerung nicht auslösbar (Export war jung) |

### 5. Wächter (waechter.md)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| 1 Installer-Herkunft Erstlauf | grün | `lauf INSTALLER_HERKUNFT: 1 Nutzer-Apps, offen 1, neu gemeldet 0 ereignisse=0 ausfall=-` |
| 2/3 fremd / Wechsel | grün | Paket-Signal löst den Lauf aus (nicht erst der Debug-Lauf): Ereignis `INSTALLER_AUFFAELLIG` Stufe **WARNUNG**, Befund „wurde von einem anderen Installer als bisher installiert“, Detail „Installer keiner (adb/Datei) → com.android.vending · angestoßen von com.android.shell“; `-i com.aurora.store` ergab Hinweis „stammt nicht von einem bekannten Installer“ (Installer wurde `keiner`, Aurora nicht installiert). Hinweis: der Debug-`lauf` unmittelbar danach meldet `ereignisse=0` (bereits gemeldet/Entprellung) |
| 4 Bestätigen | grün | `installer_bestaetigen … (Debug, ohne PIN): true`, danach `offen 0` |
| 5 Bluetooth | Emulator | `bt_lesen: Bluetoothlage(an=true, geraete=0) kennungen=[]`, `lauf BLUETOOTH_KOPPLUNG: 0 gekoppelt, neu 0, entkoppelt 0 ereignisse=0 ausfall=-` – der Emulator hat einen Adapter (kein Ausfall); Kopplung nur am Core-M6 prüfbar |
| 6 Tracker-Scan | teils (**B-6**) | YouTube: `Gefunden(ids=[firebase_analytics, google_admob, google_mediation]) in 593 ms`; YouTube Music identisch; Chrome: `Gefunden(ids=[])`; Play-Dienste: `ZuGross`. `lauf TRACKER_SCAN` scannt nur Nutzer-Apps (`von 1 Nutzer-Apps`), Systemapps nur per Einzelbefehl |
| 7 Simulator | grün | `simulator INSTALLER_AUFFAELLIG (Stufe WARNUNG, Kanal warnungen)`, `BLUETOOTH_KOPPLUNG (WARNUNG)`, `TRACKER_NEU (HINWEIS)` je `Ereignisse n≥1` (Logzeilen erscheinen doppelt, nur Debug-Log) |
| 8 Grundlinie zurücksetzen | grün | `grundlinie_zuruecksetzen TRACKER_SCAN: true (nächster Lauf setzt sie neu)`, Folgelauf ohne Ereignisse |

### 6. Regression
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Boot-Abgleich | grün | `LaufzeitDebugReceiver boot`: `nach Neustart: 11 Schritte, 0 gescheitert` (Schritt „Richtlinien-Rückrufe aus dem Direktstart: keine/1 abgeflossen“) |
| `Oberflaeche stand` | grün | `stufe=FESTUNG sollIds=34 offen=0 abgeschlossen=true aus=[debugging, self_protection] hinweise=true` |
| Startseite | grün | „Failure – Attention – a watchdog failed“, Stufe „Fortress“, „Open deviations none“, Log intact |
| Wächter-Gesundheit | grün | `gesundheit`: einziger Ausfall `BOOT_INTEGRITAET … Boot-Integrität nicht attestierbar (Kette nicht attestiert, GUELTIG)` (Emulator erwartet); Bluetooth ohne Ausfall |
| Protokollkette | grün | `ProtokollDebugReceiver pruefen`/`kette_pruefen`: `Intakt`; UI „Chain intact … signature match“ |
| Logcat | grün | `logcat -b crash` leer, keine `FATAL EXCEPTION` von `de.ble1st.vigil` |

## Ergebnis r8test (gleicher Emulator, über Debug installiert)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install | grün | `adb install -r app-r8test.apk` Success, `versionCode=21`, `pkgFlags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]` (nicht debuggable), Device Owner bleibt (`dpm list-owners`) |
| Debug-Receiver absent | grün | `dumpsys package de.ble1st.vigil \| grep -c DebugReceiver` = **0**; `am broadcast … OberflaecheDebugReceiver` → `result=0`, `logcat -s VigilDebug` 0 Zeilen |
| Start, Startseite | grün | Startseite wie im Debug-Bau (Fortress, Boot-Integrität Ausfall) |
| Seiten Netzverkehr / Entsperr-Chronik / Leihnutzer / Gerät prüfen | grün | Netzverkehr „Network log is off“; Entsperr-Chronik „Days (3)“, „3 failed attempts“ (Daten aus dem Debug-Lauf); Guest user „No guest user“; Check device „6 items open“ |
| Neustart (mit Displaysperre) | grün | vor Entsperren 0 Vigil-Zeilen, 0× „Couldn't find any receivers“, Puffer-Datei mit 1 Eintrag; nach Entsperren Datei geleert `{"eintraege":[],…}` |
| Boot-Abgleich im Protokoll | grün | Log-Seite: #31 Boot-Spur „BOOT_COUNT 7 → 8: unerwartet“, #40 Vor-Neustart-Sicherheitsprotokoll, **#41 „Boot-Abgleich: nach Neustart: 11 Schritte, davon 0 gescheitert“**; „Checked entries: 42 – chain and signature match“ |
| Restriktionen vor/nach | grün | `dumpsys user` „Effective restrictions“ Nutzer 0: 41 vor, 41 nach `adb reboot`, `diff` leer |
| Kein App-Log (E-110) | grün | `logcat -b all` nach Boot und Entsperren: 0 Zeilen `Vigil*`; `logcat -b crash` leer |

## Befunde
- **B-1 (Mobilfunkdaten, Einstufung: Fehler, geringe Schwere – Sperre geht nach Neuinstallation verloren, Anzeige/Liste behaupten sie weiter):**
  Nach `pm uninstall` + `adb install` einer gesperrten App bleibt der Paketname in der DPM-Liste, aber Android wendet
  die Sperre nur auf die alte UID an; die neue UID ist ungesperrt, Vigil hat die App aus dem Soll genommen und gleicht nicht nach.
  ```
  $ bc AenderungDebugReceiver mobildaten --es paket de.ble1st.vigil.testapp     # → AUSGEFUEHRT
  $ adb shell pm list packages -U de.ble1st.vigil.testapp   → uid:10211
  $ adb shell dumpsys netpolicy | grep -A1 "Admin restricted"   → u0: {10211}
  $ adb shell pm uninstall de.ble1st.vigil.testapp; adb install -r testapk-debug.apk
  $ adb shell pm list packages -U …                          → uid:10212
  $ adb shell dumpsys netpolicy | grep -A1 "Admin restricted"   → u0: {10211}   (stale, 10212 fehlt)
  $ adb shell dumpsys device_policy | grep meteredDisabled    → [de.ble1st.vigil.testapp]
  ```
  Beantwortet den „Offen“-Punkt des Changelogs: der Listeneintrag bleibt, wirkt aber nicht auf die neue UID.
  Reproduziert in zwei Durchläufen. Ob die Reinstallation von Vigil erkannt wird (Paket-Signal) und die Sperre nachsetzen
  müsste, ist eine Entscheidung des Autors; am Core-M6 gegenprüfen.
- **B-2 (Browser-Profil, Einstufung: Hinweis):** Auf Chrome 124 sind `DefaultNotificationsSetting`, `DeveloperToolsAvailability`,
  `PromotionsEnabled`, `RemoteDebuggingAllowed` laut `chrome://policy` Status Error „Unknown policy.“, `SyncDisabled`
  „Unreleased“; die übrigen zwölf OK, auch `HttpsOnlyMode=force_enabled` und `DnsOverHttpsMode=automatic`. Von den vier
  stehen drei in `AM_GERAET_ZU_PRUEFEN`, `DefaultNotificationsSetting` nicht. Zudem blieb der DevTools-Socket
  (`chrome_devtools_remote`) trotz `RemoteDebuggingAllowed=false` erreichbar (Userdebug-Image; am Core-M6 mit Release-Chrome prüfen).
  Vigil meldet das Rücklesen als `gehaertet=true abweichend=[]`, weil das Bündel gesetzt ist – ob Chrome die Schlüssel versteht, sieht Vigil nicht.
- **B-3 (System-Apps, Einstufung: Hinweis):** `com.android.shell` (adb-Shell-Paket) ist nicht durch L3 geschützt und
  ließ sich pausieren; Android lehnte nicht ab, ein Test der Meldung „von Android abgelehnt“ war damit am Emulator nicht möglich.
- **B-4 (QS-Kachel Leihnutzer, Einstufung: Fehler-Kandidat, ungeklärt):** Antippen der Kachel („Guest user, with PIN“) bei laufender
  App bringt Vigil nur nach vorn (Startseite/letzte Seite), nicht auf die Seite „Guest user“. Logcat:
  `ActivityTaskManager: START … cmp=de.ble1st.vigil/.MainActivity (has extras) with LAUNCH_MULTIPLE`, `onActivityRestartAttempt`.
  `MainActivity` hat `standard`-Launchmode ohne `singleTop`; die Extra `Meldeziel.EXTRA` kommt vermutlich nicht in
  `onNewIntent` an (Gegenprobe: `am start … --es de.ble1st.vigil.extra.ZIEL Apps` meldet „Activity not started, its current task has
  been brought to the front“, ebenfalls ohne Navigation). Betrifft dann auch Benachrichtigungs-Deep-Links bei laufender App.
  Kaltstart nicht prüfbar, weil `am force-stop` den Device-Owner-Prozess nicht beendet (pid bleibt 787).
- **B-5 (Netzverkehr, Einstufung: Hinweis):** Apps mit gemeinsamer UID erscheinen als `com.google.uid.shared:10144`
  (Seite und `netzverkehr.json`) statt als lesbarer Name.
- **B-6 (Tracker-Scan, Einstufung: Hinweis):** Erwartung „YouTube/Chrome/Play-Dienste liefern Signaturen“ trifft nur für YouTube
  und YouTube Music zu; Chrome 0 Signaturen, Play-Dienste `ZuGross` (240 MB). `lauf TRACKER_SCAN` erfasst nur Nutzer-Apps.
- **B-7 (Protokollrauschen, Einstufung: Hinweis):** Nach jedem ENTSPERRT der Diebstahl-Sperre schreibt der Soll-Abgleich je
  zurückgenommener eigener Restriktion eine ZUSTAND-Zeile „Android meldet: Richtlinie userRestriction_… aufgehoben“
  (#142–#150, 9 Zeilen für Kamera, Flug, WLAN, Bluetooth, Standort, Mobilnetz, Tethering, WLAN-Konfig, Mikrofon).
  Keine Abweichung, keine Meldung, aber Rauschen im Protokoll bei jedem Sperrzyklus.
- **B-8 (Einstellungen, Einstufung: Hinweis, ungeprüft):** Einstellungen › Language zeigt „German“, die Oberfläche ist
  englisch (`cmd locale get-app-locales` leer, Systemsprache englisch). Protokolltexte stehen dauerhaft deutsch in der
  englischen Oberfläche („Boot-Abgleich: Zustand – …“, „Prüfstellen-Selbsttest bestanden“, „Unerwarteter Neustart (Warnung)“);
  vermutlich bekannt (Protokolltext wird gespeichert).
- **B-9 (Emulator-Grenzen):** gemessenes WLAN ließ sich nicht simulieren; Nutzer 10 für uiautomator/Screenshot nicht lesbar
  (Gastseite nicht gelesen, Grundschutz nur per `dumpsys`/Log belegt); `pm create-user` durch `no_add_user` blockiert
  (fail-closed-Test entfällt); Boot-Integrität Ausfall (Software-Keystore); Direktstart liefert nur 1 Rückruf.
- **B-10 (Debug-Werkzeug, Einstufung: Hinweis):** Debug-`export_debug` setzt „Last export“ der App und „Exports so far“ (nur Debug-Bau relevant); Simulator-Logzeilen doppelt.

## Abgrenzung: nur am Core-M6 prüfbar
Echte Mobilfunkwirkung (SIM, gemessenes WLAN) und UID-Verhalten bei Neuinstallation (B-1); Wirkung der Browser-Policies in
Release-Chrome bzw. Vanadium/Brave/Vivaldi/Cromite/Edge; OEM-Verhalten beim Pausieren vorinstallierter Apps;
Kamera-HAL und Kamera-Schnelltaste am echten Keyguard, Videoanrufe; Anzahl und Codes der Policy-Rückrufe im echten FBE-Direktstart;
Methode bei Fingerabdruck- und Smart-Lock-Entsperrung; echte Verkehrsmengen/Dateigrößen; echtes Nutzerlimit und
Hersteller-`switchUser`; Bluetooth-Kopplung und Bond-State-Broadcast; Laufzeit des Tracker-Scans großer APKs.

## Aufräumen
Displaysperre entfernt (`locksettings clear --old 1234`), `user_switcher_enabled` auf 0, Testapp deinstalliert,
`network_logging` wieder aus, Emulator mit `adb emu kill` beendet, `config.ini` aus `config.ini.bak-test2` zurückgesetzt.
Die Vigil-Protokolldatei im AVD wurde im Test (Schritt NV6) per „Delete log“ geleert und umfasst seitdem nur diese Runde.
Scratch: `/tmp/claude-1000/-home-gerd-vigil-main/349dec1a-460c-425a-bd52-2dd3001bef9c/scratchpad/test2/`.
