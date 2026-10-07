// :ui – alle Seiten als Pakete ui.<bereich> in einem Modul (E-15), Navigation Compose mit typsicheren Routen.
plugins {
    id("vigil.android.lib")
    id("vigil.android.compose")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "de.ble1st.vigil.ui"
}

dependencies {
    implementation(project(":kern"))
    implementation(project(":design"))
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
}
