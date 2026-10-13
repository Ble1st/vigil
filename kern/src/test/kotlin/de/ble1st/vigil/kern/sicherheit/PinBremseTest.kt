package de.ble1st.vigil.kern.sicherheit

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PinBremseTest {
    private val t0 = Zeitpunkt(wandMs = 1_800_000_000_000L, laufMs = 5_000_000L, boot = 3)

    private fun nach(n: Int, jetzt: Zeitpunkt = t0): Bremsstand =
        (1..n).fold(Bremsstand()) { s, _ -> PinBremse.fehlversuch(s, jetzt) }

    @Test
    fun `vier freie Versuche, dann 30 s, 1 min, 2 min … hoechstens 15 min (wie Warden)`() {
        assertEquals(listOf(0L, 0L, 0L, 0L), (1..4).map { PinBremse.sperrdauer(it) })
        assertEquals(listOf(30_000L, 60_000L, 120_000L, 240_000L, 480_000L, 900_000L, 900_000L),
            (5..11).map { PinBremse.sperrdauer(it) })
        assertEquals(PinBremse.HOECHSTE_SPERRE_MS, PinBremse.sperrdauer(Int.MAX_VALUE))
    }

    @Test
    fun `Sperre laeuft auf beiden Uhren, Erfolg setzt zurueck`() {
        val s = nach(5)
        assertEquals(30_000L, PinBremse.pruefen(s, t0).restMs)
        val spaeter = t0.copy(wandMs = t0.wandMs + 10_000, laufMs = t0.laufMs + 10_000)
        assertEquals(20_000L, PinBremse.pruefen(s, spaeter).restMs)
        // Wanduhr vorgestellt: die Laufuhr hält die Sperre.
        assertEquals(20_000L, PinBremse.pruefen(s, spaeter.copy(wandMs = t0.wandMs + 3_600_000)).restMs)
        assertFalse(PinBremse.pruefen(PinBremse.erfolg(), t0).gesperrt)
    }

    @Test
    fun `zurueckgestellte Wanduhr sperrt nie laenger als die Sperrdauer`() {
        val s = nach(5)
        // Neustart (anderer Boot): die Laufuhr sagt nichts, die zurückgestellte Wanduhr deckelt auf die Dauer.
        val zurueck = t0.copy(wandMs = t0.wandMs - 365L * 24 * 3_600_000, laufMs = t0.laufMs + 40_000, boot = 4)
        assertEquals(30_000L, PinBremse.pruefen(s, zurueck).restMs)
    }

    @Test
    fun `P-09 im selben Boot entscheidet die Laufuhr - Zurueckstellen laesst die Sperre nicht aufleben`() {
        val s = nach(5) // 30 s
        val abgelaufen = t0.copy(laufMs = t0.laufMs + 31_000, wandMs = t0.wandMs + 31_000)
        assertFalse(PinBremse.pruefen(s, abgelaufen).gesperrt)
        val zurueck = abgelaufen.copy(wandMs = t0.wandMs - 3_600_000)
        assertFalse(PinBremse.pruefen(s, zurueck).gesperrt)
        // Vorstellen verkürzt sie ebenfalls nicht.
        val vor = t0.copy(laufMs = t0.laufMs + 10_000, wandMs = t0.wandMs + 3_600_000)
        assertEquals(20_000L, PinBremse.pruefen(s, vor).restMs)
    }

    @Test
    fun `Neustart startet die Sperre in voller Laenge neu`() {
        val s = nach(6)
        val nachNeustart = Zeitpunkt(wandMs = t0.wandMs + 50_000, laufMs = 1_000, boot = 4)
        val a = PinBremse.pruefen(s, nachNeustart)
        assertEquals(60_000L, a.restMs)
        assertEquals(4L, a.stand.boot)
        val etwasSpaeter = nachNeustart.copy(laufMs = 30_000, wandMs = nachNeustart.wandMs + 29_000)
        assertTrue(PinBremse.pruefen(a.stand, etwasSpaeter).gesperrt)
    }

    @Test
    fun `abgelaufene Sperre lebt nach einem Neustart nicht wieder auf (Bugfind M6)`() {
        val s = nach(5) // 30 s Sperre bei t0
        // Beide Uhren abgelaufen.
        val abgelaufen = Zeitpunkt(wandMs = t0.wandMs + 31_000, laufMs = t0.laufMs + 31_000, boot = 3)
        val a = PinBremse.pruefen(s, abgelaufen)
        assertFalse(a.gesperrt)
        assertEquals(s, a.stand)
        // Neustart nach dem Ablauf: keine Erneuerung in voller Länge (sonst Sperre nach jedem Boot).
        val nachNeustart = abgelaufen.copy(laufMs = 1_000, boot = 4)
        val b = PinBremse.pruefen(a.stand, nachNeustart)
        assertFalse(b.gesperrt) { "abgelaufene Sperre darf nicht re-armed werden: $b" }
        assertEquals(a.stand, b.stand)
        // Eine noch laufende Sperre wird dagegen erneuert (siehe Test oben).
        val laufend = PinBremse.pruefen(s, t0.copy(boot = 4, laufMs = 1_000))
        assertTrue(laufend.gesperrt)
        assertEquals(30_000L, laufend.restMs)
    }
}
