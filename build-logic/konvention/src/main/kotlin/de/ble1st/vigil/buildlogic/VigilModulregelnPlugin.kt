package de.ble1st.vigil.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependency
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.register

/**
 * `vigil.modulregeln` (nur Wurzelprojekt): Task `pruefeModulgraph` vergleicht die deklarierten
 * `project(...)`-Abhängigkeiten aller Module mit der Tabelle aus Plan §2.1 (Stand E-15: 10 Module,
 * plus `:testapk` und seit V-05 das Macrobenchmark-Modul `:benchmark`, das nur `:app` testet).
 * Zweite Schranke neben den Konsist-Regeln in :pruefung-architektur (die prüfen Importe).
 */
class VigilModulregelnPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        require(target == target.rootProject) { "vigil.modulregeln nur im Wurzelprojekt anwenden" }
        target.tasks.register<PruefeModulgraph>("pruefeModulgraph") {
            group = "verification"
            description = "Prüft die erlaubten Abhängigkeitsrichtungen zwischen den Vigil-Modulen (Plan §2.1)."
            // Wird erst nach der Konfiguration aller Module ausgewertet (Configuration Cache: beim Speichern).
            kanten.set(target.provider { Modulgraph.kanten(target) })
            module.set(target.provider { Modulgraph.module(target) })
        }
    }
}

/** Liest den deklarierten Graphen; Zeilenformat einfach, damit der Task cache-fähig bleibt. */
internal object Modulgraph {
    /** `von|nach|bereich` mit bereich = haupt | test; nach = Modulpfad oder `ext:gruppe:name`. */
    fun kanten(root: Project): List<String> = root.subprojects.flatMap { p ->
        p.configurations.filter { istDeklaration(it.name) }.flatMap { c ->
            val bereich = if (istTestKonfiguration(c.name)) "test" else "haupt"
            c.dependencies.mapNotNull { d ->
                when (d) {
                    is ProjectDependency -> "${p.path}|${d.path}|$bereich"
                    is ExternalModuleDependency -> "${p.path}|ext:${d.group}:${d.name}|$bereich"
                    else -> null
                }
            }
        }
    }.distinct().sorted()

    /** `pfad|android` bzw. `pfad|jvm` je Modul. */
    fun module(root: Project): List<String> = root.subprojects.map { p ->
        val android = p.pluginManager.hasPlugin("com.android.library") ||
            p.pluginManager.hasPlugin("com.android.application") ||
            // V-05: :benchmark (com.android.test) ist ein Android-Modul, baut aber keine Bibliothek.
            p.pluginManager.hasPlugin("com.android.test")
        "${p.path}|${if (android) "android" else "jvm"}"
    }.sorted()

    /** Nur die vom Build-Skript befüllten Eimer (implementation, api, …), keine Werkzeug-Klassenpfade. */
    private fun istDeklaration(name: String): Boolean = name.lowercase().let { n ->
        DEKLARATION.any { n.endsWith(it) }
    }

    private val DEKLARATION = listOf("implementation", "api", "compileonly", "runtimeonly")

    private fun istTestKonfiguration(name: String): Boolean =
        name.startsWith("test") || name.startsWith("androidTest") || name.contains("UnitTest") ||
            name.contains("AndroidTest")
}

abstract class PruefeModulgraph : DefaultTask() {
    @get:Input
    abstract val kanten: ListProperty<String>

    @get:Input
    abstract val module: ListProperty<String>

    @TaskAction
    fun pruefen() {
        val verstoesse = Modulregeln.pruefen(module.get(), kanten.get())
        if (verstoesse.isNotEmpty()) {
            throw GradleException(
                "Modulgraph verletzt Plan §2.1 (${verstoesse.size}):\n" + verstoesse.joinToString("\n") { "  - $it" },
            )
        }
        val intern = kanten.get().count { !it.split("|")[1].startsWith("ext:") }
        logger.lifecycle("Modulgraph in Ordnung: ${module.get().size} Module, $intern Modulkanten.")
    }
}

/** Die Regeltabelle (Plan §2.1, angepasst an E-15). Rein, damit sie lesbar bleibt. */
internal object Modulregeln {
    private val ALLE = setOf(
        ":app", ":kern", ":geraet", ":daten", ":waechter", ":laufzeit", ":design", ":ui", ":testing",
        ":pruefung-architektur", ":testapk", ":benchmark",
    )

    /** Erlaubte Modulabhängigkeiten im Produktionscode. */
    private val ERLAUBT: Map<String, Set<String>> = mapOf(
        ":kern" to emptySet(),
        ":testing" to setOf(":kern"),
        ":design" to emptySet(),
        ":daten" to setOf(":kern"),
        ":geraet" to setOf(":kern"),
        ":waechter" to setOf(":kern", ":daten"),
        ":laufzeit" to setOf(":kern", ":daten", ":geraet", ":waechter"),
        ":ui" to setOf(":kern", ":design"),
        ":app" to ALLE - ":app" - ":testing" - ":pruefung-architektur" - ":testapk" - ":benchmark",
        ":pruefung-architektur" to emptySet(),
        // Installations-Probe für den Emulatortest (M4 Dl. 3): hängt von nichts ab, niemand hängt von ihr ab.
        ":testapk" to emptySet(),
        // V-05: Macrobenchmark-Modul (com.android.test, targetProjectPath = ":app") – testet die App,
        // ist selbst kein Produktionsmodul und nie Teil von tools/pruefen.sh.
        ":benchmark" to setOf(":app"),
    )

    /** Ausdrückliche Verbote mit Begründung (für eine klare Meldung). */
    private val NIE: Map<Pair<String, String>, String> = mapOf(
        (":waechter" to ":geraet") to "Wächter schreiben nie – Kompiliergrenze statt Disziplin",
        (":geraet" to ":daten") to ":geraet kennt :daten nicht",
        (":design" to ":kern") to "Design bleibt domänenfrei",
        (":ui" to ":daten") to "Oberfläche kennt keinen Speicher",
        (":ui" to ":geraet") to "Oberfläche kennt das Gerät nicht",
        (":laufzeit" to ":ui") to "Laufzeit kennt keine Oberfläche",
    )

    /** Module ohne Android: Plugin und externe Abhängigkeiten werden geprüft. */
    private val NUR_JVM = setOf(":kern", ":testing", ":pruefung-architektur")

    private val ANDROID_GRUPPEN = listOf("androidx.", "com.android.", "com.google.android.", "android.")

    fun pruefen(module: List<String>, kanten: List<String>): List<String> {
        val v = mutableListOf<String>()
        val art = module.associate { it.substringBefore("|") to it.substringAfter("|") }
        (art.keys - ALLE).forEach { v += "$it steht nicht in der Regeltabelle (Plan §2.1)" }
        (ALLE - art.keys).forEach { v += "$it fehlt im Build (settings.gradle.kts)" }
        NUR_JVM.filter { art[it] == "android" }.forEach {
            v +=
                "$it muss reines Kotlin/JVM sein, wendet aber ein Android-Plugin an"
        }

        for (zeile in kanten) {
            val (von, nach, bereich) = zeile.split("|")
            if (nach.startsWith("ext:")) {
                pruefeExtern(von, nach.removePrefix("ext:"), bereich)?.let { v += it }
                continue
            }
            if (von == nach) continue
            val erlaubt = ERLAUBT[von] ?: continue
            val testErlaubt = bereich == "test" && nach == ":testing" && von != ":testing"
            if (nach !in erlaubt && !testErlaubt) {
                val grund = NIE[von to nach]?.let { " ($it)" } ?: ""
                v += "$von → $nach [$bereich] nicht erlaubt$grund"
            }
        }
        return v
    }

    private fun pruefeExtern(von: String, modul: String, bereich: String): String? {
        if (von !in NUR_JVM) return null
        val gruppe = modul.substringBefore(":")
        if (ANDROID_GRUPPEN.any {
                gruppe.startsWith(it)
            }) return "$von → $modul [$bereich]: Android-Abhängigkeit in reinem JVM-Modul"
        if (von == ":kern" && bereich == "haupt") {
            val ok = gruppe == "org.jetbrains.kotlin" ||
                (gruppe == "org.jetbrains.kotlinx" && modul.substringAfter(":").startsWith("kotlinx-serialization"))
            if (!ok) {
                return ":kern → $modul: im Produktionscode nur Kotlin-Stdlib und kotlinx-serialization (Plan §2.1)"
            }
        }
        return null
    }
}
