# Emulatortest Vigil 0.9.2 – r8test (R8-Prüfbau) als Ziel am 10.10.2026 – GRÜN, keine roten Befunde, kein ANR, kein Absturz

Ziel: Der R8-Prüfbau (`r8test`, release-artig, debug-signiert) läuft als App auf dem Emulator –
nach `pruefeR8test` (statisch) jetzt der Live-Nachweis, dass R8 nichts zerlegt. Gerät:
`emulator-5556` (AVD `vigil-api35`, Android 15 / API 35 `google_apis` x86_64, headless, laufend,
Snapshot `vigil-do-basis` geladen; Vigil 0.8.3 vc 11 war installiert und Device Owner).
HEAD `81e0beb` (0.9.2, Arbeitsbaum sauber). Gebaut mit `tools/pruefen.sh` (grün, Lauf 21:12–21:15,
Commit `81e0beb`); die APK stammt aus diesem Lauf:

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/r8test/app-r8test.apk` | `deb17d3a9fcfefe54ad6d5c79473bd72786998d188f83edec9af5ad31a08b02b` | `de.ble1st.vigil` **15** / `0.9.2` (R8, debug-signiert) |

`aapt dump badging`: `package: name='de.ble1st.vigil' versionCode='15' versionName='0.9.2'`, kein
`debuggable` in der Badging-Ausgabe. Verbote nicht berührt: kein `pm uninstall/clear`, kein `rm`,
kein `locksettings`, kein Werksreset, kein `git stash`, kein `dpm` außer `tools/emulator.sh
provisionieren`, kein Zugriff auf `~/.vigil-keys`, nichts an Warden, Core-M6 nicht angefasst.

## Ergebnis je Prüfung

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install + Device Owner | grün | `tools/emulator.sh provisionieren app-r8test.apk`: `install -r` Success (0.8.3 → 0.9.2, gleiche Debug-Signatur, DO erhalten); das Skript meldete danach „Device Owner nach 8 Versuchen nicht gesetzt“, weil `dpm set-device-owner` nur „was already an admin … No need to set it again“ antwortet (kein `^Success`) – DO war und blieb gesetzt: `dumpsys device_policy`: `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}` |
| Version auf dem Gerät | grün | `dumpsys package`: `versionCode=15`, `versionName=0.9.2`; `pm list packages -3`: nur `de.ble1st.vigil` |
| Nicht debuggable | grün | `dumpsys package`: `flags=0x0` (kein DEBUGGABLE); `installerPackageName=null` (adb) |
| App startet, kein Absturz | grün | Prozessstart via Launcher; `logcat -d`: **kein** „FATAL EXCEPTION“, 0 Zeilen `AndroidRuntime` aus dem Vigil-Prozess (die 15 `AndroidRuntime`-Zeilen im Puffer stammen vom `uiautomator dump`-eigenen VM: „Calling main entry com.android.commands.uiautomator.Launcher“); Prozess lebt: `ps -A` zeigt `de.ble1st.vigil` |
| Startseite rendert | grün | uiautomator-Dump (Locale en): „Vigil“, „Setup incomplete.“, „Set a PIN and recovery codes, export the log and choose a level…“, „Continue setup“, Lage „Level: none“, „Recovery codes: 0“, „Log: intact (entries: 28)“ – Einführung offen (Zustandsdateien des Snapshots), Compose rendert unter R8 |
| Einführung rendert | grün | Tipp auf „Continue setup“: „Setup“, „Step 1 of 5“, „Set a PIN“, Ziffernblock 1–9/0, „Next“ – kein Absturz, kein ANR (`logcat -d \| grep -ciE "ANR in de.ble1st.vigil"` = 0; `logcat -d -b crash` = 0 Zeilen) |
| Debug-Receiver absent (r8test) | grün | `dumpsys package de.ble1st.vigil \| grep -i DebugReceiver`: leer – `src/debug`-Receiver ist im R8-Prüfbau nicht enthalten |
| Log-Stripping (E-110) | grün | `logcat -c`, `am force-stop` (ignoriert: „protected package“ – DO aktiv), App neu gestartet, 8 s gewartet: **0** Zeilen mit `VigilWaechter`/`VigilDebug`/`VigilTest`/`Vigil` aus dem App-Prozess; die 6 „vigil“-Treffer im Puffer sind Systemzeilen (ActivityManager „Ignoring request to force stop protected package“, Monkey-Argumente, ActivityTaskManager START) – die Wächter liefen beim Dienststart, loggten aber nichts |

## Abgrenzung

Kein vollständiger Kartensatz (keine Einführung zu Ende, keine Ausweg-/Wächter-Seiten im Detail,
kein Update-Test) – die App-Logik ist durch `GERAETETEST-VIGIL-081-2026-10-08` (0.8.1) und den
Core-M6-Live-Test (0.9.2, 10.10.2026) belegt; dieser Lauf prüft gezielt den R8-Prüfbau auf dem
Emulator: Start, Render, DO, keine Debug-Artefakte, keine App-Logs, kein Absturz. `pruefeR8test`
(statisch: debuggable=false, 4346 Klassen im Dex, keine Debug-/Simulator-Klasse von Vigil,
Mapping 5130 Klassen geprüft) war im selben Lauf grün.
