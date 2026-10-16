# Emulatortest Vigil 0.9.8+ (Unveröffentlicht nach 0.9.8) – sparsamer Emulator (1 Kern, 4 GB) + r8test am 16.10.2026 – GRÜN, zwei Befunde (N14 Direct Boot, Emulator-Grenzen)

Ziel: Live-Nachweis der am 16.10.2026 umgesetzten Punkte aus `analyse-2026-10-16/feature-recherche.md`
(N1, N2–N11/N21 Katalog, N12, N13, N14, N16, N18, N20, MTE-Anzeige) und der Rechte-Teilablehnung im
Paketpfad, dazu der R8-Prüfbau-Sanity (Install über Debug, Start, Neustart, Boot-Abgleich, keine
Debug-Artefakte, kein App-Log). Auftrag: „sparsamer Emulatortest (1 CPU-Kern, max 4 GB RAM), danach
r8test am gleichen Emulator“.

**Umgebung:** `emulator-5554`, AVD `vigil-api35` (Android 15 / API 35 `google_apis` x86_64), Android
Emulator **37.2.12.0**, headless `-gpu swangle_indirect -cores 1 -memory 4096 -no-snapshot-load`;
`config.ini` für den Lauf auf `hw.cpu.ncore = 1`, `hw.ramSize = 4096M` (Sicherung
`config.ini.bak-2026-10-16`). Im Gast: `nproc` = 1, 3920 MB RAM. Die Datenpartition war Device-Owner-
provisioniert, die Einführung offen; sie wurde per UI durchgeführt (Wegwerf-PIN, 5 Codes, Debug-Export,
Stufe Alltag mit „ADB jetzt sperren“ **aus**). Kein Sperrbildschirm gesetzt (Startseite: „Screen lock:
none – theft protection ineffective“), keine Klasse-3-Biometrie, keine eUICC, Keystore nur Software.
Verbote nicht berührt: kein `pm uninstall/clear`, kein Werksreset, kein `dpm set-device-owner`, kein
Zugriff auf `~/.vigil-keys`, nichts an Warden; Core-M6 nicht angeschlossen.

Gebaut mit `tools/pruefen.sh` (grün, `gate5.log`, GATE-EXIT 0; alle neuesten stabilen Abhängigkeiten:
Gradle 9.8.1, AGP 9.4.1, Kotlin 2.4.21). APKs aus diesem Lauf:

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` (nach dem Debug-Receiver-Zusatz neu gebaut, s. u.) | `7f55fc5d167aaa3e40db5de0ed25db5d961c26462136a134f287508e987f97d8` | `de.ble1st.vigil` 21 / 0.9.8 (debug) |
| `app/build/outputs/apk/r8test/app-r8test.apk` | `65e8b4aa741c7bd7cac0d7082245abf413c223673e484786c29bb770191dd328` | `de.ble1st.vigil` 21 / 0.9.8 (R8, debug-signiert, kein `debuggable`) |

Der Debug-Receiver `AutomatikDebugReceiver` erhielt für den Test die Extras `--ez hotspot` und
`--ez mikrofon` (`automatik_werte`); danach lief das Gate erneut (`gate6.log`).

## Ergebnis je Prüfung (Debug-APK)

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Einführung auf 1 Kern / 4 GB | grün | 5 Schritte per `uiautomator dump` + `input tap`; `OberflaecheDebugReceiver stand`: `stufe=ALLTAG sollIds=17 abgeschlossen=true aus=[debugging]`. Einmal „System UI isn't responding“ kurz nach dem Boot (1 Kern; weggetippt, ohne Folgen). |
| N1 Support-Meldung | grün | Boot-Abgleich (`LaufzeitDebugReceiver boot`): 10 Schritte, 0 gescheitert, darunter „Support-Meldung: angebracht, rückgelesen“. |
| N2/N3/N9/N10 Festung | grün | `stufe FESTUNG` AUSGEFUEHRT; `default_apps_locked`, `vpn_config_locked`, `network_reset_locked` GESETZT ist=true. `sim_globally_locked` NICHT_UNTERSTUETZT (keine eUICC – erwartet). `dumpsys user`: `disallow_config_default_apps` (so heißt der Schlüssel in Android), `no_config_vpn`, `no_network_reset`. |
| N6/N21 Alltag | grün | `no_content_capture` + `no_assist_content` gesetzt. `backup_service_disabled` wird auf dem unberührten DO-Gerät als „an“ gelesen und ins Soll übernommen (Design: Standard an). |
| N5/N7/N8/N11 Unterwegs | grün | Einzeln gesetzt, ist=true: `screenCaptureDisabled` in `dumpsys device_policy`; `no_wifi_direct`, `no_ultra_wideband_radio` (NFC-Schlüssel vom API-35-Image nicht angenommen – fehlertolerant, erwartet); `no_add_wifi_config`; Keyguard-Bits 28 (8+16+4). |
| N12 Boot-Integrität | grün (fail-closed, Emulator) | Wächter `BOOT_INTEGRITAET` dauerhaft **Ausfall** „nicht attestierbar (Kette nicht attestiert)“ – Software-Keystore, Wurzel „Google Test LLC“. Startseite: „Failure – a watchdog failed / Boot-Integrität“. Am Emulator erwartbar; TOFU-Grundlinie entsteht erst auf einem Gerät mit TEE (Core-M6). |
| N13 Echtheit am PC | grün (UNBELEGT, erwartet) | Debug-Export enthält `schluessel.json` (Kette 3 Zertifikate); `tools/protokoll-pruefen.sh <zip>` ⇒ Signaturen und Kette intakt, Befund **UNBELEGT, Exit 5** (Software-Attestierung, fremde Wurzel) – genau der neue Befund. |
| N18 Mikrofon bei Sperre | grün | `automatik_werte --ez mikrofon true` ⇒ `mikrofonBeiSperre=true`. `signal BILDSCHIRM_AUS` ohne Debug-Fakt: Gerät gilt als nicht gesperrt (kein Sperrbildschirm) ⇒ kein Stummschalten (korrekt). Mit `--ez gesperrt true`: 3 Befehle, `diebstahl_sperre setzen [no_unmute_microphone]` AUSGEFUEHRT, Besitzliste der Sperre um `no_unmute_microphone` erweitert, `dumpsys user` zeigt `no_unmute_microphone`. `signal ENTSPERRT --ez gesperrt false`: Besitzliste leer, Restriktion weg (0 Treffer). |
| N20 Gerät prüfen | grün | Einstellungen › „Check device“: Karte „Notice – 7 items open“; gelesen: Show passwords **on** (Hinweis + „Open in Settings“ öffnet Safety Center), Developer options off, USB debugging on (nur Übersicht). Checkliste: SIM-PIN, Theft Detection Lock, Offline Device Lock, Identity Check, Play Protect, Recovery codes stored. Haken „Recovery codes stored“ gesetzt ⇒ nach Zurück/Neuöffnen „6 items open“ (persistent, auch nach dem r8test-Update sichtbar). |
| MTE-Anzeige | grün | Info › Betrieb: „Memory tagging (MTE): not readable“ (x86_64-Emulator, Vorgabe UNLESBAR; Core-M6: „not supported“ erwartet). |
| N16 OTA-Hinweis, N14 Rückrufe | teils | N16 nur Code/Tests (kein OTA am Emulator). N14: Receiver registriert (`dumpsys package`: `DEVICE_POLICY_SET_RESULT` + `DEVICE_POLICY_CHANGED`), Befund B-1 unten. |

## Ergebnis je Prüfung (r8test, gleicher Emulator)

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install über Debug-APK | grün | `adb install -r app-r8test.apk` Success, gleiche Debug-Signatur, DO erhalten (`admin=ComponentInfo{de.ble1st.vigil/…VigilDeviceAdminReceiver}`), `versionCode=21`, `targetSdk=37`. |
| Debug-Receiver absent | grün | `am broadcast … OberflaecheDebugReceiver` ⇒ `result=0`, 0 Zeilen `VigilDebug`. |
| Start, Startseite, Einstellungen, Gerät prüfen | grün | Startseite wie im Debug-Bau (Fortress, Log intact 106 → 119, Boot-Integrität Ausfall); „Check device“ zeigt den persistierten Haken (6 offen). |
| Restriktionen vor/nach Neustart | grün | 24 Nutzer-Restriktionen vor `adb reboot`, 24 danach (u. a. `no_config_vpn`, `no_network_reset`, `no_content_capture`, `no_wifi_direct`, `no_add_wifi_config`, `disallow_config_default_apps`). |
| Neustart, Boot-Abgleich | grün | `boot_completed` nach ~40 s; `VigilAdminService` vom System gestartet; Protokoll #107 Selbsttest bestanden, #108 Boot-Spur „BOOT_COUNT 3 → 4: unerwartet“ (adb reboot – erwartet), #110–#115 Soll-Abgleich (`accessibility_ime_allowlist`, `dhcp_hostname` kurz nach dem Start „aus“ gelesen, nachgesetzt – bekanntes asynchrones Rücklesen), **#117 „Boot-Abgleich: nach Neustart: 10 Schritte, davon 0 gescheitert“**, #118 Sicherheitsprotokoll-Zustand, #119 ADB-Shell-Ereignis. Kette intakt (119). |
| Kein App-Log (E-110) | grün | `logcat` nach dem Boot: nur System-/ART-Zeilen zum Paket, **0** Zeilen `Vigil*`. |

## Befunde

- **B-1 (N14, Einstufung: Hinweis, kein Fehler):** `DevicePolicyEngine: Couldn't find any receivers that handle
  ACTION_DEVICE_POLICY_SET_RESULT in package de.ble1st.vigil` um 16:37:03 – die Policy-Engine setzt beim
  Gerätestart die Richtlinien neu, **7 s vor** `onUserUnlocking 0`. `RichtlinienEmpfaenger` ist nicht
  `directBootAware` (bewusst: der Strang braucht den CE-Speicher), die Boot-Rückrufe gehen verloren; den
  Zustand nach dem Start prüft der Boot-Abgleich ohnehin. Rückrufe nach der Entsperrung kommen an. Im KDoc
  vermerkt. Entscheidung offen: `directBootAware` mit DE-Speicher-Puffer wäre eine spätere Erweiterung.
- **B-2 (Emulator-Grenzen, kein Fehler):** Boot-Integrität (N12) fällt am Emulator dauerhaft aus (Software-
  Keystore), N13 endet mit UNBELEGT, `sim_globally_locked` NICHT_UNTERSTUETZT, MTE „not readable“. Alle vier
  brauchen den Core-M6 für den positiven Nachweis.
- **B-3 (Alt, Übersetzung):** In der Ausfall-Zeile der Startseite erscheint der Wächtername aus `Waechter.titel`
  (deutsch, z. B. „Boot-Integrität“) auch in englischer Oberfläche; die Wächterseite nutzt `kt_w_*`/`w_b_*`.
  Betrifft alle Wächter, nicht nur N12 (`Bedienung.kt`, `ausfaelle = … map { it.titel }`). Ebenso die
  Export-Erinnerung „Das Protokoll wurde noch nie exportiert …“ (deutsch in englischer UI). Nicht behoben.
- **B-4 (1 Kern):** einmaliges „System UI isn't responding“ nach dem Kaltstart; sonst keine ANR, kein Absturz,
  keine Vigil-Zeile im `logcat -b crash`.

## Abgrenzung

Nicht geprüft: Biometrie/Klasse 3, Sperrbildschirm-Automatik mit echtem Keyguard (Debug-Fakt `gesperrt`
ersetzt ihn), OTA (N16), Anruf-Erkennung für N18 (`AUDIOMODUS`), eSIM (N10), Attestierung mit TEE (N12/N13),
MTE-Hardware. Nicht umgesetzt und daher nicht getestet: N4, N15, N17, N19, N22 (Entscheidung des Autors
nötig, siehe `feature-recherche.md` §E).

Nach dem Test: `adb -s emulator-5554 emu kill`; `config.ini` aus der Sicherung zurückgesetzt (2 Kerne).
