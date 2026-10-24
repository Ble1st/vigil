# Emulator-Nachtest Vigil 1.0.4 (vc 26) und Nachtest 2 (1.0.5, vc 27) am 24.10.2026 – kein Absturz; B-1…B-10 und alle Hinweise aus Runde 2 behoben bestätigt; 5 neue niedrige Befunde (C-1…C-5, davon C-1 mit Wirkung, C-2…C-5 Restdeutsch in englischer Oberfläche); Update-Probe (vc 27) nicht prüfbar (kein Rückweg auf r8test)

Umfang: Nachtest der Fixes aus `CHANGELOG.md` „1.0.4“ nach den Prüfanweisungen im Abschnitt „Umsetzung in 1.0.4“ von `GERAETETEST-EMULATOR-2026-10-23.md`, dazu Regression der Kernwege mit Debug- und r8test-APK. Kein Code geändert, kein Gradle-Build, kein Commit.

## Umgebung
- AVD `vigil-api35-frisch` (API 35), `emulator-5556`, 4 Kerne/6144 MB per `config.ini` (vorher gesichert, am Ende zurück), kein anderer Emulator und kein Gradle parallel (`pgrep` vorher leer). Device Owner, Stufe FESTUNG, PIN 4829173.
- Ausgangszustand: r8test 1.0.3 (vc 25). Update per `adb install -r` mit der Debug-APK 1.0.4: `dpm list-owners` vorher/nachher gleich (DeviceOwner), Nutzer-Restriktionen vorher/nachher identisch, Boot-Abgleich „nach App-Update: 11 Schritte, davon 0 gescheitert“ (#15). Das ist der geforderte Update-Test vc 25 → 26.
- Hinweis: Info › „Revision (commit)“ zeigt `0ba4acd743-dirty`, HEAD ist `752f26a`; die APKs wurden also vor dem 1.0.4-Commit aus dem Arbeitsbaum gebaut. Hashes entsprechen dem Auftrag.

| APK | SHA-256 (vorher geprüft, = Auftrag) |
|---|---|
| app-debug.apk (1.0.4, vc 26) | 98704c22da1c715c47c1fea1456bfd2e7843dc79b9fb6992dc2718f809378ed9 |
| app-r8test.apk (1.0.4, vc 26) | 681d39e066330d6c6437751bb92ab0b11116965dc74adfcb3226def243421347 |
| app-updateProbe.apk (1.0.4-probe, vc 27) | 00671a6fba74d39bcfa1ff093412bc288e7bd29fecbe799ce1cb1e0acc84b98b |
| testapk-debug.apk | 583ce6d36664c7ee1856e235b2404068c274ac9a74a6acf5a56d96fd1fa5d49f |

## Ergebnis je Befund
| Befund | Ergebnis | Beleg |
|---|---|---|
| B-1 Standortrecht | behoben bestätigt | Messages (`rechte_entziehen`, Register `entzogen` enthielt COARSE+FINE); nur „ACCESS_FINE_LOCATION: Reset (with PIN)“ → #52/#53 „Rechte zurückgeben [ACCESS_FINE_LOCATION] – von Android mit zurückgegeben: [ACCESS_COARSE_LOCATION]“; `apps.json` `zurueckgegeben` = COARSE + FINE, beide Zeilen in der UI „returned by you, not granted“ (nicht „revoked by Vigil“); `POLICY_FIXED` weg (dumpsys); Wächterlauf BERECHTIGUNGEN danach entzieht nichts erneut |
| B-2 System-App-Quelle | behoben bestätigt | Apps › System › Messages: „Source: preinstalled (system)“; Testapp (adb) weiter „installed manually“ |
| B-3/B-7 Sprache | weitgehend behoben, 4 Reste (C-2…C-5) | Englische Runde: 33 Seiten + Meldungsdetail + Wochenbericht + Katalog-Detail + FRP + Update + Info (Details unten). Deutsche Runde: 31 Seiten, 0 englische Reste, keine kaputten Platzhalter |
| B-4 Ergebnis-Band | behoben bestätigt | Privates DNS erzwungen (dns.google, Gerät `hostname/dns.google`) → Quad9 → Apply (PIN): Band rot „Applied steps: 0 · not confirmed: 0 · failed: 1“, Satz „Stopped after the failure: the remaining steps did not run. The target reconciliation tries them again.“, Toast „Android did not accept the value – the previous value remains in effect.“, Wert zeigt wieder `dns.google`; #61 `SCHRITT FEHLER`, #62 „Maßnahmenwerte zurückgenommen (Auftrag nicht ausgeführt)“. FRP: Konto eintragen, Katalog „Protection after reset (FRP)“ an → „Applied steps: 0 · not confirmed: 0 · not supported on this device: 1“ (#65 `NICHT_UNTERSTUETZT`) |
| B-5 Autozeit | behoben bestätigt (mit Lücke C-1) | siehe unten |
| B-6 Echo eigener Änderungen | behoben bestätigt | `auto_time` aus, Kiosk STANDARD ein/aus (`mLockTaskModeState` LOCKED → NONE), je Logcat `VigilRichtlinie … eigene Änderung, keine Zeile` für `no_config_date_time`, `persistentPreferredActivity`, `lockTask`, `no_safe_boot`; Protokoll: keine „Android meldet“-Zeile |
| B-8 große Schrift | behoben bestätigt | 2,0 + `wm density 560`: PIN-Sheet scrollt, „Cancel“ (y 657), „With recovery code“, „Verify“ vollständig erreichbar; Startseite: Werte unter den Beschriftungen, „23.10.2026, 21:23“ in einem Stück, „Open deviations“ nicht getrennt. 1,3 und 1,0: PIN-Sheet und Start in Ordnung |
| B-9 Werte-Seite | behoben bestätigt | Seite offen, `strong_auth_timeout` per Debug-Befehl an, dann 4 h → 24 h Apply: sofort `strongAuthUnlockTimeout=86400000` (dumpsys), #73/#74 „Einzeln strong_auth_timeout an“ |
| B-10 FRP entfernen | behoben bestätigt | Konto entfernen: **eine** PIN-Abfrage; #67 `BRAUCHT_FRISCHE_PIN` (Kopf), direkt danach #68/#69 AUSFUEHREN ohne zweiten Dialog |

### B-5 im Einzelnen
- `auto_time` an (#17/#18). Datumseinstellungen, Tipp auf „Set time automatically“: nach ≤ 1 s wieder `auto_time=1`; Logcat `VigilAutozeit: automatische Zeit aus, im Soll – Soll-Abgleich: abweichend=1`; Protokoll #19–#22: VORGANG ABGLEICH, SCHRITT GESETZT `auto_time`, REAKTION `SOLL_ABWEICHUNG: MELDEN – ausgeführt`; Benachrichtigung „Schutz weicht vom Soll ab“.
- 8 Taps im Abstand ~0,3 s: 4× aus → 4 Reparaturen (#23–#30), Endzustand 1, kein Dauerfeuer, keine Schleife. Burst `settings put … 0` 12× in 1,8 s: genau 1 Reparatur, danach Logcat „automatische Zeit aus – Abgleich lief eben erst“.
- Gegenprobe: `config_date_time` an, `auto_time` aus (#44/#45): `no_config_date_time` bleibt in `dumpsys device_policy` und im Effective-Set; kein „Android meldet“-Eintrag. `config_date_time` aus, `auto_time` nicht im Soll, 1→0 geschrieben: Wache greift nicht (Wert bleibt 0, kein Logeintrag).
- Katalog-Detail (en): „On Android 15 it stays usable: if you turn automatic time off, Vigil turns it back on immediately and reports the deviation. To lock the clock completely, use „Block date and time“.“; Herkunft „setAutoTimePolicy (API 36) or setAutoTimeEnabled (API 35)“.

### Hinweise aus Runde 2
| Hinweis | Ergebnis | Beleg |
|---|---|---|
| Falsche Vigil-PIN im Protokoll | bestätigt | #90 `SICHERHEIT „Vigil-PIN falsch (Fehlversuch 1)“`, ohne Eingabe/Länge; auch in r8test (#151) |
| Falscher Wiederherstellungscode | bestätigt | #91/#92 „Wiederherstellungscode falsch (Fehlversuch 2/3)“ (Code `AAAABBBB`/`CCCCDDDD`, kein echter Code verbraucht) |
| Sperre nach 5 Fehlversuchen | bestätigt | #93 „(Fehlversuch 4)“, #94 „(Fehlversuch 5, gesperrt für 30 s)“, UI „Locked for another 29 s“, Zähler nach richtiger PIN zurück |
| „Checking …“ | bestätigt | PIN ändern › „Forgot PIN“: Knopf „Checking …“ und Satz „The code is being checked. This can take a few seconds.“; in der Bestätigungsmaske „Verifying …“. Dauer 15–25 s am Emulator |
| „Forgot PIN?“ nur im ersten Schritt | bestätigt | „Enter old PIN“: Link da; „Enter new PIN“: Link weg |
| „General“/„Allgemein“ | bestätigt | Einstellungen en „General“, de „Allgemein“ |

### Sprachrunde (B-3/B-7)
- **Englisch** (System und App-Sprache en): Seiten Start, Schutz, Katalog (+ Detail `auto_time`), Wächter-Liste, Wächter-Details von 13 Wächtern (Displaysperre, Boot-Integrität, USB-Debugging, Standard-Apps, Kennungen, Rechte ungenutzter Apps, Sicherheitsprotokoll, Zero Trust, Tracker, Biometrie, Soll-Abgleich, Berechtigungen u. a.), Meldungen + Meldungsdetail (2), Reaktionen, Automatik, Kiosk, Einstellungen, PIN ändern, Werte, FRP, Sperrbildschirm-Anzeige, Prüfen, Apps (System/Dritt), Eingabe, Update, Leihnutzer, Protokoll, Export, Netzverkehr, Entsperr-Chronik, Wochenbericht, Info (nur in r8test geöffnet). Ergebnis: Boot-Integrität „Boot integrity not attestable (chain not attested, certificates valid)“, Ereignislisten und Wochenbericht („Boot comparison (state): after restart: 11 steps, 0 of them failed“), „Advanced Protection (Android 16) – not available (Android 15)“, Update-Ergebnis „Self-update installed: now version …“ und FRP-Seite („“Protection after reset (FRP)” is not in target yet“) sind übersetzt. Bewusst deutsch (nicht gewertet): Seite Protokoll (Liste/Detail, z. B. „App · gesetzt · …“, „braucht PIN“), Vorgangs-/Schrittzeilen. Die Seiten Sicherheitsprotokoll, Netzverkehr, Entsperr-Chronik und Export zeigten keine Reste.
- **Restdeutsch** siehe C-2…C-5.
- **Deutsch**: 31 Seiten inkl. Reaktions-, Werte-, PIN-Dialog, Meldungs- und Wächterdetail, Lockerung: 0 englische Reste (Stoppwort- und Ressourcenvergleich), kein `%1$s`, `{0}`, `${…}`, `null`. Nur Eigennamen wie „Offline-Gerätesperre (Offline Device Lock)“.
- Nicht mit Oberfläche prüfbar: Auswege (E-38/E-45) und Grundlinie „Rechte ungenutzter Apps“ im Ausfallfall – dafür müsste der Protokollschlüssel gelöscht werden (zerstörerisch, `schluessel_verlust_simulieren`); Ausfall-Grund Boot-Integrität (Failure-Zeile) dagegen geprüft.

## Regression Kernwege
| Punkt | Ergebnis | Beleg |
|---|---|---|
| Start/Lage | grün | Startseite „Failure – a watchdog failed“ (Boot-Integrität am Emulator, erwartet), Stufe Fortress, Protokoll „intact“ |
| Soll-Abgleich | grün | `abgleich`: 33 IDs, nur `auto_time` gesetzt; Restriktionen unverändert |
| Wächterlauf | grün | `lauf alle` (Ausfall nur Boot-Integrität, erwartet), in r8test „Check now“: Zeitstempel aktualisiert |
| Reaktion | grün | `OVERLAY_NEU`/`SOLL_ABWEICHUNG`: MELDEN – ausgeführt, Benachrichtigungen |
| E-112 Rechte zurückgeben (Testapp CAMERA) | grün | Wächter entzog CAMERA, UI „CAMERA: Reset (with PIN)“ → #110 BRAUCHT_FRISCHE_PIN, #111/#112 „Rechte zurückgeben [CAMERA]“, `POLICY_FIXED` weg; nach `pm grant` und erneutem Wächterlauf keine erneute Entziehung |
| Diebstahl-Sperre-Zyklus (N-1) | grün | mit Test-Sperr-PIN (`locksettings`), Display aus: 8 Restriktionen (`no_airplane_mode`, `no_change_wifi_state`, `no_config_bluetooth/location/mobile_networks/tethering/wifi`, `no_unmute_microphone`), nach Entsperren 0 Differenz; Logcat „eigene Änderung, keine Zeile“ ×33, 0 „Android meldet“. Kamera-Policy 3 Zyklen an/aus: 0 fremde Zeilen |
| Netzverkehr | Seite geöffnet, keine Fehler | Inhalt unverändert; kein Verkehrstest über die Netzwege (kein Anlass) |
| Export + `tools/protokoll-pruefen.sh` | grün (UNBELEGT erwartet) | Debug: 131 Zeilen, Kopf n=131; r8test per SAF „Export log now“: `vigil-export-20261024-0537.zip`, 149 Zeilen, Kopf stimmt; Ausgabe jeweils „UNBELEGT … Wurzel nicht gepinnt, Attestierung nicht in Hardware (Stufe Software)“ (Exit 5, Emulator) – Kette und Signaturen über die neuen SICHERHEIT-Zeilen intakt |
| Neustart mit Boot-Abgleich | grün | Debug (#134–#143) und r8test (#153–#162): „nach Neustart: 11 Schritte, davon 0 gescheitert“, DeviceOwner und Restriktionen unverändert, Selbsttest bestanden |
| Update vc 25 → 26 | grün | siehe Umgebung |

## r8test (vc 26, über Debug installiert, DeviceOwner blieb)
- Kernseiten (Start, Schutz, Wächter, Meldungen, Einstellungen, Werte, Prüfen, Update, Wächter-Details Standard-Apps, Boot, Kennungen, Sicherheitsprotokoll, Info): Kernübersetzung funktioniert unter R8 identisch zur Debug-APK (gleiche Reste wie C-2, C-3, C-5), keine Seite mit rohem Enum oder Platzhalter.
- PIN: falsche PIN „Wrong PIN (failed attempts: 1)“, #151 Zeile SICHERHEIT; richtige PIN „Verification provided“. Wächterlauf (Check now), Export per SAF, Neustart mit Boot-Abgleich: siehe oben.
- Kein FATAL, kein ANR, keine Ausnahme aus `de.ble1st.vigil` im Logcat (vor und nach dem Neustart).

## Neue Befunde
- **C-1 (niedrig, Wirkung):** Die Autozeitwache verwirft einen gedrosselten Auslöser ohne Nachlauf. Reproduktion: `auto_time` im Soll; „aus“ → nach ≤ 1 s Reparatur → innerhalb ~1 s wieder „aus“ (Schalter zweimal schnell, oder `settings put global auto_time 0; sleep 0.4; … 1; sleep 0.1; … 0`). Erwartet: spätestens kurz danach wieder `auto_time=1`. Tatsächlich: Logcat `VigilAutozeit: automatische Zeit aus – Abgleich lief eben erst`, Endzustand `auto_time=0` bleibt (zweimal reproduziert, 20 s Beobachtung); erst der nächste Auslöser (nächstes Ausschalten, Abgleich, 6-h-Lauf) stellt es her. Wirkung gering (Nutzer müsste in der Sekunde nach der Reparatur erneut ausschalten), aber das Ziel „sofort wieder an“ gilt dann nicht.
- **C-2 (niedrig, Sprache):** Grundlinien in englischer Oberfläche: Standard-Apps zeigt Rollen deutsch („Assistent=com.google…“, „Startbildschirm=…“, „Telefon=…“; „Browser=“/„SMS=“ identisch), Kennungen die rohen Schlüssel (`bluetooth_name`, `private_dns_mode` …) und Hashwerte. Im CHANGELOG als angeschlossen genannt (`Grundlinientexte`).
- **C-3 (niedrig, Sprache):** Wächter-Detail „Security log“ › „Recent events and states“: Zeile „Sicherheitsprotokoll: ADB-Shell genutzt (erster Zugriff seit dem Gerätestart)“ bleibt deutsch, derselbe Eintrag im Wochenbericht ist übersetzt („Security log: ADB shell used (first access since device start)“).
- **C-4 (niedrig, Sprache):** Meldungsdetail (en) „Detail data“: Werte/Schlüssel roh: „type: UNERWARTETER_NEUSTART“, „type: SOLL_ABWEICHUNG“, „reparatur: repaired“ (Schlüssel `reparatur` deutsch). Titel, „What happened“/„What to do“ sind übersetzt.
- **C-5 (niedrig, Sprache, nur Test-Builds):** Info (en) „Build type: r8test (R8-Prüfbau, debug-signiert – nie verteilen)“ deutsch. Debug-APK Info-Seite nicht separat geöffnet.
- Hinweise (keine Befunde): `adb reboot` (geordnet) wird als „Neustart BOOT_COUNT 8 → 9: unerwartet (kein Herunterfahren gesehen)“ mit Meldung „Unexpected restart“ gewertet (Emulator, beide APKs); die Werte-Seite zeigt nach einem extern ausgeschalteten Soll noch „Policy on“, bis sie neu geöffnet wird (Anzeige, B-9-Klasse, Wert wird korrekt gesetzt); „Check code“-Dauer 15–25 s.

## Nicht prüfbar / nicht getestet
- **Update-Probe (vc 27)**: nicht installiert. Grund: vc 27 > 26 von Debug und r8test; ein Zurück auf r8test (Vorgabe „r8test installiert lassen“) wäre nur per Deinstallation möglich, die verboten ist. Der Update-Pfad ist durch vc 25 → 26 (Debug über r8test) und Debug → r8test (gleiche vc, gleiche Signatur) belegt; „Choose APK“ nicht übertragbar (FUSE, Runde 2).
- USB-Hardware-Schalter und ADB-Sperre (kein Rückweg), TalkBack, FRP-Wirkung am Gerät (Emulator ohne FRP), echte Quad9-Erreichbarkeit (Fehlschlag war gewollt), Auswege E-38/E-45 per Oberfläche.
- Info-Seite der Debug-APK nicht geöffnet; Netzverkehr nur Seitenaufruf.

## Aufräumen
Test-App deinstalliert; Test-Sperr-PIN per `locksettings clear` entfernt (`get-disabled` true); Maßnahmenwerte wieder 4 h, `dns.quad9.net`; `strong_auth_timeout`, `private_dns_enforced`, `frp_policy` wieder aus, FRP-Konto entfernt; `camera_dpm` (war im Soll an) wieder an; `auto_time` nicht im Soll, Gerätewert 1; `font_scale 1.0`, `wm density reset` (420), Nachtmodus unverändert „no“, App-Sprache auf System; Kiosk aus; temporäre Dateien in `/data/local/tmp` entfernt; PIN 4829173 (unverändert), 4 Wiederherstellungscodes (keiner verbraucht); r8test 1.0.4 (vc 26) installiert, DeviceOwner; `config.ini` aus der Sicherung zurück (`hw.cpu.ncore = 2`, `hw.ramSize = 2048M`); Emulator gestoppt. Verbleibend: die per SAF erzeugte Export-Datei `Download/vigil-export-20261024-0537.zip` (am Emulator nicht löschbar, „Operation not permitted“), das Protokoll hat die Zeilen #1–#164+ (kein „Delete log“).

## Root-Befehle (`su 0`, nur lesend)
`su 0 cat /data/user/0/de.ble1st.vigil/files/protokoll/protokoll.jsonl` (viele Male über `plog.sh`), `su 0 ls /data/user/0/de.ble1st.vigil/files/`, `su 0 ls -R …/files/zustand …/files/waechter`, `su 0 cat …/files/zustand/apps.json` (mehrfach über `apps.sh`), ein fehlgeschlagenes `su 0 cat …/files/apps.json` (falscher Pfad). Keine Schreib-, Lösch- oder Ersetz-Zugriffe, kein `pm clear`. `run-as` und `adb exec-out cat` auf die Debug-Exportdatei (kein Root).

## Umsetzung in 1.0.5 (24.10.2026, vc 27) – Prüfanweisungen für den Nachtest

Details und Begründungen: `CHANGELOG.md` „1.0.5“. Debug-APK 1.0.5 (vc 27) über 1.0.4 installieren (Device Owner
bleibt; das ist zugleich der Update-Test vc 26 → 27), r8test 1.0.5 (vc 27) danach über Debug. Die Update-Probe
1.0.5-probe (vc 28) **vor** dem Zurück auf r8test prüfen (Debug vc 27 → Probe vc 28 per `adb install -r`, dann per
`install -r -d` zurück auf Debug bzw. r8test vc 27 – nur zurückstufen, nie deinstallieren). App-Sprache je nach Punkt
`en` (`cmd locale set-app-locales de.ble1st.vigil --locales en`), deutsche Gegenprobe mit `--locales de`.

| Befund | Prüfung | Erwartet |
|---|---|---|
| C-1 | `auto_time` im Soll (Katalog „Enforce automatic time“). `settings put global auto_time 0; sleep 0.4; settings put global auto_time 1; sleep 0.1; settings put global auto_time 0`, dann 20 s beobachten (`settings get global auto_time` je Sekunde). Danach Schalter in den Datumseinstellungen zweimal schnell aus. Burst `settings put global auto_time 0` 12× in 1,8 s | jeweils binnen ~1–2 s wieder `auto_time=1` und bleibt 1; Logcat `VigilAutozeit … Abgleich lief eben erst, Nachlauf in n ms`, dann `Nachlauf: automatische Zeit aus, im Soll – Soll-Abgleich: abweichend=1`; je Sekunde höchstens ein Abgleich (Protokoll: SCHRITT GESETZT `auto_time`), kein Dauerfeuer. Gegenprobe `auto_time` nicht im Soll, 1→0: Wert bleibt 0, kein Nachlauf |
| C-2 | en: Wächter › Default apps, › Identifiers (Grundlinie); de: dieselben Seiten | Standard-Apps: unter dem App-Namen „Assistant: com.google…“, „Home screen: …“, „Phone: …“ (de „Assistent: …“, „Startbildschirm: …“, „Telefon: …“), kein `Assistent=`; Kennungen: Zeilen „Device name“, „Bluetooth name“, „Private DNS“, „Private DNS provider“, „Captive portal check“ mit Wert darunter („„225b…““, „not set“, „automatic“, „none“, „on“), kein `bluetooth_name`/`private_dns_mode` |
| C-3 | en: Wächter › Security log › „Recent events and states“ (nach Neustart bzw. erstem `adb shell`), dazu Meldungen-Liste | „Security log: ADB shell used (first access since device start)“, wie im Wochenbericht; de unverändert „Sicherheitsprotokoll: ADB-Shell genutzt …“; Kennungs-Ereignis „Identifier changed: Bluetooth name“ (nicht „Bluetooth-Name“) |
| C-4 | en: Meldungsdetail eines unerwarteten Neustarts und einer Soll-Abweichung (z. B. aus C-1); de: dasselbe | „Detail data“: „Type: Unexpected restart“ bzw. „Type: Policy deviates from target“, „Source: …“, „Time: …“, „Policies: auto_time“, „Repair: …“; kein `UNERWARTETER_NEUSTART`, `SOLL_ABWEICHUNG`, `reparatur`; de „Art: Unerwarteter Neustart“, „Richtlinien: …“, „Reparatur: …“ |
| C-5 | en: Info in r8test, Debug und Update-Probe; de: Info in r8test | r8test „Build type: r8test (R8 test build, debug-signed – never distribute)“, Probe „updateProbe (update probe, debug-signed – never distribute)“, Debug „debug“; de „r8test (R8-Prüfbau, debug-signiert – nie verteilen)“ |
| Hinweis a | `adb shell svc power reboot` (geordnet), danach `adb reboot` | nach `svc power reboot`: Zustandszeile „Neustart BOOT_COUNT n → n+1: sauber heruntergefahren“, kein `UNERWARTETER_NEUSTART`; nach `adb reboot` weiter „unerwartet (kein Herunterfahren gesehen)“ als HINWEIS (bewusst, CHANGELOG 1.0.5) |
| Hinweis b | Info › „Revision (commit)“ aller drei APKs, im Repo `git log -1 --format='%h %t %p'` | APKs aus dem Pflichtlauf des Commit-Hooks zeigen `<Vorgänger>+baum:<Baum>`; `<Baum>` = die ersten 10 Stellen von `%t` des 1.0.5-Commits, `<Vorgänger>` = `%p`; kein `-dirty` |
| Regression | Kernwege wie oben (Soll-Abgleich, Wächterlauf, Export + `tools/protokoll-pruefen.sh`, Neustart mit Boot-Abgleich), Sprachrunde en/de | unverändert grün; Seite Protokoll bleibt bewusst der deutsche Beleg |


## Nachtest 2 (1.0.5)

Umfang: Nachtest der Fixes aus `CHANGELOG.md` „1.0.5“ (C-1…C-5, Hinweise a/b) nach den Prüfanweisungen oben, dazu Regression B-1…B-10 (Stichproben) und Kernwege, englische und deutsche Vollrunde. Kein Code geändert, kein Gradle-Build, kein Commit. Ergebnis: **C-1…C-5 und beide Hinweise behoben bestätigt (Hinweis a mit einer Einschränkung), kein Absturz, 3 neue niedrige Befunde (D-1…D-3).**

### Umgebung
- AVD `vigil-api35-frisch` (API 35), `emulator-5556`, 4 Kerne/6144 MB per `config.ini` (vorher gesichert, am Ende zurück auf `hw.cpu.ncore = 2`, `hw.ramSize = 2048M`); vorher kein anderer Emulator, kein Gradle. Device Owner, Stufe FESTUNG, PIN 4829173.
- Reihenfolge: r8test 1.0.4 (vc 26) → Debug 1.0.5 (vc 27, `install -r`) → alle Debug-Prüfungen → r8test 1.0.5 (vc 27, `install -r`) → Update-Probe (vc 28) → zurück auf r8test vc 27 mit `install -r -d` (**klappte**, Vigil nie deinstalliert).
- Update-Test vc 26 → 27 (Debug über r8test): `dpm list-owners` vorher/nachher gleich (DeviceOwner), Nutzer-Restriktionen vorher/nachher identisch, Boot-Abgleich #178 „nach App-Update: 11 Schritte, davon 0 gescheitert“. Gleiches bei Debug → r8test (#272), r8test → Probe vc 28 (#318) und Probe → r8test mit `-d` (#323); dumpsys `device_policy` vor/nach der Runde ohne Unterschied.

| APK | SHA-256 (vorher geprüft, = Auftrag) |
|---|---|
| app-debug.apk (1.0.5, vc 27) | ee9a249db034f857a4a2ee0021923c8be0a6f24039600c647e4a975d753a7959 |
| app-r8test.apk (1.0.5, vc 27) | e01df7c1d2e76f15587938b66ff3cb806695d9f51688a0711e2154b4358a775d |
| app-updateProbe.apk (1.0.5-probe, vc 28) | 22267fb0944798c02078a277de8d7c1f70e50539a4bea2f000590b5a123279bc |
| testapk-debug.apk | 583ce6d36664c7ee1856e235b2404068c274ac9a74a6acf5a56d96fd1fa5d49f |

### Ergebnis je Befund
| Befund | Ergebnis | Beleg |
|---|---|---|
| C-1 Autozeit-Nachlauf | **behoben bestätigt** | `auto_time` im Soll (Katalog, #180/#181). Muster „aus, 0,4 s, an, 0,1 s, aus“ dreimal (Debug zweimal, r8test): jeweils `auto_time` nach ≤ 0,5 s wieder 1 und bleibt 1 über 12 s Beobachtung; Logcat `VigilAutozeit: … Abgleich lief eben erst, Nachlauf in 454 ms` → `Nachlauf: automatische Zeit aus, im Soll – Soll-Abgleich: abweichend=1`. Burst (12× `settings put … 0` in ~2–3 s): Endwert 1, 3 Abgleiche in 2 s (je ≤ 1 pro Sekunde, `Nachlauf in 828 ms`, `Nachlauf steht schon aus` bei weiteren Auslösern), kein Dauerfeuer, keine Schleife. Schalter in den Datumseinstellungen 4× und 8× schnell getippt: Endwert 1, 2 bzw. 2 Reparaturen (#202–#205). Gegenprobe Richtlinie aus (#209/#210): 1→0 (+ 0,4 s + 1 + 0,1 s + 0) bleibt 0, kein Logcat-Eintrag, keine Protokollzeile, kein Nachlauf. r8test: Muster doppel/burst/doppel Endwert 1 (Logcat in R8 nicht sichtbar, Wirkung belegt, 7 Reparaturschritte im Protokoll) |
| C-2 Grundlinien (Standard-Apps, Kennungen) | **behoben bestätigt** | en: Standard-Apps „Assistant: com.google…“, „Browser: …“, „SMS: …“, „Home screen: …“, „Phone: …“ unter dem App-Namen; Kennungen „Bluetooth name“, „Captive portal check“ (not set), „Device name“, „Private DNS“ (automatic), „Private DNS provider“ (none) mit Wert darunter („„225b52700344060b“"); kein `bluetooth_name`/`Assistent=`. de: „Assistent:/Startbildschirm:/Telefon:“, „Bluetooth-Name“, „Captive-Portal-Prüfung“ (nicht gesetzt), „Gerätename“, „Privates DNS“ (automatisch), „Privates-DNS-Anbieter“ (keiner). Debug und r8test identisch |
| C-3 Sicherheitsprotokoll-Ereignis | **behoben bestätigt** | en: Wächter-Detail Security log „Security log: ADB shell used (first access since device start)“ (#179, #233 …) und „Security log: Screen lock removed (complexity 0)“ (r8test); de „Sicherheitsprotokoll: ADB-Shell genutzt (…)“. Kennungs-Ereignis: `device_name` geändert → en „Identifier changed: Device name“, de „Kennung geändert: Gerätename“ (#211/#212; „Bluetooth name“ selbst nicht auslösbar: `settings put secure bluetooth_name` wird von der Kennungswache nicht als Änderung erkannt, der Name wird also vermutlich über den Adapter gelesen – Klasse „Kern-Name im Titel“ trotzdem belegt, ebenso „Private DNS provider“) |
| C-4 Meldungsdetail | **behoben bestätigt** | en „Detail data“: „Type: Policy deviates from target“, „Source: Target comparison“, „Time: …“, „Policies: auto_time“, „Repair: repaired“; „Type: Unexpected restart“, „Source: Boot trace“, „Time“, „Text“. de: „Art: Unerwarteter Neustart“, „Quelle: Boot-Spur“, „Zeit“, „Text“. Kein `UNERWARTETER_NEUSTART`, `SOLL_ABWEICHUNG`, `reparatur`. Debug und r8test (Soll-Abweichung) |
| C-5 Info Build-Typ | **behoben bestätigt** | Debug en „Build type: debug“; r8test en „r8test (R8 test build, debug-signed – never distribute)“, de „r8test (R8-Prüfbau, debug-signiert – nie verteilen)“; Probe en „updateProbe (update probe, debug-signed – never distribute)“ |
| Hinweis a `svc power reboot` / `adb reboot` | **bestätigt, mit Einschränkung** | `svc power reboot` (Debug #214 und r8test #294): „Neustart BOOT_COUNT 11 → 12 / 13 → 14: sauber heruntergefahren“, kein `UNERWARTETER_NEUSTART`, keine Reaktion/Meldung. `adb reboot` (#223): „unerwartet (kein Herunterfahren gesehen)“. **Einschränkung:** hier trug die Meldung Stufe WARNUNG („10-mal in 24 Stunden“, Schwelle > 3 in 24 h, durch die vielen Testneustarts) und löste eine Benachrichtigung aus; der Fall „HINWEIS ohne Benachrichtigung“ ist am selben Tag nicht prüfbar (Zähler 24 h) |
| Hinweis b Revision | **bestätigt** | Debug, r8test und Probe: `752f26a56c+baum:36111b8c23`, kein „-dirty“; `git log -1 --format='%h %t %p'` = `dccc927 36111b8 752f26a` (Baum 36111b8c23…, Vorgänger 752f26a) |

### Sprachrunde
- **Englisch (Debug, System und App-Sprache en)**: 36 Seiten: Start, Schutz, Katalog, Wächter-Liste, Meldungen, Reaktionen, Automatik, Kiosk, Einstellungen, PIN ändern, Werte, FRP, Anzeige, Prüfen, Apps, Eingabe, Info, Update, Leihnutzer, 13 Wächter-Details (Displaysperre, Boot-Integrität, USB-Debugging, Standard-Apps, Kennungen, Rechte ungenutzter Apps, Sicherheitsprotokoll, Zero Trust, Tracker, Biometrie, Soll-Abgleich, Berechtigungen), Lockerung (`auto_time`), Wochenbericht, Protokoll, Sicherheitsprotokoll, Export, Netzverkehr, Entsperr-Chronik, Meldungsdetail (Soll-Abweichung, unerwarteter Neustart). Stoppwort-/Umlaut-/Enum-/Platzhalter-Suche: keine deutschen Reste, keine Enum-Namen, keine `%1$s`/`{0}`/`null`; die zwei Treffer der Wortsuche sind englische Sätze. Ausnahmen siehe D-1…D-3. r8test (13 Seiten, darunter Wächter-Details Standard-Apps, Boot, Kennungen, Sicherheitsprotokoll, Info): identisch.
- **Deutsch**: 31 Seiten plus Wächter-Details (Standard-Apps, Kennungen, Sicherheitsprotokoll) und Protokoll-Unterseiten: 0 englische Reste (Ressourcenvergleich, `deanalyse.py`), keine kaputten Platzhalter. Eigennamen („Phone“, „Messages“, „Pixel Launcher“ = App-Namen) bleiben.
- **Bewusst deutsch (nur aufgelistet, nicht gewertet)**: Seite Protokoll (Liste/Detail, z. B. „App · gesetzt · Enforce automatic time aus“, „Abgleich · nichts zu tun · …“, „SOLL_ABWEICHUNG: MELDEN – ausgeführt“, Zeilentexte aus dem Protokoll, „Sicherheitsprotokoll: ADB-Shell genutzt … (Hinweis)“), Vorgangs-/Schrittzeilen; Wochenbericht-Zeilen sind übersetzt.

### Regression (B-1…B-10 Stichproben und Kernwege)
| Punkt | Ergebnis | Beleg |
|---|---|---|
| B-4 Ergebnis-Band | grün | Policy-Werte: Anbieter Mullvad → Apply (PIN) am Emulator ohne Erreichbarkeit: Band „Applied steps: 0 · not confirmed: 0 · failed: 1“, „Stopped after the failure: …“, „Android did not accept the value – the previous value remains in effect.“, Wert bleibt `dns.quad9.net`; #257 `SCHRITT FEHLER`, #258 „Maßnahmenwerte zurückgenommen (Auftrag nicht ausgeführt)“ |
| B-5 Autozeit | grün | siehe C-1; Gegenprobe ohne Soll bleibt aus |
| B-8 große Schrift | grün | `font_scale 2.0` + `wm density 560`: Start lesbar, Werte unter Beschriftungen, `ovl.py` 0 auffällig; PIN-Sheet: „Cancel“ (y 590 nach Scrollen), „With recovery code“, „Verify“ erreichbar |
| B-10 FRP | teilweise prüfbar | FRP-Konto eintragen (1 PIN, #264 `frp_policy` Maßnahmenwerte) und entfernen (1 PIN, #265); die Kombination „Policy `frp_policy` im Soll“ nicht gefahren (am Emulator `NICHT_UNTERSTUETZT`) |
| Soll-Abgleich | grün | `abgleich` 32 IDs, keine Schritte, Restriktionen = Ausgangszustand |
| Wächterlauf | grün | `lauf alle`: 24 Wächter ohne Ausfall, nur BOOT_INTEGRITAET Ausfall (Emulator, erwartet); r8test „Check now“ aktualisiert Zeitstempel (08:32 → 08:35) |
| Reaktion | grün | `SOLL_ABWEICHUNG`/`UNERWARTETER_NEUSTART`/`APP_AUFFAELLIG`: MELDEN – ausgeführt |
| E-112 (Testapp CAMERA) | grün | Wächter entzog CAMERA (#240–#242, `POLICY_FIXED`); UI „CAMERA: Reset (with PIN)“ → #245 `BRAUCHT_FRISCHE_PIN`, #246/#247 „Rechte zurückgeben [CAMERA]“, `POLICY_FIXED` weg; nach `pm grant` und `lauf alle` keine erneute Entziehung |
| Diebstahl-Sperre-Zyklus | grün | Test-Sperr-PIN, Display aus: 8 Restriktionen (`no_airplane_mode`, `no_change_wifi_state`, `no_config_bluetooth/location/mobile_networks/tethering/wifi`, `no_unmute_microphone`), nach Entsperren 0 Differenz; Logcat „eigene Änderung, keine Zeile“ ×8, 0 „Android meldet“; im Protokoll nur #248 „Displaysperre eingerichtet“ und die Reaktion #249/#250 beim Entfernen (erwartet) |
| Export + `tools/protokoll-pruefen.sh` | grün (UNBELEGT erwartet) | Debug `export_debug`: 266 Zeilen, Kopf n=266; r8test per SAF „Export log now“ (`vigil-export-20261024-0833.zip`, #303 Zeile): 302 Zeilen, Kopf n=302; jeweils „UNBELEGT … Wurzel nicht gepinnt, Attestierung nicht in Hardware“ (Exit 5, Emulator) |
| Neustart mit Boot-Abgleich | grün | Debug #221, r8test #301: „nach Neustart: 11 Schritte, davon 0 gescheitert“, DeviceOwner und Restriktionen unverändert, Selbsttest bestanden |
| PIN falsch → SICHERHEIT | grün | #266 (Debug), #304 (r8test): `SICHERHEIT „Vigil-PIN falsch (Fehlversuch 1)“`; richtige PIN: „Verification provided“, Zähler zurück |
| Update-Probe vc 28 | grün | `install -r` ohne Deinstallation, DeviceOwner und Restriktionen unverändert, Boot-Abgleich „nach App-Update … 0 gescheitert“, Info „1.0.5-probe (28)“ und Build-Typ „updateProbe (update probe, debug-signed – never distribute)“; Rückweg auf r8test vc 27 mit `install -r -d` erfolgreich |
| Logcat | grün | kein FATAL, kein ANR, keine Ausnahme aus `de.ble1st.vigil` (nach jedem Installationsschritt und am Ende geprüft; `AndroidRuntime`-Zeilen nur vom uiautomator des Tests) |

### Neue Befunde
- **D-1 (niedrig, Sprache):** Benachrichtigungen sind in englischer Oberfläche deutsch. Reproduktion: App-Sprache `en` (System en-US), `auto_time` im Soll, `settings put global auto_time 0`, `dumpsys notification --noredact`. Erwartet: englischer Titel/Text („Protection deviates from target“ …). Tatsächlich: `android.title=Schutz weicht vom Soll ab`, `android.text=Richtlinien waren nicht wie eingestellt – repariert.`; ebenso `Unerwarteter Neustart` samt Text („… – 10-mal in 24 Stunden“) nach `adb reboot`. Das Meldungsdetail derselben Meldung ist englisch. (Schon in Nachtest 1 deutsch zitiert, dort nicht als Befund geführt.)
- **D-2 (niedrig, Sprache):** Seite „Security log“/„Sicherheitsprotokoll“ zeigt je Eintrag den rohen Ereignis-Tag: „24.10.2026 07:14:51 · ADB_SHELL_CMD“ (en und de, Titel „ADB shell command run“ / „ADB-Shell-Befehl ausgeführt“ sind übersetzt). Erwartet: kein Enum-/Tag-Name oder bewusst als technische Kennung gekennzeichnet. Beleg: `en/33-Security_Log.txt`, 32 Zeilen mit `ADB_SHELL_CMD`.
- **D-3 (sehr niedrig, Sprache):** Info › „Keystore level“/„Keystore-Stufe“ zeigt den rohen Enum-Namen `SOFTWARE` (en und de; die Nachbarzeile „Key attestation: not attestable (software only …)“ ist übersetzt). Erwartet: „Software“.
- Beobachtungen ohne Befund-Status: (1) Nach jedem Start setzt der Soll-Abgleich `accessibility_ime_allowlist` und `dhcp_hostname` erneut („kurz nach dem Start „aus“ gelesen … ohne Meldung nachgezogen“, #172–#175, #215–#218, #226–#229, #295–#298) – dokumentiertes Verhalten, aber 2 Schreibzugriffe je Boot. (2) Der Nachlauf nach einem schnellen UI-Doppeltipp hinterlässt gelegentlich eine Zeile „Abgleich … nichts zu tun“ (#206/#207), wenn der Wert beim Nachlauf schon wieder 1 ist – harmlos. (3) Die Seite Protokoll trennt „Enforce automatic time aus“ (englischer Katalogname) von deutschem Zeilentext – bewusst deutsch.

### Nicht prüfbar / nicht getestet
- Hinweis a, Fall „HINWEIS ohne Benachrichtigung“ (weniger als 4 unerwartete Neustarts in 24 h): der 24-h-Zähler stand durch die Testneustarts (und die Vorrunden) bei 9–10, daher immer WARNUNG.
- B-10 mit `frp_policy` im Soll (Emulator ohne FRP, `NICHT_UNTERSTUETZT`); B-1, B-2, B-3, B-6, B-7, B-9 nur über die Sprach-/Kernrunde berührt, nicht einzeln wiederholt.
- Kennungs-Ereignis „Bluetooth name“ (siehe C-3), USB-Hardware-Schalter und ADB-Sperre (bewusst nicht ausgelöst), TalkBack, Auswege E-38/E-45.
- Die Debug-Befehle fehlen in r8test; C-1-Logcat dort nicht sichtbar (R8 entfernt Log), Wirkung über den Wert und das Protokoll belegt.

### Aufräumen
Test-App `de.ble1st.vigil.testapp` deinstalliert; Test-Sperr-PIN per `locksettings clear --old` entfernt (`get-disabled` true); `auto_time` nicht im Soll, Gerätewert 1; `private_dns_enforced` aus (Modus `opportunistic`), FRP-Konto entfernt (0 registriert); `font_scale 1.0`, `wm density` 420; App-Sprache auf System (`[]`); Maßnahmenwerte unverändert (Anbieter Quad9); `/data/local/tmp/u.xml` entfernt; PIN 4829173 unverändert, 4 Wiederherstellungscodes (keiner verbraucht); **r8test 1.0.5 (vc 27) installiert**, DeviceOwner, Restriktionen = Ausgangszustand; `config.ini` aus der Sicherung zurück (`hw.cpu.ncore = 2`, `hw.ramSize = 2048M`); Emulator gestoppt. Verbleibend: die per SAF erzeugte Datei `Download/vigil-export-20261024-0833.zip` (am Emulator nicht löschbar), das Protokoll hat die Zeilen #1–#323+.

### Root-Befehle (`su 0`, nur lesend)
`su 0 id` (einmal, Rechteprüfung), `su 0 cat /data/user/0/de.ble1st.vigil/files/protokoll/protokoll.jsonl` (viele Male über `plog.sh`; einmal direkt mit `tail`/`grep` auf #211 und #224). Keine Schreib-, Lösch- oder Ersetz-Zugriffe, kein `pm clear`; `run-as`/`exec-out cat` auf die Debug-Exportdatei ohne Root.

### Umsetzung in 1.0.6 (24.10.2026, vc 28) – Prüfanweisungen für den Nachtest 3

Details und Begründungen: `CHANGELOG.md` „1.0.6“. Debug-APK 1.0.6 (vc 28) über r8test 1.0.5 (vc 27) installieren
(Device Owner bleibt; zugleich Update-Test vc 27 → 28), r8test 1.0.6 (vc 28) danach über Debug. Update-Probe
1.0.6-probe (vc 29) **vor** dem Zurück auf r8test prüfen (`adb install -r`, zurück mit `install -r -d` – nie
deinstallieren). App-Sprache `en` per `cmd locale set-app-locales de.ble1st.vigil --locales en`, deutsche Gegenprobe
mit `--locales de`; Benachrichtigungen mit `adb shell dumpsys notification --noredact` lesen (Felder `android.title`,
`android.text`, `android.bigText`, Aktionen). Der 24-h-Zähler der unerwarteten Neustarts steht noch hoch – `adb
reboot` ergibt weiter WARNUNG mit Benachrichtigung (gewollt, Schwelle > 3 in 24 h).

| Befund | Prüfung | Erwartet |
|---|---|---|
| D-1 Meldung | App-Sprache `en` (System en-US), `auto_time` im Soll, `settings put global auto_time 0`, dann `dumpsys notification --noredact`; danach `adb reboot` (geordnet nicht nötig) und nach dem Start erneut | `android.title=Protection deviates from target`, `android.text=Policies were not as set – repaired.`, `android.bigText` mit „What to do: …“ und „Detail: Policies: auto_time“; nach `adb reboot`: Titel „Unexpected restart“, Text endet „… – 10 times in 24 hours“ (Zahl je nach Zähler); kein „Schutz“, „Richtlinien“, „Was tun“, „Stunden“. Meldungsdetail derselben Meldung unverändert englisch |
| D-1 Kanäle und Sprachwechsel | Einstellungen › Apps › Vigil › Benachrichtigungen (en), danach `--locales de` setzen, Seite neu öffnen; gleicher Auslöser wie oben | en „Danger“, „Warnings“, „Report“ mit englischer Beschreibung; nach dem Wechsel auf `de` ohne Neustart „Gefahr“, „Warnungen“, „Bericht“; deutsche Benachrichtigung **wörtlich** wie bisher („Schutz weicht vom Soll ab“, „Richtlinien waren nicht wie eingestellt – repariert.“, „Was tun: …“, „Detail: Richtlinien auto_time“) |
| D-1 Mitteilung, Ausfall, Bericht (Stichproben, en) | Zero-Trust an, Test-App installieren (Mitteilung „Neue App pausiert“); Debug `export_debug`/Export-Erinnerung bzw. Wochenbericht auslösen; eine Ausfall-Benachrichtigung, falls eine auftritt (z. B. Boot-Integrität am Emulator) | „New app paused: <Name>“, Text „“<Name>” was newly installed and only starts after your approval (with PIN).“, Knopf „Approve“; Bericht „Weekly report“ bzw. „Export log“; Ausfall-Titel „Failure: <Wächtername englisch>“; Sperrbildschirm-Fassung „Vigil: Warning“ / „Unlock to see details.“ |
| D-2 | en und de: Wächter › Security log › Seite „Security log“, ein Eintrag „ADB shell command run“ antippen | Kurzzeile nur „24.10.2026 hh:mm:ss“ (ggf. „· before restart“), **kein** „· ADB_SHELL_CMD“; aufgeklappt „Android identifier: TAG_ADB_SHELL_CMD (210002)“ (de „Android-Kennung: …“), darunter die Daten wie bisher. Netzprotokoll (Experte, falls an): Art „DNS“/„Connection“ (de „Verbindung“) statt `dns`/`connect` |
| D-3 | en und de: Info › Keystore level; Export › Prüfen (Attestierung) | Emulator „Software“ (en und de), kein `SOFTWARE`; Gerät mit TEE: „TEE (trusted execution environment)“ / „TEE (vertrauenswürdige Ausführungsumgebung)“, StrongBox „StrongBox (security chip)“ / „StrongBox (Sicherheitschip)“; Satz „not attestable (software only …)“ unverändert |
| Regression | Kernwege wie in Nachtest 2 (Soll-Abgleich, Wächterlauf, Export + `tools/protokoll-pruefen.sh`, Neustart mit Boot-Abgleich), Sprachrunde en/de inkl. Meldungsliste/-detail | unverändert grün; Seite Protokoll bleibt bewusst der deutsche Beleg; Info „1.0.6 (28)“, Probe „1.0.6-probe (29)“, Revision „dccc927bc3+baum:<Baum>“ mit `<Baum>` = erste 10 Stellen von `git log -1 --format=%t` des 1.0.6-Commits, kein „-dirty“ |
