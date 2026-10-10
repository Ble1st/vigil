plugins {
    `kotlin-dsl`
}

group = "de.ble1st.vigil.buildlogic"

// Nur zum Kompilieren: die Plugins selbst stehen über die Wurzel-build.gradle.kts (apply false) auf dem
// Klassenpfad der Module.
dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.gradle.plugin)
    // V-05: Das androidx.baselineprofile-Plugin als Laufzeitabhängigkeit – das Convention-Plugin
    // vigil.baselineprofile (nur :app) wendet es per pluginManager an. So landet es auf dem Klassenpfad des
    // Builds, ohne dass ein Modul das androidx-Plugin selbst deklarieren muss.
    implementation(libs.androidx.baselineprofile.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("vigilJvm") {
            id = "vigil.jvm"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilJvmPlugin"
        }
        register("vigilAndroidLib") {
            id = "vigil.android.lib"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidLibPlugin"
        }
        register("vigilAndroidCompose") {
            id = "vigil.android.compose"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidComposePlugin"
        }
        register("vigilAndroidApp") {
            id = "vigil.android.app"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilAndroidAppPlugin"
        }
        register("vigilBaselineprofile") {
            id = "vigil.baselineprofile"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilBaselineprofilePlugin"
        }
        register("vigilDetekt") {
            id = "vigil.detekt"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilDetektPlugin"
        }
        register("vigilModulregeln") {
            id = "vigil.modulregeln"
            implementationClass = "de.ble1st.vigil.buildlogic.VigilModulregelnPlugin"
        }
    }
}
