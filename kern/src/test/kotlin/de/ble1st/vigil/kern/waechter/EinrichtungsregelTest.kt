package de.ble1st.vigil.kern.waechter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M7-Gesamttest Befund 1: ein Schritt, der ohne Geräteverwaltung wirft, wartet; mit Device Owner: Ausfall. */
class EinrichtungsregelTest {
    private val bereit = Verwaltung(deviceOwner = true, adminAktiv = true)

    @Test
    fun `bereit nur mit Device Owner und aktivem Admin`() {
        assertTrue(bereit.bereit)
        assertFalse(Verwaltung(deviceOwner = false, adminAktiv = true).bereit)
        assertFalse(Verwaltung(deviceOwner = true, adminAktiv = false).bereit)
        assertFalse(Verwaltung(deviceOwner = false, adminAktiv = false).bereit)
    }

    @Test
    fun `SecurityException ohne Device Owner wartet, mit Device Owner Ausfall, ohne Fehler Erfolg`() {
        val se = SecurityException("No active admin")
        val w = assertInstanceOf(
            Schrittfolge.Wartet::class.java,
            Einrichtungsregel.bewerten(se, Verwaltung(deviceOwner = false, adminAktiv = true)),
        )
        assertEquals("SecurityException: No active admin", w.grund)
        assertInstanceOf(Schrittfolge.Wartet::class.java, Einrichtungsregel.bewerten(se, null))
        assertInstanceOf(Schrittfolge.Ausfall::class.java, Einrichtungsregel.bewerten(se, bereit))
        assertEquals(Schrittfolge.Erfolg, Einrichtungsregel.bewerten(null, null))
    }
}
