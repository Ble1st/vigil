package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.Richtlinienpuffer
import de.ble1st.vigil.daten.speicher.Richtlinienpuffer.Eintrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** N14/B-1: Puffer der Policy-Engine-Rückrufe aus dem Direktstart (Format, Grenze, Entnehmen, Fehlerfälle). */
class RichtlinienpufferTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val datei: File get() = File(tmp.root, "de/${Richtlinienpuffer.DATEINAME}")

    private fun eintrag(i: Int) = Eintrag("ergebnis", "userRestriction_no_$i", 0, 1_000L + i, 10L + i)

    @Test
    fun `fehlende Datei ist leer, ohne sie anzulegen`() {
        val p = Richtlinienpuffer(datei)
        assertEquals(Richtlinienpuffer.Inhalt(), p.entnehmen().getOrThrow())
        assertFalse(datei.exists())
    }

    @Test
    fun `Rundweg - anhaengen, entnehmen leert, zweites Entnehmen leer ohne Schreiben`() {
        val p = Richtlinienpuffer(datei)
        p.anhaengen(eintrag(1)).getOrThrow()
        p.anhaengen(Eintrag("geaendert", "cameraDisabled", 1, 5L, 6L)).getOrThrow()
        // Eine zweite Instanz (Empfänger und Strang bauen je eine) sieht denselben Stand.
        val inhalt = Richtlinienpuffer(datei).entnehmen().getOrThrow()
        assertEquals(listOf(eintrag(1), Eintrag("geaendert", "cameraDisabled", 1, 5L, 6L)), inhalt.eintraege)
        assertEquals(0, inhalt.verworfen)
        val geaendert = datei.lastModified()
        assertTrue(p.entnehmen().getOrThrow().eintraege.isEmpty())
        assertEquals(geaendert, datei.lastModified())
    }

    @Test
    fun `Dateiformat - Schemafeld v, nur Identifier, Code, Art und Zeiten`() {
        Richtlinienpuffer(datei).anhaengen(eintrag(7)).getOrThrow()
        assertEquals(
            """{"eintraege":[{"art":"ergebnis","richtlinie":"userRestriction_no_7","code":0,"wandMs":1007,""" +
                """"laufMs":17}],"verworfen":0,"v":1}""",
            datei.readText(),
        )
        // Ältere bzw. knappe Form ohne „verworfen“ bleibt lesbar.
        datei.writeText("""{"v":1,"eintraege":[{"art":"ergebnis","richtlinie":"x","code":2,"wandMs":1,"laufMs":2}]}""")
        val knapp = Richtlinienpuffer(datei).entnehmen().getOrThrow()
        assertEquals(listOf(Eintrag("ergebnis", "x", 2, 1L, 2L)), knapp.eintraege)
    }

    @Test
    fun `hoechstens 50 Eintraege - die aeltesten fallen weg und werden gezaehlt`() {
        val p = Richtlinienpuffer(datei)
        (1..Richtlinienpuffer.MAX + 7).forEach { p.anhaengen(eintrag(it)).getOrThrow() }
        val inhalt = p.entnehmen().getOrThrow()
        assertEquals(Richtlinienpuffer.MAX, inhalt.eintraege.size)
        assertEquals(eintrag(8), inhalt.eintraege.first())
        assertEquals(eintrag(Richtlinienpuffer.MAX + 7), inhalt.eintraege.last())
        assertEquals(7, inhalt.verworfen)
    }

    @Test
    fun `unlesbare Datei - Anhaengen beginnt neu und zaehlt, Entnehmen ist ein Fehler und leert`() {
        datei.parentFile?.mkdirs()
        datei.writeText("kaputt")
        val p = Richtlinienpuffer(datei)
        p.anhaengen(eintrag(1)).getOrThrow()
        assertEquals(Richtlinienpuffer.Inhalt(listOf(eintrag(1)), verworfen = 1), p.entnehmen().getOrThrow())
        datei.writeText("""{"v":99,"eintraege":[]}""")
        assertTrue(p.entnehmen().isFailure)
        assertEquals(Richtlinienpuffer.Inhalt(), p.entnehmen().getOrThrow())
    }

    @Test
    fun `gleichzeitiges Anhaengen aus mehreren Faeden verliert nichts`() {
        val pool = Executors.newFixedThreadPool(4)
        (1..40).forEach { i -> pool.execute { Richtlinienpuffer(datei).anhaengen(eintrag(i)).getOrThrow() } }
        pool.shutdown()
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS))
        assertEquals((1..40).toSet(), Richtlinienpuffer(datei).entnehmen().getOrThrow().eintraege.map {
            it.richtlinie.removePrefix("userRestriction_no_").toInt()
        }.toSet())
    }
}
