package de.ble1st.vigil.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * `vigil.android.compose`: Compose-Compiler, BOM, Material 3; Tooling nur debug. Zusätzlich zu
 * `vigil.android.lib` oder `vigil.android.app` anwenden (Reihenfolge egal).
 */
class VigilAndroidComposePlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        listOf("com.android.library", "com.android.application").forEach { id ->
            pluginManager.withPlugin(id) {
                extensions.configure<CommonExtension> { buildFeatures.compose = true }
            }
        }
        dependencies {
            val bom = platform(libs.lib("androidx-compose-bom"))
            add("implementation", bom)
            add("implementation", libs.lib("androidx-ui"))
            add("implementation", libs.lib("androidx-ui-graphics"))
            add("implementation", libs.lib("androidx-material3"))
            add("implementation", libs.lib("androidx-ui-tooling-preview"))
            add("debugImplementation", libs.lib("androidx-ui-tooling"))
            // Registriert ComponentActivity für createComposeRule() – nur im Debug-Manifest.
            add("debugImplementation", libs.lib("androidx-ui-test-manifest"))
            add("testImplementation", bom)
            add("testImplementation", libs.lib("androidx-ui-test-junit4"))
        }
        Unit
    }
}
