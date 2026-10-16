package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.DateiNeustartMerker
import de.ble1st.vigil.daten.speicher.Terminspeicher
import de.ble1st.vigil.daten.speicher.WerteSpeicher
import de.ble1st.vigil.daten.speicher.Zubehoerliste
import de.ble1st.vigil.kern.automatik.Alarmart
import de.ble1st.vigil.kern.automatik.Termin
import de.ble1st.vigil.kern.automatik.Zubehoer
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.reaktion.Neustartmarke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Speicher der Automaten (M5 Dl. 1): Termine, Zubehör-Liste, Merker mit Anlass, Automatik-Werte. */
class AutomatikspeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei(name: String) = File(tmp.root, "zustand/$name")

    @Test
    fun `Termine - Rundweg, Entfernen, unbekannter Name uebergangen`() {
        val s = Terminspeicher(datei("termine.json"))
        assertTrue(s.lesen().isEmpty())
        val t = Termin(Alarmart.INAKTIVITAET, 123L, 7L, versuche = 2)
        s.schreiben(t).getOrThrow()
        s.schreiben(Termin(Alarmart.TAEGLICHER_NEUSTART, 9L, 7L)).getOrThrow()
        assertEquals(t, Terminspeicher(datei("termine.json")).lesen()[Alarmart.INAKTIVITAET])
        s.entfernen(Alarmart.INAKTIVITAET).getOrThrow()
        assertEquals(setOf(Alarmart.TAEGLICHER_NEUSTART), s.lesen().keys)
        datei("termine.json").writeText("""{"v":1,"je":{"UNBEKANNT":{"zeitpunktMs":1,"boot":1}}}""")
        assertTrue(s.lesen().isEmpty())
    }

    @Test
    fun `Zubehoer - merken erneuert Name und Zeit, Vertrauen bleibt, unbekannt nicht vertrauensfaehig, Obergrenze`() {
        val z = Zubehoerliste(datei("zubehoer.json"))
        z.merken(Zubehoer("Firma|Radio", "Radio", 1L)).getOrThrow()
        assertTrue(z.vertrauen("Firma|Radio", true).getOrThrow())
        assertFalse(z.vertrauen("gibt|es nicht", true).getOrThrow())
        z.merken(Zubehoer("Firma|Radio", "Radio 2", 2L)).getOrThrow()
        val e = Zubehoerliste(datei("zubehoer.json")).lesen().single()
        assertEquals(Zubehoer("Firma|Radio", "Radio 2", 2L, vertraut = true), e)
        (1..Zubehoerliste.HOECHSTENS + 5).forEach { i -> z.merken(Zubehoer("$i:$i", "Stick $i", 10L + i)).getOrThrow() }
        val alle = z.lesen()
        assertEquals(Zubehoerliste.HOECHSTENS, alle.size)
        assertTrue("vertraut fällt nie heraus", alle.any { it.schluessel == "Firma|Radio" && it.vertraut })
        assertFalse(datei("zubehoer.json").readText().contains("serial", ignoreCase = true))
    }

    @Test
    fun `Zubehoer entfernen nimmt den Eintrag mit seinem Vertrauen (Seite Automatik)`() {
        val z = Zubehoerliste(datei("zubehoer.json"))
        z.merken(Zubehoer("Firma|Radio", "Radio", 1L)).getOrThrow()
        z.vertrauen("Firma|Radio", true).getOrThrow()
        assertTrue(z.entfernen("Firma|Radio").getOrThrow())
        assertFalse(z.entfernen("Firma|Radio").getOrThrow())
        assertTrue(Zubehoerliste(datei("zubehoer.json")).lesen().isEmpty())
    }

    @Test
    fun `Neustart-Merker mit Anlass, alte Datei ohne Anlass lesbar`() {
        val m = DateiNeustartMerker(datei("neustart.json"))
        m.schreiben(Neustartmarke(3L, 99L, "Inaktivität: 480 min ohne Entsperren")).getOrThrow()
        val gelesen = DateiNeustartMerker(datei("neustart.json")).lesen()
        assertEquals("Inaktivität: 480 min ohne Entsperren", gelesen?.anlass)
        datei("neustart.json").writeText("""{"v":1,"marke":{"boot":3,"laufMs":99}}""")
        assertEquals(Neustartmarke(3L, 99L), m.lesen())
    }

    @Test
    fun `Automatik-Werte im Rundweg, ungueltige Frist abgelehnt`() {
        val w = WerteSpeicher(datei("werte.json"))
        val neu = Einstellwerte(
            inaktivitaetMinuten = 10, neustartMinute = 180, usbHardware = true, hotspotBeiSperre = true,
            mikrofonBeiSperre = true, kameraBeiSperre = true,
        )
        w.schreiben(neu).getOrThrow()
        assertEquals(neu, WerteSpeicher(datei("werte.json")).lesen())
        // Ältere Datei ohne das Feld ⇒ Kamera bei Sperre aus.
        val alt = datei("werte.json").readText().replace("\"kameraBeiSperre\":true,", "")
        check(!alt.contains("kameraBeiSperre")) { alt }
        datei("werte.json").writeText(alt)
        assertEquals(neu.copy(kameraBeiSperre = false), WerteSpeicher(datei("werte.json")).lesen())
        assertTrue(w.schreiben(Einstellwerte(inaktivitaetMinuten = 7)).isFailure)
        assertTrue(w.schreiben(Einstellwerte(neustartMinute = 61)).isFailure)
    }
}
