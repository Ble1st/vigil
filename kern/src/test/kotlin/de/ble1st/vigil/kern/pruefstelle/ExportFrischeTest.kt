package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.testing.Beispiele
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** L1-Trio: Frische des letzten Exports gegen die Wanduhr – Plausibilitätsgrenzen ([L01Trio.exportFrisch]). */
class ExportFrischeTest {
    private val jetzt = 1_800_000_000_000L
    private val hoechstalter = L01Trio.EXPORT_HOECHSTALTER_MS

    private fun frisch(export: Long?, jetztWand: Long = jetzt) =
        L01Trio.exportFrisch(Beispiele.fakten().copy(letzterExportWandMs = export, jetztWandMs = jetztWand))

    @Test
    fun `junger Export ist frisch, die Grenze selbst nicht mehr`() {
        assertTrue(frisch(jetzt))
        assertTrue(frisch(jetzt - hoechstalter + 1))
        assertFalse(frisch(jetzt - hoechstalter))
        assertFalse(frisch(jetzt - hoechstalter - 1))
    }

    @Test
    fun `nie exportiert ist nicht frisch`() {
        assertFalse(frisch(null))
    }

    @Test
    fun `Export in der Zukunft ist nicht frisch - auch um eine Millisekunde`() {
        assertFalse(frisch(jetzt + 1))
        assertFalse(frisch(jetzt + hoechstalter))
        assertFalse(frisch(Long.MAX_VALUE))
    }

    @Test
    fun `nicht positive Zeitstempel sind nicht plausibel - Epoche null und beschaedigte Werte`() {
        assertFalse(frisch(0L, jetztWand = hoechstalter - 1))
        assertFalse(frisch(-1L, jetztWand = 10L))
        assertFalse(frisch(Long.MIN_VALUE))
        // Gegenprobe: ein kleiner, aber positiver Zeitstempel bei kleiner Uhr bleibt frisch.
        assertTrue(frisch(1L, jetztWand = 10L))
    }

    @Test
    fun `Ueberlauf der Differenz ist nicht frisch`() {
        assertFalse(frisch(export = Long.MIN_VALUE + 1, jetztWand = Long.MAX_VALUE))
    }
}
