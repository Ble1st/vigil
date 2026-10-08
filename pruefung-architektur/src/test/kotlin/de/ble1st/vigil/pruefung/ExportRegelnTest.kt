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
}

private const val PRUEFMODUL = "pruefung-architektur"
private const val KIOSKPFAD = "/kern/src/main/kotlin/de/ble1st/vigil/kern/aenderung/Kioskpfad.kt"
