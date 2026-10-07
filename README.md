# Vigil

Vigil – schlanke Device-Owner-Härtungs-App, Neuentwurf mit Warden als Referenz.

- Android 15+ (`minSdk 35`), `compileSdk`/`targetSdk 37`
- Kotlin, Jetpack Compose (Material3), Gradle Kotlin-DSL mit Version Catalog
- Paket: `de.ble1st.vigil`

## Stand

Reines Grundgerüst: Eine Activity mit Platzhalter-Text und ein leerer Device-Admin-Empfänger.
Funktionsumfang ist noch keiner vorhanden. Release-Builds sind unsigniert.

## Bauen

Voraussetzung: JDK 25 und Android-SDK mit Plattform 37 (`sdk.dir` in `local.properties`).

```sh
export JAVA_HOME=$(ls -d ~/.gradle/jdks/jdk-25* | head -1)
./gradlew --no-daemon assembleDebug testDebugUnitTest lintDebug
```
