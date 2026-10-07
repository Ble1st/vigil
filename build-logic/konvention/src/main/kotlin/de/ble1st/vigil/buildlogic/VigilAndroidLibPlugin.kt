package de.ble1st.vigil.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * `vigil.android.lib`: Android-Bibliothek (compileSdk 37, minSdk 35, Java/Kotlin-Ziel 17, Lint,
 * Robolectric offline). Kotlin kommt aus AGP 9 selbst (kein kotlin-android-Plugin).
 */
class VigilAndroidLibPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")
        pluginManager.apply("vigil.detekt")
        extensions.configure<LibraryExtension> {
            vigilAndroid(target)
        }
        robolectricOffline()
        dependencies {
            add("testImplementation", libs.lib("junit4"))
            add("testImplementation", libs.lib("robolectric"))
            // Robolectric/ui-test ziehen sonst ältere androidx.test-Stände, die SDK 37 nicht kennen (Warden).
            add("testImplementation", libs.lib("androidx-test-ext-junit"))
            add("testImplementation", libs.lib("androidx-espresso-core"))
        }
        Unit
    }
}
