# Lieferkette: Abhängigkeitsprüfung (Gradle Dependency Verification)

**Stand 2026-10-16 · Status: `gradle/verification-metadata.xml` erzeugt** (SHA-256, 880 Komponenten, 1473 Prüfsummen,
keine trusted-/ignored-Ausnahmen; Abhängigkeits-Update 16.10.2026, vorher 883/1477). Erzeugt mit dem Befehl aus
Abschnitt 1 (`--no-configuration-cache --continue` ergänzt, Start mit leerer `<components>`-Liste, damit Altversionen
entfallen), Pflichtlauf `tools/pruefen.sh` danach grün. **Negativprobe bestanden:** eine absichtlich verfälschte Prüfsumme
(kotlinx-serialization-json) bricht den Build mit „Dependency verification failed“. Die Datei ist „trust on first
use“ – vor dem ersten Commit das Diff gegen die erwarteten Artefakte durchsehen.

Was schon festliegt: der Gradle-Wrapper (`gradle/wrapper/gradle-wrapper.jar.sha256`, `distributionSha256Sum`),
alle Bibliotheks- und Plugin-Versionen exakt im Catalog (`gradle/libs.versions.toml`, keine dynamischen
Versionen). Was fehlt: die Prüfsummen der aufgelösten Artefakte – ohne sie vertraut der Build dem, was Maven
Central/Google Maven/Plugin-Portal im Moment ausliefern.

## 1. Metadaten erzeugen (einmal, dann bei jedem Versions-Update)

Voraussetzung: JDK 25 wie in `tools/pruefen.sh`, Netz, kein paralleler Gradle-Lauf. Aus dem Projektwurzel-
verzeichnis (dieselben Aufgaben wie `tools/pruefen.sh`, damit **alle** Konfigurationen aufgelöst werden: Build-
Logic, Spotless/ktlint, detekt-CLI, Robolectric-android-all, AGP-Werkzeuge, Lint):

```bash
flock -w 3600 ~/.warden-build.lock ./gradlew --no-daemon --refresh-dependencies \
  --write-verification-metadata sha256 \
  pruefeModulgraph spotlessCheck testDebugUnitTest lintDebug detekt assembleDebug \
  :app:assembleUpdateProbe :app:assembleR8test :app:pruefeR8test :benchmark:assemble :testapk:assembleDebug
```

* `--write-verification-metadata sha256` schreibt `gradle/verification-metadata.xml` mit SHA-256 je Artefakt
  (`sha256,pgp` zusätzlich mit Signaturprüfung – für diese Projektgröße unnötig, viele Artefakte sind unsigniert).
* `--refresh-dependencies` zwingt zum erneuten Laden, damit nichts nur aus dem Cache ohne Eintrag stammt.
  Aufgaben, die ohne Gerät nicht laufen (`connected…`), gehören nicht dazu; was sie zusätzlich auflösen
  würden, fällt beim ersten strikten Lauf auf (siehe 3.) und wird mit demselben Befehl nachgetragen.
* Die erzeugte Datei **prüfen, bevor sie eingecheckt wird**: Jede Prüfsumme ist „trust on first use“. Auffällig sind
  Artefakte, deren Prüfsumme sich bei einem zweiten Lauf unterscheidet, und unerwartete neue Gruppen.

## 2. Festschreiben

* `gradle/verification-metadata.xml` einchecken; `<verify-metadata>true</verify-metadata>` und
  `<verify-signatures>false</verify-signatures>` stehen im Kopf (Standard der Erzeugung).
* Strikt ist der Standard, sobald die Datei existiert (`--dependency-verification=strict`); `lenient`/`off`
  nur bewusst und lokal, nie in `tools/pruefen.sh`.
* **Dependency Locking** ist hier nicht nötig (alle Versionen sind exakt gepinnt, es gibt keine Bereiche/`+`).
  Falls trotzdem gewünscht: `dependencyLocking { lockAllConfigurations() }` in einem Convention-Plugin, dann
  `./gradlew dependencies --write-locks` (Gradle schreibt je Projekt eine `gradle.lockfile`; sie ändern sich nur
  bei Versions-Updates).

## 3. Prüfen

```bash
tools/pruefen.sh                      # Pflichtlauf (strikte Prüfung greift automatisch)
./gradlew --no-daemon --dependency-verification=strict help
```

Ein fehlender Eintrag bricht den Build mit „Dependency verification failed“ und nennt Artefakt und
Prüfsumme – das ist gewollt. Bei einem **legitimen** Versions-Update: Schritt 1 erneut ausführen, das Diff der
XML-Datei Zeile für Zeile durchsehen (nur die erwarteten Artefakte), dann einchecken.

## 4. Offline-Cache

* Nach einem erfolgreichen Lauf liegt alles im Gradle-Cache (`~/.gradle/caches/modules-2`); ein Build ohne Netz
  läuft mit `./gradlew --offline …`. Die Prüfsummen werden **auch offline** gegen die XML geprüft.
* Robolectric lädt nichts zur Laufzeit: `vigil.android.lib/app` kopiert das android-all-JAR über Gradle
  (`robolectricAndroidAllKopieren`, `build-logic/…/Gemeinsam.kt`) – damit ist es von der Verifizierung erfasst.
* `tools/protokoll-pruefen.sh` liest die Kotlin-Compiler-Jars aus demselben Cache, startet aber kein Gradle.
  Bei einem frischen Cache (neuer Rechner) einmal Schritt 1 ausführen.

## Offene Punkte (zu klären, nicht geprüft)

* `build-logic/`: Die Plugin-Abhängigkeiten (u. a. `org.gradle.kotlin.kotlin-dsl`) stehen in der Wurzel-XML,
  ein strikter Lauf (`--dependency-verification=strict`) ist grün. **Geklärt 2026-10-16:** eine verfälschte
  Prüfsumme des reinen Plugin-Artefakts `com.android.tools.build:gradle:9.4.1` bricht schon `help` mit
  „Dependency verification failed for configuration ':build-logic:konvention:…'“.
* Der Wrapper-Download wird bereits über `distributionSha256Sum` abgesichert; die XML deckt die Distribution
  nicht ab.
