package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.NetzSpeicher
import de.ble1st.vigil.daten.speicher.NotfallSpeicher
import de.ble1st.vigil.daten.speicher.WerteSpeicher
import de.ble1st.vigil.kern.automatik.Netzstand
import de.ble1st.vigil.kern.automatik.Simfrist
import de.ble1st.vigil.kern.automatik.Simzustand
import de.ble1st.vigil.kern.modell.Einstellwerte
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** M5 Dl. 3: Netzstand (#38/#39/#41), Notfall-Marke (E-83), neue Automatik-Werte. */
class NetzspeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei(name: String) = File(tmp.root, name)

    @Test
    fun `Netzstand - Rundweg, fehlt = leer, unlesbar wirft`() {
        val s = NetzSpeicher(datei("zustand/netz.json"))
        assertEquals(Netzstand(), s.lesen())
        val n = Netzstand(
            boot = 4L,
            sim = mapOf(0 to Simzustand.BEREIT, 1 to Simzustand.FEHLT),
            simFrist = Simfrist(1, 5_000L, 4L, versuche = 2),
            simAusgeloest = 4L,
            offlineSeitLaufMs = 9_000L,
            offlineGefeuert = setOf(15, 30),
            wlanLeerSeitLaufMs = 7L,
            btLeerSeitLaufMs = null,
        )
        s.schreiben(n).getOrThrow()
        assertEquals(n, NetzSpeicher(datei("zustand/netz.json")).lesen())
        datei("zustand/netz.json").writeText("kaputt")
        assertTrue(runCatching { NetzSpeicher(datei("zustand/netz.json")).lesen() }.isFailure)
    }

    @Test
    fun `Notfall-Marke - Rundweg, fehlt = keine`() {
        val s = NotfallSpeicher(datei("sicherheit/notfall.json"))
        assertNull(s.lesen())
        s.schreiben(12L).getOrThrow()
        assertEquals(12L, NotfallSpeicher(datei("sicherheit/notfall.json")).lesen())
    }

    @Test
    fun `Automatik-Werte M5 Dl 3 - Rundweg und Grenzen`() {
        val w = WerteSpeicher(datei("zustand/werte.json"))
        val neu = Einstellwerte(
            simNotschalter = true, offlineSchwellen = setOf(30, 15), funkAusWlan = true, funkAusMinuten = 5,
        )
        w.schreiben(neu).getOrThrow()
        assertEquals(neu, WerteSpeicher(datei("zustand/werte.json")).lesen())
        assertTrue(w.schreiben(Einstellwerte(offlineSchwellen = setOf(45))).isFailure)
        assertTrue(w.schreiben(Einstellwerte(funkAusMinuten = 7)).isFailure)
    }
}
