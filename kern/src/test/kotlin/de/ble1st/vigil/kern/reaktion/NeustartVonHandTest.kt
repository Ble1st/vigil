package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.protokoll.Eintragstyp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Neustart-Kachel (M3 Dl. 3): derselbe Neustart-Weg wie die Reaktion, Anruf-Regel zuerst. */
class NeustartVonHandTest {
    private val w = ReaktionsWelt()

    @Test
    fun `bei laufendem oder unlesbarem Anruf verweigert, kein Neustart, kein Merker`() {
        listOf(true, null).forEach { anruf ->
            w.zustand.anruf = anruf
            assertEquals(Handneustart.ANRUF, w.reaktionen.neustartVonHand("Kachel"))
        }
        assertTrue(w.laufzeit.aufrufe.isEmpty())
        assertNull(w.merker.marke)
        assertTrue(w.buch.eintraege.all { it.typ == Eintragstyp.REAKTION && it.inhalt.contains("übersprungen") })
    }

    @Test
    fun `ohne Anruf - Merker, Protokollzeile, dann Neustart`() {
        assertEquals(Handneustart.AUSGELOEST, w.reaktionen.neustartVonHand("Kachel"))
        assertEquals(listOf("neustart"), w.laufzeit.aufrufe)
        assertEquals(w.zustand.boot, w.merker.marke?.boot)
        assertEquals(Eintragstyp.REAKTION, w.buch.eintraege.single().typ)
    }

    @Test
    fun `Merker nicht schreibbar oder Neustart abgelehnt - alter Merker gilt`() {
        w.merker.schreibenScheitert = true
        assertEquals(Handneustart.MERKER, w.reaktionen.neustartVonHand("Kachel"))
        assertTrue(w.laufzeit.aufrufe.isEmpty())
        w.merker.schreibenScheitert = false
        w.laufzeit.anruf = true
        assertEquals(Handneustart.FEHLGESCHLAGEN, w.reaktionen.neustartVonHand("Kachel"))
        assertNull(w.merker.marke)
    }
}
