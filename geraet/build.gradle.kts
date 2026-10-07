// :geraet – einzige Stelle mit DPM-/UserManager-/WifiManager-Settern (Plan §2.2). Kennt :daten nicht.
plugins {
    id("vigil.android.lib")
}

android {
    namespace = "de.ble1st.vigil.geraet"
}

dependencies {
    implementation(project(":kern"))
    testImplementation(project(":testing"))
}
