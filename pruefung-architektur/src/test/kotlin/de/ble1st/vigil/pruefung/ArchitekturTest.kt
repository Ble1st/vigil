package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Konsist-Grundregeln (Plan §6.4, M0 „leer grün“): Importgrenzen der Module als zweite Schranke neben
 * `pruefeModulgraph`, dazu die Regeln, die schon heute ohne Fachcode gelten. Weitere Regeln aus §6.4
 * kommen mit dem Code, den sie betreffen (M1–M7).
 *
 * Konsist wirft bei Prüfungen auf leeren Listen; leere Module (M0) gelten deshalb ausdrücklich als grün.
 */
class ArchitekturTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    /** Alle Kotlin-Dateien eines Moduls (ohne dieses Prüfmodul). */
    private fun modul(name: String): List<KoFileDeclaration> = projekt.files.filter { it.moduleName == name }

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    private fun alleOhnePruefmodul(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && !it.path.contains("/build-logic/") }

    private fun verletzt(dateien: List<KoFileDeclaration>, verboten: (String) -> Boolean): List<String> =
        dateien.flatMap { d -> d.imports.filter { verboten(it.name) }.map { "${d.path}: import ${it.name}" } }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    @Test
    fun `projekt wird gefunden`() {
        // Schutz gegen „grün, weil nichts gelesen“: :design und :ui seit M0, :kern und :testing seit M1.
        listOf("design", "ui", "kern", "testing").forEach { m ->
            assertTrue(modul(m).isNotEmpty()) { "Konsist findet :$m nicht" }
        }
    }

    @Test
    fun `kern importiert nichts Android-haftes und keine Coroutines`() = erwarteLeer(
        ":kern ohne android/androidx/coroutines (Plan §2.1)",
        verletzt(modul("kern")) { n -> listOf("android.", "androidx.", "kotlinx.coroutines").any { n.startsWith(it) } },
    )

    @Test
    fun `kern-Produktionscode importiert nur Stdlib, kotlinx-serialization und sich selbst`() = erwarteLeer(
        ":kern/src/main nur kotlin.*, kotlinx.serialization.*, de.ble1st.vigil.kern.* (Plan §2.1)",
        verletzt(modul("kern").filter { it.path.contains("/src/main/") }) { n ->
            KERN_ERLAUBT.none { n.startsWith(it) }
        },
    )

    @Test
    fun `Klassen mit Geheimnissen ueberschreiben toString`() = erwarteLeer(
        "PinNachweis, Code, PinHash: toString ohne Inhalt (Plan §6.4 Regel 10)",
        produktion().flatMap { d -> d.classes().filter { it.name in GEHEIMNISTRAEGER } }
            .filter { k -> k.functions().none { it.name == "toString" && it.hasOverrideModifier } }
            .map { "${it.path}: ${it.name}" },
    )

    @Test
    fun `testing importiert nichts Android-haftes`() = erwarteLeer(
        ":testing ohne Android (Plan §2.1)",
        verletzt(modul("testing")) { it.startsWith("android.") || it.startsWith("androidx.") },
    )

    @Test
    fun `waechter importiert nichts aus geraet`() = erwarteLeer(
        ":waechter darf nie :geraet kennen – Wächter schreiben nie (Plan §2.1)",
        verletzt(modul("waechter")) { it.startsWith("de.ble1st.vigil.geraet") },
    )

    @Test
    fun `ui kennt weder Speicher noch Geraet noch Laufzeit`() = erwarteLeer(
        ":ui ohne :daten/:geraet/:waechter/:laufzeit (Plan §6.4 Regel 6)",
        verletzt(modul("ui")) { n -> VERBOTEN_FUER_UI.any { n.startsWith(it) } },
    )

    @Test
    fun `design bleibt domaenenfrei`() = erwarteLeer(
        ":design ohne Fachmodule (Plan §2.1)",
        verletzt(modul("design")) { n -> n.startsWith("de.ble1st.vigil.") && !n.startsWith("de.ble1st.vigil.design") },
    )

    @Test
    fun `kein Loeschcode im ganzen Code`() = erwarteLeer(
        "kein wipeData/wipeDevice (E-8: kein eigener Löschcode)",
        alleOhnePruefmodul().filter { d -> LOESCHAUFRUFE.any { d.text.contains(it) } }.map { it.path },
    )

    @Test
    fun `kein Modell kennt Loeschen`() = erwarteLeer(
        "E-8/E-22: in :kern weder Aktion noch Feld, Typ oder Code für Löschen (ersetzt Eigenschaft P15)",
        modul("kern").filter { it.path.contains("/src/main/") }.flatMap { d ->
            val namen = d.classes().flatMap { k -> k.enumConstants.map { it.name } } +
                d.classesAndInterfacesAndObjects().map { it.name } +
                d.properties(includeNested = true).map { it.name }
            namen.filter { n -> LOESCHNAMEN.any { n.contains(it, ignoreCase = true) } }.map { "${d.path}: $it" }
        },
    )

    @Test
    fun `keine Simulatoren in main`() = erwarteLeer(
        "src/main ohne Simulator/Simulation, Debug-Hilfen nur in src/debug (Plan §6.4 Regel 8)",
        produktion().filter { d ->
            d.name.contains("Simulat") || d.classesAndInterfacesAndObjects().any { it.name.contains("Simulat") }
        }.map { it.path },
    )

    @Test
    fun `hoechstens drei Activities und nur in app`() {
        val activities = produktion().flatMap { d ->
            d.classes().filter { k -> k.parents().any { it.name.endsWith("Activity") } }.map { d.moduleName to it.name }
        }
        assertTrue(activities.all { it.first == "app" }) { "Activity außerhalb von :app: $activities" }
        assertTrue(activities.size <= MAX_ACTIVITIES) { "mehr als $MAX_ACTIVITIES Activities (Plan §3.3): $activities" }
    }

    @Test
    fun `Systemplanung und Empfaenger nur in laufzeit`() = erwarteLeer(
        "AlarmManager/WorkManager/JobScheduler/ContentObserver/registerReceiver nur in :laufzeit (Plan §6.4 Regel 5)",
        produktion().filter { it.moduleName != "laufzeit" }.flatMap { d ->
            val importe = d.imports.map { it.name }.filter { n -> NUR_LAUFZEIT_IMPORTE.any { n.startsWith(it) } }
            val aufruf = if (d.text.contains("registerReceiver(")) listOf("registerReceiver(") else emptyList()
            (importe + aufruf).map { "${d.path}: $it" }
        },
    )

    private companion object {
        const val PRUEFMODUL = "pruefung-architektur"
        const val MAX_ACTIVITIES = 3
        val KERN_ERLAUBT = listOf("kotlin.", "kotlinx.serialization.", "de.ble1st.vigil.kern.")
        val GEHEIMNISTRAEGER = setOf("PinNachweis", "Code", "PinHash")
        val VERBOTEN_FUER_UI = listOf(
            "de.ble1st.vigil.daten", "de.ble1st.vigil.geraet", "de.ble1st.vigil.waechter", "de.ble1st.vigil.laufzeit",
        )

        // Zusammengesetzt, damit dieser Test sich nicht selbst findet.
        val LOESCHAUFRUFE = listOf("wipe" + "Data", "wipe" + "Device")
        val LOESCHNAMEN = listOf("loesch", "wipe")
        val NUR_LAUFZEIT_IMPORTE = listOf(
            "android.app.AlarmManager", "androidx.work.", "android.app.job.", "android.database.ContentObserver",
        )
    }
}
