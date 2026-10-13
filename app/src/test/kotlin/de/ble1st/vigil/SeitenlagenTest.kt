package de.ble1st.vigil

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.ui.waechter.Waechterlogik
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * `Seitenlagen` (Lagen der M4-Seiten aus den [Dienste]n) unter Robolectric, im Stil von [DiensteTest]: aufgerufen wie
 * im Betrieb **auf dem Strang**; ohne Device Owner und ohne Soll sind die Lagen leer bzw. „aus“ – nie eine Ausnahme.
 */
@RunWith(AndroidJUnit4::class)
class SeitenlagenTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()

    /** Führt [block] auf dem Strang aus (wie `Bedienung.strang`) und gibt das Ergebnis zurück; Ausnahmen werfen. */
    private fun <T> aufStrang(block: () -> T): T {
        val fertig = CountDownLatch(1)
        val ergebnis = AtomicReference<Result<T>>()
        app.dienste.strang.einreihen {
            ergebnis.set(runCatching(block))
            fertig.countDown()
        }
        assertTrue("Strang hängt", fertig.await(30, TimeUnit.SECONDS))
        return ergebnis.get().getOrThrow()
    }

    private fun lagen() = Seitenlagen(app.dienste, app)

    @Test
    fun `Waechterlage - ohne Soll sind die schutzabhaengigen Waechter aus, der Kiosk ist aus`() {
        val l = aufStrang { lagen().waechter() }
        // Ohne Soll: Zero-Trust, Berechtigungs-Wächter und Sicherheitsprotokoll haben keine Wirkung (E-86).
        assertTrue(Waechter.ZERO_TRUST in l.aus)
        assertTrue(Waechter.BERECHTIGUNGEN in l.aus)
        assertTrue(Waechter.SICHERHEITSPROTOKOLL in l.aus)
        // Kein aktiver Kiosk ⇒ der Kiosk-Wächter ist „aus“, die Automaten ohne Katalog-ID im Soll ebenso.
        assertTrue(Waechter.KIOSK in l.aus)
        assertTrue(Waechter.USB_AUTOSPERRE in l.aus)
        assertTrue(Waechter.TAEGLICHER_NEUSTART in l.aus)
        // Verdrahtet sind die K-B-Wächter samt der Abläufe und Automaten aus der Wächterlogik.
        assertTrue(Waechter.ADB in l.verdrahtet)
        assertTrue(l.verdrahtet.containsAll(Waechterlogik.AUTOMATEN))
        assertTrue(l.uebernehmbar.all { it in Waechter.entries })
    }

    @Test
    fun `Appslage - ohne Soll Zero-Trust aus, die eigene App fehlt in der Liste`() {
        val l = aufStrang { lagen().apps() }
        assertFalse(l.zeroTrustAn)
        assertTrue(l.apps.none { it.paket == app.packageName })
        assertEquals("Pakete eindeutig", l.apps.size, l.apps.distinctBy { it.paket }.size)
    }

    @Test
    fun `Eingabelage - Eintraege eindeutig, Eingabe-Richtlinie nicht im Soll`() {
        val l = aufStrang { lagen().eingabe() }
        assertFalse(l.idAktiv)
        assertEquals(l.eintraege.size, l.eintraege.distinctBy { it.art to it.paket }.size)
    }

    @Test
    fun `Sicherheitsprotokoll - ohne Soll nicht im Soll, Zeilen ohne Vorstufe lesbar`() {
        val l = aufStrang { lagen().sicherheitsprotokoll() }
        assertFalse(l.imSoll)
        // Netzprotokoll nur lesbar, wenn der Dienst es liefert – die Lage selbst bleibt immer vorhanden.
        assertEquals(l.zeilen.size, l.zeilen.distinctBy { it.eintrag.id to it.eintrag.zeitNs }.size)
    }
}
