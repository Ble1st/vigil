# Emulatortest Vigil 0.9.4 – M8 Dl. 6: alle „Nie am Emulator setzen“-Richtlinien live getestet (10/10) am 11.10.2026 – GRÜN, keine Code-Fehler, eine zerstörende Karte bestätigt + Wiederherstellung belegt, kein ANR, kein Absturz

Ziel: die komplette Liste „Nie am Emulator setzen“ (`docs/STAND.md`, 10 IDs: `debugging`, `safe_boot`,
`usb_data_signaling`, `install_apps`, `uninstall_apps`, `apps_control`, `self_protection`, `wifi_state`,
`location_enforce`, `required_password_complexity`) **live am Emulator** testen – jede Richtlinie einmal
an- und wieder ausgeschaltet über den Debug-Pfad (`AenderungDebugReceiver setzen … ziel true/false
bestaetigen true`), dabei Gerätewirkung, adb-Verbindung, Soll/Protokoll und App-Gesundheit prüfen. Der
Core-M6 wurde **nicht** angetastet. Gerät: `emulator-5556` (AVD `vigil-api35`, Android 15 / API 35
`google_apis` x86_64, headless, laufend; Vigil 0.9.4 vc 17 installiert und Device Owner, App-PIN [Test-PIN],
Einführung abgeschlossen, Stufe ALLTAG, Soll = 14 IDs, `aus=["debugging"]`). HEAD `3e69b2e` (Arbeitsbaum
sauber). Die installierte APK stammt aus dem E-111-Build (unverändert, kein Rebuild nötig – die eine
Code-Änderung dieses Durchlaufs betrifft nur die Debug-Liste `NIE_AM_EMULATOR`, die der Testpfad `setzen`
nicht konsultiert; siehe Befund B6):

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` (während der Matrix installiert/getestet) | `18555a893012b1873a2b138616028238124cfa81fee77a6915634307b81f6d57` | `de.ble1st.vigil` **17** / `0.9.4` (debug-signiert) |

`dumpsys package de.ble1st.vigil`: `versionCode=17 … versionName=0.9.4`. **Nach der Matrix** hat
`tools/pruefen.sh` (`assembleDebug`) die APK mit dem B6-Fix neu gebaut
(`ceda5fc0883b52fb82764b4433204d599b59fde0836f1a8b0d431c31862cfbba`, weiterhin vc 17) und per `adb -s
emulator-5556 install -r` auf den Emulator installiert (DO erhalten, gleiche Debug-Signatur; device-seitige
SHA-256 des installierten `base.apk` bestätigt); Smoke-Test danach grün (`ruecklesen debugging` /
`self_protection`: `ist=false … offen=false`, Soll 14, 0 ANR, 0 FATAL).

Verbote nicht berührt: kein `pm uninstall/clear` von Vigil (Gegenproben liefen ins Leere bzw. wurden
abgewiesen, siehe Tabelle), kein `rm`, kein `locksettings`, kein Werksreset, kein `git stash`, keine
`dpm`-Shell-Befehle (Richtlinien nur über `AenderungDebugReceiver setzen`), kein Zugriff auf
`~/.vigil-keys`, nichts an Warden, keine `sudo`-/iptables-Regeln auf der Workstation, **Core-M6 nicht
angeschlossen/bedient**. **Test-Aktionen im Emulator-Gast (root, reversibel, nach dem Test
zurückgesetzt bzw. per Snapshot wiederhergestellt):** Gegenproben `pm disable de.ble1st.vigil` (abgewiesen:
SecurityException), `pm uninstall de.ble1st.vigil` (abgewiesen: `DELETE_FAILED_DEVICE_POLICY_MANAGER`),
`pm disable-user`/`pm clear` (apps_control, abgewiesen: Shell-Permission), `pm install`/`adb install -r`
(install_apps, blockiert während der Restriction, `Success` nach dem Revert), `pm uninstall
com.example.keins` (uninstall_apps, `DELETE_FAILED_USER_RESTRICTED` mit Restriction), `settings put secure
location_mode 3` (Wiederherstellung nach `location_enforce` – das Zurücknehmen der Richtlinie schaltet den
Standort konstruktionsbedingt **nicht** wieder ein, STAND.md „Abgrenzung“), Snapshot `vigil-test-matrix`
vor dem zerstörenden Test angelegt (`emu avd snapshot save`), Wiederherstellung nach dem `debugging`-Test
per Emulator-Console (`telnet localhost:5556` → `avd snapshot load vigil-test-matrix` – **ohne** guestseitigen
adbd, siehe Befund B1), Logcat-Mitschnitt auf der Workstation (`adb logcat -s VigilDebug:I` →
`/tmp/vigil-logcat2.log`, überlebt den adb-Abbruch nicht, sichert aber die Evidence-Zeilen vorher).

Debug-Abkürzungen: `S=adb -s emulator-5556 shell`, `A=… .debug.AenderungDebugReceiver --es befehl`.
Testzyklus je ID: `ruecklesen` vorher → `setzen … ziel true bestaetigen true` → 6 s warten → Logcat
(`setzen`/`ruecklesen`-Zeilen), Geräte-Prüfung (`dumpsys device_policy`, `dumpsys wifi`, `dumpsys
connectivity`, `settings`, `pm`-Gegenproben), `adb … echo adb-ok`, Soll-Grep → `setzen … ziel false
bestaetigen true` → gleiche Prüfungen. Zuverlässige Restriction-Prüfung: `dumpsys device_policy | grep -A2
"userRestriction_<key>" | grep -c EnforcingAdmin` (1 = durchgesetzt, 0 = entfernt; Roh-Grep auf die Keys
zeigt geleerte Reste als `Per-admin Policy: null`-Artefakte und täuscht).

## Ergebnis je Prüfung

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| App startet, kein Absturz (gesamt) | grün | `logcat -d`: 0× „FATAL EXCEPTION“, 0× `ANR in de.ble1st.vigil` (Puffer bis zum adb-Abbruch 14:28:29 sowie nach der Wiederherstellung); App-PID 24655 **durchgehend identisch** – auch während `self_protection` an und nach dem Snapshot-Load |
| `safe_boot` | grün | vorher `ist=false … offen=false`; AN: `schritte=[safe_boot an GESETZT ist=true]`, `userRestriction_no_safe_boot` EnforcingAdmin=1; AUS: `ist=false`, enforced=0; Soll 14→15→14; adb durchgehend ok |
| `location_enforce` | grün | AN: `userRestriction_no_config_location` enforced=1, `location_mode` 3→0; AUS: enforced=0, `location_mode` bleibt 0 (konstruktionsbedingt – Revert entfernt nur die Restriction), danach `settings put secure location_mode 3` (Endzustand 3); Soll 14→15→14 |
| `required_password_complexity` | grün | AN: `mPasswordComplexity` 0→327680 (HIGH, Wert `komplexitaet=HOCH`); AUS: →0; Soll 14→15→14 |
| `install_apps` | grün + Gegenprobe | AN: `userRestriction_no_install_apps` enforced=1; mit Restriction `adb install -r` und `pm install` blockiert (Binder/`SecurityException`-Stack); nach AUS `adb install -r` → `Success`; Soll 14→15→14 |
| `uninstall_apps` | grün + Gegenprobe | AN: `userRestriction_no_uninstall_apps` enforced=1; `pm uninstall com.example.keins` → `DELETE_FAILED_USER_RESTRICTED` (mit Restriction) vs. `DELETE_FAILED_INTERNAL_ERROR` (ohne); `pm uninstall de.ble1st.vigil` → `DELETE_FAILED_DEVICE_POLICY_MANAGER` (App bleibt installiert); Soll 14→15→14 |
| `apps_control` | grün (App-Seite) | AN: `ist=true imSoll=true offen=false`; AUS: `ist=false imSoll=false`; dumpsys-Key ist `userRestriction_no_control_apps` (nicht `no_apps_control`); Soll 14→15→14. Geräte-Gegenprobe von der Shell **nicht aussagekräftig**: `pm clear`/`pm disable` scheitern mit Shell-Permission-`SecurityException` unabhängig von der Restriction (Befund B5); Daten unangetastet (9 Dateien in `files/zustand/`), App lebendig |
| `self_protection` | grün + Gegenprobe | AN: dumpsys `userControlDisabledPackages` = `PackageNameSetPolicyValue { [de.ble1st.vigil] }` **und** `packageUninstallBlocked` = `BooleanPolicyValue { mValue= true }`, beide mit EnforcingAdmin Vigil; Gegenproben: `pm disable de.ble1st.vigil` → `SecurityException` (Binder-Stack), `pm uninstall de.ble1st.vigil` → `DELETE_FAILED_DEVICE_POLICY_MANAGER`; App-Prozess **lebt weiter** (PID 24655 unverändert – `setUserControlDisabledPackages` deaktiviert die Nutzer-Kontrolle, nicht den Prozess, API 35); AUS: `userControlDisabledPackages`-Eintrag **komplett entfernt**, `packageUninstallBlocked` bleibt als `mValue= false` (explizit „nicht blockiert“, ruhender Zustand); Soll 14→15→14 |
| `usb_data_signaling` | grün | Emulator meldet `unterstuetzt=true` (`canUsbDataSignalingBeDisabled()` – USB-HAL ≥ 1.3 vorhanden); AN: Gate `BRAUCHT_BESTAETIGUNG codes=[L1_ADB_BESTAETIGEN]` (14:25:26.977), Retry mit `bestaetigen=true` → `AUSGEFUEHRT … ist=true` (`isUsbDataSignalingEnabled` false); **adb bleibt verbunden** (`adb-ok` nach AN – die Emulator-adb-Verbindung läuft nicht über die guestseitige USB-Datensignalisierung, Befund B3); AUS: `ist=false`; Soll 14→15→14 |
| `wifi_state` | grün | AN: `userRestriction_no_change_wifi_state` enforced=1; WLAN bleibt **CONNECTED** (SSID „AndroidWifi“, Supplicant `COMPLETED`, IP 10.0.2.16), Netz `VALIDATED` (`EVER_VALIDATED&IS_VALIDATED`), `ping 8.8.8.8` rtt 14,6 ms – die Restriction sperrt nur Zustandsänderungen, nicht die bestehende Verbindung (Befund B4); AUS: enforced=0, WLAN weiterhin CONNECTED/VALIDATED; Soll 14→15→14 |
| `debugging` | grün (zerstörend bestätigt) + Wiederherstellung | AN: Gate `BRAUCHT_BESTAETIGUNG codes=[L1_ADB_BESTAETIGEN]` (14:28:29.585), dann `BRAUCHT_FRISCHE_PIN` (14:28:29.612), Retry → `AUSGEFUEHRT … schritte=[debugging an GESETZT ist=true]`, `ruecklesen: ist=true imSoll=true offen=false` (14:28:29.662, im Logcat-Mitschnitt gesichert); **adb getrennt**: Poll `adb … echo adb-ok` → `adb: device offline` bereits beim ersten Check (t+2 s) – das System hat adbd gekillt (`DISALLOW_DEBUGGING_FEATURES` ⇒ `adb_enabled=0`); Wiederherstellung **ohne guestseitigen adbd**: Emulator-Console `telnet localhost:5556` → `avd snapshot load vigil-test-matrix` (Snapshot von 14:24:06, vor dem Test angelegt); danach `adb-ok`, `adb_enabled=1`, DO aktiv (`admin=de.ble1st.vigil/.VigilDeviceAdminReceiver,DeviceOwner,Affiliated`), App vc 17 installiert, Soll = 14 ohne `debugging`, `userRestriction_no_debugging_features` enforced=0; `ruecklesen debugging`: `ist=false unterstuetzt=true imSoll=false offen=false` |
| Soll/Protokoll (gesamt) | grün | während AN jeder ID im Soll (grep=1), nach AUS grep=0; Endzustand Soll = 14 IDs, `aus=["debugging"]` unverändert; Protokoll (nach Snapshot-Load Stand 14:24:06) enthält die VORGANG/SCHRITT-Zeilen der Tests 1–6 (`safe_boot` 6, `location_enforce` 5, `required_password_complexity` 5, `install_apps` 15, `uninstall_apps` 5, `apps_control` 20 Zeilen); Tests 7–10 liegen nach dem Snapshot-Zeitpunkt und sind über den Logcat-Mitschnitt belegt (`setzen … AUSGEFUEHRT … schritte=[… GESETZT ist=…]`, `ruecklesen … offen=false` für alle) |
| PIN-Gates (gesamt) | grün | `usb_data_signaling`/`debugging` AN: `BRAUCHT_BESTAETIGUNG codes=[L1_ADB_BESTAETIGEN] wortNoetig=true` (L1-Gate greift – adb-/verbindungsbrechende Karten), Reverts von `self_protection`/`usb_data_signaling`/`wifi_state`/`debugging` AN bzw. AUS: `BRAUCHT_FRISCHE_PIN` – interne Retries (max. VERSUCHE=3) mit `bestaetigen=true` liefen alle durch, kein Vorgang blieb hängen |
| Endzustand Emulator | grün | Soll 14, `aus=["debugging"]`; die 7 Soll-Restrictions durchgesetzt (`no_add_user`, `no_bluetooth_sharing`, `no_usb_file_transfer`, `no_content_suggestions`, `no_factory_reset`, `no_config_credentials`, `no_install_unknown_sources` je enforced=1), alle 10 getesteten enforced=0; `adb_enabled=1`, `wifi_on=1`, `mobile_data=1`, `location_mode=3`; keine `userControlDisabledPackages`/`packageUninstallBlocked`-Einträge mehr; App lebt (PID 24655 während der Matrix, 25499 nach dem `install -r`), 0 ANR, 0 FATAL; Snapshot `vigil-test-matrix` liegt als Wiederherstellungspunkt; Emulator läuft nach dem `install -r` den pruefen.sh-Build `ceda5fc0…` (vc 17, inkl. B6-Fix) |

## Befunde

- **B1 – `debugging` ist am Emulator tatsächlich zerstörend (bestätigt, Erholung belegt):** `setzen
  debugging ziel=true` wurde sauber ausgeführt (`ist=true imSoll=true`), danach war adb **sofort offline**
  (`device offline` beim ersten Poll t+2 s; adbd vom System beendet, `adb_enabled` nicht mehr lesbar). Die
  in STAND.md genannte „zerstörende Karte“ gilt also auch für den Emulator. **Erholung ohne guestseitigen
  adbd:** die Emulator-Console (`telnet localhost:5556`, auth-Token unter `~/.emulator_console_auth_token`)
  antwortet unabhängig von adbd; `avd snapshot load vigil-test-matrix` stellte den kompletten Zustand
  wieder her (DO, App, PIN-/Einführungs-Marker, Soll 14, `adb_enabled=1`, Restriction entfernt). Der
  Logcat-Mitschnitt auf der Workstation sicherte die Evidence-Zeilen, bevor der Mitschnitt selbst mit dem
  adb-Abbruch starb (Exit 255).
- **B2 – `self_protection` tötet den App-Prozess nicht (API 35):** `setUserControlDisabledPackages` auf das
  eigene Paket deaktiviert die **Nutzer-Kontrolle** (Settings), nicht das Paket – PID 24655 lief während des
  gesamten Tests unverändert weiter, `pm disable`/`pm uninstall` wurden abgewiesen. Die Richtlinie ist am
  Emulator testbar; sie bleibt in der „Nie am Emulator setzen“-Liste, weil `setUninstallBlocked` auf dem
  Produktivgerät (Core M6) den App-Schutz verschärft und ein versehentliches Deinstallieren verhindern soll.
- **B3 – `usb_data_signaling` trennt am Emulator kein adb:** der Emulator meldet `canUsbDataSignalingBeDisabled()
  = true` und setzt/read-backed sauber, aber die adb-Verbindung des Emulators läuft nicht über die
  guestseitige USB-Datensignalisierung (nach AN `adb-ok`). Auf echter Hardware (USB-Kabel) würde das Setzen
  die Datenleitungen trennen – die Richtlinie bleibt deshalb Produktiv-only.
- **B4 – `wifi_state` reißt die bestehende Verbindung nicht ab:** `DISALLOW_CHANGE_WIFI_STATE` sperrt nur
  Zustandsänderungen; WLAN blieb CONNECTED/VALIDATED, Ping lief. Live belegt, kein Code-Befund.
- **B5 – `apps_control` ohne aussagekräftige adb-Gegenprobe:** `pm clear`/`pm disable` aus der adb-Shell
  scheitern mit `SecurityException` (Shell-UID hat das Recht nicht) – unabhängig von der Restriction. Die
  Wirkung ist damit per adb nicht direkt prüfbar; belegt sind App-Readback (`ist`), Soll-Mitgliedschaft und
  der dumpsys-Key `userRestriction_no_control_apps`. Kein Code-Befund (die Shell-Permission ist Android-Design).
- **B6 – Konsistenz-Fix (einzige Code-Änderung):** `NIE_AM_EMULATOR` in `AenderungDebugReceiver.kt` enthielt
  noch `private_dns_enforced`, obwohl STAND.md die ID seit E-111 als „Erlaubt“ führt – der `stufe`-Befehl
  hätte sie fälschlich in die `aus`-Liste aufgenommen. Aus der Liste entfernt (KDoc aktualisiert). Betrifft
  nur den Debug-Befehl `stufe`; der Testpfad `setzen` konsultiert die Liste nicht, die Geräteergebnisse
  bleiben gültig. Abgedeckt durch `tools/pruefen.sh` (Kompilierung + Unit-Tests; die Debug-Receiver haben
  keine Unit-Tests).

## Abgrenzung

Kein vollständiger Kartensatz – dieser Lauf testet gezielt die 10 „Nie am Emulator setzen“-Richtlinien
(An-/Ausschalten, Gerätewirkung, adb-Überleben, Soll/Protokoll, App-Gesundheit) am Emulator; die übrige
App-Logik ist durch `GERAETETEST-VIGIL-111-2026-10-10.md` (0.9.4 vc 17, E-111), `GERAETETEST-VIGIL-081-2026-10-08.md`
(0.8.1), den Core-M6-Live-Test (0.9.2) und `GERAETETEST-VIGIL-R8TEST-092/093` belegt. `apps_control` ist
ohne Shell-Recht nicht geräteseitig gegenprüfbar (B5); `debugging` wurde nur bis zum adb-Abbruch geprüft
und per Snapshot wiederhergestellt (B1) – ein „Revert nach dem Abbruch“ ist per adb definitionsgemäß nicht
möglich, auf dem Produktivgerät greift dafür der Ausweg/PIN-Pfad der App. `tools/pruefen.sh` wurde nach der
B6-Änderung erneut ausgeführt (grün, siehe Commit).
