package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **U-B1 (Emulator-Feature-Test 8, 1.1.8): Bremse gegen Startschleifen der Kiosk-Fläche.** Die Schleife von 1.1.7
 * (≈ 28 neue Instanzen je Sekunde, Logcat `lc/u1-loop-final.log`: 144 Alias-Starts nach 5 s) wird nach
 * [Startschleife.SCHWELLE] Starts erkannt – genau **einmal**, auch wenn sie minutenlang weiterläuft; erst nach einer
 * ganzen Fensterlänge Ruhe ist die Bremse wieder scharf. Der Normalbetrieb (Kiosk-Start, Prozess-Tod,
 * Konfigurationswechsel; „Home“ erzeugt keine Instanz) löst nie aus.
 */
class StartschleifeTest {
    @Test
    fun `die Schleife von 1_1_7 - nach 10 Starts in 0,4 s erkannt, danach genau einmal, auch nach 7 s`() {
        val s = Startschleife()
        var zeit = 5_000L
        val treffer = mutableListOf<Int>()
        repeat(28 * 7) { n ->
            if (s.melden(zeit)) treffer += n + 1
            zeit += 1_000L / 28
        }
        assertEquals(listOf(Startschleife.SCHWELLE), treffer)
        assertTrue((Startschleife.SCHWELLE - 1) * (1_000L / 28) < 400L)
    }

    @Test
    fun `Normalbetrieb - Kiosk-Start, Prozess-Tod, Konfigurationswechsel loesen nie aus`() {
        val s = Startschleife()
        // Kiosk ein, zwei Sprachwechsel, Dunkelmodus, ein Prozess-Tod: fünf Instanzen in einer Minute.
        listOf(0L, 4_000L, 9_000L, 20_000L, 55_000L).forEach { assertFalse(s.melden(it)) }
        // Neun Starts im Fenster sind noch keine Schleife.
        val t = 100_000L
        repeat(Startschleife.SCHWELLE - 1) { assertFalse(s.melden(t + it)) }
    }

    @Test
    fun `nach einer ganzen Fensterlaenge Ruhe wieder scharf, rueckwaerts laufende Zeit beginnt neu`() {
        val s = Startschleife()
        repeat(Startschleife.SCHWELLE) { s.melden(1_000L) }
        assertFalse(s.melden(1_001L), "gemeldet – schweigt während der Schleife")
        val ruhe = 1_001L + Startschleife.FENSTER_MS
        val zweite = (0 until Startschleife.SCHWELLE).map { s.melden(ruhe + it) }
        assertEquals(listOf(true), zweite.filter { it })
        assertTrue(zweite.last())
        // Uhrsprung rückwärts (nur in Tests denkbar): neu zählen, nie ein Fehlalarm.
        assertFalse(s.melden(0L))
        assertEquals(1, s.anzahl)
    }

    @Test
    fun `Grund - fester Kern-Text mit Schwelle und Fenster`() {
        assertEquals("Kiosk-Bildschirm: Startgrenze 10 in 10 s erreicht", Startschleife.grund())
    }

    /**
     * Eigenschaft über zufällige Abstände: gemeldet wird **nur**, wenn im Fenster bis zu diesem Start mindestens
     * [Startschleife.SCHWELLE] Starts liegen, und zwischen zwei Meldungen liegt stets eine Ruhe von einer
     * Fensterlänge. Abstände über ≈ 1,1 s melden nie (9 Abstände > 10 s).
     */
    @Test
    fun `Eigenschaft - gemeldet nur bei SCHWELLE Starts im Fenster und hoechstens einmal je Schleife`() {
        var gemeldet = 0
        Eigenschaft.fuerAlle(Arb.list(Arb.long(0L, 3_000L), 1..80), Arb.int(0, 1)) { abstaende, ruhig ->
            val s = Startschleife()
            val zeiten = mutableListOf<Long>()
            var zeit = 0L
            var letzteMeldung: Int? = null
            abstaende.forEachIndexed { i, a ->
                zeit += if (ruhig == 1) a + 1_112L else a
                zeiten += zeit
                if (s.melden(zeit)) {
                    gemeldet++
                    val imFenster = zeiten.count { zeit - it < Startschleife.FENSTER_MS }
                    assertTrue(imFenster >= Startschleife.SCHWELLE) { "gemeldet mit $imFenster" }
                    assertTrue(ruhig == 0) { "Fehlalarm bei ruhigen Abständen" }
                    letzteMeldung?.let { vorher ->
                        val ruhe = (vorher + 1..i).any { j -> zeiten[j] - zeiten[j - 1] >= Startschleife.FENSTER_MS }
                        assertTrue(ruhe) { "zweite Meldung ohne Ruhe" }
                    }
                    letzteMeldung = i
                }
            }
        }
        assertTrue(gemeldet > 0)
    }
}
