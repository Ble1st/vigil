package de.ble1st.vigil.pruefung

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.container.KoScope
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * M6 Dl. 2 (Export, E-38, E-91): eigene Datei, damit `ArchitekturTest` nicht weiter wächst. Gleiche Hilfen
 * (`nurCode`) wie dort.
 */
class ExportRegelnTest {
    private val projekt: KoScope = Konsist.scopeFromProject()

    private fun produktion(): List<KoFileDeclaration> =
        projekt.files.filter { it.moduleName != PRUEFMODUL && it.path.contains("/src/main/") }

    private fun erwarteLeer(regel: String, verstoesse: List<String>) =
        assertTrue(verstoesse.isEmpty()) { "$regel:\n" + verstoesse.joinToString("\n") }

    /**
     * E-91: Der Kiosk-Ausstieg ist die **einzige** Ausnahme zu E-29 – der Vermerk „E-91“ steht in `src/main` nur im
     * `Kioskpfad` (Verhalten belegt `KioskTest` „E-91 …“).
     */
    @Test
    fun `E-91 einzige Ausnahme zu E-29 nur im Kioskpfad`() {
        val treffer = produktion().filter { it.text.contains("E-91") }.map { it.path }
        erwarteLeer("E-91 (Ausnahme zu E-29) nur in $KIOSKPFAD", treffer.filterNot { it.endsWith(KIOSKPFAD) })
        assertTrue(treffer.any { it.endsWith(KIOSKPFAD) }) { "Kioskpfad ohne E-91-Vermerk" }
    }

    /** SAF-Dateiwahl (`CreateDocument`/`OpenDocument`) nur in der Oberfläche (`:ui`) und in `:app`. */
    @Test
    fun `SAF-Dateiwahl nur in ui und app`() {
        val treffer = produktion().filter { d -> SAF.containsMatchIn(nurCode(d.text)) }
        erwarteLeer(
            "CreateDocument/OpenDocument nur in :ui und :app",
            treffer.filterNot { it.moduleName == "ui" || it.moduleName == "app" }.map { it.path },
        )
    }

    /**
     * E-38: Die Schlüssel-Neuanlage läuft nur über den Ausweg – `ausweg.ausfuehren(` in `src/main` nur im
     * `Exportdienst`, und der prüft Bestätigungswort **und** frische PIN (`Bestaetigungswort.passt(`, `mitPin(`);
     * `archivieren(` nur im `Schluesselausweg`; der Protokollschlüssel wird in `src/main` nur in `Daten` gelöscht.
     */
    @Test
    fun `E-38 Schluessel-Neuanlage nur im Ausweg mit Wort und PIN`() {
        val aufrufer = produktion().filter { d -> AUSWEG.containsMatchIn(nurCode(d.text)) }
        val fremd = aufrufer.filterNot { it.path.endsWith(EXPORTDIENST) }.map { it.path }
        erwarteLeer("ausweg.ausfuehren( nur in $EXPORTDIENST", fremd)
        val dienst = aufrufer.single { it.path.endsWith(EXPORTDIENST) }
        assertTrue("Bestaetigungswort.passt(" in dienst.text && ".mitPin(" in dienst.text) { "E-38 ohne Wort und PIN" }
        val archiv = produktion().filter { d -> ARCHIVIEREN.containsMatchIn(nurCode(d.text)) }.map { it.path }
        erwarteLeer("archivieren( nur in $AUSWEG_DATEI", archiv.filterNot { it.endsWith(AUSWEG_DATEI) })
        val loeschen = produktion().filter { d -> SCHLUESSEL_LOESCHEN.containsMatchIn(d.text) }.map { it.path }
        erwarteLeer("Protokollschlüssel löschen nur in $DATEN", loeschen.filterNot { it.endsWith(DATEN) })
    }

    private fun nurCode(text: String): String = text
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), " ")
        .replace(Regex("//[^\\n]*"), " ")
}

private const val PRUEFMODUL = "pruefung-architektur"
private val SAF = Regex("""\b(CreateDocument|OpenDocument)\b""")
private val AUSWEG = Regex("""\bausweg\.ausfuehren\(""")
private val ARCHIVIEREN = Regex("""\.archivieren\(""")
private val SCHLUESSEL_LOESCHEN = Regex("""loeschen\(\s*KeystoreProtokollSchluessel\.ALIAS""")
private const val EXPORTDIENST = "/app/src/main/java/de/ble1st/vigil/Exportdienst.kt"
private const val AUSWEG_DATEI = "/daten/src/main/kotlin/de/ble1st/vigil/daten/protokoll/Schluesselausweg.kt"
private const val DATEN = "/daten/src/main/kotlin/de/ble1st/vigil/daten/Daten.kt"
private const val KIOSKPFAD = "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kioskpfad.kt"
