package de.ble1st.vigil.kern.reaktion

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.aenderung.PfadWelt
import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.subsequence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** E-13 Reaktionstabelle einstellbar (M5 Dl. 3): PR-1, Standard wiederherstellen, E-81. */
class ReaktionswahlTest {
    private fun reaktion(a: Aktion) =
        if (a == Aktion.RICHTLINIE_EIN) Reaktion(a, KatalogId("usb_file_transfer")) else Reaktion(a)

    /**
     * **PR-1** „Reaktionswahl außerhalb der erlaubten Menge ⇒ VERWEIGERT; NOTFALL_PIN nur {MELDEN, SPERREN,
     * NEUSTART_BFU}“: Für jede Art und jede Aktionsauswahl (mit frischer PIN über die Oberfläche) speichert der Pfad
     * die Wahl genau dann, wenn sie nicht leer und ⊆ erlaubt ist; sonst bleibt die Tabelle unverändert.
     */
    @Test
    fun `PR-1 Reaktionswahl nur innerhalb der erlaubten Menge, Notfall-PIN still`() = fuerAlle(
        Arb.enum<Ereignisart>(),
        Arb.subsequence(Aktion.entries),
        durchlaeufe = 800,
    ) { art, aktionen ->
        val w = PfadWelt()
        val wunsch = aktionen.map(::reaktion).toSet()
        val auftrag = Auftrag.Reaktionswahl(art, wunsch, Herkunft.OBERFLAECHE)
        val r = w.ausfuehren(auftrag, Freigabe(w.nachweis(emptySet())))
        val zulaessig = wunsch.isNotEmpty() && aktionen.all { it in Reaktionstabelle.erlaubt(art) }
        assertEquals(zulaessig, r is Ergebnis.Ausgefuehrt) { "$art $aktionen → $r" }
        if (!zulaessig) {
            assertTrue(r is Ergebnis.Verweigert) { "$r" }
            assertEquals(Belegung.STANDARD, w.reaktionsSpeicher.belegung)
        } else {
            assertEquals(wunsch, w.reaktionsSpeicher.belegung.fuer(art))
        }
        if (art == Ereignisart.NOTFALL_PIN) {
            val still = setOf(Aktion.MELDEN, Aktion.SPERREN, Aktion.NEUSTART_BFU)
            assertEquals(still, Reaktionstabelle.erlaubt(art))
            assertEquals(zulaessig, wunsch.isNotEmpty() && aktionen.all { it in still })
        }
    }

    @Test
    fun `Standard wiederherstellen entfernt die Zeile, ohne PIN nie`() {
        val w = PfadWelt()
        val art = Ereignisart.OFFLINE_SEIT
        val sperren = setOf(Reaktion(Aktion.MELDEN), Reaktion(Aktion.SPERREN))
        w.ausfuehren(Auftrag.Reaktionswahl(art, sperren, Herkunft.OBERFLAECHE), Freigabe(w.nachweis(emptySet())))
        assertEquals(sperren, w.reaktionsSpeicher.belegung.fuer(art))
        val standard = Auftrag.Reaktionswahl(art, Reaktionstabelle.standard(art), Herkunft.OBERFLAECHE)
        assertTrue(w.ausfuehren(standard) is Ergebnis.BrauchtFrischePin)
        assertTrue(w.ausfuehren(standard, Freigabe(w.nachweis(emptySet()))) is Ergebnis.Ausgefuehrt)
        assertFalse(art in w.reaktionsSpeicher.belegung.je)
        assertEquals(Reaktionstabelle.standard(art), w.reaktionsSpeicher.belegung.fuer(art))
        // Kiosk nur bei SIM und Offline (E-12), dort erlaubt; bei Notfall-PIN nie (E-81).
        assertTrue(Aktion.KIOSK_EIN in Reaktionstabelle.erlaubt(Ereignisart.SIM_ENTNOMMEN_GESPERRT))
        assertFalse(Aktion.KIOSK_EIN in Reaktionstabelle.erlaubt(Ereignisart.NOTFALL_PIN))
    }
}
