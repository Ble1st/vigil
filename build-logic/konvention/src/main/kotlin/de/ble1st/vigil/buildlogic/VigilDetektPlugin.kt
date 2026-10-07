package de.ble1st.vigil.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.JavaExec
import org.gradle.kotlin.dsl.register

/**
 * `vigil.detekt`: detekt als eigenständiges CLI (JavaExec) statt Gradle-Plugin. Grund: Das detekt-
 * Gradle-Plugin 1.23.x erkennt das in AGP 9 eingebaute Kotlin nicht und ist nicht auf Gradle 9
 * ausgelegt; das CLI braucht nur Quellordner. Konfiguration `config/detekt/detekt.yml` (auf der
 * Standardkonfiguration aufbauend), Baseline `config/detekt/baseline.xml` (leer).
 */
class VigilDetektPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        val cli = configurations.create("detektCli") {
            isCanBeConsumed = false
            // detekt 1.23.8 ist gegen Kotlin 2.0.21 gebaut und prüft das beim Start: nichts hochziehen lassen.
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.kotlin") useVersion(DETEKT_KOTLIN)
            }
        }
        dependencies.add(cli.name, libs.lib("detekt-cli"))

        val quellen = QUELLORDNER.map { file(it) }
        val konfig = rootProject.file("config/detekt/detekt.yml")
        val baseline = rootProject.file("config/detekt/baseline.xml")
        val bericht = layout.buildDirectory.file("reports/detekt/detekt.txt")
        tasks.register<JavaExec>("detekt") {
            group = "verification"
            description = "Statische Analyse mit detekt (CLI)."
            classpath = cli
            mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
            val vorhanden = quellen.filter { it.isDirectory }
            inputs.files(vorhanden).withPropertyName("quellen")
            inputs.files(konfig, baseline).withPropertyName("konfiguration")
            outputs.file(bericht)
            onlyIf { vorhanden.isNotEmpty() }
            args(
                "--input", vorhanden.joinToString(",") { it.absolutePath },
                "--config", konfig.absolutePath,
                "--build-upon-default-config",
                "--baseline", baseline.absolutePath,
                "--jvm-target", Vigil.JAVA_ZIEL_INT.toString(),
                "--report", "txt:${bericht.get().asFile.absolutePath}",
            )
        }
        Unit
    }

    private companion object {
        const val DETEKT_KOTLIN = "2.0.21"
        val QUELLORDNER = listOf(
            "src/main/kotlin", "src/main/java", "src/debug/kotlin", "src/debug/java",
            "src/test/kotlin", "src/test/java",
        )
    }
}
