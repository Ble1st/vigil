package de.ble1st.vigil.geraet

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.betrieb.ErweiterterSchutz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Fake der API-36-Weiche: liefert einen festen Zustand und löst den Callback auf Wunsch aus. */
private class FakeSchutzLeser(var wert: ErweiterterSchutz) : ErweiterterSchutzLeser {
    var rueckruf: ((ErweiterterSchutz) -> Unit)? = null
    var abgemeldet = false

    override fun zustand(): ErweiterterSchutz = wert

    override fun beobachten(beiAenderung: (ErweiterterSchutz) -> Unit): AutoCloseable {
        rueckruf = beiAenderung
        return AutoCloseable { abgemeldet = true }
    }

    fun aendern(neu: ErweiterterSchutz) {
        wert = neu
        rueckruf?.invoke(neu)
    }
}

/** M7 Dl. 2 (Android 16): Erweiterter Schutz nur lesen – Stand folgt dem Callback, Wechsel genau einmal gemeldet. */
class ErweiterterSchutzTest {
    @Test
    fun `Stand liest einmal und folgt dem Callback`() {
        val leser = FakeSchutzLeser(ErweiterterSchutz.AUS)
        val wechsel = mutableListOf<Pair<ErweiterterSchutz, ErweiterterSchutz>>()
        val stand = ErweiterterSchutzStand(leser) { alt, neu -> wechsel += alt to neu }
        assertEquals(ErweiterterSchutz.AUS, stand.aktuell)
        leser.aendern(ErweiterterSchutz.AN)
        leser.aendern(ErweiterterSchutz.AN)
        assertEquals(ErweiterterSchutz.AN, stand.aktuell)
        assertEquals(listOf(ErweiterterSchutz.AUS to ErweiterterSchutz.AN), wechsel)
        stand.close()
        assertTrue(leser.abgemeldet)
    }

    @Test
    fun `Android 15 - nicht verfuegbar, Beobachtung ohne Wirkung`() {
        val stand = ErweiterterSchutzStand(ErweiterterSchutzLeser.OHNE)
        assertEquals(ErweiterterSchutz.NICHT_VERFUEGBAR, stand.aktuell)
        assertEquals("nicht verfügbar (Android 15)", stand.aktuell.text)
        stand.close()
    }

    @Test
    fun `Texte fuer die Seite Info`() {
        assertEquals("an", ErweiterterSchutz.von(true).text)
        assertEquals("aus", ErweiterterSchutz.von(false).text)
    }
}

/** Die echte Hülle unter Robolectric (SDK 37 ⇒ Zweig ab 36): liest ohne Ausnahme, Beobachtung meldet sauber ab. */
@RunWith(AndroidJUnit4::class)
class ErweiterterSchutzHuelleTest {
    @Test
    fun `AdvancedProtectionManager lesen ohne Absturz`() {
        val z = AndroidDpmZugriff(ApplicationProvider.getApplicationContext())
        val wert = z.erweiterterSchutz.zustand()
        assertTrue("$wert", wert in ErweiterterSchutz.entries)
        z.erweiterterSchutz.beobachten { }.close()
    }
}
