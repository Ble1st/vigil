# Emulatortest Vigil 1.0.0 (vc 22) Runde 3 – Nachprüfung B-1/B-3/B-5/B-6/B-7/B-8 + r8test am 16.10.2026 – GRÜN mit einem Rest zu B-7 (Kamera)

Auftrag: `/home/gerd/vigil-work/TESTER-AUFTRAG-3.md` (Grundlage `TESTER-AUFTRAG.md`, Bericht Runde 2, CHANGELOG-Block
„Befunde Emulatortest Runde 2 behoben“). Kein Code geändert, kein Gradle, kein Commit.

## Umgebung
- `emulator-5554`, AVD `vigil-api35` (API 35 `google_apis` x86_64), headless `-gpu swangle_indirect -cores 4 -memory 6144
  -no-snapshot-load -no-audio -no-boot-anim`; `config.ini` auf `hw.cpu.ncore = 4`, `hw.ramSize = 6144M` (Sicherung
  `config.ini.bak-test3`, am Ende zurückkopiert: `ncore = 2`, `ramSize = 2048M`). Host 12 Kerne / 14 GB.
- Im Gast: `nproc` = **4**, `free -m` total **5929 MB** (Swap 4447 MB).
- Device Owner `de.ble1st.vigil/.VigilDeviceAdminReceiver` (DeviceOwner, Affiliated), Stufe FESTUNG, PIN 4829173. Für den
  Direktstart vorübergehend `locksettings set-pin 1234` (am Ende `clear --old 1234`).
- FLAG_SECURE: Bedienung per `uiautomator dump` + `input` (Hilfsskripte `ui.sh`, Scratch `test3/bc.sh`, `test3/finde.sh`).
  Vor der ersten Entsperrung ist `/sdcard` nicht verfügbar – Dump dann nach `/data/local/tmp`.

| APK | SHA-256 (geprüft, = Auftrag) | Paket / Version |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `f0e786d3956bf0e155b180690d87fbd09e416981fc3ca6763101e07c709052a5` | `de.ble1st.vigil` 22 / 1.0.0, `application-debuggable` |
| `app/build/outputs/apk/r8test/app-r8test.apk` | `cad9419dadb139ec906eedd6dde58f3525c010de956beff21d821eb691795e35` | `de.ble1st.vigil` 22 / 1.0.0 (R8), nicht debuggable |
| `~/Schreibtisch/vigil-1.0.0-vc22/vigil-1.0.0-vc22.apk` (Release, nur geprüft) | `2bb59329193a952aff3e42c4fe959e2552dac675891373b5bad09b38d9a0de26` | s. u. |
| `testapk/build/outputs/apk/debug/testapk-debug.apk` (Test-App) | `7649e08d539f79d68564a8f43cac00dcaa4e06e9cadc5ff1d07ba676256baec2` | `de.ble1st.vigil.testapp` |

Release-APK (build-tools 37.0.0), nicht installiert (Signaturwechsel gegenüber dem debug-signierten Device Owner):
```
$ apksigner verify --print-certs -v vigil-1.0.0-vc22.apk
Verifies
Verified using v1 scheme (JAR signing): false
Verified using v2 scheme (APK Signature Scheme v2): false
Verified using v3 scheme (APK Signature Scheme v3): true
Number of signers: 1
V3.0 Signer: certificate DN: CN=Ble1st, OU=Vigil, O=Privat, C=DE
V3.0 Signer: certificate SHA-256 digest: ae8b8aa873bfa08a9b0f4f72a7b61b57c37e4a537779f3d164a629dc998e70d7
V3.0 Signer: key algorithm: RSA, key size (bits): 4096
$ aapt dump badging vigil-1.0.0-vc22.apk
package: name='de.ble1st.vigil' versionCode='22' versionName='1.0.0' … compileSdkVersion='37'
sdkVersion:'35'  targetSdkVersion:'37'
(keine Zeile „application-debuggable“; zum Vergleich app-debug.apk: „application-debuggable“)
```
Ergebnis: versionCode 22, versionName 1.0.0, **nicht debuggable**, nur v3-signiert.

Debug-APK per `adb install -r` über die r8test aus Runde 2: `Success`, `versionCode=22 … pkgFlags=[ DEBUGGABLE HAS_CODE … ]`,
`dpm list-owners` unverändert. Startzustand: `stand: … stufe=FESTUNG sollIds=33 offen=0 … abgeschlossen=true`,
`boot: nach Neustart: 11 Schritte, 0 gescheitert`; „Effective restrictions“ Nutzer 0: 41 Zeilen.

## Ergebnis je Befund (Debug-APK)

| Befund | Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|---|
| **B-1** | Sperren | grün | `mobildaten [de.ble1st.vigil.testapp] versuch=1: AUSGEFUEHRT bestaetigt=true`; `pm list packages -U` → `uid:10210`; `dumpsys netpolicy` „Admin restricted uids for metered data: u0: {10210}“ |
| | Deinstallation | grün | `adb uninstall` → `proapp_lesen soll mobildatenGesperrt=[de.ble1st.vigil.testapp]` (**Soll bleibt**), DPM-Liste `[de.ble1st.vigil.testapp]` |
| | Neuinstallation | **behoben bestätigt** | `adb install` → `uid:10211`; Logcat `VigilSignal: Signal PAKET_NEU {paket=de.ble1st.vigil.testapp}`; Protokoll #77 `VORGANG REAKTION AUSFUEHREN „Apps [de.ble1st.vigil.testapp]: Mobilfunkdaten sperren (neu installiert)“`, #78 `SCHRITT GESETZT „… Mobilfunkdaten sperren (neu installiert)“`; `dumpsys netpolicy` „u0: {**10211**}“ (neue UID gesperrt, alte 10210 weg); Soll weiter `[de.ble1st.vigil.testapp]` |
| **B-3** | Oberfläche | grün | Apps › System › Suche „Shell“ → Detail `com.android.shell`: „Protected: Vigil never suspends or restricts this app …“, **kein** Suspend-Knopf (Runde 2: pausierbar) |
| | Prüfstelle | **behoben bestätigt** | Es gibt keinen Debug-Befehl zum Pausieren; L3 im Pfad per `WaechterDebugReceiver rechte_entziehen --es paket com.android.shell` geprüft: `VERWEIGERT codes=[L3_KRITISCHES_PAKET] grund=Prüfstelle verweigert`; Protokoll #85 `VORGANG REAKTION VERWEIGERT codes=[L3_KRITISCHES_PAKET]`; `dumpsys package com.android.shell` `suspended=false`; `adb shell echo adb-ok` → `adb-ok` |
| **B-5** | Einspeisung | grün | `setzen network_logging ziel true` → `AUSGEFUEHRT … ist=true`; `dumpsys package com.google.android.gms` → `sharedUser=… com.google.uid.shared/10144`, `pm list packages -U --uid 10144` → gsf + gms; `netzverkehr_einspeisen --es paket com.google.uid.shared:10144 …` → `2 neue Domains im Stapel` |
| | echter Verkehr | grün | `am start -a VIEW -d https://example.org` (Chrome lädt), `dpm force-network-logs` → `Success`; `Signal NETZPROTOKOLL {anzahl=25, token=1}`, `Netzprotokoll: 25 Ereignisse … Netzverkehr: 4 Apps, 8 neue Domains im Stapel` |
| | Anzeige | **behoben bestätigt** | Log › Network traffic: Liste „**Google Play services (+1 more)** · 7 domains · 7 new · 1 connection without a name“, „Cell Broadcast Service (+2 more)“ (UID 1073, s. N-4), „Chrome“; Detail: Titel „Google Play services (+1 more)“, Unterzeile `com.google.uid.shared:10144`, „**Shared UID, traffic counts for all of them: com.google.android.gms, com.google.android.gsf**“, Domains `android.googleapis.com`, `safebrowsing.googleapis.com`, … (gespeicherter Schlüssel bleibt der UID-Name, wie beschrieben) |
| **B-6** | Play-Dienste | **behoben bestätigt** | APK `/product/priv-app/PrebuiltGmsCore/PrebuiltGmsCore.apk` 239 821 225 Bytes; `tracker_scan com.google.android.gms: Gefunden(ids=[firebase_analytics, google_ad_id, google_admob, google_analytics, google_mediation]) in 1125 ms` – kein `ZuGross`, weit im 30-s-Budget (Host-Gesamtdauer des Broadcasts 4,4 s) |
| | YouTube / weitere | grün | YouTube `Gefunden(ids=[firebase_analytics, google_admob, google_mediation]) in 559 ms` (3 Signaturen); YouTube Music identisch (326 ms); Chrome `Gefunden(ids=[]) in 226 ms`; `tracker_bilanz: 0 Apps mit Trackern (0 Signaturen) von 1 Nutzer-Apps` (Bilanz nur Nutzer-Apps, wie Runde 2) |
| **B-7** | Diebstahl-Sperre Zyklus | **teilweise** (Rest **N-1**) | `automatik_werte --ez mikrofon true --ez kamera true` → `mikrofonBeiSperre=true, kameraBeiSperre=true`; `signal BILDSCHIRM_AUS --ez gesperrt true` → 4 Befehle, `besitzliste: {diebstahl_sperre=[camera_dpm, no_airplane_mode, …, no_unmute_microphone]}`; `signal ENTSPERRT --ez gesperrt false` → `zurücknehmen […]: AUSGEFUEHRT besitz=[]`. Logcat `VigilRichtlinie`: **8×** „Richtlinie userRestriction_… aufgehoben – eigene Änderung, keine Zeile (1 … 8 bisher)“, aber **1×** „Android meldet: Richtlinie userRestriction_no_camera aufgehoben; Soll-Abgleich: abweichend=0“. Protokoll: statt 9 nur noch **1** ZUSTAND-Zeile (#88 „Android meldet: Richtlinie userRestriction_no_camera aufgehoben“) |
| | fremder Rückruf (Gegenprobe) | nicht prüfbar (Emulator-Grenze) | `pm set-user-restriction no_sms 1` → `SecurityException: You need MANAGE_USERS permission`; als root (`su 0 pm set-user-restriction no_sms 1/0`) wirkt es (`get-user-restriction` true/false), erzeugt aber **keinen** DPM-Rückruf (0 Zeilen `VigilSignal RICHTLINIE`) – der Weg geht an der DevicePolicyEngine vorbei. `dpm` hat keinen Befehl für Restriktionen, ein zweiter DPC fehlt. Unit-Test `RichtlinienrueckrufTest` deckt fremd/Konflikt ab |
| **B-8** | englisch | **behoben bestätigt** | Settings › Language: „**follows the system (English)**“ (`system_locales` en-US, `cmd locale get-app-locales` → `[]`) |
| | deutsch | **behoben bestätigt** | `settings put system system_locales de-DE` wirkt nicht live (`am get-config` bleibt `en-rUS`); daher `su 0 setprop persist.sys.locale de-DE` + Neustart (zusammen mit Prüfung 7) → `am get-config` `de-rDE`; Startseite deutsch („Achtung – Wächter ausgefallen.“), Einstellungen › „Sprache“: „**folgt dem System (Deutsch)**“. Danach `persist.sys.locale`/`system_locales` zurück auf `en-US`, nach dem nächsten Neustart `en-rUS` |

## Regression (Debug-APK)
| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Boot-Abgleich | grün | `LaufzeitDebugReceiver boot`: `nach Neustart: 11 Schritte, 0 gescheitert` (Schritt „Richtlinien-Rückrufe aus dem Direktstart: keine“) |
| Startseite | grün | „Failure – Attention – a watchdog failed.“, Level „Fortress“, „Open deviations none“, „Log intact (entries: 84)“, Ausfall „Boot integrity“ |
| Wächter | grün | `gesundheit`: einziger `ausfall=` bei `BOOT_INTEGRITAET` („Boot-Integrität nicht attestierbar (Kette nicht attestiert, GUELTIG)“, Emulator erwartet); Wächterseite in der UI überflogen (Einträge „State: OK …“), Startseite nennt nur „Boot integrity“ |
| Protokollkette | grün | `ProtokollDebugReceiver pruefen`: `Intakt(zeilen=88)`, nach Neustart `Intakt(zeilen=104)`; `kette_pruefen: Intakt` |
| `adb reboot` (PIN 1234) vor Entsperren | grün | `logcat -b all`: **0×** „Couldn't find any receivers“ (DevicePolicyEngine liest/schreibt `device_policy_state.xml` normal); `VigilDirektstart: Prozess im Direktstart: Start bis zur Entsperrung verschoben`; `VigilRichtlinie: Direktstart: Rückruf ergebnis securityLogging (0) gepuffert: true`; `richtlinien_direktstart.json` → `{"eintraege":[{"art":"ergebnis","richtlinie":"securityLogging","code":0,…}],"verworfen":0,"v":1}` |
| nach Entsperren | grün | `VigilDirektstart: Nutzer entsperrt: Prozessstart nachgeholt`; `Boot-Schritt Richtlinien-Rückrufe aus dem Direktstart: 1 abgeflossen, davon 0 nicht „gesetzt“`; `Boot-Abgleich: nach Neustart: 11 Schritte, 0 gescheitert`; Datei danach `{"eintraege":[],"verworfen":0,"v":1}`; Protokoll #103 „Boot-Abgleich nach Neustart: 11 Schritte, davon 0 gescheitert“; `logcat -b crash` leer. Nebenbefunde N-1 (#104), N-2 (#101), N-3 (#95–#99) |

## Ergebnis r8test (gleicher Emulator, über Debug installiert)
Vorher im Debug-Bau aufgeräumt: Test-App freigegeben (`mobildaten … ziel false`: `BRAUCHT_FRISCHE_PIN` → `AUSGEFUEHRT`, Soll
`[]`, `meteredDisabledPackages=[]`, netpolicy `u0: {}`) und deinstalliert, `network_logging` aus (`ist=false imSoll=false`).

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install | grün | `adb install -r app-r8test.apk` → `Success`, `versionCode=22`, `versionName=1.0.0`, `pkgFlags=[ HAS_CODE ALLOW_CLEAR_USER_DATA ]`, Device Owner bleibt |
| Debug-Receiver absent | grün | `dumpsys package de.ble1st.vigil \| grep -c DebugReceiver` = **0**; Broadcast an `OberflaecheDebugReceiver` → `result=0`, 0 Zeilen `VigilDebug` |
| Start, Startseite | grün | „Failure – Attention – a watchdog failed.“, Fortress, „Open deviations none“, „Log intact (entries: 133)“, Ausfall „Boot integrity“ |
| Seiten | grün | Network traffic: „Network log is off“ + „Go to the policy …“, Liste weiter mit „Google Play services (+1 more)“ (B-5 auch unter R8); Unlock history: „Days (3)“, „3 failed attempts“, „9 unlocks · first 20:35, last 22:29“; Guest user: „No guest user“, Name „Gast“, „Start guest user (with PIN)“; Check device: „6 items open“, „Show passwords on“, „Developer options off“ |
| Neustart (PIN 1234) | grün | vor Entsperren 0 `Vigil*`-Zeilen, 0× „Couldn't find any receivers“, Puffer-Datei 1 Eintrag (`securityLogging`, 0); nach Entsperren Datei `{"eintraege":[],…}` |
| Boot-Abgleich im Protokoll | grün | Log-Seite: #120 Boot-Spur „BOOT_COUNT 10 → 11: unerwartet“, #130 „Vor-Neustart-Sicherheitsprotokoll: keine …“, **#131 „Boot-Abgleich: Zustand – nach Neustart: 11 Schritte, davon 0 gescheitert“**; „Chain intact. Checked entries: 133 – chain and signature match.“ Auch hier #132 Kamera-Zeile (N-1), #129 `wifi_state` (N-2), #123–#126 IME-Abweichung (N-3) |
| Restriktionen vor/nach | grün | `dumpsys user` „Effective restrictions“: 41 vor (identisch mit Teststart), 41 nach `adb reboot`, `diff` leer |
| Kein App-Log (E-110) | grün | `logcat -b all` nach Boot, Entsperren und Seitenaufrufen: **0** Zeilen `Vigil*`; `logcat -b crash` leer; einzige Exception mit `de.ble1st.vigil` im Text ist systemseitig (`NotificationPrefHelper … NameNotFoundException: de.ble1st.vigil.testapp`, deinstallierte Test-App) |

## Befunde
### Nachprüfung Runde 2
| Befund | Urteil |
|---|---|
| B-1 Mobilfunkdaten nach Neuinstallation | **behoben bestätigt** – Soll bleibt, Schrittzeile „(neu installiert)“, neue UID 10211 gesperrt |
| B-3 `com.android.shell` in L3 | **behoben bestätigt** – UI „Protected“ ohne Suspend, Pfad `VERWEIGERT codes=[L3_KRITISCHES_PAKET]`, adb funktioniert |
| B-5 gemeinsame UID | **behoben bestätigt** – „Google Play services (+1 more)“, Detail listet gms + gsf |
| B-6 Tracker-Scan Größengrenze | **behoben bestätigt** – Play-Dienste 5 Signaturen in 1125 ms statt `ZuGross`; YouTube 3 |
| B-7 Rückruf-Rauschen | **teilweise bestätigt** – 8 von 9 Rückrufen unterdrückt; Kamera bleibt (N-1). Fremder Rückruf nicht erzeugbar |
| B-8 Sprachzeile | **behoben bestätigt** – „follows the system (English)“ / „folgt dem System (Deutsch)“ |

### Neue Befunde
- **N-1 (B-7-Rest Kamera, Einstufung: Fehler, geringe Schwere – Protokollrauschen):** Nach jeder Rücknahme der
  Diebstahl-Sperre schreibt Vigil weiterhin eine ZUSTAND-Zeile für die **Kamera**. Der Vermerk in
  `geraet/…/AndroidDpmZugriff.kt` setzt vor `setCameraDisabled` den Identifier `DevicePolicyIdentifiers.CAMERA_DISABLED_POLICY`
  (Zeile 123), API 35 meldet den Rückruf aber als `userRestriction_no_camera` – der Abgleich in `EigeneRichtlinien` trifft nicht.
  Dreifach reproduziert (Debug-Signal, echter Neustart Debug, echter Neustart r8test):
  ```
  $ bc AutomatikDebugReceiver signal --es art BILDSCHIRM_AUS --ez gesperrt true   # … setzen [camera_dpm]: AUSGEFUEHRT
  $ bc AutomatikDebugReceiver signal --es art ENTSPERRT --ez gesperrt false
  I VigilSignal: Signal RICHTLINIE {art=ergebnis, richtlinie=userRestriction_no_camera, code=2}
  I VigilRichtlinie: Android meldet: Richtlinie userRestriction_no_camera aufgehoben; Soll-Abgleich: abweichend=0
  I VigilRichtlinie: Richtlinie userRestriction_no_airplane_mode aufgehoben – eigene Änderung, keine Zeile (1 bisher)
  … (8 eigene unterdrückt)
  Protokoll #88  WAECHTER ZUSTAND Soll-Abgleich „Android meldet: Richtlinie userRestriction_no_camera aufgehoben“
  Protokoll #104 (Neustart Debug), #132 (Neustart r8test) gleiche Zeile
  ```
  Zweiter Zyklus innerhalb 60 s: `Richtlinie userRestriction_no_camera aufgehoben (entprellt)` – also nur Entprellung, keine
  Erkennung als eigene Änderung. Bei Setzen kommt `userRestriction_no_camera, code=0` (ergebnis). Abhilfe-Richtung (nicht
  umgesetzt): für die Kamera zusätzlich `getIdentifierForUserRestriction(DISALLOW_CAMERA)` vermerken.
- **N-2 (Neustart, Einstufung: Hinweis):** Nach dem Neustart startet der Prozess erst nach der ersten Entsperrung; der
  Boot-Eingang der Automatik sieht den Keyguard noch im Abgang und setzt die Diebstahl-Sperre (22:24:40–41 `Boot: diebstahl_sperre
  setzen […, camera_dpm, no_unmute_microphone]`, Keyguard-Exit 22:24:42). Zurückgenommen erst ~17 s später (22:24:58 `Takt:
  … zurücknehmen [no_unmute_microphone]`/`[camera_dpm]`, 22:24:59 `Entsperrt: … zurücknehmen […]`). In diesem Fenster schreibt
  der 6-h-Lauf „**am Gerät an, nicht im Soll: wifi_state**“ (#101 Debug, #129 r8test). Gezielt reproduziert: `signal
  BILDSCHIRM_AUS --ez gesperrt true` + `LaufzeitDebugReceiver sechs_stunden` → #105 „am Gerät an, nicht im Soll: wifi_state“
  (Runde 2 A5 prüfte nur den Befehl `abgleich`, der diese Zeile nicht schreibt – auch hier nicht). Folge: bei stehender Sperre
  (echt: gesperrtes Gerät im 6-h-Takt) eine Zustandszeile je Lauf; der Boot-Fall sperrt Kamera/Mikrofon/Funk-Einstellungen kurz
  nach dem Entsperren. Am Core-M6 prüfen, ob dort ebenfalls ein Fenster entsteht.
- **N-3 (Neustart, Einstufung: Fehler-Kandidat, ungeklärt, nicht neu):** Nach **jedem** Neustart liest der Soll-Abgleich
  `accessibility_ime_allowlist` (und `dhcp_hostname`) als „aus“ und setzt sie neu; für `dhcp_hostname` greift die Schonfrist
  („kurz nach dem Start „aus“ gelesen (Rücklesen asynchron), ohne Meldung nachgezogen“), für `accessibility_ime_allowlist`
  **nicht**: Ereignis `SOLL_ABWEICHUNG` Stufe **WARNUNG** („Schutz weicht vom Soll ab (Warnung)“, Reaktion MELDEN, `reparatur=repariert`).
  Belege: Protokoll #95–#100 (Neustart Debug), #123–#128 (r8test); schon in der Protokolldatei aus Runde 2 (#34–#38, #53–#57), dort
  nicht berichtet. Der Nutzer bekommt so nach jedem Neustart eine Warnmeldung. Ob die Ausgabe von
  `getPermittedInputMethods`/`getPermittedAccessibilityServices` kurz nach dem Start leer ist (Emulator) oder tatsächlich verloren geht,
  ist am Core-M6 zu prüfen.
- **N-4 (Netzverkehr, Einstufung: Hinweis):** Die gemeinsame UID `android.uid.networkstack:1073` erscheint als „Cell Broadcast
  Service (+2 more)“ – das erste Paket nach Sortierung ist `com.google.android.cellbroadcastservice`, der Verkehr stammt aber
  vom Netzstack (`com.google.android.networkstack`, `…networkstack.tethering`). Kosmetisch; das Detail listet alle drei.
- **N-5 (Deep-Link, Einstufung: Hinweis, nur adb):** `am start -n …/.MainActivity --es de.ble1st.vigil.extra.ZIEL Leihnutzer`
  ohne Flags meldet „intent has been delivered to currently running top-most instance“, navigiert aber nicht; mit
  `-f 0x34000000` (NEW_TASK|CLEAR_TOP|SINGLE_TOP, wie Kachel und Melder seit B-4) öffnet sich „Guest user“. Kein Produktfehler.
- **N-6 (Emulator-Grenzen):** fremder Policy-Rückruf nicht erzeugbar (s. B-7); `system_locales` wirkt nicht live
  (Systemsprache nur über `persist.sys.locale` + Neustart); kein Debug-Befehl zum Pausieren (B-3 über `rechte_entziehen`
  belegt, gleicher L3-Prüfpunkt); Boot-Integrität Ausfall (Software-Keystore); Direktstart liefert nur den einen Rückruf `securityLogging`.
- **Hinweis zu B-6:** die fünf Signaturen der Play-Dienste stammen aus deren eigenem SDK-Code (AdMob/Firebase/Analytics liegen
  in GmsCore); „Gefunden“ ist technisch korrekt, inhaltlich für den Anbieter selbst wenig aussagekräftig – Entscheidung des Autors.

## Abgrenzung: nur am Core-M6 prüfbar
Mobilfunkwirkung der UID-Sperre mit echter SIM (B-1); Laufzeit des Tracker-Scans der Play-Dienste auf echter Hardware (B-6);
Anzahl und Identifier der Policy-Rückrufe am echten Gerät, insbesondere Kamera (N-1) und fremde Rückrufe (B-7); Zeitfenster
zwischen erster Entsperrung und Prozessstart (N-2); Rücklesen der IME-/Bedienungshilfen-Allowlist nach dem Start (N-3);
Release-APK (nur mit Release-signiertem Device Owner installierbar).

## Aufräumen
Test-App freigegeben und deinstalliert (`pm list packages | grep -c testapp` = 0), `network_logging` aus, Displaysperre
entfernt (`locksettings clear --old 1234` → „Lock credential cleared“), Systemsprache `en-US` (`persist.sys.locale`,
`system_locales`). Im AVD bleibt wie zu Beginn die **r8test-APK** (jetzt 1.0.0/22). Automatik-Werte `mikrofonBeiSperre`/`kameraBeiSperre`
stehen auf `true` (für B-7 gesetzt). Emulator mit `adb -s emulator-5554 emu kill` beendet, `config.ini` aus `config.ini.bak-test3`
zurück (`hw.cpu.ncore = 2`, `hw.ramSize = 2048M`). Scratch: `/tmp/claude-1000/-home-gerd-vigil-main/349dec1a-460c-425a-bd52-2dd3001bef9c/scratchpad/test3/`.
