package de.ble1st.vigil

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.daten.protokoll.JsonlProtokollDatei
import de.ble1st.vigil.kern.aenderung.Ergebnis
import de.ble1st.vigil.kern.modell.Auftrag
import de.ble1st.vigil.kern.modell.Freigabe
import de.ble1st.vigil.kern.modell.Herkunft
import de.ble1st.vigil.kern.modell.KatalogId
import de.ble1st.vigil.kern.selbsttest.Selbsttestergebnis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Verdrahtung unter Robolectric: `VigilApplication` baut die `Dienste`, die Startroutine läuft auf dem Strang
 * (Selbsttest bestanden), und ohne Device Owner bricht der Änderungspfad vor jeder Wirkung ab (fail-closed).
 */
@RunWith(AndroidJUnit4::class)
class DiensteTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()

    private fun strangLeer() {
        val fertig = CountDownLatch(1)
        app.dienste.strang.einreihen { fertig.countDown() }
        assertTrue("Strang hängt", fertig.await(30, TimeUnit.SECONDS))
    }

    @Test
    fun `Start auf dem Strang, Selbsttest bestanden, ohne Device Owner kein Setzen`() {
        strangLeer()
        val d = app.dienste
        assertTrue("Selbsttest nach dem Start", d.selbsttest.bestanden())
        assertEquals(Selbsttestergebnis.Bestanden, d.selbsttestAusfuehren())
        assertEquals(app.packageName, d.fakten.fakten().eigenesPaket)
        val usb = KatalogId("usb_file_transfer")
        val r = d.aenderungen.ausfuehren(Auftrag.Einzeln(usb, true, Herkunft.OBERFLAECHE), Freigabe.KEINE, d.fakten)
        assertTrue(r.toString(), r is Ergebnis.Abgebrochen)
        assertTrue("nichts im Soll", usb !in d.daten.soll.lesen().ids)
    }

    @Test
    fun `Export (E-46) schreibt Protokoll als ZIP und merkt den Zeitpunkt fuer die Fakten`() {
        strangLeer()
        val d = app.dienste
        val aus = ByteArrayOutputStream()
        assertTrue(d.exportieren { aus })
        val gemerkt = d.daten.export.letzterExportWandMs()
        assertNotNull(gemerkt)
        assertEquals(gemerkt, d.fakten.fakten().letzterExportWandMs)
        val namen = ZipInputStream(ByteArrayInputStream(aus.toByteArray())).use { z ->
            generateSequence { z.nextEntry?.name }.toList()
        }
        assertTrue(namen.toString(), JsonlProtokollDatei.DATEI in namen)
    }
}
