package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Mitteilung
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** N16 Systemupdate-Hinweis im Patchstand-Wächter: HINWEIS als Zustand, nach 30 Tagen WARNUNG mit Mitteilung. */
class SystemupdateTest {
    private val tag = PatchstandBewerter.TAG_MS

    private class Lauf(val welt: WaechterWelt = WaechterWelt()) {
        var update: Updatestand = Updatestand.KEINS
        var netz: Boolean = true
        val mitteilungen = mutableListOf<Mitteilung>()
        val waechter = PatchstandWaechter(
            leser = {
                val wand = welt.uhr.wandMs()
                Patchprobe("2026-10-01", wand, welt.uhr.laufMs(), if (netz) wand else null, update)
            },
            marke = { null },
            u = welt.umgebung,
            mitteilen = { mitteilungen += it },
        )
    }

    private fun ms(datum: String): Long = Patchdatum.tage(datum)!! * tag

    private fun lauf(heute: String): Lauf = Lauf().also { it.welt.uhr.wand = ms(heute) + 12 * 3_600_000L }

    @Test
    fun `Kalendertag - Umkehrung von Patchdatum`() {
        listOf("2008-01-01", "2012-02-29", "2024-02-29", "2024-03-01", "2026-10-16", "2099-12-31").forEach {
            assertEquals(it, Kalendertag.text(ms(it)))
            assertEquals(it, Kalendertag.text(ms(it) + tag - 1))
        }
        assertEquals("1970-01-01", Kalendertag.text(0L))
        assertEquals("1969-12-31", Kalendertag.text(-1L))
    }

    @Test
    fun `Bewerter - HINWEIS bis 29 Tage, ab 30 WARNUNG nur mit gestuetzter Zeit, Zukunft zaehlt 0`() {
        val seit = ms("2026-09-01")
        assertEquals(29L, SystemupdateBewerter.wartetTage(seit, seit + 29 * tag + 1))
        assertEquals(0L, SystemupdateBewerter.wartetTage(seit, seit - 5 * tag))
        assertEquals(Meldestufe.HINWEIS, SystemupdateBewerter.stufe(29, true))
        assertEquals(Meldestufe.WARNUNG, SystemupdateBewerter.stufe(30, true))
        assertEquals(Meldestufe.HINWEIS, SystemupdateBewerter.stufe(90, false))
    }

    @Test
    fun `wartendes Update - Zustand einmal je Eingang, nach 30 Tagen einmal WARNUNG, Abgang als Zeile`() {
        val l = lauf("2026-10-13")
        l.waechter.laufen()
        assertTrue(l.welt.befunde.isEmpty())

        l.update = Updatestand(ms("2026-10-10"), sicherheit = true)
        val b = l.waechter.laufen()
        assertNull(b.ausfall)
        assertEquals("Sicherheitsupdate wartet seit 2026-10-10 (3 Tage)", l.welt.zustaende().single())
        assertTrue(l.mitteilungen.isEmpty())
        assertTrue(b.text.contains("Update wartet seit 2026-10-10"))
        l.waechter.laufen()
        assertEquals(1, l.welt.zustaende().size)

        l.welt.uhr.weiter(28 * tag) // 31 Tage
        l.waechter.laufen()
        assertEquals(2, l.welt.zustaende().size)
        val m = l.mitteilungen.single()
        assertEquals(Meldestufe.WARNUNG, m.stufe)
        assertTrue(m.titel.contains("31 Tagen"))
        l.waechter.laufen()
        assertEquals(1, l.mitteilungen.size)

        l.update = Updatestand.KEINS
        l.waechter.laufen()
        assertTrue(l.welt.zustaende().last().contains("wartet nicht mehr"))
        assertEquals(3, l.welt.zustaende().size)
    }

    @Test
    fun `ohne Netzzeit nach 30 Tagen nur HINWEIS, nicht lesbar nur einmal Zustand und kein Ausfall`() {
        val l = lauf("2026-10-13").apply {
            netz = false
            update = Updatestand(ms("2026-08-01"))
        }
        l.waechter.laufen()
        assertTrue(l.welt.zustaende().single().contains("Uhr nicht durch Netzzeit bestätigt"))
        assertTrue(l.mitteilungen.isEmpty())

        val u = lauf("2026-10-13").apply { update = Updatestand.UNLESBAR }
        assertNull(u.waechter.laufen().ausfall)
        u.waechter.laufen()
        assertEquals(1, u.welt.zustaende().size)
        assertTrue(u.welt.ausfaelle().isEmpty())
        u.update = Updatestand.KEINS
        u.waechter.laufen()
        assertEquals(1, u.welt.zustaende().size) // von „nicht lesbar“ zu „keins“: keine Abgangszeile
    }

    @Test
    fun `Merkmal mit Update - Hin und Zurueck, Altformat ohne Update`() {
        val m = Patchmerkmal("2026-10-01", null, "HINWEIS@1760000000000")
        assertEquals(m, Patchmerkmal.lesen(m.text()))
        assertEquals(Patchmerkmal("2026-10-01", "WARNUNG@2900"), Patchmerkmal.lesen("p=2026-10-01|a=WARNUNG@2900"))
    }
}
