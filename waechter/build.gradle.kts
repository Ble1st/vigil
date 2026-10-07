// :waechter – nur Leser (Plan §2.2). Hängt bewusst NICHT von :geraet ab: Wächter schreiben nie.
plugins {
    id("vigil.android.lib")
}

android {
    namespace = "de.ble1st.vigil.waechter"
}

dependencies {
    implementation(project(":kern"))
    implementation(project(":daten"))
}
