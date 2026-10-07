# Gerätetest Vigil M1 am Emulator (08.10.2026) – Rauchtest V-M1-01 GRÜN

Gerät `emulator-5556`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64), headless, gestartet mit
`tools/emulator.sh reset` (Snapshot `vigil-do-basis`, Stand M0, Boot fertig ohne Wartezeit).
Commit `0fc4ce4` (Branch main). Geprüft wurde eine Kopie der Debug-APK
(`app/build/outputs/apk/debug/app-debug.apk`, 31 526 480 Byte, Datei vom 08.10. 00:57, nicht neu gebaut),
SHA-256 `7545eb9cc9d1c05b5f263a44fe7d2803f5501fe21f6fb01046432f6e7fc4b458`.
`aapt dump badging`: `versionCode='2' versionName='0.2.0'`, `targetSdkVersion='37'`.
Warden-Emulator (5554) lief nicht und wurde nicht angefasst. Screenshots und Dumps nur im Scratchpad, nicht im Repo.

## Karte

| Karte | Ergebnis | Kurzbeleg |
|---|---|---|
| V-M1-01 App unverändert lauffähig | grün | Update-Installation Success, Device Owner bleibt, 0.2.0/vc2, alle Routen ohne Absturz, Dienst `[bound] [connected]`, `logcat -b crash` leer |

## V-M1-01 Belege

1. **Update über M0-Stand:** `adb -s emulator-5556 install -r …/vigil-m1-app-debug.apk` → `Performing Streamed Install` / `Success`.
   Device Owner vor und nach dem Update identisch (`dumpsys device_policy`):
   `Device Owner:` / `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}` /
   `package=de.ble1st.vigil` / `isOrganizationOwnedDevice=true`, `Device Owner Type: 0`.
2. **Version:** `dumpsys package de.ble1st.vigil`: `versionCode=2 minSdk=35 targetSdk=37`, `versionName=0.2.0`.
3. **Start:** `am start -n de.ble1st.vigil/.MainActivity` → `Starting: Intent { cmp=de.ble1st.vigil/.MainActivity }`.
   Screenshot angesehen: heller, fast weißer Grund, Titel „Vigil“, Satz „Lage auf einen Blick.“, Platzhalterzeile
   „Platzhalter. Diese Seite entsteht in Meilenstein M3.“, Abschnittskopf „Weiter zu“ in Moosgrün, sechs Zeilen
   (Schutz, Wächter, Protokoll, Einstellungen, Einführung, Nicht verwaltet) mit Trennlinien und moosgrünen Chevrons.
   Optisch identisch zur Beschreibung im M0-Bericht, Wald-Design, kein Absturz.
4. **Routen (nur hell, `input tap` nach uiautomator-Koordinaten, Titel jeweils im Dump belegt, Zurück per BACK):**

   | Ebene | Route | Ergebnis |
   |---|---|---|
   | 1 | Schutz | Titel „Schutz“, Platzhalter M3 |
   | 2 | Vorschau, Katalog, Apps, Eingabe | alle erreichbar (M3, M3, M4, M4) |
   | 3 | Richtlinie (über Katalog, „Kennung: beispiel“) | erreichbar |
   | 3 | Nachweis-Dialog (über Vorschau), Knopf „Schließen“ | Dialog „Nachweis – Bestätigung mit PIN, Biometrie oder Bestätigungswort.“ öffnet, „Schließen“ führt zurück auf Vorschau |
   | 1 | Wächter | erreichbar (M4) |
   | 2 | Wächter im Detail („Kennung: beispiel“), Meldungen, Reaktionen, Automatik, Kiosk | alle erreichbar (M4, M4, M5, M5, M6) |
   | 1 | Protokoll | erreichbar (M3) |
   | 2 | Sicherheitsprotokoll, Wochenbericht, Export, Export prüfen | alle erreichbar (M4, M6, M6, M6) |
   | 1 | Einstellungen | erreichbar (M3) |
   | 2 | Wiederherstellungscodes, Update, Info | alle erreichbar (M3, M7, M7) |
   | 1 | Einführung („Schritt 1“) | erreichbar |
   | 1 | Nicht verwaltet | erreichbar |

   Dieselben 19 Routen plus Nachweis-Dialog wie im M0-Bericht, Zurück führt jeweils eine Ebene zurück, am Ende wieder Start
   (`topResumedActivity … de.ble1st.vigil/.MainActivity`). Kein Absturz, kein Hänger.
5. **Dienst:** `dumpsys activity services de.ble1st.vigil`:
   `ServiceRecord{c07b6fa u0 de.ble1st.vigil/.laufzeit.VigilAdminService c:android}`,
   `permission=android.permission.BIND_DEVICE_ADMIN`, `requested=true received=true hasBound=true`;
   `dumpsys device_policy`: `de.ble1st.vigil/.laufzeit.VigilAdminService u0 [bound] [connected]`.
6. **Logcat:** `logcat -d -b crash` leer; `logcat -d | grep -i vigil | grep -iE "exception|fatal|anr"` leer;
   kein `ANR in`, kein `FATAL`. Nur übliche Warnungen: `PackageManager: Cannot suspend package "de.ble1st.vigil": has an
   active device admin`, `Unexpected CPU variant for x86: x86_64`, `Unable to open …/base.dm`, Verifikationszeiten von
   `androidx.lifecycle`.
7. `input keyevent HOME` → Launcher (`NexusLauncherActivity`) im Vordergrund. **Kein** neuer Snapshot (Basis bleibt M0-Stand).
   `tools/emulator.sh stop` → `OK: killing emulator`, `adb devices` danach leer.

## Beobachtungen

- Das M1-Kernpaket (Ereignis, Reaktion, Protokoll, Bericht, Selbsttest) ist noch nicht an die Oberfläche angebunden; die App zeigt
  weiterhin die M0-Platzhalter. Das ist für V-M1-01 erwartet; Funktionsprüfung der Pipeline am Gerät folgt ab M3/M4.
- Die Platzhalterseiten Apps, Eingabe, Reaktionen, Automatik, Wiederherstellungscodes und Update tragen zusätzlich eine
  Zeile „Nachweis“ unter „Weiter zu“ (Dialog-Route). Nur der Weg über Vorschau wurde durchgespielt (wie M0); die anderen
  Nachweis-Zeilen wurden nicht angetippt.
- Die Logcat-Zeilen mit Vigil-Bezug stammen mit Zeitstempel 22:41 vom Snapshot-Stand (M0-Lauf), da der Snapshot den Puffer
  mitführt; „frische“ Zeilen vom Update-Lauf enthielten keine Fehler (Abfrage nach Ausnahme, FATAL, ANR leer).

## Befunde

Keine neuen Fehler. Offene Hinweise aus M0 bleiben unverändert gültig (kein Baseline-Profil, Dunkel/200 % Schrift/Rotation in
diesem Rauchtest nicht erneut geprüft, da nicht Teil der Karte).

Verbote eingehalten: kein `rm`, `pm clear/uninstall`, `dpm remove-active-admin`, Werksreset, `bmgr`, `locksettings`, kein
Notruf/Dialer, keine Einstellungen geändert, kein Gradle-Aufruf, nichts an Warden. Verändert wurden nur die installierte
Vigil-Version im Emulator (Snapshot unverändert) und der Laufzustand des Emulators.
