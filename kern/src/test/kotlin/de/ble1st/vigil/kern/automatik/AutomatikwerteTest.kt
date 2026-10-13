package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.kern.modell.Einstellwerte
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Seite Automatik (M5 Dl. 4, E-86): geänderte Werte planen genau ihre Termine neu. */
class AutomatikwerteTest {
    @Test
    fun `geaenderte Werte nennen sich und planen ihre Termine neu`() {
        val alt = Einstellwerte()
        assertTrue(Automatikwerte.neuZuPlanen(alt, alt).isEmpty())
        assertTrue(Automatikwerte.unterschied(alt, alt).isEmpty())
        val neu =
            alt.copy(inaktivitaetMinuten = 30, neustartMinute = 120, offlineSchwellen = setOf(15), funkAusBt = true)
        assertEquals(
            setOf(Alarmart.INAKTIVITAET, Alarmart.TAEGLICHER_NEUSTART, Alarmart.OFFLINE_PRUEFUNG, Alarmart.FUNK_AUS),
            Automatikwerte.neuZuPlanen(alt, neu),
        )
        assertEquals(4, Automatikwerte.unterschied(alt, neu).size)
        // Schwelle/SIM/USB-Hardware: Wirkung beim nächsten Eingang, kein Termin.
        val ohne = alt.copy(fehlversuchSchwelle = 3, simNotschalter = true, usbHardware = true)
        assertTrue(Automatikwerte.neuZuPlanen(alt, ohne).isEmpty())
        assertEquals(3, Automatikwerte.unterschied(alt, ohne).size)
        // V-2: der Hotspot-Wert ist ein benannter Unterschied, plant aber keinen Termin.
        val hotspot = alt.copy(hotspotBeiSperre = true)
        assertTrue(Automatikwerte.neuZuPlanen(alt, hotspot).isEmpty())
        assertEquals(listOf("Hotspot bei Sperre behalten an"), Automatikwerte.unterschied(alt, hotspot))
    }
}
