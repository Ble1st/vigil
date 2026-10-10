# Vigil

Vigil – Device-Owner-Härtung für Android 15+, Neuentwurf mit Warden als Referenz.
Plan: `docs/PLAN-VIGIL-2026-10-07.md` (inkl. Entscheidungsstand 07.10.2026), Konzept: `docs/KONZEPT-VIGIL-2026-10-07.md`,
Stand: `docs/STAND.md`, Änderungen: `CHANGELOG.md`.

- Android 15+ (`minSdk 35`), `compileSdk`/`targetSdk 37`, Paket `de.ble1st.vigil`
- Reines Kotlin, Jetpack Compose (Material 3), Navigation Compose mit typsicheren Routen
- Gradle 9.7.1, AGP 9.4.0 (Kotlin eingebaut), Kotlin 2.4.20, Version Catalog `gradle/libs.versions.toml`

## Module (10, Plan §2.1 / E-15)

| Modul | Art | Inhalt | darf abhängen von |
|---|---|---|---|
| `:kern` | Kotlin/JVM | Modell, Katalog, Profile, Prüfstelle L1–L11 (M1); Änderungspfad, Pipeline folgen | nichts (Stdlib, kotlinx-serialization) |
| `:testing` | Kotlin/JVM | Fakes, Generatoren, Warden-Vektor-Adapter | `:kern` |
| `:daten` | Android | DataStore, Protokolldatei, Keystore (ab M2) | `:kern` |
| `:geraet` | Android | einzige DPM-Setter (ab M2) | `:kern` |
| `:waechter` | Android | Leser der Wächter (ab M4) | `:kern`, `:daten` – **nie** `:geraet` |
| `:laufzeit` | Android | `VigilAdminService`, Empfänger, Worker (ab M4) | `:kern`, `:daten`, `:geraet`, `:waechter` |
| `:design` | Android/Compose | Wald-Tokens, `VigilTheme`, 8 Grundkomponenten | nichts |
| `:ui` | Android/Compose | NavHost, Seiten als Pakete `ui.<bereich>` | `:kern`, `:design` |
| `:app` | Anwendung | `MainActivity`, `VigilDeviceAdminReceiver`, Manifest | alle |
| `:pruefung-architektur` | JVM, nur Tests | Konsist-Regeln | – |

`build-logic/` (includeBuild) liefert die Convention-Plugins `vigil.jvm`, `vigil.android.lib`,
`vigil.android.compose`, `vigil.android.app`, `vigil.detekt`, `vigil.modulregeln`.
Die erlaubten Richtungen prüft `./gradlew pruefeModulgraph`, die Importgrenzen Konsist.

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
Schlüssel** gegen Kürzung prüfen: `tools/protokoll-pruefen.kts` liest das JSONL, prüft die
SHA-256-Vorgänger-Kette ab `n=1`, vergleicht den Kopf und erkennt den Kürzungsvermerk – Ausgabe
INTAKT/ABBRUCH/BRUCH. Der HMAC pro Zeile bleibt geräteseitig (Konzept §5c).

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
