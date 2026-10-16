// :ui – alle Seiten als Pakete ui.<bereich> in einem Modul (E-15), Navigation Compose mit typsicheren Routen.
// Ab M3: ViewModel je Seite (Zustand als StateFlow), BiometricPrompt (Class 3, CryptoObject) in ui.nachweis.
plugins {
    id("vigil.android.lib")
    id("vigil.android.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "de.ble1st.vigil.ui"
}

// Referenzbilder der Seiten (hell/dunkel) im Repo; tools/pruefen.sh vergleicht sie (verifyRoborazziDebug).
// Aufnehmen: ./gradlew :ui:recordRoborazziDebug
roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

dependencies {
    implementation(project(":kern"))
    implementation(project(":design"))
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":testing"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
