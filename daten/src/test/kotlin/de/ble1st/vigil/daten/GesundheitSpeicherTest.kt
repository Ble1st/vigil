package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.GesundheitSpeicher
import de.ble1st.vigil.kern.waechter.Gesundheit
import de.ble1st.vigil.kern.waechter.Gesundheitsfolge
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.testing.FakeUhr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Datei-Roundtrip des Ausfall-Merkers (`waechter/gesundheit.json`, #23; M7-Gesamttest Befund 1): ein Ausfall
 * überlebt den Prozessneustart – und endet nach dem Neustart mit dem nächsten erfolgreichen Lauf.
 */
class GesundheitSpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val uhr = FakeUhr()

    @Test
    fun `Ausfall ueberlebt den Neustart und endet mit dem naechsten Erfolg`() {
        val datei = File(tmp.root, "waechter/gesundheit.json")
        val vorher = Gesundheit(GesundheitSpeicher(datei), uhr) {}
        vorher.ausfall(Waechter.SOLL_ABGLEICH, "Gerät nicht lesbar")
        vorher.ausfall(Waechter.MELDER, "Benachrichtigungen nicht erlaubt")
        vorher.gemeldetSetzen(Waechter.SOLL_ABGLEICH, "u=[];z=[x]")
        // Neuer Prozess: neue Objekte, gleiche Datei.
        val stand = GesundheitSpeicher(datei).lesen()
        val soll = stand.von(Waechter.SOLL_ABGLEICH)
        assertEquals("Gerät nicht lesbar", soll.ausfall)
        assertEquals(uhr.wand, soll.ausfallSeitWandMs)
        assertEquals("u=[];z=[x]", soll.gemeldet)
        assertTrue(stand.von(Waechter.MELDER).faellt)
        val nachher = Gesundheit(GesundheitSpeicher(datei), uhr) {}
        uhr.wand += 1_000
        assertEquals(Gesundheitsfolge.RUECKKEHR, nachher.erfolg(Waechter.SOLL_ABGLEICH))
        val neu = GesundheitSpeicher(datei).lesen().von(Waechter.SOLL_ABGLEICH)
        assertFalse(neu.faellt)
        assertNull(neu.ausfallSeitWandMs)
        assertEquals(uhr.wand, neu.letzterErfolgWandMs)
        assertEquals("gemeldetes Merkmal bleibt", "u=[];z=[x]", neu.gemeldet)
        assertTrue(GesundheitSpeicher(datei).lesen().von(Waechter.MELDER).faellt)
    }
}
