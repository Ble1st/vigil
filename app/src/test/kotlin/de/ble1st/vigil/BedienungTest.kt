package de.ble1st.vigil

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.katalog.Katalog
import de.ble1st.vigil.kern.protokoll.Lesemarke
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `Bedienung` (Implementierung des Oberflächen-Interfaces) unter Robolectric, im Stil von [DiensteTest]: jede Methode
 * läuft über den Strang; ohne Device Owner und frischen Zustand liefern die Lagen die vorsichtigen Werte, nie eine
 * Ausnahme zur Oberfläche.
 */
@RunWith(AndroidJUnit4::class)
class BedienungTest {
    private val app = ApplicationProvider.getApplicationContext<VigilApplication>()
    private val b get() = app.dienste.bedienung

    @Test
    fun `Lage ohne Device Owner und ohne Einfuehrung`() {
        val l = runBlocking { b.lage() }
        assertFalse(l.deviceOwner)
        assertTrue(l.einfuehrungOffen)
        assertNull(l.letzterExportWandMs)
        assertNull(l.auswegPruefbar)
        assertTrue(l.ausfaelle.distinct().size == l.ausfaelle.size)
    }

    @Test
    fun `Einfuehrungslage - nichts gesetzt, nicht abgeschlossen`() {
        val l = runBlocking { b.einfuehrungslage() }
        assertFalse(l.abgeschlossen)
        assertFalse(l.codesNotiert)
        assertFalse(l.exportiert)
    }

    @Test
    fun `Hinweise lassen sich setzen und zuruecknehmen, die Einstellungslage folgt`() {
        runBlocking {
            assertTrue(b.hinweiseSetzen(false))
            assertFalse(b.einstellungslage().hinweise)
            assertFalse(checkNotNull(b.schutzlage()).hinweise)
            assertTrue(b.hinweiseSetzen(true))
            assertTrue(b.einstellungslage().hinweise)
        }
    }

    @Test
    fun `Gelesen-Marken - setzen und lesen`() {
        runBlocking {
            val marken = setOf(Lesemarke(3L, 1_000L), Lesemarke(5L, 2_000L))
            assertTrue(b.gelesenSetzen(marken))
            assertEquals(marken, b.gelesen())
            assertTrue(b.gelesenSetzen(emptySet()))
        }
    }

    @Test
    fun `Schutzlage - alle Katalog-IDs mit Ist-Wert-Zeile, nichts im Soll`() {
        val l = checkNotNull(runBlocking { b.schutzlage() })
        assertEquals(Katalog.ids, l.ist.keys)
        assertTrue(l.soll.isEmpty())
    }

    @Test
    fun `Kioskbild - Kiosk aus, ohne Device Owner`() {
        val k = checkNotNull(runBlocking { b.kioskbild() })
        assertFalse(k.aktiv)
        assertFalse(k.deviceOwner)
        assertEquals(false, k.lockTaskErlaubt)
    }

    @Test
    fun `Automatikstand - leeres Soll, kein Notfall-PIN`() {
        val a = checkNotNull(runBlocking { b.automatikstand() })
        assertTrue(a.soll.isEmpty())
        assertTrue(a.notfallGesetzt != true)
    }

    @Test
    fun `Werte zuruecknehmen ohne vorherige Aenderung - false`() {
        assertFalse(runBlocking { b.werteZuruecknehmen() })
    }

    @Test
    fun `Wochenberichte - leer, nicht null`() {
        assertNotNull(runBlocking { b.wochenberichte() })
    }
}
