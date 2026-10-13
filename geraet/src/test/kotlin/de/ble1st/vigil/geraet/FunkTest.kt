package de.ble1st.vigil.geraet

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Funk-Aus mit Anrufprüfung und Rücklesen (C-03) und die Anruferkennung nach Audio-Modus (C-05), ohne Android. */
class FunkTest {
    private var abgeschaltet = 0
    private var an: Boolean? = true

    private fun aus(
        anruf: () -> Boolean?,
        annehmen: Boolean = true,
        wirkt: Boolean = true,
        verzoegert: Int = 0,
    ): Result<Unit> {
        var lesungen = 0
        return Funkabschaltung.ausfuehren(
            titel = "WLAN",
            anrufAktiv = anruf,
            abschalten = {
                abgeschaltet++
                if (annehmen && wirkt) an = false
                annehmen
            },
            an = { an.also { lesungen++ }.takeIf { lesungen > verzoegert } ?: true },
            warten = {},
        )
    }

    @Test
    fun `ohne Anruf wird abgeschaltet und zurueckgelesen`() {
        assertTrue(aus(anruf = { false }).isSuccess)
        assertEquals(1, abgeschaltet)
        assertEquals(false, an)
    }

    @Test
    fun `laufender oder unlesbarer Anruf verschiebt das Abschalten, nichts wird angefasst`() {
        listOf<() -> Boolean?>({ true }, { null }, { error("gestört") }).forEach { anruf ->
            val r = aus(anruf)
            assertTrue(r.exceptionOrNull() is FunkAnrufException)
        }
        assertEquals(0, abgeschaltet)
        assertEquals(true, an)
    }

    @Test
    fun `vom System abgelehnt ist ein Fehler`() {
        val r = aus(anruf = { false }, annehmen = false)
        assertTrue(r.isFailure)
        assertFalse(r.exceptionOrNull() is FunkAnrufException)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("abgelehnt"))
    }

    @Test
    fun `angenommen ohne Wirkung ist ein Fehler, der Funk bleibt an`() {
        val r = aus(anruf = { false }, wirkt = false)
        assertTrue(r.isFailure)
        assertTrue(r.exceptionOrNull()?.message.orEmpty().contains("noch an"))
    }

    @Test
    fun `das System wechselt asynchron - spaeteres Rücklesen bestaetigt`() {
        assertTrue(aus(anruf = { false }, verzoegert = 3).isSuccess)
    }

    @Test
    fun `Rücklesen unlesbar ist kein Beleg`() {
        an = null
        val r = Funkabschaltung.ausfuehren("BT", { false }, { true }, { null }, warten = {})
        assertTrue(r.isFailure)
    }

    @Test
    fun `C-05 Telefonie-Modi zaehlen immer, VoIP nur mit Telecom-Bestaetigung`() {
        val nie: () -> Boolean? = { error("Telecom darf hier nicht gefragt werden") }
        assertTrue(AndroidGeraetezustand.anruf(AudioManager.MODE_IN_CALL, nie))
        assertTrue(AndroidGeraetezustand.anruf(AudioManager.MODE_RINGTONE, nie))
        assertTrue(AndroidGeraetezustand.anruf(AudioManager.MODE_CALL_SCREENING, nie))
        assertFalse(AndroidGeraetezustand.anruf(AudioManager.MODE_NORMAL, nie))
        assertTrue(AndroidGeraetezustand.anruf(AudioManager.MODE_IN_COMMUNICATION) { true })
        assertFalse(AndroidGeraetezustand.anruf(AudioManager.MODE_IN_COMMUNICATION) { false })
        assertFalse(
            "Telecom unlesbar: VoIP-Modus allein blockiert nicht",
            AndroidGeraetezustand.anruf(AudioManager.MODE_IN_COMMUNICATION) { null },
        )
    }
}
