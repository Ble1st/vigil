package de.ble1st.vigil.daten

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.daten.schluessel.AndroidSchluesselquelle
import de.ble1st.vigil.kern.protokoll.Eintraege
import de.ble1st.vigil.kern.protokoll.Eintragstyp
import de.ble1st.vigil.kern.protokoll.Kettenbefund
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Verdrahtung unter Robolectric: Ablageorte aus dem Context (CE/DE), und ohne echten AndroidKeyStore (Robolectric
 * hat keinen) arbeiten die Keystore-Ports fail-closed: kein Pfeffer, keine Protokollzeile.
 */
@RunWith(AndroidJUnit4::class)
class DatenAndroidTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `Orte liegen in filesDir bzw im DE-Speicher, ohne Keystore fail-closed`() {
        val orte = DatenOrte.aus(context)
        assertEquals(context.filesDir, orte.ce)
        assertTrue(orte.de.absolutePath != orte.ce.absolutePath)
        val daten = Daten(orte, AndroidSchluesselquelle(context), FakeUhr()) { 1L }
        assertNull("ohne Keystore kein Pfeffer ⇒ keine PIN (E-28)", daten.pfeffer.hmac(ByteArray(32)))
        val e = Eintraege.text(Eintragstyp.BERICHT, 1, 1, "x")
        assertTrue(daten.protokoll.eintragen(e).isFailure)
        assertEquals(Kettenbefund.Intakt(0), daten.start.pruefen().nachher)
        daten.neustart.schreiben(Neustartmarke(1, 2)).getOrThrow()
        assertTrue(File(orte.de, "neustart.json").isFile)
    }
}
