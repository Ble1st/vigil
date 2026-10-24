package de.ble1st.vigil.laufzeit

import de.ble1st.vigil.kern.ports.Uhr
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.takt.Abgleichbericht
import de.ble1st.vigil.laufzeit.takt.Autozeitwache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B-5 (Emulatortest 23.10.2026): Auf API 35 sperrt `auto_time` den Schalter „Uhrzeit automatisch einstellen“ nicht.
 * Schaltet ihn jemand ab, stößt die Wache sofort den Soll-Abgleich an – nur wenn `auto_time` im Soll ist und der Wert
 * wirklich „aus“ liest; ein Wechsel auf „an“ (auch Vigils eigene Reparatur) bleibt ohne Lauf.
 */
class AutozeitwacheTest {
    private class Testuhr(var lauf: Long = 1_000L) : Uhr {
        override fun wandMs(): Long = 5_000L

        override fun laufMs(): Long = lauf
    }

    private var aus: Boolean? = true
    private var imSoll = true
    private var laeufe = 0
    private val uhr = Testuhr()
    private val wache = Autozeitwache(
        { aus },
        { imSoll },
        {
            laeufe++
            Abgleichbericht(null, null, null)
        },
        uhr,
    )

    private fun signal(s: Signal) = Systemereignis(s, 5_000L, uhr.lauf)

    @Test
    fun `abgeschaltet und im Soll - sofort ein Soll-Abgleich`() {
        val zeile = wache.bearbeiten()
        assertEquals(1, laeufe)
        assertTrue(zeile.orEmpty(), zeile.orEmpty().startsWith("automatische Zeit aus, im Soll"))
    }

    @Test
    fun `an, nicht im Soll oder unlesbar - kein Lauf`() {
        aus = false
        assertNull(wache.bearbeiten())
        aus = null
        assertNull(wache.bearbeiten())
        aus = true
        imSoll = false
        assertNull(wache.bearbeiten())
        assertEquals(0, laeufe)
    }

    @Test
    fun `mehrfache Rueckrufe zu einer Aenderung - ein Lauf je Pause, danach wieder`() {
        wache.bearbeiten()
        uhr.lauf += 200
        assertTrue(wache.bearbeiten().orEmpty().contains("lief eben erst"))
        assertEquals(1, laeufe)
        uhr.lauf += Autozeitwache.PAUSE_MS
        wache.bearbeiten()
        assertEquals(2, laeufe)
    }

    @Test
    fun `andere Signale beachtet die Wache nicht`() {
        // (empfangen schreibt bei AUTO_ZEIT eine Logzeile – hier ohne Android-Laufzeit nur das fremde Signal.)
        wache.empfangen(signal(Signal.ZEIT_GEAENDERT))
        assertEquals(0, laeufe)
    }

    @Test
    fun `Ausnahme im Abgleich bricht nichts ab`() {
        val w = Autozeitwache({ true }, { true }, { error("kaputt") }, uhr)
        assertTrue(w.bearbeiten().orEmpty().contains("Ausnahme"))
    }
}
