package de.ble1st.vigil.laufzeit

import android.app.Application
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.laufzeit.anker.Wlanwache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * **Y-B1 (Feature-Test 12, 1.1.12):** die Wache meldet sich beim Öffnen der WLAN-Seite bzw. beim Umlegen von
 * „Netznamen prüfen“ neu an; Android meldet die bestehende Verbindung dann sofort wieder. Bis 1.1.11 galt sie danach
 * als „schon da“ mit Beginn = Anmeldung (`wlan_lesen`: `seit=801039` → `seit=904578`) – „Verbunden seit“ sprang auf die
 * Zeit des Öffnens. Jetzt behält dieselbe Verbindung Beginn, „bekannt“ und Lage beim Verbinden; eine neue nicht.
 */
@RunWith(AndroidJUnit4::class)
class WlanwacheTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))

    private fun rueckruf(): ConnectivityManager.NetworkCallback = shadowOf(cm).networkCallbacks.single()

    private fun weiter(s: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(s))

    @Test
    fun `Y-B1 - Neuanmelden bei derselben Verbindung behaelt den Beginn, eine neue Verbindung beginnt neu`() {
        val wache = Wlanwache(app, {}, { _, _ -> })
        assertTrue(wache.sicherstellen())
        weiter(10)
        val netz = ShadowNetwork.newInstance(42)
        rueckruf().onAvailable(netz)
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        assertTrue(vorher.bekannt)
        // Die WLAN-Seite wird geöffnet: neu anmelden, Android meldet die bestehende Verbindung gleich wieder.
        weiter(90)
        assertTrue(wache.neuAnmelden())
        rueckruf().onAvailable(netz)
        val nachher = checkNotNull(wache.stand().verbindungen).single()
        assertEquals("Beginn derselben Verbindung", vorher.seitLaufMs, nachher.seitLaufMs)
        assertTrue("weiter „bekannt“ (kein „schon vor Vigil da“)", nachher.bekannt)
        assertEquals(vorher.gesperrt, nachher.gesperrt)
        assertEquals(vorher.aus, nachher.aus)
        // Noch einmal (Schalter umgelegt): dasselbe.
        weiter(30)
        assertTrue(wache.neuAnmelden())
        rueckruf().onAvailable(netz)
        assertEquals(vorher.seitLaufMs, checkNotNull(wache.stand().verbindungen).single().seitLaufMs)
        // Eine andere Verbindung, die erst nach dem Anmeldefenster kommt, ist neu (Beginn = jetzt).
        weiter(10)
        rueckruf().onAvailable(ShadowNetwork.newInstance(43))
        val neu = checkNotNull(wache.stand().verbindungen).first { it.netz != vorher.netz }
        assertTrue(neu.seitLaufMs > vorher.seitLaufMs)
        assertTrue(neu.bekannt)
    }

    @Test
    fun `abmelden vergisst alles - danach ist eine bestehende Verbindung wieder schon da mit Beginn der Anmeldung`() {
        val wache = Wlanwache(app, {}, { _, _ -> })
        assertTrue(wache.sicherstellen())
        weiter(10)
        val netz = ShadowNetwork.newInstance(44)
        rueckruf().onAvailable(netz)
        val vorher = checkNotNull(wache.stand().verbindungen).single()
        weiter(60)
        wache.abmelden()
        assertTrue(wache.sicherstellen())
        rueckruf().onAvailable(netz)
        val nachher = checkNotNull(wache.stand().verbindungen).single()
        assertFalse(nachher.bekannt)
        assertTrue(nachher.seitLaufMs > vorher.seitLaufMs)
    }
}
