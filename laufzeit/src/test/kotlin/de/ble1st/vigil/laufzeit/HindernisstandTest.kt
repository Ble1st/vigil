package de.ble1st.vigil.laufzeit

import de.ble1st.vigil.kern.ereignis.Meldekanal
import de.ble1st.vigil.laufzeit.melder.Hindernis
import de.ble1st.vigil.laufzeit.melder.Hindernisart
import de.ble1st.vigil.laufzeit.melder.Hindernisstand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** **K-2 (Feature-Test 3, 1.1.3):** die Regeln der offenen Hindernisse des Melders (rein). */
class HindernisstandTest {
    private val gefahr = Hindernis(Hindernisart.KANAL, Meldekanal.GEFAHR)
    private val warnungen = Hindernis(Hindernisart.KANAL, Meldekanal.WARNUNGEN)
    private val postenGefahr = Hindernis(Hindernisart.POSTEN, Meldekanal.GEFAHR)

    @Test
    fun `eine gezeigte Meldung widerlegt nur die Hindernisse ihres Kanals, App aus und Grenze`() {
        val h = Hindernisstand()
        h.gescheitert(gefahr, "Kanal „Gefahr“ stummgeschaltet")
        h.gescheitert(Hindernis(Hindernisart.APP_AUS), "Benachrichtigungen nicht erlaubt")
        h.gescheitert(Hindernis(Hindernisart.GRENZE), "Grenze der Mitteilungen erreicht")
        h.gezeigt(Meldekanal.WARNUNGEN, herabgestuft = false)
        assertEquals(setOf(gefahr), h.hindernisse)
        h.gezeigt(Meldekanal.GEFAHR, herabgestuft = true)
        assertEquals("herabgestuft bleibt ein Hindernis", setOf(gefahr), h.hindernisse)
        h.gezeigt(Meldekanal.GEFAHR, herabgestuft = false)
        assertTrue(h.leer)
    }

    @Test
    fun `Probe ersetzt, was sie pruefen kann - Posten gescheitert bleibt`() {
        val h = Hindernisstand()
        h.gescheitert(gefahr, "Kanal „Gefahr“ stummgeschaltet")
        h.gescheitert(postenGefahr, "Posten gescheitert: SecurityException")
        h.probe(mapOf(warnungen to "Kanal „Warnungen“ stummgeschaltet"))
        assertEquals(setOf(postenGefahr, warnungen), h.hindernisse)
        h.probe(emptyMap())
        assertFalse(h.leer)
        h.gezeigt(Meldekanal.GEFAHR, herabgestuft = false)
        assertTrue(h.leer)
    }

    @Test
    fun `Grund nennt alle offenen in fester Reihenfolge, je Grund einmal`() {
        val h = Hindernisstand()
        assertEquals(null, h.grund())
        h.gescheitert(warnungen, "Kanal „Warnungen“ stummgeschaltet")
        h.gescheitert(Hindernis(Hindernisart.GRENZE), "Grenze der Mitteilungen erreicht")
        h.gescheitert(gefahr, "Kanal „Gefahr“ stummgeschaltet")
        assertEquals(
            "Kanal „Gefahr“ stummgeschaltet; Kanal „Warnungen“ stummgeschaltet; Grenze der Mitteilungen erreicht",
            h.grund(),
        )
    }
}
