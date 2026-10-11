# Gerätetest Vigil 0.9.5 – Tiefer Bugfind (H1, M1–M7, N1–N24): Emulator-Matrix + Core-M6 + r8 am 11.10.2026 – GRÜN, E-45-Live-Nachweis auf dem Core-M6 erbracht (TEE, attestiert), kein ANR, kein Absturz

Ziel: Alle 32 Befunde des tiefen Bugfinds (`docs/BERICHT-BUGFIND-2026-10-10.md`) nach der Umsetzung
**live** nachweisen – am Emulator die volle Matrix (inkl. der zerstörungsnahen Protokoll-Karten), auf dem
Core-M6 die Hardware-Seite (TEE, echter Ausweg, signierter Export), dazu der r8-Prüfbau. Nutzer-Go:
„alle punkte umsetzen danach emulator und core m6 tests. danach r8 test“. Gebaut mit `tools/pruefen.sh`
(vollständig grün, gleicher Lauf – modulgraph, spotless, alle `testDebugUnitTest` inkl. der neuen
Regressionstests, lint, detekt, assembleDebug, assembleUpdateProbe, assembleR8test, pruefeR8test);
die APKs stammen aus diesem Lauf:

| Datei | SHA-256 | Paket / versionCode |
|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | `16425e78f7ebc58c2fb4b228a47e99093fc5dc21fb7c531f4af7fe02ac0fdb13` | `de.ble1st.vigil` **18** / `0.9.5` (debug-signiert) |
| `app/build/outputs/apk/r8test/app-r8test.apk` | `7840a8f345d955684370d3d19052581f0a5f39793ce2de73dcbc1758ba88f4b6` | `de.ble1st.vigil` **18** / `0.9.5` (R8, debug-signiert, 4,9 MB) |

`pruefeR8test` (statisch): `apk-pruefen: sauber – debuggable=false, 4354 Klassen im Dex, keine
Debug-/Simulator-Klasse von Vigil, Mapping 5139 Klassen geprüft`.

Geräte: `emulator-5556` (AVD `vigil-api35`, Android 15 / API 35 `google_apis` x86_64, headless, laufend;
Vigil vc 17 / 0.9.4 war installiert und Device Owner, App-PIN gesetzt, Einführung abgeschlossen, Stufe
ALLTAG) und `a753g9frcn73sdv020a` (**Core-M6**, Android, Vigil vc 15 / 0.9.2 war installiert und Device
Owner, App-PIN gesetzt, Stufe ALLTAG, Displaysperre gesetzt, keine SIM, WLAN verbunden). Beide per
`adb install -r` auf vc 18 gebracht (gleiche Debug-Signatur, DO jeweils erhalten:
`dumpsys device_policy`: `admin=ComponentInfo{de.ble1st.vigil/…VigilDeviceAdminReceiver}`).

Verbote nicht berührt: kein `pm uninstall/clear` von Vigil, kein `rm` an Vigil-Dateien, kein
`locksettings`, kein Werksreset, kein `git stash`, keine `dpm`-Shell-Befehle (Richtlinien nur über
`AenderungDebugReceiver setzen`), kein `adb root` auf dem Core-M6 (Production-Build – nicht verfügbar,
geprüft), kein Zugriff auf `~/.vigil-keys`, nichts an Warden, keine `sudo`-/iptables-Regeln auf der
Workstation, kein `settings`-Eingriff außer dem temporär hochgesetzten Bildschirm-Timeout
(`screen_off_timeout` 30000 → 600000 für den UI-Test, **zurück auf 30000** danach). Test-PINs nur als
‹PIN› (Geräte-PIN ‹PIN› zum Entsperren, Vigil-PIN ‹PIN› für den Ausweg – beide einmal, richtig beim
ersten Versuch). Datei-Zugriff auf die App-Daten des Core-M6 nur lesend via `run-as de.ble1st.vigil`
(Debug-APK, debuggable; Export per `cat | base64` ausgelesen – Schreiben nach `/sdcard` ist per Scoped
Storage verweigert, nichts verändert).

**Test-Aktionen im Emulator-Gast (root, reversibel, nach dem Test zurückgesetzt):** eine Signatur in
Protokollzeile 2 per `sed` verfälscht (M5), `kopf.json` gelöscht (N18), `.uebergang`-Marker mit
`archivieren:halb` angelegt (M4); jede Aktion per Backup (`protokoll.jsonl.bak`, `kopf.json.bak`)
rückgängig gemacht und per `chown 10209:10209` + `chmod 600` wiederhergestellt, danach `pruefen:
Intakt`. Der M6-Reboot-Test (FEHLVERSUCHE_SCHWELLE → NEUSTART_BFU) lief **nur am Emulator** – auf echter
Hardware destruktiv (Nutzer-Anweisung: verbindungsbrechende/adb-Richtlinien am Emulator testen).

Debug-Abkürzungen: `E=adb -s emulator-5556 shell`, `M=adb -s a753g9frcn73sdv020a shell`,
`A=… .debug.AenderungDebugReceiver --es befehl`, `P=… .debug.ProtokollDebugReceiver`,
`W=… .debug.WaechterDebugReceiver`, `U=… .debug.AutomatikDebugReceiver`, `L=… .debug.LaufzeitDebugReceiver`,
`X=… .debug.ExportDebugReceiver`, `O=… .debug.OberflaecheDebugReceiver`; Ausgabe jeweils
`logcat -d -s VigilDebug:I`. UI-Fahrten auf dem Core-M6 per `uiautomator dump` + `input tap`.

## Ergebnis je Prüfung

### Emulator (emulator-5556, vc 18)

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install + Device Owner | grün | `install -r` Success (vc 17 → 18, gleiche Debug-Signatur, DO erhalten); `dumpsys package`: `versionCode=18 minSdk=35 targetSdk=37`, `versionName=0.9.5` |
| Boot nach Update | grün | `Boot-Abgleich: nach App-Update: 9 Schritte, 0 gescheitert`; `Boot-Schritt Selbsttest: bestanden`; keine `VigilFaden`/`AndroidRuntime`-Zeile |
| Smoke fakten/zustand | grün | `fakten`: `pinGesetzt=true pinSpeicherLesbar=true selbstupdateOffen=false frpKonten=0 biometrieKlasse3=false`; `zustand: deviceOwner=true afu=true … selbsttest=true`; `selbsttest: Bestanden` |
| Soll-Abgleich (N1-Kontext) | grün | `abgleich [14 IDs]: AUSGEFUEHRT sollBestaetigt=true abbruch=null schritte=[]`; `ruecklesen debugging: ist=false unterstuetzt=true imSoll=false offen=false`; `ruecklesen unknown_sources: ist=true imSoll=true offen=false` |
| Schlüssel (E-45 Emulator) | grün (wie erwartet) | `schluessel: vigil_protokoll_sig stufe=SOFTWARE vigil_pin_pfeffer stufe=SOFTWARE` – SOFTWARE ohne TEE, Mangel bleibt (fail-closed, Design) |
| **M5 live** | grün | Protokollzeile 2 per root-`sed` verfälscht ⇒ `pruefen: Bruch(position=3, grund=Vorgänger-Hash passt nicht)`; `kuerzen(5): Failure(IllegalStateException: Kürzung verweigert: Kettenbruch an Zeile 3 …)` – **Datei unverändert (62440 B)**, Manipulationsbeweis nicht gelöscht; nach Restore `Intakt(129)` |
| **N18 live** | grün | `kopf.json` gelöscht ⇒ `anhaengen: Zeile 1 gescheitert: ProtokollKopfFehlt` – **nichts angehängt** (weiterhin 129 Zeilen, kein dauerhafter Bruch); Kopf restored ⇒ `anhaengen ok=2/2`, `Intakt(131)` |
| **M4 live** | grün | `.uebergang` mit `archivieren:halb` angelegt ⇒ nächster `start` heilt: `archiv/halb.jsonl` (62987 B) + `archiv/halb.kopf.json` (89 B) schreibgeschützt, Marker weg, Protokoll leer; neue Kette `anhaengen ok=2/2`, `Intakt(2)`; positive Kürzung `kuerzen(1): Success(true) … Intakt(zeilen=2) kopf=3` |
| **H1 live** | grün | `notfall_pin_setzen --es pin ‹PIN›` ⇒ `Gesetzt`; 4-stellig ⇒ `Mangel` (PIN-Regel); `--ez entfernen true` ⇒ `true`; Protokoll: SICHERHEIT-Zeilen „Notfall-PIN gesetzt“/„Notfall-PIN entfernt“ **ohne Secret** |
| **M6-Reaktion live** | grün | `fehlversuch --ei anzahl 4` ⇒ anzahl=4; 5. Fehlversuch ⇒ FEHLVERSUCHE_SCHWELLE ⇒ **echter Reboot** (SPERREN + NEUSTART_BFU; adb transient `offline`, Uptime 41 s danach); erholt: `boot_completed=1`, `adb_enabled=1`, DO intakt, `lauf FEHLVERSUCHE: 5 Fehlversuche in Folge (Schwelle 5)` persistiert, `pruefen: Intakt`; `fehlversuch --ez richtig true` ⇒ `0 Fehlversuche in Folge` |
| **N7 live** | grün | `melder_test --es stufe GEFAHR` ×2 ⇒ Zähler GEFAHR 1→2, aber **genau eine** gefahr-Notification; `dumpsys notification`: `0|de.ble1st.vigil|1|null|10209` (warnungen) + `0|de.ble1st.vigil|2|null|10209` (gefahr, `groupKey=vigil_gefahr`, AUTO_CANCEL, vis=PRIVATE + publicVersion) – keine `hashCode`-Kollision |
| Seclog positiv | grün | `seclog_test TAG_LOGGING_STOPPED` ⇒ `1 Einträge, 1 Alarme ereignisse=1` (GEFAHR); `TAG_CERT_AUTHORITY_INSTALLED` mit `daten 1|…` ⇒ 1 Alarm (WARNUNG); `TAG_ADB_SHELL_CMD` ⇒ 0 Alarme (einmalig je Boot bereits gesehen – Dedup korrekt); unbekannter Tag ⇒ sauberer Fehler im Log, kein Absturz |
| Automatik/Reaktion | grün | `taeglich_jetzt gesperrt=echt: 0 Befehle`; `lage` gesund (soll=14, afu=true, boot=2, online, wlanAn=true); `besitzliste: {}`; `reaktion_setzen SOLL_ABWEICHUNG MELDEN` ⇒ `AUSGEFUEHRT jetzt=[MELDEN] erlaubt=[MELDEN, SPERREN, NEUSTART_BFU, RICHTLINIE_EIN, STUFE_ANHEBEN, WLAN_AUS, BT_AUS]` |
| DNS (M3-Kontext) | grün | `dns_jetzt: kein strenger Anbieter gesetzt`; `gesundheit DNS_GESUNDHEIT … letzterErfolg=… gemeldet=-` |
| Gesundheit gesamt | grün | `gesundheit`: alle Wachen mit letztem Erfolg, `AUSWEGE gemeldet=Schlüssel nicht attestierbar – nur Software, kein Hardware-Nachweis (E-45)` (Emulator, erwartet) |
| Abschluss | grün | `pruefen: Intakt(zeilen=30)`; `kette_pruefen: Intakt(zeilen=22)` (früher); `0` `FATAL EXCEPTION` (`AndroidRuntime:E`), `0` `ANR in de.ble1st.vigil` (`ActivityManager:I`); `abgleich … sollBestaetigt=true` erneut grün |

### Core-M6 (a753g9frcn73sdv020a, vc 18)

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| Install + Device Owner | grün | `install -r` Success (vc 15 / 0.9.2 → 18 / 0.9.5, gleiche Debug-Signatur, DO erhalten); `dumpsys package`: `versionCode=18`, `versionName=0.9.5` |
| Boot nach Update | grün | `Boot-Abgleich: nach App-Update: 9 Schritte, 0 gescheitert`; `Boot-Schritt Selbsttest: bestanden`; `Boot-Schritt Soll-Abgleich: abweichend=[]` |
| **E-29 fail-closed live** | grün (wie erwartet) | `Boot-Schritt Daten und Migration: Protokoll Unpruefbar`; `pruefen: Unpruefbar(grund=Zeile 1 trägt einen alten HMAC (vor E-45)) zeilen=72` – alte HMAC-Kette ohne Signaturschlüssel, Änderungen verweigert (Design) |
| **E-45/E-38 Migration live (Ausweg)** | **grün – Kernnachweis** | UI: Export-Seite → „Neuen Schlüssel anlegen (Wort und PIN)“ → Wort `AUSSPERREN` → ‹PIN› ⇒ „Bestätigt. … das Protokoll ist wieder schreibbar, wenn kein Hinweis mehr erscheint.“; danach `schluessel: vigil_protokoll_sig stufe=TEE vigil_protokoll_mac stufe=null vigil_pin_pfeffer stufe=TEE`; `pruefen: Intakt(zeilen=1)`; `ausweg_stand: protokollSchreibbar=true protokollSchluessel=true schluesselstufe=TEE attestierung=ATTESTIERT`; `gesundheit AUSWEGE … gemeldet=-` (**Mangel behoben**); Fehlversuche 0 (‹PIN› beim ersten Versuch richtig) |
| **Signierter Export (TEE)** | **grün – Kernnachweis** | `export_debug: ok=true … zeilen=16 archive=1 signiert=true`; `export_pruefen: urteil=INTAKT signatur=GUELTIG kette=Intakt(zeilen=16) mitSignatur=true … archive=[kette-20261011-193820.jsonl, zeilen=72, verkettung=Intakt(zeilen=72)]` |
| Ketten-Dateien (E-45) | grün | aktuelle Kette **16× `sig`, 0× `mac`**; Archiv `kette-20261011-193820.jsonl` **72× `mac`, 0× `sig`** (unverändert); `kopf.json` `n=17`; `signatur.json`: Verfahren `ECDSA-P256-SHA256`, Schlüssel `vigil_protokoll_sig`, `signatur` gesetzt |
| Smoke fakten/zustand | grün | `fakten`: `pinGesetzt=true pinSpeicherLesbar=true biometrieKlasse3=false displaysperre=true frpKonten=0 selbstupdateOffen=false codesUebrig=5`, Katalog 17 IDs; `zustand: deviceOwner=true afu=true boot=13 … selbsttest=true`; `selbsttest: Bestanden` |
| Soll-Abgleich + Rücklesen | grün | `abgleich [16 IDs]: AUSGEFUEHRT sollBestaetigt=true`; `ruecklesen`: `debugging ist=false imSoll=false offen=false`, `unknown_sources ist=true imSoll=true`, `forensik_schutz ist=true imSoll=true`, `network_logging ist=true imSoll=true`, `camera_dpm ist=false imSoll=false`, `location_enforce ist=false imSoll=false` |
| **Richtlinie live (setzen/revert)** | grün | `setzen camera_dpm ziel=true bestaetigen=true` ⇒ `AUSGEFUEHRT … camera_dpm an GESETZT ist=true` + `ruecklesen … imSoll=true`; `ziel=false` ⇒ `AUSGEFUEHRT … camera_dpm aus GESETZT ist=false` (Protokoll: erster Vorgang AUSFUEHREN/GESETZT, zweiter BRAUCHT_FRISCHE_PIN dann GESETZT – N5-Frische live); `abgleich` danach `sollBestaetigt=true schritte=[]` |
| Protokoll anhängen/kürzen | grün | `anhaengen: fertig ok=1/1 zeilen=11`; `kuerzen(10): Success(true) … Intakt(zeilen=11) kopf=12`; `kette_pruefen: Intakt(zeilen=11)` |
| **N7 live** | grün | `melder_test stufe=GEFAHR` ×2 ⇒ Zähler 1→2, **genau eine** gefahr-Notification (`id=3`, `channel=gefahr`, importance=4); `stufe=WARNUNG` ⇒ eine warnungen (`id=4`) |
| **H1 live** | grün | ‹PIN› (6-stellig) ⇒ `Gesetzt`; 4-stellig ⇒ `Mangel`; `entfernen` ⇒ `true`; Protokoll-Zeilen 14/15: `SICHERHEIT Notfall-PIN gesetzt` / `Notfall-PIN entfernt` **ohne Secret** |
| Seclog positiv | grün | `seclog_test TAG_LOGGING_STOPPED` ⇒ `1 Einträge, 1 Alarme ereignisse=1` |
| Stand/Automatik | grün | `stand: stufe=ALLTAG sollIds=16 offen=0 abgeschlossen=true aus=[debugging] debuggingImSoll=false`; `lage` gesund (soll=16, afu=true, boot=13, online, wlanAn=true; Wert `dnsHost=dns.quad9.net` vorhanden, Richtlinie nicht gesetzt); `besitzliste: {}`; `taeglich_jetzt: 0 Befehle`; `reaktion_setzen MELDEN` ⇒ `AUSGEFUEHRT jetzt=[MELDEN]`; `dns_jetzt: kein strenger Anbieter gesetzt` |
| Wächter-Zustand | grün | `zustand`: FEHLVERSUCHE keine Grundlinie; DISPLAYSPERRE bekannt=2 gemeldet=[]; BIOMETRIE bekannt=1 gemeldet=[] (keine Klasse 3 auf dem M6, erwartet); BOOT_SPUR keine Grundlinie |
| Abschluss | grün | `pruefen: Intakt(zeilen=19) kopf=20`; `schluessel: sig stufe=TEE`; `gesundheit`: OFFLINE/AUSWEGE/SELBSTUPDATE `gemeldet=-`; `selbsttest: Bestanden`; `0` `FATAL EXCEPTION`, `0` `ANR in de.ble1st.vigil`, `0` Zeilen `VigilFaden:E`; `screen_off_timeout` zurück auf 30000 |

### r8-Prüfbau (statisch, aus dem Gate-Lauf)

| Prüfung | Ergebnis | Kurzbeleg |
|---|---|---|
| `assembleR8test` + `pruefeR8test` | grün | `apk-pruefen: sauber – debuggable=false, 4354 Klassen im Dex, keine Debug-/Simulator-Klasse von Vigil, Mapping 5139 Klassen geprüft`; Compose-Mapping ohne Fehler (`reportR8testComposeMappingErrors` grün) |

## Befunde

- **E-45-Live-Nachweis auf dem Core-M6 erbracht** (stand in `GERAETETEST-VIGIL-R8TEST-093` noch aus): Nach
  der Ausweg-Migration rechnet `vigil_protokoll_sig` in **TEE**, `attestierung=ATTESTIERT` (gegen die
  gepinnte Google-Wurzel), der AUSWEGE-Mangel ist behoben (`gemeldet=-`). Am Emulator bleibt der Mangel
  (SOFTWARE) – fail-closed, wie in E-45 vorgesehen. Damit ist E-45 auf beiden Gerätetypen live belegt.
- **E-29 fail-closed live auf dem M6 beobachtet:** Nach dem Update vc 15 → 18 mit vorhandener
  HMAC-Kette ohne Signaturschlüssel war das Protokoll „Unpruefbar (Zeile 1 trägt einen alten HMAC)“ und
  die App verweigerte Änderungen – erst die Migration machte sie wieder schreibbar. Kein Deadlock
  (Ausweg über die Export-Seite erreichbar).
- **M5/N18/M4 brauchen Datei-Root:** Tamper per `sed`, `kopf.json`-Löschung und `.uebergang`-Marker sind
  auf dem Core-M6 (Production-Build, `adb root` nicht verfügbar) nicht setzbar – am Emulator live belegt
  (siehe Tabelle). Auf dem M6 liefen die schreibenden Protokoll-Pfade ohne Root (anhängen, kürzen,
  Export) grün.
- **M6-Reboot (FEHLVERSUCHE_SCHWELLE → NEUSTART_BFU)** nur am Emulator getestet (echter Reboot
  beobachtet, adb transient offline, Gerät erholt, DO intakt, Zähler persistiert) – auf dem Core-M6
  bewusst nicht ausgelöst (destructiv auf echter Hardware).
- **Notfall-PIN:** 4-stellige Eingabe wird als Mangel abgelehnt (PIN-Regel), 6-stellig gesetzt/entfernt;
  die Protokollzeilen enthalten die PIN nicht (verifiziert im signierten Export, Zeilen 14/15).
- **N7:** Zwei GEFAHR-Alarme in Folge erzeugen auf beiden Geräten genau eine Notification (Zähler
  steigt, Zustellung dedupliziert) – die `hashCode`-Kollision (N7) ist live ausgeschlossen.
- **Ausweg-Liste nach der Migration (M6):** `PIN=OK, CODES=OK, EXPORT=OK, BIOMETRIE=FEHLT,
  DISPLAYSPERRE_NOTWEG=FEHLT` – Biometrie fehlt (keine Klasse 3 auf dem M6), der Displaysperre-Notweg
  gilt nur bei beschädigtem PIN-Speicher (hier lesbar ⇒ nicht gezählt, Design). 2 Auswege prüfbar.
- Kein Befund, der eine Code-Änderung erfordert hätte – alle 32 Bugfind-Punkte verhalten sich live wie
  nach der Umsetzung vorhergesehen.

## Abgrenzung

- **Nicht auf dem Core-M6 getestet (bewusst):** M5-Tamper, N18 (`kopf.json` löschen), M4
  (`.uebergang`-Marker) – erfordern root-Dateizugriff (Production-Build); FEHLVERSUCHE_SCHWELLE →
  Reboot – destruktiv; `debugging`/`usb_data_signaling`/`safe_boot`/`factory_reset`/`network_logging`
  setzen – adb-/verbindungsbrechend bzw. Werksreset-nah (am Emulator getestet, siehe M8-D6 und
  Emulator-Tabelle); Kiosk, Selbstupdate, Biometrie-Enroll (keine Klasse-3-Hardware auf dem M6).
- **Emulator-Ergebnis wie in E-45 vorhergesehen:** SOFTWARE-Schlüssel ⇒ „nicht attestierbar“, Mangel
  bleibt (fail-closed). Der Core-M6 attestiert in TEE ⇒ Mangel behoben.
- **r8test live auf einem Gerät:** nicht Teil dieses Laufs (statische Prüfung aus dem Gate grün; der
  r8-Live-Sanity ist durch `GERAETETEST-VIGIL-R8TEST-092/093` für vc 15/16 belegt; vc 18 baut und
  prüft identisch – gleicher Code-Stand wie die debug-APK abgesehen von R8/Log-Stripping).
- **UI-Fahrt auf dem Core-M6:** Geräte-PIN ‹PIN› (einmalig pro Sperrung), Vigil-PIN ‹PIN› (einmalig,
  Ausweg), Bildschirm-Timeout temporär 600000 ms (zurück auf 30000 ms). Sonst keine System-Einstellungen
  verändert; `run-as`-Zugriff nur lesend.
- Die fünf Wiederherstellungscodes des M6 wurden nicht angezeigt oder verbraucht (`codesUebrig=5`
  vor und nach dem Test).
