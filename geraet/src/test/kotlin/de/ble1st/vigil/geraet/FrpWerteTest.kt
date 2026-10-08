package de.ble1st.vigil.geraet

import de.ble1st.vigil.kern.modell.Einstellwerte
import org.junit.Assert.assertEquals
import org.junit.Test

/** E-54 (M7 Dl. 2): die gespeicherten FRP-Konten erreichen die Maßnahme `frp_policy` (und damit `Fakten.frpKonten`). */
class FrpWerteTest {
    @Test
    fun `FRP-Konten aus den Einstellwerten`() {
        val w = Einstellwerte(frpKonten = listOf("123456789012345678901"))
        assertEquals(listOf("123456789012345678901"), Massnahmenwerte.aus(w).frpKonten)
        assertEquals(emptyList<String>(), Massnahmenwerte.aus(Einstellwerte()).frpKonten)
    }
}
