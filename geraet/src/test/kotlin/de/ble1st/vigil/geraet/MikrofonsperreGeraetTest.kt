package de.ble1st.vigil.geraet

import android.os.UserManager
import de.ble1st.vigil.kern.automatik.Mikrofonsperre
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N18: `no_unmute_microphone` über den Port `Laufzeitgeraet` (Diebstahl-Sperre) – Setzen und Rücklesen aus
 * `getUserRestrictions`, ohne Katalog-ID (Sicherheitsprotokoll meldet ein Fremd-Entfernen wie bei
 * `no_config_tethering` als „nicht im Soll“).
 */
class MikrofonsperreGeraetTest {
    private val z = FakeDpmZugriff()
    private val tabelle = Massnahmentabelle(z, { Massnahmenwerte() }, FakeGeraetemerker())
    private val geraet = Laufzeitrestriktionen(z, tabelle)
    private val mik = Mikrofonsperre.RESTRIKTION

    @Test
    fun `Schluessel ist DISALLOW_UNMUTE_MICROPHONE und hat keine Katalog-ID`() {
        assertEquals(UserManager.DISALLOW_UNMUTE_MICROPHONE, mik)
        assertNull(geraet.katalogId(mik))
        assertNull(tabelle.idFuerRestriktion(UserManager.DISALLOW_CONFIG_TETHERING))
    }

    @Test
    fun `setzen und zuruecknehmen werden aus den Nutzerrestriktionen zurueckgelesen`() {
        assertEquals(false, geraet.ist(mik))
        assertTrue(geraet.setzen(mik, true).isSuccess)
        assertEquals(true, geraet.ist(mik))
        assertTrue(mik in z.restriktionen)
        assertTrue(geraet.setzen(mik, false).isSuccess)
        assertEquals(false, geraet.ist(mik))
    }

    /** Core-M6 (1.0.2): ein hängender Rest gilt nicht als zurückgenommen und wird über Auffrischen entfernt. */
    @Test
    fun `haengender Rest - wirksam, nicht eigen, Auffrischen entfernt ihn`() {
        val wlan = "no_change_wifi_state"
        z.haengend += wlan
        assertEquals(true, geraet.ist(wlan))
        assertEquals(setOf(wlan), geraet.nichtEigenWirksam())
        assertTrue(geraet.auffrischen(wlan).isSuccess)
        assertEquals(false, geraet.ist(wlan))
        assertEquals(emptySet<String>(), geraet.nichtEigenWirksam())
        z.deviceOwner = false
        assertTrue(geraet.auffrischen(wlan).isFailure)
    }

    @Test
    fun `still verworfen - Setzen gelingt, Ruecklesen zeigt die Abweichung`() {
        z.restriktionVerworfen += mik
        assertTrue(geraet.setzen(mik, true).isSuccess)
        assertEquals(false, geraet.ist(mik))
    }

    @Test
    fun `abgelehnt, ohne Device Owner oder unlesbar - Fehler bzw null, nie eine Annahme`() {
        z.restriktionAbgelehnt += mik
        assertTrue(geraet.setzen(mik, true).isFailure)
        z.restriktionAbgelehnt.clear()
        z.deviceOwner = false
        assertTrue(geraet.setzen(mik, true).isFailure)
        assertFalse(mik in z.restriktionen)
        z.lesenWirft = true
        assertNull(geraet.ist(mik))
    }
}
