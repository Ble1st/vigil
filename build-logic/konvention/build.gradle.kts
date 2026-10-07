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
