package de.ble1st.vigil.kern.bericht

import de.ble1st.vigil.kern.ereignis.Befundart
import de.ble1st.vigil.kern.ereignis.Ereignis
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.ereignis.Meldestufe
import de.ble1st.vigil.kern.ereignis.Waechterbefund
import de.ble1st.vigil.kern.ereignis.Zusammenfassung
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintrag
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.protokoll.Kettenkopf
import de.ble1st.vigil.kern.protokoll.Kettenzeile
import de.ble1st.vigil.kern.protokoll.Kette
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import de.ble1st.vigil.testing.FakeProtokollSchluessel
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choice
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WochenberichtTest {
    private val jetzt = Beispiele.JETZT
    private val schluessel = FakeProtokollSchluessel()

    private fun kette(eintraege: List<Eintrag>): List<Kettenzeile> {
        var kopf = Kettenkopf.LEER
        return eintraege.map { e -> Kette.anhaengen(kopf, e, schluessel)!!.also { kopf = Kette.kopf(it) } }
    }

    private fun ereignis(art: Ereignisart, wand: Long, stufe: Meldestufe = art.stufe) = Eintraege.ereignis(
        Ereignis(art, wand, 1, "Test", ReaktionsWelt.standardNutzlast(art), stufe),
    )

    private fun fakten(export: Long? = jetzt - Beispiele.TAG, waechter: List<Waechterbefund> = emptyList()) =
        Berichtsfakten(jetzt, export, waechter, Kettenbefund.Intakt(0))

    @Test
    fun `Zeitraum 7 Tage, Zaehlung je Art und Stufe, Hinweise der Woche`() {
        val alt = jetzt - 8 * Beispiele.TAG
        val zeilen = kette(
            listOf(
                ereignis(Ereignisart.ADB_AN, alt),
                ereignis(Ereignisart.ADB_AN, jetzt - 1000),
                ereignis(Ereignisart.KENNUNG_GEAENDERT, jetzt - 2000),
                ereignis(Ereignisart.KENNUNG_GEAENDERT, jetzt - 3000),
                ereignis(Ereignisart.UHR_VERSTELLT, jetzt - 4000),
                Eintraege.zusammenfassung(
                    Zusammenfassung(Ereignisart.FEHLVERSUCH, 37, jetzt - 5000, jetzt - 4000, Meldestufe.HINWEIS),
                    5,
                ),
                Eintraege.waechter(Waechterbefund("AutoRevoke", Befundart.ZUSTAND, "Auto-Revoke aus", jetzt - 100, 1)),
                Eintrag(Eintragstyp.EREIGNIS, jetzt - 50, 1, "kaputt"),
            ),
        )
        val b = Wochenberichte.erstellen(zeilen, fakten())
        assertEquals(7, b.zeilen)
        assertEquals(mapOf("EREIGNIS" to 5, "WAECHTER" to 1, "ZUSAMMENFASSUNG" to 1), b.jeTyp)
        val arten = mapOf(Ereignisart.ADB_AN to 1, Ereignisart.KENNUNG_GEAENDERT to 2, Ereignisart.UHR_VERSTELLT to 1)
        assertEquals(arten, b.jeArt)
        assertEquals(mapOf(Meldestufe.HINWEIS to 3, Meldestufe.GEFAHR to 1), b.jeStufe)
        assertEquals(1, b.unlesbar)
        assertEquals(37, b.zusammengefasst)
        assertEquals(Hinweisgruppe("Test", "KENNUNG_GEAENDERT", 2), b.hinweise.first())
        assertEquals(3, b.hinweise.size)
        assertTrue(b.hinweisAbschnitt.startsWith("Hinweise der Woche: 4"))
        assertEquals("1 Gefahren in 7 Tagen", b.kopfzeile)
        assertEquals(1L, b.exportAlterTage)
        assertFalse(b.exportErinnerung)
        assertEquals(Eintragstyp.BERICHT, Wochenberichte.eintrag(b, 1).typ)
    }

    @Test
    fun `Kopfzeile - Kette, Ausfall, Export-Erinnerung, ruhig`() {
        val ausfall = Waechterbefund("Bedienungshilfen", Befundart.AUSFALL, "Lesefehler", jetzt, 1)
        val leer = emptyList<Kettenzeile>()
        val bruch = Wochenberichte.erstellen(leer, fakten().copy(kette = Kettenbefund.Bruch(3, "MAC")))
        assertEquals("Protokollkette gebrochen – bitte prüfen", bruch.kopfzeile)
        val mitAusfall = Wochenberichte.erstellen(leer, fakten(waechter = listOf(ausfall)))
        assertEquals("1 Wächter ausgefallen", mitAusfall.kopfzeile)
        val ohneExport = Wochenberichte.erstellen(leer, fakten(export = null))
        assertTrue(ohneExport.exportErinnerung)
        assertEquals("Export älter als 30 Tage", ohneExport.kopfzeile)
        assertTrue(Wochenberichte.erstellen(leer, fakten(export = jetzt - 31 * Beispiele.TAG)).exportErinnerung)
        assertEquals("Keine Auffälligkeiten in den letzten 7 Tagen", Wochenberichte.erstellen(leer, fakten()).kopfzeile)
        assertTrue(Wochenberichte.erstellen(leer, fakten()).kurzzeile.contains("Kette intakt"))
    }

    @Test
    fun `E-63 Wochenbericht nennt die Zaehlerstaende der Zustandswechsel`() {
        val leer = emptyList<Kettenzeile>()
        val f = fakten().copy(gezaehlt = mapOf(Ereignisart.ENTSPERRT to 9L, Ereignisart.BILDSCHIRM_AUS to 12L))
        val b = Wochenberichte.erstellen(leer, f)
        assertEquals(mapOf(Ereignisart.BILDSCHIRM_AUS to 12L, Ereignisart.ENTSPERRT to 9L), b.gezaehlt)
        assertTrue(b.kurzzeile.endsWith(" · gezählt BILDSCHIRM_AUS 12, ENTSPERRT 9")) { b.kurzzeile }
        assertFalse(Wochenberichte.erstellen(leer, fakten()).kurzzeile.contains("gezählt"))
    }

    @Test
    fun `PE7 Wochenbericht-Zaehlungen summieren zur Zeilenzahl`() = fuerAlle(
        Arb.list(
            Arb.choice(
                arbitrary {
                    val wand = jetzt - Arb.long(0L..10 * Beispiele.TAG).bind()
                    ereignis(Arb.enum<Ereignisart>().bind(), wand, Arb.enum<Meldestufe>().bind())
                },
                arbitrary {
                    val wand = jetzt - Arb.long(0L..10 * Beispiele.TAG).bind()
                    Eintrag(Arb.enum<Eintragstyp>().bind(), wand, 1, "x${Arb.int(0..9).bind()}")
                },
            ),
            0..40,
        ),
    ) { eintraege ->
        val b = Wochenberichte.erstellen(kette(eintraege), fakten())
        val imZeitraum = eintraege.count { it.wandMs in (jetzt - Wochenberichte.ZEITRAUM_MS)..jetzt }
        assertEquals(imZeitraum, b.zeilen)
        assertEquals(b.zeilen, b.jeTyp.values.sum())
        assertEquals(b.jeTyp["EREIGNIS"] ?: 0, b.jeArt.values.sum() + b.unlesbar)
        assertEquals(b.jeArt.values.sum(), b.jeStufe.values.sum())
        val hinweise = b.hinweise.filterNot { it.bereich.endsWith("(Zustand)") }.sumOf { it.anzahl }
        assertEquals(b.jeStufe[Meldestufe.HINWEIS] ?: 0, hinweise)
    }
}
