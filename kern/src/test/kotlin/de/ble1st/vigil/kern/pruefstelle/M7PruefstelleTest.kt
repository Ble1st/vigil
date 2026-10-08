package de.ble1st.vigil.kern.pruefstelle

import de.ble1st.vigil.kern.modell.Aenderung
import de.ble1st.vigil.kern.modell.Anfrage
import de.ble1st.vigil.kern.modell.Fakten
import de.ble1st.vigil.kern.modell.Pruefcode
import de.ble1st.vigil.kern.modell.Urteil
import de.ble1st.vigil.kern.modell.ids
import de.ble1st.vigil.testing.Beispiele
import de.ble1st.vigil.testing.Eigenschaft.fuerAlle
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.orNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** M7 Dl. 1: E-96 (Biometrie zählt nur mit Vigils Schlüssel) und L7 mit dem Fakt „Selbstupdate-Session offen“. */
class M7PruefstelleTest {
    private val gut = Beispiele.fakten()

    @Test
    fun `E-96 Biometrie-Fakt nur true, wenn System und Vigil-Schluessel true sind`() =
        fuerAlle(Arb.boolean().orNull(0.3), Arb.boolean().orNull(0.3)) { system, schluessel ->
            val f = Fakten.biometrieAusstieg(system, schluessel)
            assertEquals(system == true && schluessel == true, f == true)
            if (system == false || schluessel == false) assertEquals(false, f)
            // Gleiche Zählung wie der Ausweg-Bewerter: ohne Schlüssel zählt Biometrie nie als Ausstieg (L2).
            val mit = Pruefstelle.ausstiege(gut.copy(biometrieKlasse3 = f))
            val ohne = Pruefstelle.ausstiege(gut.copy(biometrieKlasse3 = false))
            assertEquals(if (f == true) ohne + 1 else ohne, mit)
        }

    @Test
    fun `L7 neue Installationssperre bei offener Selbstupdate-Session wird auch einzeln verweigert`() {
        val einzeln = Anfrage.Einzeln(Aenderung(emptySet(), ids("install_apps")))
        assertTrue(Pruefstelle.bewerten(einzeln, gut) is Urteil.Bestaetigung)
        val offen = Pruefstelle.bewerten(einzeln, gut.copy(selbstupdateOffen = true))
        assertTrue(offen is Urteil.Verweigert && offen.hat(Pruefcode.L7_INSTALL_SPERRE)) { "$offen" }
        val unlesbar = Pruefstelle.bewerten(einzeln, gut.copy(selbstupdateOffen = null))
        assertTrue(unlesbar is Urteil.Verweigert && unlesbar.hat(Pruefcode.FAKTEN_UNLESBAR)) { "$unlesbar" }
        // Lockerung bleibt immer erlaubt, auch bei offener Session.
        val aus = Anfrage.Einzeln(Aenderung(ids("install_apps"), emptySet()))
        assertTrue(Pruefstelle.bewerten(aus, gut.copy(selbstupdateOffen = null)) is Urteil.Erlaubt)
    }
}
