package de.ble1st.vigil

import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import org.junit.Assert.assertEquals
import org.junit.Test

/** E-70: Einführungsabschluss und ausgeführter Stufenwechsel stoßen sofort einen Wächter-Gesamtlauf an. */
class GesamtlaufTest {
    private val anlaesse = mutableListOf<String>()
    private var termine = 0
    private val g = Gesamtlauf({ anlaesse += it }) { termine++ }

    @Test
    fun `Einfuehrungsabschluss stoesst den Gesamtlauf an, ein gescheiterter nicht`() {
        g.nachAbschluss(false)
        assertEquals(emptyList<String>(), anlaesse)
        g.nachAbschluss(true)
        assertEquals(listOf(Gesamtlauf.EINFUEHRUNG), anlaesse)
    }

    @Test
    fun `nur ein ausgefuehrter Stufenwechsel stoesst an`() {
        val wahl = Auftrag.Wahl(Richtlinienwahl(stufe = Stufe.ALLTAG), Herkunft.OBERFLAECHE)
        g.nachAuftrag(wahl, Ergebnis.BrauchtFrischePin(emptySet()))
        g.nachAuftrag(wahl, Ergebnis.Abgebrochen("x"))
        g.nachAuftrag(Auftrag.Einzeln(KatalogId("usb_file_transfer"), true, Herkunft.OBERFLAECHE), ausgefuehrt())
        assertEquals(emptyList<String>(), anlaesse)
        g.nachAuftrag(wahl, ausgefuehrt())
        assertEquals(listOf(Gesamtlauf.STUFENWECHSEL), anlaesse)
        // M5: Automaten-Termine nach jedem ausgeführten Richtlinien-Auftrag (Einzeln und Wahl), sonst nicht.
        assertEquals(2, termine)
    }

    private fun ausgefuehrt() = Ergebnis.Ausgefuehrt(emptyList(), true)
}
