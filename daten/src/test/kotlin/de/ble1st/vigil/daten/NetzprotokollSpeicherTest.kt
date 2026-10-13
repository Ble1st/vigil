package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.NetzprotokollSpeicher
import de.ble1st.vigil.kern.protokoll.Netzeintrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Datei-Roundtrip des Netzprotokolls (#58, E-14): JSONL, keine Nutzdaten, Löschung > 7 Tage beim Abruf/Tageslauf. */
class NetzprotokollSpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val jetzt = 1_800_000_000_000L
    private val tag = 24L * 60 * 60 * 1000

    @Test
    fun `Roundtrip, alte Eintraege fallen beim Abruf und im Tageslauf weg`() {
        val datei = File(tmp.root, "waechter/netzprotokoll.jsonl")
        val s = NetzprotokollSpeicher(datei)
        val dns = Netzeintrag(jetzt - tag, "com.app", Netzeintrag.DNS, "beispiel.de", antworten = 2)
        val conn = Netzeintrag(jetzt - 2 * tag, "com.app", Netzeintrag.VERBINDUNG, "192.0.2.1", 443)
        assertEquals(2, s.anhaengen(listOf(dns, conn), jetzt).getOrThrow())
        assertEquals(listOf(conn, dns), NetzprotokollSpeicher(datei).eintraege())
        assertFalse("keine Antwortadressen", datei.readText().contains("addrs"))
        // Synthetisch alte Zeile (wie der Debug-Befehl) – der Tageslauf entfernt sie.
        datei.appendText("{\"t\":${jetzt - 8 * tag},\"paket\":\"alt\",\"art\":\"dns\",\"ziel\":\"alt.de\"}\nkaputt\n")
        assertEquals(1, s.bereinigen(jetzt).getOrThrow())
        assertEquals(listOf(conn, dns), s.eintraege())
        // Nach 7 Tagen ist auch der Rest weg.
        assertEquals(2, s.bereinigen(jetzt + 7 * tag).getOrThrow())
        assertEquals(emptyList<Netzeintrag>(), s.eintraege())
    }

    @Test
    fun `loeschen entfernt Datei und Temp-Datei, ist idempotent und die Ablage danach nutzbar`() {
        val datei = File(tmp.root, "waechter/netzprotokoll.jsonl")
        val s = NetzprotokollSpeicher(datei)
        // Ohne Datei und ohne Verzeichnis: Erfolg.
        s.loeschen().getOrThrow()
        s.anhaengen(listOf(Netzeintrag(jetzt, "com.app", Netzeintrag.DNS, "beispiel.de")), jetzt).getOrThrow()
        File(datei.parentFile, datei.name + ".tmp").writeText("rest")
        assertTrue(datei.isFile)
        s.loeschen().getOrThrow()
        assertFalse(datei.exists())
        assertFalse(File(datei.parentFile, datei.name + ".tmp").exists())
        assertEquals(emptyList<Netzeintrag>(), s.eintraege())
        assertEquals(0L, s.bytes())
        s.loeschen().getOrThrow()
        assertEquals(1, s.anhaengen(listOf(Netzeintrag(jetzt, "com.app", Netzeintrag.DNS, "b.de")), jetzt).getOrThrow())
    }
}
