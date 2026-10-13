package de.ble1st.vigil.ui.suche

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reine JVM-Tests der Suchnormalisierung. */
class SuchnormalisierungTest {
    @Test
    fun `Umlaute, ss und Gross-Kleinschreibung werden gleich`() {
        val soll = "waechter"
        assertEquals(soll, Suchnormalisierung.normalisiere("Wächter"))
        assertEquals(soll, Suchnormalisierung.normalisiere("Waechter"))
        assertEquals(soll, Suchnormalisierung.normalisiere("WAECHTER"))
        assertEquals("strasse", Suchnormalisierung.normalisiere("Straße"))
    }

    @Test
    fun `Diakritika entfallen und Trennzeichen werden Leerzeichen`() {
        assertEquals("cafe", Suchnormalisierung.normalisiere("Café"))
        val soll = "usb debugging"
        assertEquals(soll, Suchnormalisierung.normalisiere("usb-debugging"))
        assertEquals(soll, Suchnormalisierung.normalisiere("usb_debugging"))
        assertEquals(soll, Suchnormalisierung.normalisiere("  USB   Debugging "))
        assertEquals("usb debugging adb", Suchnormalisierung.normalisiere("USB-Debugging (adb)"))
    }

    @Test
    fun `Normalisierung ist idempotent`() {
        listOf("Wächter für Zertifikate", "2G sperren", "  a--b__c ", "ÄÖÜß", "").forEach {
            val einmal = Suchnormalisierung.normalisiere(it)
            assertEquals(einmal, Suchnormalisierung.normalisiere(einmal))
        }
    }

    @Test
    fun `Woerter und Stoppwoerter`() {
        assertEquals(listOf("2g", "sperren"), Suchnormalisierung.woerter("2G sperren"))
        assertTrue(Suchnormalisierung.istStoppwort("sperren"))
        assertTrue(Suchnormalisierung.istStoppwort("block"))
        assertTrue(Suchnormalisierung.istStoppwort(Suchnormalisierung.normalisiere("für")))
        assertFalse(Suchnormalisierung.istStoppwort("kamera"))
    }

    @Test
    fun `Distanz zaehlt Einfuegen, Ersetzen und Vertauschen als eins`() {
        assertEquals(0, Suchnormalisierung.distanz("kamera", "kamera"))
        assertEquals(1, Suchnormalisierung.distanz("kammera", "kamera"))
        assertEquals(1, Suchnormalisierung.distanz("bluetoth", "bluetooth"))
        assertEquals(1, Suchnormalisierung.distanz("bluetooht", "bluetooth"))
        assertEquals(6, Suchnormalisierung.distanz("kamera", "kamerasperre"))
    }
}
