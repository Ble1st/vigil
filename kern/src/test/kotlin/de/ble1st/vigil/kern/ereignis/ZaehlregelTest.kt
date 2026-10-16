package de.ble1st.vigil.kern.ereignis

import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.reaktion.Aktion
import de.ble1st.vigil.kern.reaktion.Belegung
import de.ble1st.vigil.kern.reaktion.Reaktion
import de.ble1st.vigil.kern.reaktion.ReaktionsWelt
import de.ble1st.vigil.kern.reaktion.Reaktionstabelle
import de.ble1st.vigil.kern.waechter.Kettenmerkmal
import de.ble1st.vigil.testing.Eigenschaft
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.enum
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** E-60/E-63 (Zustandswechsel ohne Reaktion nur zählen) und E-61 (Kettenbruch genau einmal). */
class ZaehlregelTest {
    @Test
    fun `BILDSCHIRM_AUS wird gezaehlt, nicht protokolliert, keine Reaktionszeile`() {
        val w = ReaktionsWelt()
        val v = w.ereignisse.verarbeiten(w.ereignis(Ereignisart.BILDSCHIRM_AUS))
        assertEquals(1L, assertInstanceOf(Verarbeitung.Gezaehlt::class.java, v).anzahl)
        assertTrue(w.buch.eintraege.isEmpty())
        assertTrue(w.melder.meldungen.isEmpty())
        w.pfad.uhr.weiter(61_000)
        w.ereignisse.verarbeiten(w.ereignis(Ereignisart.BILDSCHIRM_AUS))
        w.ereignisse.verarbeiten(w.ereignis(Ereignisart.ENTSPERRT))
        assertEquals(mapOf(Ereignisart.BILDSCHIRM_AUS to 2L, Ereignisart.ENTSPERRT to 1L), w.ereignisse.gezaehlt())
        w.ereignisse.zaehlerLeeren()
        assertTrue(w.ereignisse.gezaehlt().isEmpty())
    }

    @Test
    fun `Hinweis mit eingestellter Reaktion laeuft ganz durch die Pipeline`() {
        val w = ReaktionsWelt()
        w.pfad.reaktionsSpeicher.belegung =
            Belegung().mit(Ereignisart.BILDSCHIRM_AUS, setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.BT_AUS)))
        val v = w.ereignisse.verarbeiten(w.ereignis(Ereignisart.BILDSCHIRM_AUS))
        assertInstanceOf(Verarbeitung.Weitergegeben::class.java, v)
        assertEquals(Eintragstyp.EREIGNIS, w.buch.eintraege.first().typ)
        assertTrue(w.laufzeit.aufrufe.contains("bt_aus"))
    }

    @Test
    fun `E-63 Waechter-Hinweis wird protokolliert, aber nie gemeldet`() {
        val w = ReaktionsWelt()
        val v = w.ereignisse.verarbeiten(w.ereignis(Ereignisart.KENNUNG_GEAENDERT))
        assertInstanceOf(Verarbeitung.Weitergegeben::class.java, v)
        assertEquals(Eintragstyp.EREIGNIS, w.buch.eintraege.first().typ)
        assertTrue(w.melder.meldungen.isEmpty())
        assertTrue(w.ereignisse.gezaehlt().isEmpty())
    }

    /**
     * **PE-Z** (E-60, E-63): Für jede Art, jede Stufe und jede zulässige Belegung gilt: genau dann nur gezählt (keine
     * Zeile, keine Meldung, keine Reaktion), wenn die Stufe HINWEIS und die Belegung nur `MELDEN` ist.
     */
    @Test
    fun `PE-Z nur gezaehlt genau bei HINWEIS und nur MELDEN`() {
        Eigenschaft.fuerAlle(
            Arb.enum<Ereignisart>(),
            Arb.enum<Meldestufe>(),
            Arb.boolean(),
            durchlaeufe = 500,
        ) { art, stufe, mehr ->
            val w = ReaktionsWelt()
            // BT_AUS gehört zur Grundmenge jeder Art außer der Ausnahmeliste (E-81: NOTFALL_PIN nur still).
            val ausnahme = art in Reaktionstabelle.AUSNAHMEN_GRUNDMENGE
            assertEquals(!ausnahme, Reaktionstabelle.GRUNDMENGE.all { it in Reaktionstabelle.erlaubt(art) })
            // Ausnahmen: eine andere erlaubte Aktion (SPERREN); LEIHNUTZER erlaubt nur MELDEN ⇒ keine zweite.
            val zweite = if (ausnahme) {
                (Reaktionstabelle.erlaubt(art) - Aktion.MELDEN).firstOrNull()
            } else {
                Aktion.BT_AUS
            }
            val aktionen = if (mehr && zweite != null) setOf(Aktion.MELDEN, zweite) else setOf(Aktion.MELDEN)
            w.pfad.reaktionsSpeicher.belegung = Belegung().mit(art, aktionen.mapTo(mutableSetOf()) { Reaktion(it) })
            val e = w.ereignis(art).copy(stufe = stufe)
            val v = w.ereignisse.verarbeiten(e)
            val nurZaehlen = art in Zaehlregel.ZUSTANDSWECHSEL && stufe == Meldestufe.HINWEIS &&
                aktionen == setOf(Aktion.MELDEN)
            assertEquals(nurZaehlen, v is Verarbeitung.Gezaehlt) { "$art $stufe $aktionen" }
            if (nurZaehlen) {
                assertTrue(w.buch.eintraege.isEmpty())
                assertTrue(w.melder.meldungen.isEmpty() && w.laufzeit.aufrufe.isEmpty())
            } else {
                assertTrue(w.buch.eintraege.any { it.typ == Eintragstyp.EREIGNIS })
            }
        }
    }

    @Test
    fun `E-61 Bruch-Marke - derselbe Bruch nur einmal, ein neuer wieder`() {
        val bruch = Kettenbefund.Bruch(7, "MAC falsch")
        assertTrue(Kettenmerkmal.bruchMelden(bruch, null))
        assertFalse(Kettenmerkmal.bruchMelden(bruch, Kettenmerkmal.von(bruch)))
        assertTrue(Kettenmerkmal.bruchMelden(Kettenbefund.Bruch(9, "MAC falsch"), Kettenmerkmal.von(bruch)))
        assertFalse(Kettenmerkmal.bruchMelden(Kettenbefund.Abbruch(3, "x"), null))
        assertFalse(Kettenmerkmal.bruchMelden(Kettenbefund.Unpruefbar("x"), null))
        assertEquals("bruch:7:MAC falsch", Kettenmerkmal.von(bruch))
    }
}
