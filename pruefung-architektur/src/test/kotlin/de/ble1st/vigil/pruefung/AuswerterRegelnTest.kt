package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Auswerter „Netzverkehr“ und Entsperr-Chronik: Aufbewahrung als Konstante ≤ 30 Tage, die Speicher schreiben nur
 * durch das Fenster von `:kern`, und keine der beiden Dateien gelangt in Export oder Protokoll.
 */
class AuswerterRegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != "pruefung-architektur" && it.path.contains("/src/main/") }

    private fun datei(endung: String): String = produktion().single { it.path.endsWith(endung) }.text

    @Test
    fun `Aufbewahrung der Auswerter hoechstens 30 Tage als Konstante`() {
        listOf(NETZVERKEHR, ENTSPERRCHRONIK).forEach { p ->
            val tage = AUFBEWAHRUNG.find(datei(p))?.groupValues?.get(1)?.toInt()
            assertTrue(tage != null && tage <= HOECHST_TAGE) { "$p: AUFBEWAHRUNG_TAGE = $tage" }
        }
    }

    @Test
    fun `Speicher schreiben nur durch das Fenster`() {
        assertTrue("Netzverkehr.beschneiden(" in datei(NETZ_SPEICHER)) { "Netzverkehr ohne Fenster" }
        assertTrue("Entsperrchronik.aufnehmen(" in datei(ENTSPERR_SPEICHER)) { "Entsperr-Chronik ohne Fenster" }
    }

    /** Domains und Entsperrzeiten verlassen das Gerät nicht: der Export (Daten, Dienst) kennt beide Dateien nicht. */
    @Test
    fun `Export kennt weder Netzverkehr noch Entsperr-Chronik`() {
        val export = produktion().filter { f -> EXPORT.any { f.path.endsWith(it) } }
        assertTrue(export.size == EXPORT.size) { "Exportdateien nicht gefunden: ${export.map { it.path }}" }
        val treffer = export.filter { f -> VERBOTEN.containsMatchIn(f.text) }.map { it.path }
        assertTrue(treffer.isEmpty()) { "Export nennt Auswerter-Daten: $treffer" }
    }
}

private const val HOECHST_TAGE = 30
private const val NETZVERKEHR = "/kern/src/main/kotlin/de/ble1st/vigil/kern/auswertung/Netzverkehr.kt"
private const val ENTSPERRCHRONIK = "/kern/src/main/kotlin/de/ble1st/vigil/kern/auswertung/Entsperrchronik.kt"
private const val NETZ_SPEICHER = "/daten/src/main/kotlin/de/ble1st/vigil/daten/speicher/NetzverkehrSpeicher.kt"
private const val ENTSPERR_SPEICHER = "/daten/src/main/kotlin/de/ble1st/vigil/daten/speicher/EntsperrSpeicher.kt"
private val EXPORT = listOf(
    "/daten/src/main/kotlin/de/ble1st/vigil/daten/export/Exporteur.kt",
    "/app/src/main/java/de/ble1st/vigil/Exportdienst.kt",
)
private val AUFBEWAHRUNG = Regex("""const val AUFBEWAHRUNG_TAGE: Int = (\d+)""")
private val VERBOTEN = Regex("""(?i)netzverkehr|entsperrung|entsperrchronik""")
