package de.ble1st.vigil.kern.waechter

import de.ble1st.vigil.kern.ereignis.Ereignisart
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.sicherheit.FrischePin
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Inventur #24 (E-31) mit echter Verdrahtung: `FrischePin` liest den **Wächterzustand** (Grundlinie #1 nach einem
 * Lauf des Bedienungshilfen-Wächters) – fremde Bedienungshilfe ⇒ nur ein Einmal-Token für genau den Auftrag.
 */
class FremddienstTokenTest {
    private val welt = WaechterWelt()
    private var ist = listOf(Element("talk/.T", "Sprachausgabe", "talk", fremd = false))
    private val bedienungshilfen =
        Mengenwaechter(Waechter.BEDIENUNGSHILFEN, Ereignisart.BEDIENUNGSHILFE_NEU, { ist }, welt.umgebung)
    private val pin = FrischePin(welt.uhr, Fremddienststand(welt.linien) { error("Rückfall darf nicht nötig sein") })
    private val auftrag = Auftrag.Einzeln(KatalogId("credentials"), false, Herkunft.OBERFLAECHE)
    private val umfang = setOf(KatalogId("credentials"))

    @Test
    fun `ohne fremde Bedienungshilfe gilt das 30-s-Fenster, mit ihr nur das Einmal-Token`() {
        bedienungshilfen.laufen()
        pin.bestaetigt()
        assertNotNull(pin.nachweis(umfang)) { "ohne fremden Dienst: ungebundener Nachweis" }

        ist = ist + Element("evil/.S", "Hilfe-App", "evil", fremd = true)
        bedienungshilfen.laufen()
        pin.bestaetigt()
        assertNull(pin.nachweis(umfang)) { "fremder Dienst laut Wächterzustand: kein ungebundener Nachweis" }
        val token = checkNotNull(pin.nachweis(umfang, auftrag))
        assertNull(pin.nachweis(umfang, auftrag)) { "nur ein Token je Eingabe" }
        assertFalse(pin.einloesen(token, umfang, Auftrag.Einzeln(KatalogId("debugging"), false, Herkunft.OBERFLAECHE)))
        assertTrue(pin.einloesen(token, umfang, auftrag))
        assertFalse(pin.einloesen(token, umfang, auftrag)) { "einmalig" }
    }
}
