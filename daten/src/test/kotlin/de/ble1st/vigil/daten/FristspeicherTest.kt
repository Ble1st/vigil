package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.Fristspeicher
import de.ble1st.vigil.kern.frist.Fristeintrag
import de.ble1st.vigil.kern.modell.Richtlinienwahl
import de.ble1st.vigil.kern.modell.Stufe
import de.ble1st.vigil.kern.modell.Zusatz
import de.ble1st.vigil.kern.modell.ids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Fristmerker (F1): Rundweg, fehlende Datei = leer, unlesbar/unbekannt = Fehler, nur IDs und Zahlen. */
class FristspeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun datei() = File(tmp.root, "zustand/fristen.json")

    private val eintrag = Fristeintrag(
        nr = 4L,
        ids = ids("credentials", "bluetooth_sharing"),
        vorher = Richtlinienwahl(Stufe.FESTUNG, setOf(Zusatz.UNTERWEGS), ids("usb_otg"), ids("credentials")),
        nachher = Richtlinienwahl(Stufe.FESTUNG, setOf(Zusatz.UNTERWEGS), ids("usb_otg")),
        fristMs = 3_600_000L,
        laufMs = 123L,
        wandMs = 456L,
        boot = 9L,
        versuche = 2,
    )

    @Test
    fun `Rundweg und fehlende Datei`() {
        val s = Fristspeicher(datei())
        assertTrue(s.lesen().getOrThrow().isEmpty())
        s.schreiben(listOf(eintrag.copy(nr = 5L), eintrag)).getOrThrow()
        val neu = Fristspeicher(datei()).lesen().getOrThrow()
        assertEquals(listOf(eintrag, eintrag.copy(nr = 5L)), neu)
    }

    @Test
    fun `unlesbare Datei ist ein Fehler, kein leerer Stand`() {
        val s = Fristspeicher(datei())
        s.schreiben(listOf(eintrag)).getOrThrow()
        datei().writeText("kein json")
        assertTrue(s.lesen().isFailure)
        datei().writeText(
            """{"v":1,"eintraege":[{"nr":1,"ids":["a"],"vorher":{"stufe":"GIBT_ES_NICHT"},""" +
                """"nachher":{},"fristMs":1,"laufMs":1,"wandMs":1,"boot":1}]}""",
        )
        assertTrue(s.lesen().isFailure)
    }

    @Test
    fun `die Datei enthaelt nur IDs und Zahlen`() {
        Fristspeicher(datei()).schreiben(listOf(eintrag)).getOrThrow()
        val text = datei().readText()
        assertTrue(text.contains("credentials"))
        assertTrue(!text.contains("http") && !text.contains("serial", ignoreCase = true))
    }
}
