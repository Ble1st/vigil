# Vigil

Vigil – Device-Owner-Härtung für Android 15+, Neuentwurf mit Warden als Referenz.
Plan: `docs/PLAN-VIGIL-2026-10-07.md` (inkl. Entscheidungsstand 07.10.2026), Konzept: `docs/KONZEPT-VIGIL-2026-10-07.md`,
Stand: `docs/STAND.md`, Änderungen: `CHANGELOG.md`.

- Android 15+ (`minSdk 35`), `compileSdk`/`targetSdk 37`, Paket `de.ble1st.vigil`
- Reines Kotlin, Jetpack Compose (Material 3), Navigation Compose mit typsicheren Routen
- Gradle 9.8.1, AGP 9.4.1 (Kotlin eingebaut), Kotlin 2.4.21, Version Catalog `gradle/libs.versions.toml`

## Neu in 1.1.16 (Sicherheitsaudit 11.11.2026)

Details und Begründungen in `CHANGELOG.md` (SA-01…SA-15), Emulatortest `docs/GERAETETEST-EMULATOR-2026-11-11.md`.

- Kiosk: Drehen, Tastatur ein/aus oder Automodus beenden den Kiosk nicht mehr – die Bremse gegen Startschleifen zählt
  nur frische Starts (SA-01). Eine angetippte Vigil-Mitteilung öffnet im Kiosk nicht mehr die ganze App (SA-04). Mit
  Trio und ohne Wiederherstellungscodes startet der Kiosk nicht (SA-12).
- PC-Prüfer `tools/protokoll-pruefen.sh`: INTAKT nur noch mit belegter Echtheit – ohne `schluessel.json` UNBELEGT,
  fehlendes Manifest bzw. Gemisch aus `sig`/`mac` BRUCH (SA-02); die Attestierung muss Vigil nennen (Paket und
  Release-Zertifikat), im Gerät erzeugt, ohne verlängerte Kette; neu `--geraeteschluessel <ID>` mit der Schlüssel-ID
  von der Seite „Export“ (SA-03).
- Protokoll: der Vermerk „Protokoll gelöscht“ übersteht Kürzungen (SA-06); „Protokoll löschen“ entfernt auch
  Temp-Reste (SA-14).
- PIN-Bremse: der Fehlversuch wird vor dem Rechnen gespeichert, sonst keine Prüfung (SA-09).
- Update/Export-Prüfung: die gewählte Datei wird außerhalb des Strangs mit Frist gelesen (SA-08); Rotationsregel wie
  dokumentiert (SA-10); liegen gebliebene Update-Sessions werden beim Start verworfen (SA-11).

## Neu in 1.1.10 (Befunde Emulator-Feature-Test 10)

- Kiosk: Android sperrt die Kiosk-Fläche jetzt schon in dem Moment, in dem sie startet – auch nach einem Neustart, wenn
  Android sie selbst als Startbildschirm öffnet. Bis 1.1.9 konnte eine in den ersten Sekunden geöffnete andere App
  (etwa die Einstellungen) die Fläche verdrängen, bevor sie gesperrt war, und blieb dann bis zu rund 20 Sekunden vorn.
  Eine kurze Wache holt die Fläche zurück, falls sie doch einmal nicht vorn ist, und lässt dabei die Notruf-Wahl, einen
  laufenden Anruf und den Sperrbildschirm immer in Ruhe.
- Kiosk: ist die Notruf-Wahl aus der Kiosk-Fläche geöffnet, holt Vigil die Fläche nicht mehr darüber (bis 1.1.9 konnte
  das beim Start der Hintergrundarbeit nach einem Neustart geschehen).
- Wachhund: nach einem Neustart wird der Prozessstart wieder in jedem Fall gezählt, auch bei ausgeschaltetem Kiosk.

## Neu in 1.1.9 (Befund Emulator-Feature-Test 9)

- Kiosk: nach einem Neustart mit aktivem Kiosk ist die Kiosk-Fläche sofort gesperrt. Bis 1.1.8 galt die Sperre in
  manchen Neustarts erst nach rund 20 Sekunden, weil die Fläche hinter der Start-Arbeit von Vigil wartete; in dieser
  Zeit ließen sich andere Apps öffnen. Liegt beim Entsperren eine andere App vorn, holt Vigil die Kiosk-Fläche sofort
  nach vorn.

## Neu in 1.1.8 (Befunde Emulator-Feature-Test 8 – Rückschritt aus 1.1.7 behoben)

- Kiosk: „Home“ im Kiosk führt wieder in die Kiosk-Fläche, die bedienbar bleibt. 1.1.7 hatte hier eine Endlosschleife
  eingeführt (der Startbildschirm-Alias schloss sich sofort, Android startete ihn sofort neu; nur ein Neustart half) –
  **1.1.7 nicht verwenden.** Die Kiosk-Fläche ist jetzt selbst der Startbildschirm, genau eine; sie schließt sich beim
  Beenden erst, wenn der Bildschirm-Lock aufgehoben und der Startbildschirm zurückgegeben ist.
- Kiosk: eine Bremse erkennt, wenn die Kiosk-Fläche in kurzer Folge immer wieder neu startet, beendet den Kiosk sicher
  und meldet es; der Wachhund zählt Prozessstarts früher.
- Kiosk: der Knopf „Notruf“ öffnet die Notruf-Wahl des Systems mit 112 (bis 1.1.7 fing Android den Start der
  Telefon-App im Kiosk ab: „Phone is not available right now“). Nur die Notruf-Wahl ist im Kiosk freigegeben, nicht die
  Telefon-App.

## Neu in 1.1.7 (Befund Emulator-Feature-Test 7)

- Kiosk beenden: Vigil hebt den Bildschirm-Lock zuerst wirklich auf und schließt die Kiosk-Fläche erst danach – nach
  „Home“ im Kiosk erscheint beim Beenden nicht mehr „App is not available“, und das Gerät bleibt nicht gesperrt. Gelingt
  das Aufheben nicht, bleibt die Kiosk-Fläche offen und Vigil meldet es.

## Neu in 1.1.6 (Befunde Emulator-Feature-Test 6)

- Genau eine Haupt-Activity: nach dem Antippen einer Mitteilung legt ein Start über das Launcher-Symbol keine weitere
  Vigil-Oberfläche mehr übereinander – Mitteilung, Launcher, Kachel und „Zuletzt verwendet“ öffnen dieselbe, ein
  Zurück von der Startseite verlässt die App.
- Seite „Protokoll“: das Detail einer Zeile nennt den Typ wie die Liste („Security“/„Sicherheit“ statt „SICHERHEIT“).

## Neu in 1.1.5 (Befund und Beobachtungen Emulator-Feature-Test 5)

- „Protokoll löschen“: der Löschvermerk nennt auch den letzten Export (Laufnummer, Kopf-Hash) – ein Export direkt vor
  dem Löschen gilt jetzt als „vollständig bis zur Löschung“; ältere Exporte bekommen eine ehrliche Zwischenstufe mit
  der Zahl der fehlenden Zeilen (am Gerät und mit `tools/protokoll-pruefen.sh --loeschvermerk`).
- Seite „Protokoll“: der Löschvermerk steht in der Liste ganz (Prüfwerte gekürzt), das Detail zeigt Sicherheitszeilen
  in der Sprache der Oberfläche, darunter das Original.
- Netzauswertung: DNS-over-TLS meldet auch in der Lernphase (etwa gleich nach „Protokoll löschen“).
- Mitteilungen: ein angetipptes Meldeziel hinterlässt höchstens „Startseite → Ziel“ – ein Zurück zur Startseite.

## Neu in 1.1.4 (Befund und Beobachtungen Emulator-Feature-Test 4)

- Startseite: beginnt bei jeder Rückkehr oben – ein Ausfall-Banner liegt nie mehr unbemerkt oberhalb des sichtbaren
  Bereichs (auch für Bildschirmleser); eine neue Warnung holt die Seite nach oben.
- Plaketten wachsen mit mehrzeiligem Text (abgerundetes Rechteck statt Oval, 200 % Schrift ohne Anschnitt).
- „Protokoll löschen“: die neue Kette beginnt mit einem Löschvermerk (Zahl der Zeilen, letzte Laufnummer, Kopf-Hash,
  mit gelöschte Ablagen – keine Inhalte); Export-Prüfung und `tools/protokoll-pruefen.sh` erkennen ihn.
- Rechte in fester Folge (eine Zeile je Sachverhalt im Wochenbericht); Ausfalltext „Benachrichtigungen“ bei gleichem
  Hindernis immer gleich.

## Neu in 1.1.3 (Befunde Emulator-Feature-Test 3)

- Benachrichtigungen: ein Ausfall (etwa ein stummgeschalteter Kanal „Gefahr“) bleibt stehen, bis eine Meldung dieses
  Kanals wieder gezeigt wird oder die Probe das Hindernis nicht mehr sieht – die eigene Ausfall-Mitteilung hebt ihn
  nicht mehr auf; sind mehrere Kanäle stumm, nennt der Ausfall alle.
- Sprache: Kanäle und Rechte mit Namen („Kanal „Warnungen“ stummgeschaltet“, „Rechte entzogen: … (Kamera, Mikrofon)“),
  Boot-Spur „Neustart (Startzähler 26 → 27)“ – auch für ältere Zeilen, in beiden Sprachen.
- Seite „Meldungen“: „gelesen“ hängt an der Zeile (nach „Protokoll löschen“ gilt keine neue Meldung mehr als gelesen);
  Wachhund-Zeile bei ausgeschaltetem Kiosk als Information.

## Neu in 1.1.2 (Befunde Emulator-Feature-Test 2)

- Mitteilungen: Vigil zählt die zusammengefassten Mitteilungen selbst – die Zahl stimmt auch bei vielen Meldungen in
  kurzer Folge; zurückgestellte Mitteilungen füllen die Grenze nicht mehr dauerhaft, und eine zurückgestellte
  Gefahr-Mitteilung verschluckt keine neue Gefahr derselben Sache (Gefahr je Vorfall).
- Wochenbericht: jeder Titel eines Sammeltitels übersetzt, keine rohen Kennungen mehr („Entprellt (Uhr verstellt)“,
  „Stufe: Festung“).
- WLAN-Wächter: eine schon bestehende Verbindung meldet nach einem Geräteneustart nicht noch einmal.

## Neu in 1.1.1 (Befunde Emulator-Feature-Test 1)

- Kein Fehlalarm mehr im Erstlauf: WLAN-Wächter und Kamera warten auf den ersten vollständigen Rückruf-Stand.
- Mitteilungen: Vigil bleibt sicher unter der Grenze von Android (50 je App) – ältere Warnungen und Berichte werden
  je Kanal zusammengefasst, Gefahr geht nie verloren, eine nicht gezeigte Mitteilung steht ehrlich im Protokoll;
  „Gelesen“ und „Alle gelesen“ auf der Seite Meldungen räumen die Mitteilungen weg.
- Kamera/Mikrofon bei Sperre zählt jede Sitzung ab der Schwelle; „Netzverkehr“ ohne Rückwärtsauflösungen („null“);
  Display-Dauer über einen Neustart; Rufumleitung ohne alte SIM-Abos im Zustand; Wochenbericht mit Sammeltiteln.

## Neu in 1.1.0 (Feature-Runde 1.1.0)

- Neu: Wächter „Rufumleitung“ – meldet eine eingeschaltete Umleitung aller Anrufe je SIM (Anruf-Codes, Mailbox).
- Neu: Wächter „Eingriffswerkzeuge“ – findet Root- und Hooking-Werkzeuge (Magisk, KernelSU, APatch, LSPosed/Xposed und
  Module, Frida-Gadget, LSPatch) und Anzeichen im Systembau; ergänzt die Boot-Integrität um die Laufzeit-Seite.
- Neu: Wächter „Kamera/Mikrofon bei Sperre“ – meldet, wenn eine App bei gesperrtem Gerät (besonders bei
  ausgeschaltetem Bildschirm) Kamera oder Mikrofon benutzt; Hinweis auf heimliches Mitschneiden (Stalkerware).
- Neu: Wächter „Bildschirmübertragung“ – meldet neue Displays und Übertragungen (HDMI/USB-C, Miracast, virtuelle und
  simulierte Displays, Bildschirmaufnahme mit Vigil im Bild), besonders bei gesperrtem Gerät; eigene Monitore mit PIN
  vertrauen.
- Neu: Wächter „WLAN-Sicherheit“ – meldet Verbindungen mit offenen, WEP- und OWE-WLANs, besonders das Auto-Verbinden
  bei gesperrtem Gerät (Muster eines „bösen Zwillings“); ohne Standortrecht, ohne Scan, Netznamen nie gespeichert.
- Neu: Wächter „Netzprotokoll-Auswertung“ – wertet das Netzprotokoll (Experte) aus und meldet je App viele neue Ziele
  nach der Grundlinie, die erste Sendung einer stillen App, Verkehr bei gesperrtem Gerät und eigenes DNS am
  Systemresolver vorbei (DNS-over-TLS, bekannte DoH-Dienste); Meldungen nennen nie Domains, Adressen oder Ports.

## Neu seit 0.9.8 (unveröffentlicht, Feature-Runde 2 vom 16.10.2026)

Details in `CHANGELOG.md`; am Gerät noch nicht geprüft.

- Neu: Wächter für Installer-Herkunft, Bluetooth-Kopplung und Tracker-Bibliotheken in Apps.
- Leihnutzer: ephemerer Gastnutzer mit PIN, verschwindet beim Abmelden.
- Automatik: Kamera bei Sperre abschalten (Diebstahl-Sperre).
- Pro-App-Menü: Mobilfunkdaten je App sperren, Browser härten (Managed Configuration), auch System-Apps pausieren.
- Protokoll: Seiten „Netzverkehr“ (Domains je App) und „Entsperr-Chronik“.

## Module (12, Plan §2.1 / E-15)

10 Fachmodule (E-15) plus `:testapk` und `:benchmark` – so in `settings.gradle.kts`.

| Modul | Art | Inhalt | darf abhängen von |
|---|---|---|---|
| `:kern` | Kotlin/JVM | Modell, Katalog, Profile, Prüfstelle L1–L11, Änderungspfad, Protokollkette (Kette, Kürzung, Export-Format), Ereignisse, Reaktionen, Automatik, Berichte, Update-Regeln, Ports | nichts (Stdlib, kotlinx-serialization) |
| `:testing` | Kotlin/JVM | Fakes, Generatoren, Warden-Vektor-Adapter | `:kern` |
| `:daten` | Android | Speicher (JSON), Protokolldatei (JSON Lines), Keystore-Schlüssel und Attestierung, signierter Export, Netzprotokoll, Update-Ablage | `:kern` |
| `:geraet` | Android | einzige DPM-Setter (Geräteverwaltung), Installierer | `:kern` |
| `:waechter` | Android | Leser der Wächter | `:kern`, `:daten` – **nie** `:geraet` |
| `:laufzeit` | Android | `VigilAdminService`, Empfänger, Alarme, Takt, Automatik, Selbstupdate, Worker | `:kern`, `:daten`, `:geraet`, `:waechter` |
| `:design` | Android/Compose | Wald-Tokens, `VigilTheme`, 8 Grundkomponenten | nichts |
| `:ui` | Android/Compose | NavHost, Seiten als Pakete `ui.<bereich>` | `:kern`, `:design` |
| `:app` | Anwendung | `MainActivity`, `VigilDeviceAdminReceiver`, Manifest, Verdrahtung | alle Fachmodule |
| `:pruefung-architektur` | JVM, nur Tests | Konsist-Regeln | – |
| `:testapk` | Android-App (Testhilfe) | leere Probe-App mit genau einem gefährlichen Recht für den Emulatortest; nie ausgeliefert | nichts |
| `:benchmark` | Android (`com.android.test`) | Macrobenchmark (Kaltstart, Baseline-Profil V-05) gegen `:app`; nicht Teil von `tools/pruefen.sh` | `:app` (`targetProjectPath`) |

`build-logic/` (includeBuild) liefert die Convention-Plugins `vigil.jvm`, `vigil.android.lib`,
`vigil.android.compose`, `vigil.android.app`, `vigil.baselineprofile`, `vigil.detekt`, `vigil.spotless`,
`vigil.modulregeln`. SDK-Stufen (`compileSdk`, `minSdk`, `targetSdk`) und die ktlint-Version stehen nur im Version
Catalog `gradle/libs.versions.toml`. Die erlaubten Richtungen prüft `./gradlew pruefeModulgraph`, die
Importgrenzen Konsist. Lieferkette: `docs/LIEFERKETTE-VERIFIZIERUNG.md`.

## Bauen

Voraussetzung: JDK 25 und Android-SDK mit Plattform 37 (`sdk.dir` in `local.properties`). Nie parallel zu
anderen Gradle-Builds (auch nicht Warden):

```sh
export JAVA_HOME=$(ls -d ~/.gradle/jdks/jdk-25* | head -1)
flock -w 3600 ~/.warden-build.lock ./gradlew --no-daemon pruefeModulgraph spotlessCheck testDebugUnitTest lintDebug detekt assembleDebug
```

In den JVM-Modulen sind `testDebugUnitTest` und `lintDebug` Sammeltasks für `test` bzw. `lint`.
Referenzbilder des Komponentenkatalogs: `./gradlew :design:recordRoborazziDebug` (aufnehmen),
`:design:verifyRoborazziDebug` (vergleichen). Release nur lokal über `tools/release.sh` (Schlüssel E-9 außerhalb des Repos, `docs/RELEASE-SCHLUESSEL.md`).
**Kein CI** (E-104, Repo privat): vor jedem Commit und Release lokal `tools/pruefen.sh` – Gradle-Wrapper-Prüfsumme,
Pflicht-Build, Update-Probe, `r8test` + `pruefeR8test` (apkanalyzer) in einem Lauf unter dem Build-Lock.
**Pre-commit-Hook (V-13):** Einmalig pro Klon verankert der Hook den Pflichtlauf vor jedem Commit:
`git config core.hooksPath tools/hooks` (Hook-Skript `tools/hooks/pre-commit`).
**Formatierung (V-12):** Spotless mit ktlint für `.kt`/`.kts` (Stilregeln im `.editorconfig`) –
`./gradlew spotlessApply` formatiert, `spotlessCheck` läuft im Pflichtlauf `tools/pruefen.sh` mit.

## Protokoll offline prüfen (V-03)

Der Export (`vigil-export-JJJJMMTT-HHMM.zip` mit `protokoll.jsonl` + `kopf.json`) lässt sich am PC **ohne
privaten Schlüssel** gegen Kürzung und Veränderung prüfen:
`tools/protokoll-pruefen.sh [--wurzel <pem>]… <export.zip | protokoll.jsonl>` (Kotlin-Script
`tools/protokoll-pruefen.kts`, nur JDK-Kryptografie, läuft über die gecachten Kotlin-Compiler-Jars, **ohne Gradle**,
offline). Es prüft die SHA-256-Vorgänger-Kette ab `n=1` (Hash über Rumpf + Auth-Feld `sig` bzw. bei Alt-Ketten
`mac`), vergleicht den Kopf, erkennt den Kürzungsvermerk und – bei einem Schlüsselwechsel – das mitgelieferte Archiv.

**Echtheit (N13):** Exporte ab N13 tragen `schluessel.json` (öffentlicher Schlüssel von `vigil_protokoll_sig`
und seine Attestierungskette, Base64-DER, im Manifest). Damit prüft das Werkzeug zusätzlich jede **ECDSA-`sig`**,
die Export-Signatur und das Manifest gegen den exportierten Schlüssel, und die Kette: Signaturen bis zur Wurzel,
Wurzel gegen die **gepinnten Google-Wurzeln** (dieselben wie in der App), Leaf-Schlüssel = exportierter Schlüssel,
Attestierung in TEE/StrongBox, Gültigkeit zum Erzeugungszeitpunkt. RootOfTrust (Bootloader gesperrt, Boot-Zustand),
Patchlevel und etwaige Geräte-IDs stehen als Bericht dabei. Googles Sperrliste prüft es, wenn
`attestation-status.json` (von Hand geladen von `https://android.googleapis.com/attestation/status`) **neben**
dem Export liegt; sonst meldet es „Sperrliste nicht geprüft“. Google empfiehlt genau diese Prüfung außerhalb
des Geräts. Ältere Exporte ohne `schluessel.json` bleiben lesbar; der Befund lautet dann UNBELEGT („Export ohne
schluessel.json“, seit 1.1.16 – SA-02: ohne Schlüssel lässt sich die Kette neu rechnen). **SA-03 (1.1.16):** die
Attestierung muss Vigil nennen (Paket `de.ble1st.vigil`, Signatur = Release-Fingerabdruck aus
`tools/release-fingerprint.txt`; weitere mit `--app-zertifikat <sha256>`), der Schlüssel muss im Gerät erzeugt sein,
und über dem Leaf stehen nur CAs. `--geraeteschluessel <ID>` vergleicht die Schlüssel-ID, die Vigil auf der Seite
„Export“ zeigt (Gerätebindung).

Befund (letzte Zeile) und Exit: INTAKT 0 · ABBRUCH 3 · BRUCH 4 (Kette, `sig`, Export-Signatur oder Manifest passt
nicht; Manifest fehlt trotz `schluessel.json`; `sig`/`mac` gemischt) · UNBELEGT 5 (Kette intakt, aber die Echtheit ist
nicht belegt: kein `schluessel.json`, Wurzel nicht gepinnt, fremder Schlüssel, fremde App, Kette abgelaufen,
Software-Attestierung, gesperrt) · 1 Werkzeugfehler · 2 Aufruf. `--wurzel`
nimmt ausdrücklich eine weitere Wurzel an (Selbsttest); der Befund nennt sie dann „NICHT Google“.

Selbsttest mit synthetischen, korrekt verketteten und manipulierten Fixtures (`tools/testdaten/protokoll/`,
Erklärung dort in `README.md`):

```sh
tools/protokoll-pruefen-selbsttest.sh                                      # alle Fixtures gegen erwartet.txt
tools/protokoll-pruefen.sh tools/testdaten/protokoll/manipuliert-zeile.zip   # ⇒ BRUCH – Zeile 4, Exit 4
tools/protokoll-pruefen.sh tools/testdaten/protokoll/echt-intakt.zip         # ⇒ UNBELEGT (Testwurzel), Exit 5
```

## Emulator

Eigene AVD `vigil-api35` (API 35 `google_apis` x86_64, ohne Play Store), Port **5556** (Warden nutzt 5554;
trotzdem nie beide gleichzeitig betreiben), Snapshot `vigil-do-basis`.

```sh
tools/emulator-einrichten.sh        # einmalig: Systemabbild laden, AVD anlegen (--neu: neu anlegen, --name AVD)
tools/emulator.sh start             # Kaltstart ohne Snapshot, headless (Datenpartition samt Device Owner bleibt)
tools/emulator.sh start-neu         # frischer Zustand ohne Device Owner: LÖSCHT die Datenpartition (siehe unten)
tools/emulator.sh reset             # Snapshot vigil-do-basis laden (Testkarten beginnen hiermit)
tools/emulator.sh snapshot-sichern  # aktuellen Zustand als vigil-do-basis sichern
tools/emulator.sh status | stop
```

**Frischer Zustand ohne Device Owner** (z. B. Karte „Provisioning-Erststart“): `start` lädt keinen Snapshot, behält
aber die Datenpartition samt Device Owner. `tools/emulator.sh start-neu [--fenster]` startet mit `-wipe-data
-no-snapshot-load -no-snapshot-save` – die Datenpartition der AVD wird gelöscht, beim Beenden wird kein Snapshot
geschrieben. Bei der AVD, die den Basis-Snapshot `vigil-do-basis` trägt, verweigert `start-neu` ohne `--ja-loeschen`.
Empfohlen ist eine **zweite AVD** nur für frische Tests (Name frei wählbar):

```sh
tools/emulator-einrichten.sh --name vigil-api35-frisch
VIGIL_AVD=vigil-api35-frisch tools/emulator.sh start-neu
VIGIL_AVD=vigil-api35-frisch tools/emulator.sh provisionieren
VIGIL_AVD=vigil-api35-frisch tools/emulator.sh stop
```

Provisioning (Gerät/Emulator ohne Konten):

```sh
tools/emulator.sh provisionieren    # installiert die Debug-APK und setzt den Device Owner (mit Wiederholung)
# von Hand:
adb -s emulator-5556 install app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5556 shell dpm set-device-owner de.ble1st.vigil/.VigilDeviceAdminReceiver
```

Direkt nach dem Boot lehnt `dpm` mit „already some accounts on the device“ ab, solange die GMS-Kontosuche noch
läuft (auch ohne Konto). **30–60 s nach dem Boot warten** oder `provisionieren` nutzen (bis zu 8 Versuche alle
15 s). Ab dem Snapshot `vigil-do-basis` entfällt das.

Der Komponentenname `de.ble1st.vigil/.VigilDeviceAdminReceiver` ist nach dem Provisioning fest.
