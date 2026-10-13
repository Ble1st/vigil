package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** F3 Sicherheitspatch: Datum, Schwelle, Rollback, Lesefehler ⇒ Ausfall (W-07), Entprellung. */
class PatchstandTest {
    private val tag = PatchstandBewerter.TAG_MS

    /** Ein Wächter mit steuerbarem Leser und Marke; „jetzt“ ist die Wanduhr der Welt. */
    private class Lauf(val welt: WaechterWelt = WaechterWelt()) {
        var patch: String? = "2026-10-01"
        var liest: Boolean = true
        var netz: Boolean = true
        var marke: Long? = null
        val mitteilungen = mutableListOf<Mitteilung>()
        val waechter = PatchstandWaechter(
            leser = {
                if (!liest) {
                    null
                } else {
                    Patchprobe(patch, welt.uhr.wandMs(), welt.uhr.laufMs(), if (netz) welt.uhr.wandMs() else null)
                }
            },
            marke = { marke },
            u = welt.umgebung,
            mitteilen = { mitteilungen += it },
        )
    }

    private fun lauf(heute: String): Lauf = Lauf().also {
        it.welt.uhr.wand = Patchdatum.tage(heute)!! * tag + 12 * 3_600_000L
    }

    @Test
    fun `Datum - gueltige Tage, Schaltjahr, Fehlformat und Platzhalter sind null`() {
        assertEquals(18_262L, Patchdatum.tage("2020-01-01"))
        assertEquals(19_782L, Patchdatum.tage("2024-02-29"))
        assertEquals(Patchdatum.tage("2024-02-29")!! + 1, Patchdatum.tage("2024-03-01"))
        listOf(null, "", "unbekannt", "2025-13-01", "2025-02-29", "1970-01-01", "2026-1-5", "2026-10-01x").forEach {
            assertNull(Patchdatum.tage(it), "$it")
        }
    }

    @Test
    fun `Schwelle - bis 120 Tage nichts, danach HINWEIS, WARNUNG nur mit Netzzeit-Stuetze`() {
        assertNull(PatchstandBewerter.stufe(120, true))
        assertEquals(Meldestufe.HINWEIS, PatchstandBewerter.stufe(121, true))
        assertEquals(Meldestufe.HINWEIS, PatchstandBewerter.stufe(240, true))
        assertEquals(Meldestufe.WARNUNG, PatchstandBewerter.stufe(241, true))
        assertEquals(Meldestufe.HINWEIS, PatchstandBewerter.stufe(241, false))
        assertNull(PatchstandBewerter.stufe(-30, true)) // Patch „in der Zukunft“: nie ein Befund
    }

    @Test
    fun `Wechsel - erster Lauf, Update, Rollback, unveraendert`() {
        val a = Patchdatum.tage("2026-09-05")!!
        assertEquals(Patchwechsel.ERSTER, PatchstandBewerter.wechsel(null, a))
        assertEquals(Patchwechsel.UPDATE, PatchstandBewerter.wechsel(a, a + 30))
        assertEquals(Patchwechsel.ZURUECK, PatchstandBewerter.wechsel(a, a - 30))
        assertEquals(Patchwechsel.UNVERAENDERT, PatchstandBewerter.wechsel(a, a))
    }

    @Test
    fun `frischer Patch - Erfolg, kein Befund, keine Mitteilung`() {
        val l = lauf("2026-10-13")
        val b = l.waechter.laufen()
        assertNull(b.ausfall)
        assertTrue(l.welt.befunde.isEmpty() && l.mitteilungen.isEmpty())
        assertFalse(l.welt.gesundheit.stand().von(Waechter.PATCHSTAND).faellt)
    }

    @Test
    fun `Lesefehler und ungueltiger Wert - Ausfall statt Erfolg (W-07)`() {
        val l = lauf("2026-10-13")
        l.liest = false
        assertEquals("Sicherheitspatch nicht lesbar", l.waechter.laufen().ausfall)
        assertTrue(l.welt.gesundheit.stand().von(Waechter.PATCHSTAND).faellt)
        l.liest = true
        l.patch = ""
        assertTrue(l.waechter.laufen().ausfall!!.contains("kein gültiges Datum"))
        assertEquals(1, l.welt.ausfaelle().size) // einmal je Ausfall
        l.patch = "2026-10-01"
        assertNull(l.waechter.laufen().ausfall)
        assertFalse(l.welt.gesundheit.stand().von(Waechter.PATCHSTAND).faellt)
    }

    @Test
    fun `alter Patch - HINWEIS ohne Mitteilung, WARNUNG mit Mitteilung, woechentlich entprellt`() {
        val l = lauf("2026-10-13")
        l.patch = "2026-05-01" // 165 Tage
        l.waechter.laufen()
        assertEquals(1, l.welt.zustaende().size)
        assertTrue(l.mitteilungen.isEmpty())
        l.waechter.laufen() // gleiche Woche: nichts Neues
        assertEquals(1, l.welt.zustaende().size)
        l.welt.uhr.weiter(8 * tag) // nächste Woche
        l.waechter.laufen()
        assertEquals(2, l.welt.zustaende().size)

        val w = lauf("2026-10-13")
        w.patch = "2025-12-01" // 316 Tage, Netzzeit stützt die Uhr
        w.waechter.laufen()
        assertEquals(Meldestufe.WARNUNG, w.mitteilungen.single().stufe)
        val ohneNetz = lauf("2026-10-13").apply {
            patch = "2025-12-01"
            netz = false
        }
        ohneNetz.waechter.laufen()
        assertTrue(ohneNetz.mitteilungen.isEmpty()) // Uhr nicht bestätigt ⇒ nur HINWEIS
        assertEquals(1, ohneNetz.welt.zustaende().size)
    }

    @Test
    fun `Hochwassermarke - zurueckgestellte Uhr laesst den Patch nicht juenger erscheinen`() {
        val l = lauf("2026-10-13")
        l.patch = "2026-05-01"
        l.welt.uhr.wand = Patchdatum.tage("2026-05-20")!! * tag // Uhr um fünf Monate zurück
        l.netz = false
        l.marke = Patchdatum.tage("2026-10-13")!! * tag
        l.waechter.laufen()
        assertEquals(1, l.welt.zustaende().size) // Alter nach Marke: 165 Tage
    }

    @Test
    fun `Update - nur Protokollzeile, Rollback - WARNUNG, einmal`() {
        val l = lauf("2026-10-13")
        l.waechter.laufen() // 2026-10-01 gemerkt
        l.patch = "2026-10-05"
        l.waechter.laufen()
        assertTrue(l.welt.zustaende().single().contains("aktualisiert"))
        assertTrue(l.mitteilungen.isEmpty())
        l.waechter.laufen() // unverändert
        assertEquals(1, l.welt.zustaende().size)

        l.patch = "2026-08-05"
        l.waechter.laufen()
        val m = l.mitteilungen.single()
        assertEquals(Meldestufe.WARNUNG, m.stufe)
        assertTrue(l.welt.zustaende().last().contains("Rollback"))
        l.waechter.laufen() // neuer (älterer) Stand ist gemerkt: nicht erneut
        assertEquals(1, l.mitteilungen.size)
    }

    @Test
    fun `Merkmal - Hin und Zurueck, Fremdtext ohne Patch`() {
        val m = Patchmerkmal("2026-10-01", "WARNUNG@2900")
        assertEquals(m, Patchmerkmal.lesen(m.text()))
        assertEquals(Patchmerkmal(null, null), Patchmerkmal.lesen(null))
        assertEquals(Patchmerkmal(null, null), Patchmerkmal.lesen("irgendwas"))
    }
}
