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
 * wirklich „aus“ liest; ein Wechsel auf „an“ (auch Vigils eigene Reparatur) bleibt ohne Lauf. C-1 (Nachtest
 * 24.10.2026): ein in die Pause gefallenes Abschalten holt genau ein Nachlauf nach der Pause nach.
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

    /** C-1: geplante Nachläufe (Verzögerung, Aufgabe) – der Test führt sie selbst aus. */
    private val geplant = mutableListOf<Pair<Long, () -> Unit>>()
    private val logzeilen = mutableListOf<String>()
    private val wache = Autozeitwache(
        { aus },
        { imSoll },
        {
            laeufe++
            aus = false // die Reparatur setzt den Wert wieder auf „an“
            Abgleichbericht(null, null, null)
        },
        uhr,
        nachholen = { ms, a -> geplant += ms to a },
        log = { logzeilen += it },
    )

    /** Den ältesten geplanten Nachlauf nach seiner Verzögerung ausführen. */
    private fun nachlaufAusfuehren() {
        val (ms, a) = geplant.removeAt(0)
        uhr.lauf += ms
        a()
    }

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
        aus = true
        uhr.lauf += 200
        assertTrue(wache.bearbeiten().orEmpty().contains("lief eben erst"))
        assertEquals(1, laeufe)
        uhr.lauf += Autozeitwache.PAUSE_MS
        wache.bearbeiten()
        assertEquals(2, laeufe)
    }

    @Test
    fun `C-1 erneut aus direkt nach der Reparatur - Nachlauf nach der Pause stellt her`() {
        wache.bearbeiten()
        assertEquals(1, laeufe)
        // Nutzer schaltet 400 ms nach der Reparatur wieder aus: in der Pause, also kein sofortiger Lauf …
        uhr.lauf += 400
        aus = true
        assertTrue(wache.bearbeiten().orEmpty().contains("Nachlauf in 600 ms"))
        assertEquals(1, laeufe)
        // … weitere Rückrufe in der Pause planen keinen zweiten Nachlauf.
        uhr.lauf += 100
        assertTrue(wache.bearbeiten().orEmpty().contains("steht schon aus"))
        assertEquals(1, geplant.size)
        assertEquals(600L, geplant.single().first)
        // Nach Ablauf der Pause: der Nachlauf liest „aus“ und repariert genau einmal.
        uhr.lauf -= 100
        nachlaufAusfuehren()
        assertEquals(2, laeufe)
        assertEquals(false, aus)
        assertTrue(logzeilen.toString(), logzeilen.single().startsWith("Nachlauf: automatische Zeit aus, im Soll"))
        // Kein Dauerfeuer: der Nachlauf plant keinen weiteren.
        assertTrue(geplant.isEmpty())
    }

    @Test
    fun `C-1 Nachlauf ohne Grund - Wert inzwischen an oder nicht mehr im Soll, kein Lauf`() {
        wache.bearbeiten()
        uhr.lauf += 300
        aus = true
        wache.bearbeiten()
        aus = false // Nutzer schaltet in der Pause selbst wieder an
        nachlaufAusfuehren()
        assertEquals(1, laeufe)
        uhr.lauf += 300
        aus = true
        wache.bearbeiten() // Pause abgelaufen ⇒ sofort, kein Nachlauf
        assertEquals(2, laeufe)
        uhr.lauf += 300
        aus = true
        wache.bearbeiten()
        imSoll = false
        nachlaufAusfuehren()
        assertEquals(2, laeufe)
        assertTrue(geplant.isEmpty())
        assertTrue(logzeilen.isEmpty())
    }

    @Test
    fun `C-1 Reparatur scheitert - der Nachlauf laeuft einmal, keine Schleife`() {
        var versuche = 0
        val plan = mutableListOf<() -> Unit>()
        val w = Autozeitwache(
            { true },
            { true },
            {
                versuche++
                Abgleichbericht(null, null, null)
            },
            uhr,
            nachholen = { _, a -> plan += a },
            log = {},
        )
        w.bearbeiten()
        uhr.lauf += 200
        w.bearbeiten()
        uhr.lauf += Autozeitwache.PAUSE_MS
        plan.removeAt(0)()
        assertEquals(2, versuche)
        // Der Wert bleibt „aus“, aber ohne neuen Beobachter-Ruf geschieht nichts mehr.
        assertTrue(plan.isEmpty())
    }

    @Test
    fun `andere Signale beachtet die Wache nicht`() {
        // (empfangen schreibt bei AUTO_ZEIT eine Logzeile – hier ohne Android-Laufzeit nur das fremde Signal.)
        wache.empfangen(signal(Signal.ZEIT_GEAENDERT))
        assertEquals(0, laeufe)
    }

    @Test
    fun `Ausnahme im Abgleich bricht nichts ab`() {
        val w = Autozeitwache({ true }, { true }, { error("kaputt") }, uhr, nachholen = { _, _ -> }, log = {})
        assertTrue(w.bearbeiten().orEmpty().contains("Ausnahme"))
    }
}
