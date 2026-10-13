package de.ble1st.vigil.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * `vigil.android.app`: das Anwendungsmodul :app (Kompositionswurzel). Release mit R8; signiert wird nur mit dem
 * Nutzer-Schlüssel aus `keystore.properties` außerhalb des Repos (E-9, `app/build.gradle.kts`, `tools/release.sh`).
 */
class VigilAndroidAppPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")
        pluginManager.apply("vigil.detekt")
        extensions.configure<ApplicationExtension> {
            vigilAndroid(target)
            defaultConfig.targetSdk = target.sdkStufe("androidTargetSdk")
            buildTypes.getByName("release") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
        // Verdrahtungstest unter Robolectric (M2 Dl. 2): wie vigil.android.lib.
        robolectricOffline()
        dependencies {
            add("testImplementation", libs.lib("junit4"))
            add("testImplementation", libs.lib("robolectric"))
            add("testImplementation", libs.lib("androidx-test-ext-junit"))
            add("testImplementation", libs.lib("androidx-espresso-core"))
        }
        Unit
    }
}
