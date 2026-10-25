package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.TEXT
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Direkte Tests der Ergebnistypen des Boot-Spur-Bewerters: [Bootmeldung] und [Bootbefund] (Inhalt, nicht nur Art). */
class BootbefundTest {
    private fun lage(boot: Long, wandMs: Long = 50_000L) = Bootlage(
        boot, sicherJetzt = false, sicherGesperrt = false, vigilNeustart = null, gegenprobe = null, wandMs = wandMs,
    )

    @Test
    fun `Grundlinie - Stand, keine Meldung, Zustandszeile nennt den Boot`() {
        val b = BootspurBewerter.bewerten(null, lage(7L))
        assertEquals(Bootspurstand(gesehen = 7L), b.stand)
        assertTrue(b.meldungen.isEmpty())
        assertEquals("Grundlinie gesetzt: Startzähler 7", b.zeile)
    }

    @Test
    fun `schon bewerteter Boot - gleicher Stand, nichts Neues`() {
        val alt = Bootspurstand(gesehen = 7L, unerwartet = listOf(40_000L))
        val b = BootspurBewerter.bewerten(alt, lage(7L))
        assertEquals(Bootbefund(alt, emptyList(), null), b)
        assertEquals(false, BootspurBewerter.offen(alt, lage(7L)))
        assertEquals(true, BootspurBewerter.offen(alt, lage(8L)))
    }

    @Test
    fun `unerwarteter Neustart - Meldung mit Text, Stand merkt Zeit, Zeile nennt Uebergang`() {
        val alt = Bootspurstand(gesehen = 7L)
        val b = BootspurBewerter.bewerten(alt, lage(8L, wandMs = 60_000L))
        val erwartet = Bootmeldung(
            Ereignisart.UNERWARTETER_NEUSTART, Meldestufe.HINWEIS, BootspurBewerter.TEXT_UNERWARTET,
        )
        assertEquals(listOf(erwartet), b.meldungen)
        assertEquals(Bootspurstand(gesehen = 8L, unerwartet = listOf(60_000L)), b.stand)
        assertEquals(
            "Neustart (Startzähler 7 → 8): unerwartet (kein Herunterfahren gesehen)",
            b.zeile,
        )
    }

    @Test
    fun `von Vigil veranlasster Neustart - Zeile nennt den Anlass, keine Meldung`() {
        val alt = Bootspurstand(gesehen = 7L)
        val l = lage(8L).copy(vigilNeustart = Neustartmarke(7L, 1L, "Reaktion FEHLVERSUCHE_SCHWELLE"))
        val b = BootspurBewerter.bewerten(alt, l)
        assertTrue(b.meldungen.isEmpty())
        assertTrue(b.stand.unerwartet.isEmpty())
        assertEquals("Neustart (Startzähler 7 → 8): von Vigil veranlasst (Reaktion FEHLVERSUCHE_SCHWELLE)", b.zeile)
    }

    @Test
    fun `abgesichert jetzt - Meldung, Soll steigert auf GEFAHR und haengt den Text an, Stand merkt die Meldung`() {
        val alt = Bootspurstand(gesehen = 7L)
        val normal = BootspurBewerter.bewerten(alt, lage(7L).copy(sicherJetzt = true))
        assertEquals(
            listOf(Bootmeldung(Ereignisart.ABGESICHERTER_START, Meldestufe.WARNUNG, BootspurBewerter.TEXT_JETZT)),
            normal.meldungen,
        )
        assertEquals(7L, normal.stand.sicherGemeldet)
        assertNull(normal.zeile)
        val imSoll = BootspurBewerter.bewerten(alt, lage(7L).copy(sicherJetzt = true, safeBootImSoll = true))
        val m = imSoll.meldungen.single()
        assertEquals(Meldestufe.GEFAHR, m.stufe)
        assertEquals(BootspurBewerter.TEXT_JETZT + BootspurBewerter.TEXT_SOLL, m.text)
    }

    @Test
    fun `Ereignis aus der Meldung traegt Art, Stufe, Quelle und Text`() {
        val m = Bootmeldung(Ereignisart.UNERWARTETER_NEUSTART, Meldestufe.WARNUNG, "drei in 24 Stunden")
        val e = BootspurWaechter.ereignis(m, wandMs = 11L, laufMs = 22L)
        assertEquals(
            Ereignis(
                Ereignisart.UNERWARTETER_NEUSTART, 11L, 22L, Waechter.BOOT_SPUR.titel,
                mapOf(TEXT to "drei in 24 Stunden"), Meldestufe.WARNUNG,
            ),
            e,
        )
    }

    @Test
    fun `Bootmeldung und Bootbefund sind Wertobjekte`() {
        val m = Bootmeldung(Ereignisart.ABGESICHERTER_START, Meldestufe.HINWEIS, "t")
        assertEquals(m, m.copy())
        val b = Bootbefund(Bootspurstand(gesehen = 1L), listOf(m), "z")
        assertEquals(b, Bootbefund(Bootspurstand(gesehen = 1L), listOf(m), "z"))
        assertEquals("z", b.copy().zeile)
    }
}
