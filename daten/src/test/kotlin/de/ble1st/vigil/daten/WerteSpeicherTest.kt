package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.OberflaechenSpeicher
import de.ble1st.vigil.daten.speicher.WerteSpeicher
import de.ble1st.vigil.kern.modell.Einstellwerte
import de.ble1st.vigil.kern.modell.Komplexitaet
import de.ble1st.vigil.kern.modell.Updatefenster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Maßnahmenwerte (E-43) und Oberflächen-Grundeinstellungen als eigene atomare Dateien. */
class WerteSpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei() = File(tmp.root, "zustand/werte.json")

    @Test
    fun `Werte - fehlt ergibt Vorgabe, gespeichert ueberlebt neue Instanz, ungueltig wird abgewiesen`() {
        assertEquals(Einstellwerte(), WerteSpeicher(datei()).lesen())
        val w = Einstellwerte(
            starkeAuthStunden = 24,
            sperrzeitSekunden = 300,
            komplexitaet = Komplexitaet.NIEDRIG,
            updatefenster = Updatefenster(1320, 0),
            dnsHost = "dns.example.org",
            eingabeFreigabe = setOf("org.example.b", "org.example.a"),
        )
        assertTrue(WerteSpeicher(datei()).schreiben(w).isSuccess)
        assertEquals(w, WerteSpeicher(datei()).lesen())
        val s = WerteSpeicher(datei())
        assertTrue(s.schreiben(w.copy(sperrzeitSekunden = 7)).isFailure)
        assertEquals(w, WerteSpeicher(datei()).lesen())
    }

    @Test
    fun `Werte - unlesbare oder manipulierte Datei wirft statt still die Vorgabe zu liefern`() {
        datei().parentFile?.mkdirs()
        datei().writeText("{ kaputt")
        assertThrows(Exception::class.java) { WerteSpeicher(datei()).lesen() }
        datei().writeText(
            """{"v":1,"starkeAuthStunden":5,"sperrzeitSekunden":60,"komplexitaet":"HOCH",""" +
                """"updateStartMinute":120,"updateEndeMinute":240,"dnsHost":"dns.quad9.net"}""",
        )
        assertThrows(Exception::class.java) { WerteSpeicher(datei()).lesen() }
    }

    @Test
    fun `Oberflaeche - Hinweise Vorgabe an, abschaltbar`() {
        val o = OberflaechenSpeicher(File(tmp.root, "zustand/oberflaeche.json"))
        assertTrue(o.hinweise())
        assertTrue(o.hinweiseSetzen(false).isSuccess)
        assertFalse(OberflaechenSpeicher(File(tmp.root, "zustand/oberflaeche.json")).hinweise())
    }
}
