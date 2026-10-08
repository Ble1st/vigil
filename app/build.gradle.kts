// :app – Kompositionswurzel (Plan §2.2): MainActivity, Device-Admin-Empfänger, Manifest. Kennt alle Module.
plugins {
    id("vigil.android.app")
    id("vigil.android.compose")
}

android {
    namespace = "de.ble1st.vigil"

    defaultConfig {
        applicationId = "de.ble1st.vigil"
        versionCode = 3
        versionName = "0.3.0"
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
    implementation(libs.kotlinx.coroutines.core)
}
