package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.schluessel.Attestierungsablage
import de.ble1st.vigil.daten.schluessel.Attestierungseintrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * V-02: Attestierungsablage (`zustand/attestierung.json`) – V2-Format, additive Migration (V1 lesbar),
 * fehlender Datensatz = V1-Schlüssel (kein Fehler), unlesbar ⇒ `null`/`failure`, nie eine Ausnahme.
 */
class AttestierungsablageTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei() = File(tmp.root, "zustand/attestierung.json")
    private fun ablage() = Attestierungsablage(datei())

    private val eintrag = Attestierungseintrag(
        alias = "vigil_protokoll_mac",
        attestiert = true,
        sicherheitsstufe = "TEE",
        zertifikatFingerabdruck = "ab".repeat(32),
        zertifikate = listOf("QmFzZTY0", "Um9vdA=="),
        erstelltWandMs = 1_760_000_000_000L,
    )

    @Test
    fun `Rundweg - merken und lesen, Datei traegt v2`() {
        val a = ablage()
        assertTrue(a.merken(eintrag).isSuccess)
        assertEquals(eintrag, a.lesen("vigil_protokoll_mac"))
        assertTrue(datei().readText().contains("\"v\":2"))
        assertNull(a.lesen("vigil_pin_pfeffer"))
    }

    @Test
    fun `verifiedBootState laeuft durch die Ablage, fehlt in aelteren Dateien als null`() {
        val a = ablage()
        a.merken(eintrag.copy(verifiedBootState = "VERIFIED")).getOrThrow()
        assertEquals("VERIFIED", a.lesen("vigil_protokoll_mac")?.verifiedBootState)
        // Datei ohne das Feld (vor dem Nachtrag geschrieben): lesbar, Wert null.
        datei().writeText(
            "{\"eintraege\":{\"vigil_protokoll_mac\":{\"alias\":\"vigil_protokoll_mac\",\"attestiert\":true}},\"v\":2}",
        )
        val alt = ablage().lesen("vigil_protokoll_mac")
        assertEquals(true, alt?.attestiert)
        assertNull(alt?.verifiedBootState)
    }

    @Test
    fun `zwei Aliase unabhaengig, letzter Stand gewinnt`() {
        val a = ablage()
        a.merken(eintrag).getOrThrow()
        a.merken(eintrag.copy(alias = "vigil_pin_pfeffer", attestiert = false)).getOrThrow()
        assertTrue(a.lesen("vigil_protokoll_mac")!!.attestiert)
        assertFalse(a.lesen("vigil_pin_pfeffer")!!.attestiert)
        a.merken(eintrag.copy(attestiert = false)).getOrThrow()
        assertFalse(a.lesen("vigil_protokoll_mac")!!.attestiert)
        assertFalse(a.lesen("vigil_pin_pfeffer")!!.attestiert)
    }

    @Test
    fun `entfernen loescht nur den Alias`() {
        val a = ablage()
        a.merken(eintrag).getOrThrow()
        a.merken(eintrag.copy(alias = "vigil_kanarie")).getOrThrow()
        assertTrue(a.entfernen("vigil_protokoll_mac").isSuccess)
        assertNull(a.lesen("vigil_protokoll_mac"))
        assertEquals("vigil_kanarie", a.lesen("vigil_kanarie")?.alias)
        assertTrue(datei().readText().contains("\"v\":2"))
    }

    @Test
    fun `fehlende Datei - lesen null, merken legt an`() {
        val a = ablage()
        assertNull(a.lesen("vigil_protokoll_mac"))
        assertTrue(a.merken(eintrag).isSuccess)
        assertEquals(eintrag, a.lesen("vigil_protokoll_mac"))
    }

    @Test
    fun `V1-Datei bleibt lesbar - Migration traegt die Attestierungsfelder additiv nach`() {
        datei().parentFile?.mkdirs()
        datei().writeText(
            """{"eintraege":{"vigil_protokoll_mac":{"alias":"vigil_protokoll_mac"}},"v":1}""",
        )
        val a = ablage()
        val gelesen = a.lesen("vigil_protokoll_mac")
        assertEquals("vigil_protokoll_mac", gelesen?.alias)
        assertFalse(gelesen!!.attestiert)
        assertNull(gelesen.sicherheitsstufe)
        assertNull(gelesen.zertifikatFingerabdruck)
        assertTrue(gelesen.zertifikate.isEmpty())
        assertEquals(0L, gelesen.erstelltWandMs)
        // Beim nächsten Merken wird die Datei auf v2 angehoben.
        assertTrue(a.merken(eintrag).isSuccess)
        assertTrue(datei().readText().contains("\"v\":2"))
        assertEquals(eintrag, a.lesen("vigil_protokoll_mac"))
    }

    @Test
    fun `zu neues Schema (v3) oder fehlendes v - unlesbar, merken verweigert`() {
        datei().parentFile?.mkdirs()
        datei().writeText("""{"eintraege":{"vigil_protokoll_mac":{"alias":"vigil_protokoll_mac"}},"v":3}""")
        val a = ablage()
        assertNull(a.lesen("vigil_protokoll_mac"))
        assertTrue(a.merken(eintrag).isFailure)
        datei().writeText("""{"eintraege":{"vigil_protokoll_mac":{"alias":"vigil_protokoll_mac"}}}""")
        assertNull(a.lesen("vigil_protokoll_mac"))
        assertTrue(a.merken(eintrag).isFailure)
    }

    @Test
    fun `kaputte Datei - lesen null, merken verweigert (fail-closed, kein Ueberschreiben)`() {
        datei().parentFile?.mkdirs()
        datei().writeText("{kein json")
        val a = ablage()
        assertNull(a.lesen("vigil_protokoll_mac"))
        assertTrue(a.merken(eintrag).isFailure)
        assertEquals("{kein json", datei().readText())
    }
}
