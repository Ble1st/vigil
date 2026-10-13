package de.ble1st.vigil.kern.ereignis

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** E-59: genau drei Kanäle, Stufe → Kanal, HINWEIS ⇒ keine Benachrichtigung; Ziel beim Antippen. */
class MeldekanalTest {
    @Test
    fun `genau drei Kanaele mit festen IDs`() {
        assertEquals(listOf("gefahr", "warnungen", "bericht"), Meldekanal.entries.map { it.id })
    }

    @Test
    fun `Stufe waehlt den Kanal, HINWEIS postet nie, Ausfall ist Warnung`() {
        assertEquals(Meldekanal.GEFAHR, Meldekanal.fuer(Meldestufe.GEFAHR))
        assertEquals(Meldekanal.WARNUNGEN, Meldekanal.fuer(Meldestufe.WARNUNG))
        assertNull(Meldekanal.fuer(Meldestufe.HINWEIS))
        assertEquals(Meldekanal.WARNUNGEN, Meldekanal.AUSFALL)
        // Jede Ereignisart mit Standardstufe HINWEIS erzeugt keine Benachrichtigung (BILDSCHIRM_AUS, ENTSPERRT …).
        Ereignisart.entries.filter { it.stufe == Meldestufe.HINWEIS }.forEach { assertNull(Meldekanal.fuer(it.stufe)) }
    }

    @Test
    fun `Meldeziel - Waechter-Route hin und zurueck`() {
        assertEquals("Waechter/SOLL_ABGLEICH", Meldeziel.waechter("SOLL_ABGLEICH"))
        assertEquals("SOLL_ABGLEICH", Meldeziel.waechterId("Waechter/SOLL_ABGLEICH"))
        assertNull(Meldeziel.waechterId(Meldeziel.MELDUNGEN))
        assertNull(Meldeziel.waechterId("Waechter/"))
        assertNull(Meldeziel.waechterId("Waechter/GIBT_ES_NICHT"))
        assertNull(Meldeziel.waechterId("Waechter/<b>Fälschung</b>"))
    }
}
