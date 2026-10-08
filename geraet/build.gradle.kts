// :geraet – einzige Stelle mit DPM-/UserManager-/WifiManager-Settern (Plan §2.2). Kennt :daten nicht.
plugins {
    id("vigil.android.lib")
}

android {
    namespace = "de.ble1st.vigil.geraet"
    // BuildConfig.DEBUG: Hauptfaden-Prüfung nur im Debug-Build (Plan §2.8).
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":kern"))
    testImplementation(project(":testing"))
}
