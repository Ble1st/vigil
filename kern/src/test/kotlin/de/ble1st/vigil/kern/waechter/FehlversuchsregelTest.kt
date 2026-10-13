package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Die reine Fehlversuchs-Regel (#32, Warden `LoginWatchdog`) direkt, ohne Wächter und Ports. */
class FehlversuchsregelTest {
    @Test
    fun `erster Fehlversuch unter der Schwelle - nur FEHLVERSUCH, Zeit gemerkt`() {
        val b = Fehlversuchsregel.falsch(Fehlversuchsstand(), schwelle = 5, wandMs = 1_000L)
        assertEquals(Fehlversuchsstand(anzahl = 1, ersterWandMs = 1_000L, schwelleGemeldet = false), b.stand)
        assertEquals(listOf(Ereignisart.FEHLVERSUCH), b.arten)
    }

    @Test
    fun `die Schwelle ist erreicht - FEHLVERSUCH dann FEHLVERSUCHE_SCHWELLE, Merker gesetzt`() {
        val vor = Fehlversuchsstand(anzahl = 4, ersterWandMs = 10L)
        val b = Fehlversuchsregel.falsch(vor, schwelle = 5, wandMs = 99L)
        assertEquals(5, b.stand.anzahl)
        assertTrue(b.stand.schwelleGemeldet)
        assertEquals(listOf(Ereignisart.FEHLVERSUCH, Ereignisart.FEHLVERSUCHE_SCHWELLE), b.arten)
    }

    @Test
    fun `E-82 - jeder weitere Fehlversuch ueber der Schwelle loest erneut aus`() {
        var s = Fehlversuchsstand(anzahl = 4)
        repeat(4) { i ->
            val b = Fehlversuchsregel.falsch(s, schwelle = 5, wandMs = 100L + i)
            assertEquals(listOf(Ereignisart.FEHLVERSUCH, Ereignisart.FEHLVERSUCHE_SCHWELLE), b.arten)
            s = b.stand
        }
        assertEquals(8, s.anzahl)
    }

    @Test
    fun `der erste Zeitpunkt der Folge bleibt, auch ueber die Schwelle hinaus`() {
        var s = Fehlversuchsstand()
        for (i in 0 until 7) s = Fehlversuchsregel.falsch(s, schwelle = 5, wandMs = 1_000L + i).stand
        assertEquals(1_000L, s.ersterWandMs)
        assertTrue(s.schwelleGemeldet)
    }

    @Test
    fun `Schwelle 1 loest schon beim ersten Fehlversuch aus, Schwelle 0 und negativ ebenfalls`() {
        for (schwelle in listOf(1, 0, -3)) {
            val b = Fehlversuchsregel.falsch(Fehlversuchsstand(), schwelle, wandMs = 5L)
            assertTrue(Ereignisart.FEHLVERSUCHE_SCHWELLE in b.arten) { "Schwelle $schwelle" }
        }
    }

    @Test
    fun `richtige Entsperrung setzt die Folge zurueck - Standardstand`() {
        assertEquals(Fehlversuchsstand(), Fehlversuchsregel.richtig())
        val danach = Fehlversuchsregel.falsch(Fehlversuchsregel.richtig(), schwelle = 5, wandMs = 7L)
        assertEquals(1, danach.stand.anzahl)
        assertFalse(danach.stand.schwelleGemeldet)
        assertEquals(7L, danach.stand.ersterWandMs)
    }

    @Test
    fun `Standardschwelle ist 5 und die Regel ist rein`() {
        assertEquals(5, Fehlversuchsregel.STANDARD)
        val s = Fehlversuchsstand(anzahl = 2, ersterWandMs = 3L)
        assertEquals(Fehlversuchsregel.falsch(s, 5, 9L), Fehlversuchsregel.falsch(s, 5, 9L))
        assertEquals(2, s.anzahl)
    }
}
