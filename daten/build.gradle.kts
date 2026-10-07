// :daten – DataStore, Protokolldatei (fsync), Keystore, Export (Plan §2.2).
plugins {
    id("vigil.android.lib")
}

android {
    namespace = "de.ble1st.vigil.daten"
}

dependencies {
    implementation(project(":kern"))
}
