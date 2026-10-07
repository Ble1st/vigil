package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** E-34: Entprell- und Flutschutzstand überleben einen Prozessneustart (neue [Ereignisse]-Instanz). */
class EreignisstandTest {
    private class Speicher(var stand: Ereignisstand? = null, var kaputt: Boolean = false) : Ereignisstandspeicher {
        var schreibvorgaenge = 0

        override fun lesen(): Ereignisstand? = if (kaputt) error("unlesbar") else stand

        override fun schreiben(stand: Ereignisstand): Result<Unit> {
            schreibvorgaenge++
            this.stand = stand
            return Result.success(Unit)
        }
    }

    private val welt = ReaktionsWelt()

    private fun pipeline(speicher: Ereignisstandspeicher?) =
        Ereignisse(welt.buch, welt.reaktionen, welt.melder, welt.strang, welt.pfad.uhr, speicher)

    private fun konto(i: Int) = welt.ereignis(Ereignisart.KONTO_GEAENDERT, mapOf(RICHTUNG to "r$i"))

    @Test
    fun `Flutschutz zaehlt ueber einen Prozessneustart weiter`() {
        val speicher = Speicher()
        val vorher = pipeline(speicher)
        repeat(Flutschutz.KONTINGENT) { i ->
            val v = assertInstanceOf(Verarbeitung.Weitergegeben::class.java, vorher.verarbeiten(konto(i)))
            assertFalse(v.gefaltet)
        }
        assertEquals(Flutschutz.KONTINGENT, speicher.schreibvorgaenge)
        val nachher = pipeline(speicher)
        val elfte = assertInstanceOf(Verarbeitung.Weitergegeben::class.java, nachher.verarbeiten(konto(99)))
        assertTrue(elfte.gefaltet, "nach dem Neustart darf das Kontingent nicht neu beginnen")
        // Gegenprobe ohne Speicher: so hätte ein Absturz den Flutschutz umgangen (Verhalten M1).
        val ohne = pipeline(null)
        val frei = assertInstanceOf(Verarbeitung.Weitergegeben::class.java, ohne.verarbeiten(konto(100)))
        assertFalse(frei.gefaltet)
    }

    @Test
    fun `Entprellung gilt ueber einen Prozessneustart`() {
        val speicher = Speicher()
        pipeline(speicher).verarbeiten(konto(1))
        assertInstanceOf(Verarbeitung.Entprellt::class.java, pipeline(speicher).verarbeiten(konto(1)))
    }

    @Test
    fun `unlesbarer Speicher - Pipeline beginnt leer und laeuft weiter`() {
        val speicher = Speicher(kaputt = true)
        val v = pipeline(speicher).verarbeiten(konto(1))
        assertInstanceOf(Verarbeitung.Weitergegeben::class.java, v)
        assertEquals(1, speicher.schreibvorgaenge)
    }
}
