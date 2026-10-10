package de.ble1st.vigil.buildlogic

import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * `vigil.spotless` (V-12, Bericht 2026-10-09 §5): Spotless mit ktlint für `.kt` und `.kts` – detekt
 * prüft Stil, formatiert aber nicht; Spotless schließt die Lücke und erleichtert externe Beiträge.
 * Angewendet zentral im Wurzel-build.gradle.kts per `allprojects` auf das Wurzelprojekt und alle
 * Module; build-logic wendet das upstream-Plugin `com.diffplug.spotless` direkt an (ein
 * Convention-Plugin kann sich nicht selbst kompilieren). `tools/pruefen.sh` führt `spotlessCheck` im
 * Pflichtlauf.
 *
 * Versionen im Version Catalog (gradle/libs.versions.toml): Spotless 8.10.4, ktlint 1.8.0 (neueste
 * stabile, 09.10.2026). Stil-Regeln im `.editorconfig` der Wurzel (Einrückung 4, `max_line_length =
 * 120` wie detekt, `ktlint_code_style = intellij_idea`; Trailing Commas wie im Bestand – beide
 * trailing-comma-Regeln abgeschaltet. ktlint korrigiert `max-line-length` nicht automatisch, zu lange
 * Zeilen müssen von Hand umgebrochen werden).
 *
 * Targets: im Wurzelprojekt nur die wurzel-eigenen Dateien (`*.kt`, `*.kts` und alles unter `tools/`)
 * – sonst würde die Wurzel die Modulbäume doppelt formatieren; generierte Quellen unter `build/`
 * bleiben über targetExclude ausgeschlossen.
 */
class VigilSpotlessPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.diffplug.spotless")
        val istWurzel = target == rootProject
        val kotlinZiele = if (istWurzel) listOf("*.kt", "tools/**/*.kt") else listOf("**/*.kt")
        val ktsZiele = if (istWurzel) listOf("*.kts", "tools/**/*.kts") else listOf("**/*.kts")
        // Die ktlint-Version erst nach der Projekt-Evaluation lesen: Beim zentralen Anwenden via
        // allprojects (Wurzel-Build) ist der Version-Catalog des Projekts zu diesem Zeitpunkt noch
        // nicht registriert; nach der Evaluation steht `libs` überall (vgl. vigil.android.lib).
        afterEvaluate {
            val ktlintVersion = libs.findVersion("ktlint").get().requiredVersion
            extensions.configure<SpotlessExtension>("spotless") {
                kotlin {
                    target(*kotlinZiele.toTypedArray())
                    targetExclude("**/build/**")
                    ktlint(ktlintVersion)
                }
                kotlinGradle {
                    target(*ktsZiele.toTypedArray())
                    targetExclude("**/build/**")
                    ktlint(ktlintVersion)
                }
            }
        }
        Unit
    }
}
