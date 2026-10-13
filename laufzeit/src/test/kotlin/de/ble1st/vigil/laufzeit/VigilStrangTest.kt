package de.ble1st.vigil.laufzeit

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * V-16: `warten` ist **suspend** (keine `runBlocking`-Brücke mehr) und behält die `withTimeoutOrNull`-Semantik:
 * Ergebnis vom Strang (nie Hauptfaden), `null` bei Fristablauf (die Aufgabe läuft trotzdem zu Ende) oder
 * Ausnahme, FIFO und Überleben des Strangs bleiben erhalten.
 */
@RunWith(AndroidJUnit4::class)
class VigilStrangTest {
    private val strang = VigilStrang()

    @Test
    fun `warten liefert das Ergebnis und laeuft auf dem Strang, nie auf dem Hauptfaden`() = runBlocking {
        assertEquals(42, strang.warten(5_000) { 42 })
        assertTrue(strang.warten(5_000) { Looper.myLooper() != Looper.getMainLooper() } == true)
    }

    @Test
    fun `warten liefert null bei Fristablauf, die Aufgabe laeuft trotzdem zu Ende`() = runBlocking {
        val fertig = CountDownLatch(1)
        val ergebnis = strang.warten(50) {
            Thread.sleep(300)
            fertig.countDown()
            "zu Ende"
        }
        assertNull(ergebnis)
        assertTrue("Aufgabe läuft nach Fristablauf zu Ende", fertig.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun `warten liefert null bei Ausnahme, der Strang ueberlebt und bleibt FIFO`() = runBlocking {
        val reihenfolge = java.util.Collections.synchronizedList(mutableListOf<String>())
        strang.einreihen { reihenfolge += "vorher" }
        assertNull(strang.warten(5_000) { error("absichtlich") })
        strang.einreihen { reihenfolge += "nachher" }
        val ergebnis = strang.warten(5_000) {
            reihenfolge += "während"
            "ok"
        }
        assertEquals("ok", ergebnis)
        assertEquals(listOf("vorher", "nachher", "während"), reihenfolge)
    }

    @Test
    fun `wartenMitStatus unterscheidet Fertig, Frist und Fehler (Befund 5)`() = runBlocking {
        val fertig = strang.wartenMitStatus(5_000) { 42 }
        assertEquals(Wartergebnis.Fertig(42), fertig)
        // Auch ein null-Ergebnis ist Fertig – nicht mit Frist/Fehler zu verwechseln.
        assertEquals(Wartergebnis.Fertig(null), strang.wartenMitStatus<String?>(5_000) { null })

        val zuEnde = CountDownLatch(1)
        val frist = strang.wartenMitStatus(50) {
            Thread.sleep(300)
            zuEnde.countDown()
        }
        assertEquals(Wartergebnis.Frist, frist)
        assertTrue(zuEnde.await(5, TimeUnit.SECONDS))

        val fehler = strang.wartenMitStatus<String>(5_000) { error("absichtlich") }
        val ursache = (fehler as Wartergebnis.Fehler).ursache
        assertEquals("absichtlich", ursache.message)
        // Der Strang lebt weiter.
        assertEquals(Wartergebnis.Fertig("ok"), strang.wartenMitStatus(5_000) { "ok" })
    }
}
