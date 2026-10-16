package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.Checklistenpunkt
import de.ble1st.vigil.daten.speicher.Checklistenspeicher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** N20 Checkliste: Rundweg, fehlende Datei = nichts abgehakt, unlesbar = Fehler, nur Ja/Nein und Zeitstempel. */
class ChecklistenspeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei() = File(tmp.root, "zustand/checkliste.json")

    @Test
    fun `Rundweg und fehlende Datei`() {
        val s = Checklistenspeicher(datei())
        assertTrue(s.lesen().getOrThrow().isEmpty())
        s.abhaken("sim_pin", true, 1_000L).getOrThrow()
        s.abhaken("play_protect", true, 2_000L).getOrThrow()
        s.abhaken("sim_pin", false, 3_000L).getOrThrow()
        assertEquals(
            mapOf("play_protect" to Checklistenpunkt(true, 2_000L), "sim_pin" to Checklistenpunkt(false, 3_000L)),
            Checklistenspeicher(datei()).lesen().getOrThrow(),
        )
    }

    @Test
    fun `unlesbare oder zu neue Datei ist ein Fehler, Abhaken heilt sie`() {
        val s = Checklistenspeicher(datei())
        s.abhaken("sim_pin", true, 1L).getOrThrow()
        datei().writeText("kein json")
        assertTrue(s.lesen().isFailure)
        datei().writeText("""{"v":99,"punkte":[]}""")
        assertTrue(s.lesen().isFailure)
        s.abhaken("identity_check", true, 5L).getOrThrow()
        assertEquals(mapOf("identity_check" to Checklistenpunkt(true, 5L)), s.lesen().getOrThrow())
    }

    @Test
    fun `ungueltige Schluessel werden abgelehnt`() {
        val s = Checklistenspeicher(datei())
        assertTrue(s.abhaken("", true, 1L).isFailure)
        assertTrue(s.abhaken("Name mit Leerzeichen", true, 1L).isFailure)
        assertTrue(s.abhaken("x".repeat(Checklistenspeicher.SCHLUESSEL_MAX + 1), true, 1L).isFailure)
        assertFalse(datei().exists())
    }

    @Test
    fun `die Datei enthaelt nur Schluessel, Ja-Nein und Zahlen`() {
        Checklistenspeicher(datei()).abhaken("codes_verwahrt", true, 1_760_000_000_000L).getOrThrow()
        assertEquals(
            """{"punkte":[{"punkt":"codes_verwahrt","erledigt":true,"wandMs":1760000000000}],"v":1}""",
            datei().readText(),
        )
    }
}
