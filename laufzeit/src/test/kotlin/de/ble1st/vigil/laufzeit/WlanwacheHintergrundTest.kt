package de.ble1st.vigil.laufzeit

import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Wlaneinordnung
import de.ble1st.vigil.laufzeit.anker.Wlanwache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowWifiInfo
import java.time.Duration

/**
 * **F-WLAN-Hintergrund (1.1.14, Nutzerentscheidung 27.10.2026, Plan E-114):** die Wache übernimmt Netzname und
 * `networkId` aus einem Rückruf nur, wenn Vigil sie jetzt nutzen darf (`Wlanhintergrund.namenNutzbar` – bei
 * erteiltem „Immer zulassen“, aber ausgeschalteter zweiter Stufe nur, solange eine Vigil-Seite sichtbar ist). Ein
 * früher gelesener Name bleibt der Verbindung wie bis 1.1.13; eine Neuanmeldung (Ausschalten der Stufe) vergisst ihn.
 * Dazu der Empfänger für geänderte gespeicherte WLANs – nur mit „Netznamen prüfen“, ein entprellter Lauf, abgemeldet
 * mit der Wache.
 */
@RunWith(AndroidJUnit4::class)
class WlanwacheHintergrundTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
    private var erlaubt = false
    private var mitOrt = true
    private val geplant = mutableListOf<Long>()

    private fun wache() = Wlanwache(
        app,
        {},
        { ms, _ -> geplant += ms },
        mitOrt = { mitOrt },
        namenNutzbar = { erlaubt },
    )

    private fun rueckruf(): ConnectivityManager.NetworkCallback = shadowOf(cm).networkCallbacks.single()

    /** WLAN-Fähigkeiten mit einer `WifiInfo`, deren Name lesbar ist (so liefert Android mit Standortrecht). */
    private fun mitName(name: String, id: Int): NetworkCapabilities {
        val info: WifiInfo = ShadowWifiInfo.newInstance().also {
            shadowOf(it).setSSID(name)
            shadowOf(it).setNetworkId(id)
        }
        return ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            shadowOf(it).setTransportInfo(info)
        }
    }

    private fun weiter(s: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(s))

    @Test
    fun `Name und networkId nur, wenn Vigil sie nutzen darf - frueher gelesener bleibt, Neuanmelden vergisst`() {
        shadowOf(cm).clearAllNetworks()
        val w = wache()
        assertTrue(w.sicherstellen())
        weiter(10)
        val netz = ShadowNetwork.newInstance(42)
        rueckruf().onAvailable(netz)
        // Hintergrund, „Immer zulassen“ erteilt, zweite Stufe aus: Android gibt den Namen – die Wache nimmt ihn nicht.
        rueckruf().onCapabilitiesChanged(netz, mitName("Heimnetz", 3))
        val ohne = checkNotNull(w.stand().verbindungen).single()
        assertNull(ohne.ssid)
        assertNull(ohne.netzId)
        assertTrue(w.namenLive().all { it == null })
        assertFalse("Heimnetz" in w.toString())
        // Vigil sichtbar (bzw. zweite Stufe an): übernommen – nur im Speicher.
        erlaubt = true
        rueckruf().onCapabilitiesChanged(netz, mitName("Heimnetz", 3))
        val mit = checkNotNull(w.stand().verbindungen).single()
        assertEquals("Heimnetz", Wlaneinordnung.name(mit.ssid))
        assertEquals(3, mit.netzId)
        assertFalse("nie im toString/Log: $w", "Heimnetz" in w.toString())
        // Wieder im Hintergrund: der früher gelesene Name bleibt der Verbindung (wie bis 1.1.13).
        erlaubt = false
        rueckruf().onCapabilitiesChanged(netz, mitName("Heimnetz", 3))
        assertEquals("Heimnetz", Wlaneinordnung.name(checkNotNull(w.stand().verbindungen).single().ssid))
        // Ausschalten der zweiten Stufe meldet die Wache neu an – der Name ist weg und kommt im Hintergrund nicht.
        weiter(30)
        assertTrue(w.neuAnmelden())
        rueckruf().onAvailable(netz)
        rueckruf().onCapabilitiesChanged(netz, mitName("Heimnetz", 3))
        val danach = checkNotNull(w.stand().verbindungen).single()
        assertNull(danach.ssid)
        assertNull(danach.netzId)
    }

    @Test
    fun `gespeicherte WLANs geaendert - ein entprellter Lauf, nur mit Netznamen pruefen, abgemeldet mit der Wache`() {
        shadowOf(cm).clearAllNetworks()
        val w = wache()
        assertTrue(w.sicherstellen())
        geplant.clear()
        app.sendBroadcast(Intent(Wlanwache.KONFIG_GEAENDERT))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(Wlanwache.ENTPRELLUNG_MS), geplant)
        // Abgemeldet: nichts mehr.
        w.abmelden()
        geplant.clear()
        app.sendBroadcast(Intent(Wlanwache.KONFIG_GEAENDERT))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(geplant.toString(), geplant.isEmpty())
        // Ohne „Netznamen prüfen“ gibt es den Empfänger gar nicht (bis 1.1.13 unverändert).
        mitOrt = false
        val ohne = wache()
        assertTrue(ohne.sicherstellen())
        geplant.clear()
        app.sendBroadcast(Intent(Wlanwache.KONFIG_GEAENDERT))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(geplant.toString(), geplant.isEmpty())
        ohne.abmelden()
    }
}
