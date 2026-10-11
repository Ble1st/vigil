# Emulatortest Vigil 0.9.3 – r8test (R8-Prüfbau) mit E-45 (Signaturen statt HMAC) am 11.10.2026 – GRÜN, Migration live vollzogen, E-45-Mangel bleibt erwartet (Software-Schlüssel)

Ziel: Live-Nachweis von E-45 auf dem Emulator – **echte Migration einer vorhandenen
HMAC-Kette auf ECDSA-Signaturen** per Ausweg (Bestätigungswort + PIN), danach signierter
Export und Export-Prüfung INTAKT (Signatur + Kette + Archiv), dazu der R8-Prüfbau-Sanity
(Start, Neustart, keine Debug-Artefakte, kein App-Log, kein Absturz). Gerät:
`emulator-5556` (AVD `vigil-api35`, Android 15 / API 35 `google_apis` x86_64, headless,
Snapshot `vigil-do-basis` geladen; Vigil 0.9.2 vc 15 war installiert und Device Owner, mit
einer **echten HMAC-Kette (28 Zeilen, `mac`-Feld, Schlüssel `vigil_protokoll_mac`)** aus
dem Snapshot und **offener Einführung**). HEAD `57e1f74` (0.9.3, Arbeitsbaum sauber). Gebaut
mit `tools/pruefen.sh` (grün, gleicher Lauf); die APK stammt aus diesem Lauf:

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/r8test/app-r8test.apk` | `012a6d45196685208c2fadfe694087de3d8f40b7306a09118b617b5d7b566c0e` | `de.ble1st.vigil` **16** / `0.9.3` (R8, debug-signiert) |

`aapt dump badging`: `package: name='de.ble1st.vigil' versionCode='16' versionName='0.9.3'`,
kein `debuggable` in der Badging-Ausgabe. Verbote nicht berührt: kein `pm uninstall/clear`
(nach `dpm remove-active-admin` verweigert – DO-App – blieb die 0.9.2-Installation;
`adb install` ersetzte sie direkt), kein `rm`, kein `locksettings`, kein Werksreset, kein
`git stash`, kein `dpm set-device-owner` (DO blieb durchgehend gesetzt), kein Zugriff auf
`~/.vigil-keys`, nichts an Warden, Core-M6 nicht angefasst (nicht angeschlossen, siehe
Abgrenzung). Datei-Zugriff auf die App-Daten nur als `adb root` (Emulator-Image; `run-as`
geht nicht – r8test ist `debuggable=false`, s. u.).

## Ergebnis je Prüfung

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install + Device Owner | grün | `adb install app-r8test.apk` Success (0.9.2 vc 15 → 0.9.3 vc 16, gleiche Debug-Signatur, DO erhalten): `dumpsys device_policy`: `admin=ComponentInfo{de.ble1st.vigil/de.ble1st.vigil.VigilDeviceAdminReceiver}` |
| Version auf dem Gerät | grün | `dumpsys package`: `versionCode=16`, `versionName=0.9.3`, `flags=0x0` (kein DEBUGGABLE); `pm list packages -3`: nur `de.ble1st.vigil` |
| Debug-Receiver absent (r8test) | grün | `dumpsys package de.ble1st.vigil \| grep -ci DebugReceiver` = 0 – `src/debug`-Receiver ist im R8-Prüfbau nicht enthalten |
| **E-38/E-45-Lage nach dem Update** | grün (wie erwartet) | Startseite: „Attention. – The log key is missing or outdated – the log is not verifiable. The recovery option is on the Export page.“, Lage „Log: not verifiable“, „Log key: missing or outdated“. Export-Seite: Abschnitt „Log key missing or outdated“ mit E-45-Text („before version 0.9.3: HMAC – since 0.9.3 Vigil signs with an ECDSA key pair (E-45)“), Knopf „Create new key (word and PIN)“, „Since the last export: 28 entries“, „Attestation (log key): not readable“ (noch kein EC-Schlüssel) |
| Einführung Schritte 1–3 (PIN, Codes, Export) | grün | PIN gesetzt (uiautomator-Ziffernblock), 5 Codes generiert (einmalig angezeigt), Export via SAF nach `Downloads/vigil-export-20261011-0448.zip` geschrieben; „Last export: 11.10.2026 04:48“ |
| **Einführung Schritt 4 (Stufe) verweigert – E-29 fail-closed** | grün (Befund, kein Bug) | „Not possible – Vigil changed nothing: Protokoll nicht schreibbar“: Mit vorhandener HMAC-Kette und ohne EC-Schlüssel (`darfErzeugen` = Datei nicht leer) schreibt Vigil keine Zeilen und verweigert Änderungen. **Kein Deadlock:** Nach Prozess-Neustart (`kill` als root; `am force-stop` ist als DO-App ignoriert) landet die App auf der Startseite – „To the Export page“ ist erreichbar, der Ausweg liegt nicht hinter der Einführung |
| Legacy-Export (vor der Migration) | grün | ZIP `vigil-export-20261011-0448.zip` (5887 B): `protokoll.jsonl` (10018 B, 28 `mac`-Zeilen), `kopf.json` (n=28), `lagebericht.json`, `manifest.json`, `signatur.json` = `{"format":"vigil-export/1","verfahren":"ECDSA-P256-SHA256","schluessel":"vigil_protokoll_sig","manifestSha256":"4d6573c0…","signatur":null,"grund":"Protokollschlüssel rechnet nicht"}` – HMAC-Schlüssel kann nicht signieren ⇒ Export **unsigniert** mit Grund (E-45-Schema, `vigil-export/1` unverändert) |
| **Ausweg-Migration per UI (Wort + PIN)** | grün | Export-Seite → „Create new key (word and PIN)“ → Wort `AUSSPERREN` → PIN (der in Schritt 1 gesetzte) → „Confirmed. … the log is writable again when no more hint appears.“ |
| Migration – Dateien | grün | Neue Kette `protokoll.jsonl`: **1 Zeile** `{"n":1,…,"typ":"SICHERHEIT","inhalt":"Protokollschlüssel neu angelegt (E-38, mit PIN und Bestätigungswort); vorige Kette unprüfbar archiviert als kette-20261011-045428.jsonl (28 Zeilen, letzte Laufnummer 28, letzter Hash 404617a6…9482)","prev":"0000…","sig":"MEQCIEtRqxVpZwzp6NCTU3fgytAOpuhlfJ2oPDaXFAfgt3jM…"}` – Feld **`sig`** (ECDSA-DER-Base64), **kein `mac`**. Archiv: `archiv/kette-20261011-045428.jsonl` (10018 B, 28 `mac`-Zeilen, unverändert) + `archiv/kette-20261011-045428.kopf.json` (`n=28`, `hash=404617a6…` passend zum Vermerk). `zustand/attestierung.json`: nur noch `vigil_protokoll_sig` (EC, `SOFTWARE`, `attestiert:false`) + `vigil_pin_pfeffer` – der alte Eintrag `vigil_protokoll_mac` ist **gelöscht** |
| Lage nach der Migration | grün | Startseite: **keine** „Attention.“-Lage mehr (nur noch die Ausweg-Warnung, s. u.), „Log: intact (entries: …)“, „Log key“-Zeile verschwunden. Export-Seite: Ausweg-Abschnitt verschwunden, „Attestation (log key): not attestable (software only, no hardware proof)“, Abschnitt „Archived chains“ mit beiden Archiv-Dateien |
| Einführung zu Ende (nach Migration) | grün | „Continue setup“ → Schritt 4: „Apply Everyday“ (ADB-Sperre **aus** – sonst endet der adb-Zugriff) → PIN → Schritt 5 „Done. Vigil now protects this device.“ → „Finish setup“. Volle Startseite mit Bereichen (Protection, Watchdogs, Log, Settings); „Level: Everyday“, „ADB lock: open“ |
| Wächter-Lauf | grün | „Check now“ → „21 watchdogs checked.“; Protokoll-Einträge #4–#21 (Stufen-Wahl + Richtlinien), #22 Ausweg-Zustand, #23 ADB-Shell-Ereignis |
| **Neuer Export (signiert)** | grün | `Downloads/vigil-export-20261011-0455.zip` (6802 B): `protokoll.jsonl` (510 B, 1 `sig`-Zeile), `kopf.json` (n=1), `lagebericht.json`, `archiv/kette-20261011-045428.jsonl` + `.kopf.json`, `manifest.json` (SHA-256 für alle 5 Dateien), `signatur.json` = `{"format":"vigil-export/1","verfahren":"ECDSA-P256-SHA256","schluessel":"vigil_protokoll_sig","manifestSha256":"3bc4986d…","signatur":"MEQCIFZSZmSCClQHRcSH4btnZVXPVzYlwsTwNlXLTm5qsHoW…","grund":null}` – **ECDSA-Signatur über das Manifest** |
| **Export prüfen (neuer Export) – INTAKT** | grün | UI „Verify export“ → SAF `vigil-export-20261011-0455.zip`: „Result: **Intact** – unchanged since the export.“, „Signature: **valid (this device’s key)**“ (ECDSA-Verify mit dem öffentlichen Schlüssel aus dem Keystore – `oeffentlich(alias)` live unter R8), „Chain: intact (1 entries)“, „Today’s log: Export is part of today’s chain up to entry 1“, „Entries: 1 (1…1)“, **Archiv: „kette-20261011-045428.jsonl – 28 entries, intact (28 entries)“** (echte HMAC-Alt-Kette, nur Verkettung – wie E-45 vorgesehen) |
| **Export prüfen (Legacy-Export) – NICHT PRÜFBAR** | grün (fail-closed, wie erwartet) | Dasselbe ZIP `vigil-export-20261011-0448.zip`: „Result: **Not verifiable.**“, „Signature: not verifiable (key missing or export unsigned)“, „Chain: intact (28 entries) (**only chaining, without signature check**)“, „Today’s log: not reliable – the file is changed or not verifiable“, „Entries: 28 (1…28)“ |
| **E-45-Mangel bleibt (Emulator, erwartet)** | grün (fail-closed, korrekt) | Wächter → „Auswege und Schlüssel“: „State: Attention – 2 recovery options verifiable, see detail for defects“; Detail „Defects“: **„Schlüssel nicht attestierbar – nur Software, kein Hardware-Nachweis (E-45)“**; Auswege: PIN present, Codes present, Biometrie Klasse 3 missing (keine Klasse-3-Biometrie), Displaysperre-Notweg missing (nur bei beschädigtem PIN-Speicher), Export present; „2 verifiable, at least 2 required“. Startseite-Banner „Attention – check recovery options.“ entspricht dem Mangel. `attestierung.json`: `vigil_protokoll_sig` `sicherheitsstufe=SOFTWARE`, `attestiert=false`, keine Zertifikate – der EC-Schlüssel des Emulators liegt in Software ⇒ **NICHT_ATTESTIERBAR** (E-45-Design: Mangel bleibt, fail-closed) |
| Protokoll – Kette auf Platte | grün | Aktuelle Kette: 24 Zeilen, **24× `sig`, 0× `mac`** (grep), `kopf.json` `n=24`. Archiv: 28 Zeilen, **28× `mac`, 0× `sig`**. Protokoll-Seite: „Chain intact.“ + „Checked entries: 23 – **chain and signature match**.“ (signaturbasiert, nicht nur verkettet) |
| App startet nach Neustart, Log-Stripping (E-110) | grün | `logcat -c`, Prozess `kill` (root), `am start`: Prozess lebt (`ps -A`), **0** Zeilen `VigilWaechter`/`VigilDebug`/`VigilTest`/`Vigil` aus dem App-Prozess, **0** „FATAL EXCEPTION“, **0** „ANR in de.ble1st.vigil“, `logcat -b crash` = 0 Zeilen. Startseite nach Neustart: „Log: intact (entries: 24)“, Banner nur noch Ausweg-Warnung |

## Abgrenzung

- **Emulator-Ergebnis wie in E-45 vorhergesehen:** Der EC-Protokollschlüssel ist auf dem
  Emulator SOFTWARE ⇒ „nicht attestierbar“, der E-45-Mangel bleibt (fail-closed, korrekt).
  Dasselbe Gerät attestiert auf dem Core-M6 (TEE, gepinnte Google-Wurzel) ⇒ dort ist der
  Mangel nach der Migration **behoben** – der Live-Nachweis auf dem Core-M6 steht noch aus
  (Gerät am 11.10.2026 nicht angeschlossen: kein USB-Gerät, kein adb über WLAN erreichbar,
  `adb devices` zeigt nur `emulator-5556`).
- Kein Test der Biometrie-/Klasse-3- oder Displaysperre-Notweg-Karten (Emulator hat keine
  Klasse-3-Biometrie, keine Sperr-PIN gesetzt) – siehe Core-M6-Karten.
- Die Einführung war im Snapshot offen; der Test lief sie zweimal: vor der Migration
  (Schritt 4 verweigert, E-29) und danach (vollständig). Der Snapshot-Zustand
  (offene Einführung + vorhandene HMAC-Kette) ist künstlich; realistisch ist ein Update
  bei abgeschlossener Einführung – der Ablauf dort ist derselbe (Achtung → Export-Seite →
  Ausweg), nur ohne den E-29-Befund.
- `run-as` ist auf r8test nicht möglich (`debuggable=false`); Datei-Lesezugriffe erfolgten
  als `adb root` (Emulator-Image). Die Export-Prüfung lief vollständig über die UI/SAF
  (keine Debug-Receiver im r8test – bewusst so geprüft).
