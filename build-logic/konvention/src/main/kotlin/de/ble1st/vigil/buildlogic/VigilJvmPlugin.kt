package de.ble1st.vigil.buildlogic

import com.android.build.api.dsl.Lint
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

/**
 * `vigil.jvm`: reines Kotlin/JVM-Modul (:kern, :testing, :pruefung-architektur) – Compiler-Grenze gegen
 * Android. JUnit Jupiter (JUnit-6-BOM) + kotest-property. Lint über com.android.lint.
 *
 * Damit der Pflicht-Build `pruefeModulgraph testDebugUnitTest lintDebug detekt assembleDebug` auch die
 * JVM-Module prüft, gibt es hier gleichnamige Sammeltasks `testDebugUnitTest` (→ `test`) und
 * `lintDebug` (→ `lint`).
 */
class VigilJvmPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        pluginManager.apply("com.android.lint")
        pluginManager.apply("vigil.detekt")

        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = Vigil.JAVA_ZIEL
            targetCompatibility = Vigil.JAVA_ZIEL
        }
        extensions.configure<KotlinJvmProjectExtension> {
            compilerOptions {
                jvmTarget.set(JvmTarget.JVM_17)
                // Nur APIs aus JDK 17 zulassen, obwohl mit JDK 25 gebaut wird.
                freeCompilerArgs.add("-Xjdk-release=${Vigil.JAVA_ZIEL_INT}")
            }
        }
        tasks.withType<JavaCompile>().configureEach { options.release.set(Vigil.JAVA_ZIEL_INT) }
        extensions.configure<Lint> { vigilLint(target) }

        dependencies {
            add("testImplementation", platform(libs.lib("junit5-bom")))
            add("testImplementation", libs.lib("junit5-jupiter"))
            add("testRuntimeOnly", libs.lib("junit5-launcher"))
            add("testImplementation", libs.lib("kotest-property"))
        }
        tasks.withType<Test>().configureEach { useJUnitPlatform() }

        tasks.register("testDebugUnitTest") {
            group = "verification"
            description = "Sammeltask wie in Android-Modulen: führt die JVM-Tests (test) aus."
            dependsOn("test")
        }
        tasks.register("lintDebug") {
            group = "verification"
            description = "Sammeltask wie in Android-Modulen: führt Lint (lint) aus."
            dependsOn("lint")
        }
        Unit
    }
}
