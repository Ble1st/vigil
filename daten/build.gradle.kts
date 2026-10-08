// :daten – Protokolldatei (fsync), Keystore-Schlüssel, Zustandsdateien, Migration (Plan §2.2, §2.7).
// Kein DataStore: eigene atomare JSON-Dateien mit fsync (Begründung in speicher/JsonSpeicher.kt, M2 Dl. 1).
plugins {
    id("vigil.android.lib")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "de.ble1st.vigil.daten"
    // BuildConfig.DEBUG: Keystore-Hauptfaden-Prüfung nur im Debug-Build (Plan §2.8).
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":kern"))
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":testing"))
}
