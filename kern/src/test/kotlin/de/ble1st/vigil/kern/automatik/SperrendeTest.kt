package de.ble1st.vigil.kern.automatik

import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * **T-B1 (Emulator-Feature-Test 7, 1.1.7):** [Sperrende] meldet „gelöst“ erst, wenn der nachgebildete
 * `ActivityManager` frei meldet – auch wenn er nach `stopLockTask()` verzögert auf NONE wechselt (im Logcat ≈ 600 ms
 * zwischen Abräumen und „lockTask aufgehoben“); es fordert begrenzt neu an, gibt ehrlich auf und hält nie an.
 */
class SperrendeTest {
    /**
     * Nachgebildeter `lockTaskModeState`: gesperrt, bis [frei] Schritte nach der **ersten** Anforderung vergangen sind
     * (`null` = nie); [flaeche] = es gibt eine Kiosk-Fläche, die `stopLockTask()` rufen kann.
     */
    private class Am(val frei: Int?, val flaeche: Boolean = true) {
        var zeit = 0
        var angefordertBei: Int? = null
        var anforderungen = 0

        fun gesperrt(): Boolean = !(frei != null && angefordertBei != null && zeit >= angefordertBei!! + frei)

        fun anfordern(): Boolean {
            if (!flaeche) return false
            anforderungen += 1
            if (angefordertBei == null) angefordertBei = zeit
            return true
        }

        fun warten(ms: Long) {
            assertEquals(Sperrende.TAKT_MS, ms)
            zeit += 1
        }
    }

    private val grenze = Sperrende.VERSUCHE * Sperrende.TAKTE_JE_VERSUCH

    private fun lauf(am: Am, stabil: Int = 1): Sperrende.Lage =
        Sperrende.abwarten(Sperrende(am::gesperrt, am::anfordern, stabil = stabil), am::warten)

    @Test
    fun `schon frei - geloest ohne Anforderung und ohne Warten`() {
        var anforderungen = 0
        val l = Sperrende.abwarten(Sperrende({ false }, { anforderungen++ > -1 })) { error("kein Warten") }
        assertEquals(Sperrende.Lage.Geloest(0), l)
        assertEquals(0, anforderungen)
    }

    @Test
    fun `verzoegert frei - erst nach dem Wechsel geloest, eine Anforderung`() {
        val am = Am(frei = 12)
        val l = lauf(am)
        assertEquals(Sperrende.Lage.Geloest(1), l)
        assertEquals(1, am.anforderungen)
        assertEquals(12, am.zeit, "nicht vor dem Wechsel auf NONE")
    }

    @Test
    fun `spaet frei - erneut angefordert, hoechstens VERSUCHE mal`() {
        val am = Am(frei = Sperrende.TAKTE_JE_VERSUCH * 2 + 5)
        assertEquals(Sperrende.Lage.Geloest(3), lauf(am))
        assertEquals(3, am.anforderungen)
    }

    @Test
    fun `bleibt gesperrt - drei Anforderungen, dann ehrlich gescheitert`() {
        val am = Am(frei = null)
        val l = lauf(am) as Sperrende.Lage.Gescheitert
        assertEquals(Sperrende.NOCH_GESPERRT, l.grund)
        assertEquals(Sperrende.VERSUCHE, l.anforderungen)
        assertEquals(Sperrende.VERSUCHE, am.anforderungen)
        assertEquals(grenze, am.zeit, "begrenzt: ≈ 3 s")
    }

    @Test
    fun `keine Kiosk-Flaeche - sofort gescheitert, kein Warten`() {
        val am = Am(frei = 0, flaeche = false)
        val l = lauf(am) as Sperrende.Lage.Gescheitert
        assertEquals(Sperrende.KEINE_FLAECHE, l.grund)
        assertEquals(0, am.zeit)
    }

    @Test
    fun `unlesbar gilt nie als frei, eine Ausnahme beim Lesen auch nicht`() {
        var n = 0
        val l = Sperrende.abwarten(Sperrende({ null }, { true })) { n++ } as Sperrende.Lage.Gescheitert
        assertEquals(Sperrende.UNLESBAR, l.grund)
        assertEquals(grenze, n)
        val w = Sperrende.abwarten(Sperrende({ error("Binder") }, { true })) { } as Sperrende.Lage.Gescheitert
        assertEquals(Sperrende.UNLESBAR, w.grund)
    }

    @Test
    fun `nach der Freigabe - kurz frei und wieder gesperrt zaehlt nicht, erst stabil frei`() {
        // Der Wettlauf von T-B1: frei, dann (BlockedAppActivity) wieder gesperrt.
        var zeit = 0
        val kurz = Sperrende({ zeit !in 3..5 }, { true }, stabil = Sperrende.STABIL_NACH_FREIGABE)
        val l = Sperrende.abwarten(kurz) { zeit++ }
        assertInstanceOf(Sperrende.Lage.Gescheitert::class.java, l)
        zeit = 0
        val dauerhaft = Sperrende({ zeit < 7 }, { true }, stabil = Sperrende.STABIL_NACH_FREIGABE)
        assertInstanceOf(Sperrende.Lage.Geloest::class.java, Sperrende.abwarten(dauerhaft) { zeit++ })
        assertEquals(7 + Sperrende.STABIL_NACH_FREIGABE - 1, zeit)
    }

    /**
     * Eigenschaft über zufällige Verzögerungen: innerhalb der Grenze immer gelöst – und nie, solange der nachgebildete
     * Zustand noch gesperrt ist; außerhalb (oder nie frei) gescheitert. Immer begrenzt, höchstens [Sperrende.VERSUCHE]
     * Anforderungen.
     */
    @Test
    fun `Eigenschaft - geloest genau dann, wenn frei, begrenzt fuer jede Verzoegerung`() {
        var geloest = 0
        var gescheitert = 0
        Eigenschaft.fuerAlle(
            Arb.int(0, grenze + 30).orNull(0.1),
            Arb.int(1, Sperrende.STABIL_NACH_FREIGABE),
            Arb.boolean(),
        ) { frei, stabil, flaeche ->
            if (pruefen(frei, stabil, flaeche) is Sperrende.Lage.Geloest) geloest++ else gescheitert++
        }
        assertTrue(geloest > 0 && gescheitert > 0) { "nur ein Zweig: $geloest/$gescheitert" }
    }

    private fun pruefen(frei: Int?, stabil: Int, flaeche: Boolean): Sperrende.Lage {
        val am = Am(frei, flaeche)
        val l = lauf(am, stabil)
        assertTrue(am.anforderungen <= Sperrende.VERSUCHE)
        assertTrue(am.zeit <= grenze + stabil - 1) { "unbegrenzt: ${am.zeit}" }
        when (l) {
            is Sperrende.Lage.Geloest -> {
                assertTrue(!am.gesperrt()) { "gelöst, obwohl gesperrt (frei=$frei)" }
                assertTrue(flaeche && frei != null)
            }
            is Sperrende.Lage.Gescheitert -> assertTrue(!flaeche || frei == null || frei >= grenze) { "frei=$frei $l" }
            Sperrende.Lage.Warten -> error("abwarten endet nie mit Warten")
        }
        if (flaeche && frei != null && frei < grenze) assertInstanceOf(Sperrende.Lage.Geloest::class.java, l)
        return l
    }
}
