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
    fun `Werte - Anzeigetexte ueberleben den Neustart, aeltere Dateien ohne sie gelten als leer (0_9_7)`() {
        val w = Einstellwerte(organisationsname = "Familie Muster", sperrbildschirmText = "Zeile 1\nZeile 2")
        assertTrue(WerteSpeicher(datei()).schreiben(w).isSuccess)
        assertEquals(w, WerteSpeicher(datei()).lesen())
        datei().writeText(
            """{"v":1,"starkeAuthStunden":4,"sperrzeitSekunden":60,"komplexitaet":"HOCH",""" +
                """"updateStartMinute":120,"updateEndeMinute":240,"dnsHost":"dns.quad9.net"}""",
        )
        val alt = WerteSpeicher(datei()).lesen()
        assertEquals("", alt.organisationsname)
        assertEquals("", alt.sperrbildschirmText)
    }

    @Test
    fun `Werte - ungueltige Anzeigetexte werden nicht gespeichert`() {
        val s = WerteSpeicher(datei())
        assertTrue(s.schreiben(Einstellwerte(organisationsname = "a\nb")).isFailure)
        assertTrue(s.schreiben(Einstellwerte(organisationsname = " mit Rand ")).isFailure)
        assertTrue(s.schreiben(Einstellwerte(organisationsname = "x".repeat(61))).isFailure)
        assertTrue(s.schreiben(Einstellwerte(sperrbildschirmText = "1\n2\n3\n4")).isFailure)
        assertTrue(s.schreiben(Einstellwerte(sperrbildschirmText = "x".repeat(201))).isFailure)
        assertTrue(s.schreiben(Einstellwerte(sperrbildschirmText = "a\tb")).isFailure)
        assertTrue(s.schreiben(Einstellwerte(organisationsname = "\u2800".repeat(5))).isFailure)
        assertEquals(Einstellwerte(), WerteSpeicher(datei()).lesen())
    }

    @Test
    fun `B-01 - ein ungueltiger Anzeigetext macht die Datei nicht unlesbar, Fallback leer und Hinweis`() {
        datei().parentFile?.mkdirs()
        datei().writeText(
            """{"v":1,"starkeAuthStunden":4,"sperrzeitSekunden":60,"komplexitaet":"HOCH",""" +
                """"updateStartMinute":120,"updateEndeMinute":240,"dnsHost":"dns.example.org",""" +
                """"fehlversuchSchwelle":3,"organisationsname":"a\u0007b","sperrbildschirmText":"Bitte melden"}""",
        )
        val s = WerteSpeicher(datei())
        val w = s.lesen()
        assertEquals("", w.organisationsname)
        assertEquals("Bitte melden", w.sperrbildschirmText)
        // die Sicherheitswerte der Datei bleiben erhalten
        assertEquals(3, w.fehlversuchSchwelle)
        assertEquals("dns.example.org", w.dnsHost)
        assertTrue(s.anzeigeVerworfen)
        // Schreiben mit gueltigen Werten raeumt den Hinweis ab
        assertTrue(s.schreiben(w).isSuccess)
        assertFalse(s.anzeigeVerworfen)
        assertFalse(WerteSpeicher(datei()).also { it.lesen() }.anzeigeVerworfen)
    }

    @Test
    fun `B-01 - ein bereinigbarer Anzeigetext wird uebernommen, kein Hinweis`() {
        datei().parentFile?.mkdirs()
        datei().writeText(
            """{"v":1,"starkeAuthStunden":4,"sperrzeitSekunden":60,"komplexitaet":"HOCH",""" +
                """"updateStartMinute":120,"updateEndeMinute":240,"dnsHost":"dns.quad9.net",""" +
                """"organisationsname":" Mu\u0308ller "}""",
        )
        val s = WerteSpeicher(datei())
        assertEquals("M\u00FCller", s.lesen().organisationsname)
        assertFalse(s.anzeigeVerworfen)
    }

    @Test
    fun `B-01 - ein ungueltiger Sicherheitswert wirft weiterhin`() {
        datei().parentFile?.mkdirs()
        datei().writeText(
            """{"v":1,"starkeAuthStunden":4,"sperrzeitSekunden":60,"komplexitaet":"HOCH",""" +
                """"updateStartMinute":120,"updateEndeMinute":240,"dnsHost":"kein host","organisationsname":"x"}""",
        )
        assertThrows(Exception::class.java) { WerteSpeicher(datei()).lesen() }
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
