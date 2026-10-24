# Emulator-Nachtest Vigil 1.0.4 (vc 26) am 24.10.2026 – kein Absturz; B-1…B-10 und alle Hinweise aus Runde 2 behoben bestätigt; 5 neue niedrige Befunde (C-1…C-5, davon C-1 mit Wirkung, C-2…C-5 Restdeutsch in englischer Oberfläche); Update-Probe (vc 27) nicht prüfbar (kein Rückweg auf r8test)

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
