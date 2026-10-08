# Emulator-Kurztest Vigil M4 Durchlauf 1 (Laufzeit-Infrastruktur) am 08.10.2026 – GRÜN, 3 Beobachtungen (keine rote)

Gerät `emulator-5556`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64), headless, gestartet mit `tools/emulator.sh reset`
(Snapshot `vigil-do-basis`). Repo-Stand `57c7303` (Branch main, Version 0.4.0 / versionCode 4 – Version unverändert, Infrastruktur neu).
Geprüft wurde eine **Kopie** der vorhandenen Debug-APK (nicht neu gebaut, während parallel gebaut wurde),
SHA-256 `106caa368771c7ac9b3d663b2d5fb146bb2fb1c2f76481e400cc1ae6064b9a42`. `aapt dump badging`: `versionCode='4' versionName='0.4.0'`,
`targetSdkVersion='37'`. Manifest enthält `de.ble1st.vigil.debug.LaufzeitDebugReceiver`, `de.ble1st.vigil.laufzeit.boot.BootEmpfaenger`,
`android.permission.QUERY_ALL_PACKAGES` (neuer Stand bestätigt). Device Owner bestätigt
(`admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}`). Warden-Emulator (5554) lief nicht und wurde nicht
angefasst. Einführung in der App wurde nicht durchlaufen (keine PIN gesetzt); Test über Debug-Receiver. Keine Screenshots, Dumps oder
APKs im Repo. Dauer rund 20 Minuten.

## Ergebnis je Karte

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| Hauptfaden-Prüfung (`VigilFaden`) | grün | Nach Start (20 s) und nach dem Neustart `logcat -s VigilFaden:E AndroidRuntime:E` leer; Crash-Puffer 0 Zeilen |
| Anker gebunden (#51/#52) | grün | `VigilAnker: Prozessanker gebunden: Empfänger/Beobachter 3/4`; `dumpsys activity services` zeigt `VigilAdminService` mit `requested=true received=true hasBound=true` (System-Bindung `CR FGS … :system`) |
| Signale → Ereignisse | grün, `ENTSPERRT` nicht belegbar | `signale` nach `KEYCODE_POWER`/`WAKEUP`/`82`: `{USB_ZUSTAND=2, BILDSCHIRM_AUS=1, BILDSCHIRM_AN=1} ereignisse={BILDSCHIRM_AUS=1}`; nach zweitem Zyklus `BILDSCHIRM_AUS=2`. Ohne Keyguard (`isKeyguardShowing=false`) kein `USER_PRESENT` ⇒ `ENTSPERRT` bleibt 0 (bekannt, M3-Befund 4). `GESTARTET=1` nach dem Neustart. Protokoll: Ereignis `BILDSCHIRM_AUS` Stufe HINWEIS, Reaktion „MELDEN – übersprungen: Hinweis: nur Wochenbericht“ |
| Kanäle + SelfGrant (#61) | grün | `Benachrichtigungsrecht selbst gewährt: true` (ohne Dialog); drei Kanäle `warnungen` (mImportance=3), `gefahr` (4), `bericht` (2), keine weiteren |
| Boot-Abgleich (Befehl) | grün | `boot: nach Neustart: 9 Schritte, 0 gescheitert`; Schritte: Daten und Migration: Protokoll Intakt · Selbsttest: bestanden (Prozessstart) · Selbstschutz: nicht im Soll · Soll-Abgleich: abweichend=[] · Boot-Spur: BOOT_COUNT 1 (vorher 1) · Vor-Neustart-Sicherheitsprotokoll: keine (Sicherheitsprotokoll aus/nicht verfügbar) · Takte planen: Takte 6 h, 24 h, 7 d geplant (KEEP) · Kiosk fortsetzen: ab M6 · Gestartet: Ereignis GESTARTET. Kein Schritt rot |
| Boot-Abgleich (echter Neustart) | grün | `adb reboot`; `sys.boot_completed=1` 06:55:14, `VigilAnker … gebunden 3/4` 06:55:28 (Prozess 1306, noch vor Nutzung), `VigilTakt: Boot-Abgleich: nach Neustart: 9 Schritte, 0 gescheitert` 06:55:47 (rund 33 s nach `boot_completed`, Emulator träge); `Protokoll beim Start: Intakt(zeilen=7) → Intakt(zeilen=7)`; Protokoll #9 Ereignis `GESTARTET` (anlass Neustart), #11 „nach Neustart: 9 Schritte, davon 0 gescheitert“; Dienst wieder gebunden (`hasBound=true`). Beim Installieren zusätzlich `Boot-Abgleich: nach App-Update: 9 Schritte, 0 gescheitert` (ohne `GESTARTET`) |
| Takte geplant | grün | `dumpsys jobscheduler`: drei Jobs `androidx.work.systemjobscheduler:u0a209/0`, `/1`, `/2` (`SystemJobService`, Quelle `de.ble1st.vigil`), Wartezeit 5 h 58 m, 23 h 58 m, 6 d 23 h 58 m (= 6 h, 24 h, 7 d), Beschränkung `TIMING_DELAY FLEXIBILITY`, Backoff 30 s. Die WorkManager-Namen `vigil_6h/24h/7d` stehen nicht im JobScheduler-Dump; Zuordnung nur über die Intervalle |
| 6-h-Lauf (Soll-Abgleich) | grün | `sechs_stunden: Soll-Abgleich abweichend=0 unlesbar=0; Kette Intakt; Grundlinien: ab Dl. 2/3; Termine: ab M5` |
| V-M4-09 Soll-Abweichung repariert | grün | Soll gesetzt: `setzen usb_file_transfer ziel=true … AUSFUEHREN … ist=true`, `dumpsys device_policy` zeigt `userRestriction_no_usb_file_transfer … mValue= true`. `abweichung_simulieren`: `am Kern vorbei aus ok ist=false` (system_server: „Changing user restriction no_usb_file_transfer to: false“), `sechs_stunden: Soll-Abgleich abweichend=1 unlesbar=0; Kette Intakt …`, `danach ist=true` (system_server: „… to: true“); `Global Policies` wieder mit der Restriktion. Protokoll: #14 VORGANG Herkunft ABGLEICH „Abgleich [usb_file_transfer]; aus []; ein [usb_file_transfer]“, #15 SCHRITT GESETZT, #16 EREIGNIS `SOLL_ABWEICHUNG` Stufe WARNUNG `ids: usb_file_transfer`, `reparatur: repariert`, #17 REAKTION „MELDEN – ausgeführt“. Benachrichtigung: Kanal `warnungen`, `importance=3`, `groupKey=vigil_warnungen`, Titel „Schutz weicht vom Soll ab“, Text „Soll-Abgleich · ids: usb_file_transfer · reparatur: repariert“, Öffentliche Fassung „Vigil: Warnung“ / „Entsperren, um Details zu sehen.“. Rücknahme: `setzen … ziel false` ⇒ erster Versuch `BRAUCHT_FRISCHE_PIN`, `versuch=2: AUSGEFUEHRT … ist=false`; `Global Policies` leer |
| Abgleich ohne Abweichung | grün | `sechs_stunden` vor der Simulation: `abweichend=0`, keine Meldung |
| Melder GEFAHR | grün | `melder_test stufe=GEFAHR kanal=gefahr gepostet=true zaehler={GEFAHR=1, WARNUNGEN=1}`; Record `channel=gefahr … importance=4 groupKey=vigil_gefahr vis=PRIVATE publicVersion=… vis=PRIVATE`, Titel „Schutz weicht vom Soll ab“, Text „Debug-Test · ids: test“, `contentIntent` (startActivity) vorhanden |
| Melder WARNUNG | grün | `kanal=warnungen gepostet=true`; `channel=warnungen importance=3 vis=PRIVATE` (siehe Beobachtung 1: ersetzt die GEFAHR-Testmeldung) |
| Melder HINWEIS | grün | `kanal=keiner gepostet=false`, keine neue Meldung; Zähler unverändert `{GEFAHR=1, WARNUNGEN=2}` |
| Kettenprüfung | grün | `kette_pruefen: Intakt(zeilen=20)` |
| Gesundheit | grün | vier Zeilen ohne Ausfall: `SOLL_ABGLEICH letzterLauf=…04:56:50Z ausfall=-`, `PROTOKOLLKETTE … ausfall=-`, `BOOT_ABGLEICH … ausfall=-`, `MELDER letzterLauf=…04:57:34Z ausfall=-` |
| Abschluss | grün | `logcat -d -b crash`: 0 Zeilen; `logcat -d \| grep -iE "FATAL\|ANR in\|VigilFaden"`: 0 Treffer (Hauptpuffer zwischendurch mit `logcat -c -b main` geleert; Start und Neustart wurden vorher einzeln auf `VigilFaden:E AndroidRuntime:E` geprüft: leer); HOME; kein Snapshot; `tools/emulator.sh stop` |

Nicht ausgeführt (nicht Teil der Aufgabe): M3-Befund-Karten (1, 2, 6, 7, 8), Antippen der Meldung, Schnellkachel-Wege.

## Befunde

| Nr. | Schwere | Befund |
|---|---|---|
| 1 | niedrig | `melder_test` verwendet für GEFAHR und WARNUNG dieselbe Benachrichtigungs-ID (`-184400900`): die WARNUNG ersetzt die GEFAHR-Testmeldung (Kanal wechselt von `gefahr` auf `warnungen`). Es stehen nach der Reihe GEFAHR, WARNUNG, HINWEIS nie zwei Test-Meldungen gleichzeitig in den Kanälen `gefahr` und `warnungen` (die Erwartung „zwei Meldungen“ ist nur mit der Abweichungs-Meldung aus V-M4-09 erfüllbar: ID `-75899735`, `warnungen`). Wahrscheinlich ID aus Ereignisart + Inhalt; für Produktion klären, ob eine höhere Stufe derselben Sache eine niedrigere ersetzen soll |
| 2 | niedrig | Zwei Bildschirm-aus-Zyklen: Zähler `BILDSCHIRM_AUS=2`, aber im Protokoll nur **ein** Ereignis `BILDSCHIRM_AUS` (#3). Das zweite (06:54:16) fehlt; vermutlich Flutschutz bzw. Zusammenfassung, aber nicht belegt. Zu prüfen, ob gewollt (Zähler `ereignisse={BILDSCHIRM_AUS=2}` zählt es) |
| 3 | niedrig (Hinweis) | Beim ersten Start nach dem Install: `Prozessanker gebunden` (06:53:36.9), `gelöst` (06:53:37.25), erneut `gebunden` (06:53:37.36) – das System bindet kurz neu (Binder-Neuaufbau nach Paketersatz). Endzustand korrekt (3/4, `hasBound=true`). Außerdem zweimal system_server-Warnung `Cannot suspend package "de.ble1st.vigil": has an active device admin` (06:56:47, 06:56:56, nach dem Setzen von `usb_file_transfer`); vermutlich eine Prüfstellen-/Rücklesung für `app_allowlist_suspension`, nicht verfolgt |
| 4 | Hinweis (Doku) | `docs/STAND.md` nennt für den GEFAHR-Test den Titel „Vigil meldet: soll abweichung“; tatsächlich „Schutz weicht vom Soll ab“ (Text „Debug-Test · ids: test“). Der `dumpsys`-Aufruf `cmd notification list_channels` existiert auf API 35 nicht („Unknown command“); Kanäle stattdessen über `dumpsys notification` belegt. `dumpsys activity services` zeigt keine Literale `[bound] [connected]`, sondern `hasBound=true` |

Kein Hauptfaden-Absturz (`VigilFaden`), keine Abstürze, keine ANRs; Kette durchgehend intakt (zuletzt 20 Zeilen).

## Nach dem Test

- `usb_file_transfer` wieder aus (Soll und Gerät), `Global Policies` leer. Keine IDs aus „Nie am Emulator setzen“ gesetzt. Nichts an Warden.
- Einmaliger Debug-Export (`OberflaecheDebugReceiver export`) zur Prüfung der Protokollzeilen; die Datei wurde nur im Scratchpad entpackt, nicht im Repo.
- Kein Snapshot gesichert; Emulator mit `tools/emulator.sh stop` beendet. Der Gerätestand liegt nur im laufenden Image und ist weg.
