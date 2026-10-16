package de.ble1st.vigil.laufzeit

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Bootprobe
import de.ble1st.vigil.kern.waechter.BootspurWaechter
import de.ble1st.vigil.kern.waechter.Bootspurablage
import de.ble1st.vigil.kern.waechter.Bootspurquellen
import de.ble1st.vigil.kern.waechter.Bootspurstand
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Grundlinien
import de.ble1st.vigil.kern.waechter.Grundlinienablage
import de.ble1st.vigil.kern.waechter.Waechterumgebung
import de.ble1st.vigil.laufzeit.anker.Signal
import de.ble1st.vigil.laufzeit.anker.Systemereignis
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Shutdown-Marke (#37) am [Waechterbereich]: direkt aufrufbar (der Prozessanker setzt sie auf seinem eigenen Faden,
 * ohne hinter dem Strang zu warten, Befund 5) und über das Signal `HERUNTERFAHREN` weiter erreichbar.
 */
@RunWith(AndroidJUnit4::class)
class WaechterbereichTest {
    private class Spur(var stand: Bootspurstand? = null, var scheitert: Boolean = false) : Bootspurablage {
        override fun lesen(): Bootspurstand? = stand

        override fun schreiben(s: Bootspurstand): Result<Unit> {
            if (scheitert) return Result.failure(IllegalStateException("nicht schreibbar"))
            stand = s
            return Result.success(Unit)
        }
    }

    private class Linien : Grundlinienablage {
        private var g = Grundlinien()

        override fun lesen(): Grundlinien = g

        override fun schreiben(g: Grundlinien): Result<Unit> {
            this.g = g
            return Result.success(Unit)
        }
    }

    private val uhr = FakeUhr()
    private val spur = Spur()

    private fun bereich(boot: Long = 7L): Waechterbereich {
        val gesundheit = Gesundheit(Ablage(), uhr) {}
        val umgebung = Waechterumgebung(Linien(), gesundheit, {}, {}, uhr)
        val q = Bootspurquellen(
            leser = { Bootprobe(boot, sicherJetzt = false, sicherGesperrt = false) },
            ablage = spur,
            vigilNeustart = { null },
            vorNeustart = { null },
            paket = "de.ble1st.vigil",
            safeBootImSoll = { false },
        )
        return Waechterbereich(listOf(BootspurWaechter(q, umgebung)))
    }

    @Test
    fun `herunterfahren setzt die Shutdown-Marke direkt, idempotent`() {
        val b = bereich(boot = 7L)
        assertTrue(b.herunterfahren())
        assertEquals(7L, spur.stand?.sauber)
        assertTrue(b.herunterfahren())
        assertEquals(7L, spur.stand?.sauber)
    }

    @Test
    fun `herunterfahren - nicht schreibbar oder nicht verdrahtet liefert false, wirft nie`() {
        spur.scheitert = true
        assertFalse(bereich().herunterfahren())
        assertFalse(Waechterbereich(emptyList()).herunterfahren())
    }

    @Test
    fun `Signal HERUNTERFAHREN setzt dieselbe Marke ueber den Leser-Weg`() {
        val b = bereich(boot = 9L)
        b.empfangen(Systemereignis(Signal.HERUNTERFAHREN, uhr.wand, uhr.lauf))
        assertEquals(9L, spur.stand?.sauber)
    }

    @Test
    fun `BF-07 Paket-entfernt-Signal vergisst das Paket, ausser die Daten blieben erhalten`() {
        val vergessen = mutableListOf<String>()
        val b = Waechterbereich(emptyList()) { vergessen += it }
        fun entfernt(zusatz: Map<String, String>) =
            b.empfangen(Systemereignis(Signal.PAKET_ENTFERNT, uhr.wand, uhr.lauf, zusatz))
        entfernt(mapOf("paket" to "org.a", "datenWeg" to "true"))
        entfernt(mapOf("paket" to "org.b", "datenWeg" to "false"))
        entfernt(emptyMap())
        assertEquals(listOf("org.a"), vergessen)
        // Ein Fehler beim Vergessen wirft nicht aus dem Signalweg heraus.
        val kaputt = Waechterbereich(emptyList()) { error("nicht schreibbar") }
        kaputt.empfangen(Systemereignis(Signal.PAKET_ENTFERNT, uhr.wand, uhr.lauf, mapOf("paket" to "org.c")))
    }

    @Test
    fun `B-1 Paket-neu- und Paket-ersetzt-Signal melden das Paket vor den Waechtern, Entfernen nicht`() {
        val neu = mutableListOf<String>()
        val b = Waechterbereich(emptyList(), paketInstalliert = { neu += it })
        fun signal(s: Signal, paket: String?) =
            b.empfangen(Systemereignis(s, uhr.wand, uhr.lauf, paket?.let { mapOf("paket" to it) }.orEmpty()))
        signal(Signal.PAKET_NEU, "org.a")
        signal(Signal.PAKET_ERSETZT, "org.b")
        signal(Signal.PAKET_ENTFERNT, "org.c")
        signal(Signal.PAKET_NEU, null)
        assertEquals(listOf("org.a", "org.b"), neu)
        val kaputt = Waechterbereich(emptyList(), paketInstalliert = { error("kaputt") })
        kaputt.empfangen(Systemereignis(Signal.PAKET_NEU, uhr.wand, uhr.lauf, mapOf("paket" to "org.d")))
    }
}
