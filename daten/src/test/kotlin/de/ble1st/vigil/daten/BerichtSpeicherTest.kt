package de.ble1st.vigil.daten

import de.ble1st.vigil.daten.speicher.BerichtSpeicher
import de.ble1st.vigil.kern.bericht.Berichtsabschnitt
import de.ble1st.vigil.kern.bericht.Berichtsform
import de.ble1st.vigil.kern.bericht.Berichtsformen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Datei-Roundtrip der Wochenbericht-Ablage (#54, M6 Dl. 3): letzte 8, neueste zuerst, unlesbar ⇒ `null`. */
class BerichtSpeicherTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val ordner: File get() = tmp.root

    private fun bericht(i: Int) = Berichtsform(
        vonWandMs = i * 10L,
        bisWandMs = i * 10L + 7,
        vonHand = i % 2 == 0,
        kopfzeile = "Bericht $i",
        auffaellig = false,
        abschnitte = listOf(Berichtsabschnitt("Hinweise der Woche", listOf("Uhr: Uhr verstellt (${i}×)"))),
        kurzzeile = "7 Tage: $i",
    )

    @Test
    fun `Roundtrip, hoechstens 8, neueste zuerst, ueberlebt einen neuen Speicher`() {
        val datei = File(ordner, "zustand/berichte.json")
        val s = BerichtSpeicher(datei)
        assertEquals(emptyList<Berichtsform>(), s.berichte())
        (1..10).forEach { s.ablegen(bericht(it)).getOrThrow() }
        val neu = BerichtSpeicher(datei).berichte()!!
        assertEquals(Berichtsformen.VERLAUF, neu.size)
        assertEquals((10 downTo 3).map { "Bericht $it" }, neu.map { it.kopfzeile })
        assertEquals(bericht(10), neu.first())
    }

    @Test
    fun `beschaedigte Datei ist unlesbar, ein neuer Bericht ersetzt sie`() {
        val datei = File(ordner, "berichte.json").apply { writeText("{kaputt") }
        val s = BerichtSpeicher(datei)
        assertNull(s.berichte())
        s.ablegen(bericht(1)).getOrThrow()
        assertEquals(listOf(bericht(1)), s.berichte())
    }
}
