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

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0), E-14a erweitert (nicht gelockert):** der Sperrverlauf hält höchstens 30
     * Tage (hier 48 h) und schreibt nur durch sein Fenster; Netzverkehr und Sperrverlauf gehen mit „Protokoll löschen“.
     */
    @Test
    fun `Sperrverlauf hoechstens 30 Tage, nur durch das Fenster, geht mit Protokoll loeschen`() {
        val stunden = STUNDEN.find(datei(SPERRVERLAUF))?.groupValues?.get(1)?.toInt()
        assertTrue(stunden != null && stunden <= HOECHST_TAGE * 24) { "AUFBEWAHRUNG_STUNDEN = $stunden" }
        assertTrue("Sperrverlaeufe.beschneiden(" in datei(SPERR_SPEICHER)) { "Sperrverlauf ohne Fenster" }
        val loeschen = LOESCHEN.find(datei(DATEN))?.value.orEmpty()
        listOf("netzprotokoll.loeschen()", "netzverkehr.loeschen()", "sperrverlauf.loeschen()").forEach {
            assertTrue(it in loeschen) { "„Protokoll löschen“ ohne $it" }
        }
    }

    /**
     * **F-Netzprotokoll-Auswertung (1.1.0):** Ereignis-Nutzlasten gehen in die Hash-Kette und den Export – der Wächter
     * nennt nie Ziel oder Port (er kennt die Felder gar nicht), seine Nutzlast besteht nur aus [NUTZLAST_ERLAUBT]; die
     * Meldung, der gespeicherte Stand und die Datei-Formen haben kein Feld für Adresse, Port oder Host.
     */
    @Test
    fun `Netzprotokoll-Auswertung - Nutzlast ohne Adresse, Port, Hostname, Stand ohne Adressfelder`() {
        val waechter = nurCode(datei(NETZ_WAECHTER))
        assertTrue(ZIEL_PORT.find(waechter) == null) { "Wächter liest Ziel/Port: ${ZIEL_PORT.find(waechter)?.value}" }
        val felder = NUTZLAST_FELD.findAll(waechter).map { it.groupValues[1] }.toSet()
        assertTrue(felder.isNotEmpty() && NUTZLAST_ERLAUBT.containsAll(felder)) { "Nutzlast-Felder $felder" }
        listOf(NETZAUSWERTUNG, NETZVERKEHR, NETZ_SPEICHER, NETZ_WAECHTER).forEach { p ->
            val t = nurCode(datei(p))
            assertTrue(ADRESSFELD.find(t) == null) { "$p deklariert ${ADRESSFELD.find(t)?.value}" }
        }
        // Der Vergleich mit Adressen und Ports steht nur in der Auswertung (im Speicher beim Stapel).
        assertTrue(ZIEL_PORT.find(nurCode(datei(NETZAUSWERTUNG))) != null)
    }

    /** F-Netzprotokoll-Auswertung (1.1.0): auch der Sperrverlauf steht nie im Export. */
    @Test
    fun `Export kennt den Sperrverlauf nicht`() {
        val export = produktion().filter { f -> EXPORT.any { f.path.endsWith(it) } }
        val treffer = export.filter { f -> Regex("(?i)sperrverlauf|netzauswertung").containsMatchIn(f.text) }
        assertTrue(treffer.isEmpty()) { "Export nennt den Sperrverlauf: ${treffer.map { it.path }}" }
    }

    /** Quelltext ohne Kommentare und Zeichenketten. */
    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("\"\"\"[\\s\\S]*?\"\"\""), " ")
        .replace(Regex("\"(?:\\\\.|[^\"\\\\])*\""), " ")
        .replace(Regex("//[^\\n]*"), " ")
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

// F-Netzprotokoll-Auswertung (1.1.0)
private const val SPERRVERLAUF = "/kern/src/main/kotlin/de/ble1st/vigil/kern/auswertung/Sperrverlauf.kt"
private const val SPERR_SPEICHER = "/daten/src/main/kotlin/de/ble1st/vigil/daten/speicher/SperrverlaufSpeicher.kt"
private const val DATEN = "/daten/src/main/kotlin/de/ble1st/vigil/daten/Daten.kt"
private const val NETZAUSWERTUNG = "/kern/src/main/kotlin/de/ble1st/vigil/kern/auswertung/Netzauswertung.kt"
private const val NETZ_WAECHTER = "/kern/src/main/kotlin/de/ble1st/vigil/kern/waechter/NetzauswertungWaechter.kt"
private val STUNDEN = Regex("""const val AUFBEWAHRUNG_STUNDEN: Int = (\d+)""")
private val LOESCHEN = Regex("""beimLoeschen = \{[\s\S]*?\n {8}\},""")
private val ZIEL_PORT = Regex("""\.(ziel|port)\b""")
private val NUTZLAST_FELD = Regex("""\b([A-Z][A-Z0-9_]*) to """)
private val NUTZLAST_ERLAUBT = setOf("PAKET", "NAME", "BEFUND", "ANZAHL", "BISHER", "MINUTEN", "DIENST")
private val ADRESSFELD = Regex("""\bva[lr] (ziel|port|adresse|adressen|host|hostname|ip)\b""")
