// :app – Kompositionswurzel (Plan §2.2): MainActivity, Device-Admin-Empfänger, Manifest. Kennt alle Module.
plugins {
    id("vigil.android.app")
    id("vigil.android.compose")
}

// Kurzer Commit-Stand für „Info“ in den Einstellungen (ohne Git: „unbekannt“).
val commit: String = providers.exec {
    commandLine("git", "rev-parse", "--short=10", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().ifEmpty { "unbekannt" } }.getOrElse("unbekannt")

android {
    namespace = "de.ble1st.vigil"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "de.ble1st.vigil"
        versionCode = 6
        versionName = "0.6.0"
        buildConfigField("String", "COMMIT", "\"$commit\"")
    }
}

dependencies {
    implementation(project(":kern"))
    implementation(project(":geraet"))
    implementation(project(":daten"))
    implementation(project(":waechter"))
    implementation(project(":laufzeit"))
    implementation(project(":design"))
    implementation(project(":ui"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.fragment)
    // KachelEntschaerfenActivity: ViewModel der Seite aus :ui (viewModel { … }).
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.core)
}
