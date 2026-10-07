// :design – Wald-Tokens, VigilTheme, Komponenten (Plan §3). Domänenfrei: keine Modulabhängigkeit.
plugins {
    id("vigil.android.lib")
    id("vigil.android.compose")
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "de.ble1st.vigil.design"
}

// Referenzbilder des Komponentenkatalogs (hell/dunkel, 100 %/200 %) liegen im Repo neben den Tests.
// Aufnehmen: ./gradlew :design:recordRoborazziDebug · Vergleichen: ./gradlew :design:verifyRoborazziDebug
roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
}

dependencies {
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
