package de.ble1st.vigil.laufzeit

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ble1st.vigil.kern.waechter.Laufbericht
import de.ble1st.vigil.kern.waechter.Waechter
import de.ble1st.vigil.kern.waechter.Waechterlauf
import de.ble1st.vigil.laufzeit.anker.Wlanwache
import de.ble1st.vigil.laufzeit.waechter.Waechterbereich
import org.junit.Assert.assertEquals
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
 * **AA-A1 (Emulator-Feature-Test 14, Anmerkung; umgesetzt in 1.1.15): die Kette Rückruf → Lauf → Seite.** Die echte
 * [Wlanwache] gibt ihr Signal (2 s entprellt, `planen` hier von Hand) an den echten [Waechterbereich] weiter
 * (`AUSLOESER`: `Signal.WLAN` → `WLAN_SICHERHEIT`); nach jedem Lauf meldet der Bereich es dem Beobachter
 * ([Waechterbereich.nachLauf] – in `:app/Bedienung` der Zähler, auf den die sichtbare WLAN-Seite hört). Getrennt und
 * neu verbunden ergeben je **einen** Lauf und eine Meldung an die Seite; ein Sprung von Signalpegel, Datenrate oder
 * Bandbreite ergibt **keinen** (die „nur wesentliche Änderung“-Logik bleibt), ein anderer Wächter meldet der WLAN-Seite
 * nichts.
 */
@RunWith(AndroidJUnit4::class)
class WlanSeiteLaufTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val cm = checkNotNull(app.getSystemService(ConnectivityManager::class.java))
    private val geplant = mutableListOf<Pair<Long, () -> Unit>>()

    private fun rueckruf(): ConnectivityManager.NetworkCallback = shadowOf(cm).networkCallbacks.single()

    private fun weiter(s: Long) = ShadowSystemClock.advanceBy(Duration.ofSeconds(s))

    /** Die entprellten Signale der Wache zustellen (nach 2 s Ruhe – nur das letzte trägt noch die Generation). */
    private fun entprellt() {
        val jetzt = geplant.toList()
        geplant.clear()
        assertTrue(jetzt.toString(), jetzt.all { it.first == Wlanwache.ENTPRELLUNG_MS })
        jetzt.forEach { it.second() }
    }

    /** WLAN-Fähigkeiten mit Signalpegel [rssi], Datenrate [rate] und Bandbreite [kbps] auf [mhz]. */
    private fun faehigkeiten(rssi: Int, rate: Int, kbps: Int, mhz: Int = 2_412): NetworkCapabilities {
        val info: WifiInfo = ShadowWifiInfo.newInstance().also {
            shadowOf(it).setRssi(rssi)
            shadowOf(it).setLinkSpeed(rate)
            shadowOf(it).setFrequency(mhz)
        }
        return ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            shadowOf(it).setLinkDownstreamBandwidthKbps(kbps)
            shadowOf(it).setTransportInfo(info)
        }
    }

    private fun verbinden(n: Network) {
        rueckruf().onAvailable(n)
        rueckruf().onCapabilitiesChanged(n, faehigkeiten(-55, 72, 50_000))
    }

    @Test
    fun `AA-A1 - getrennt und neu verbunden je ein Lauf und eine Meldung an die Seite, Signalpegel-Sprung keiner`() {
        shadowOf(cm).clearAllNetworks()
        var wlanLaeufe = 0
        var andereLaeufe = 0
        val wlan = object : Waechterlauf {
            override val waechter = Waechter.WLAN_SICHERHEIT

            override fun laufen(): Laufbericht = Laufbericht(waechter, "Lauf ${++wlanLaeufe}")
        }
        val anderer = object : Waechterlauf {
            override val waechter = Waechter.BLUETOOTH_KOPPLUNG

            override fun laufen(): Laufbericht = Laufbericht(waechter, "Lauf ${++andereLaeufe}")
        }
        val bereich = Waechterbereich(listOf(wlan, anderer))
        var seite = 0
        bereich.nachLauf(Waechter.WLAN_SICHERHEIT) { seite++ }
        val wache = Wlanwache(app, bereich::empfangen, { ms, a -> geplant += ms to a })
        assertTrue(wache.sicherstellen())
        geplant.clear() // I-1: die Nachlauf-Zeitgeber der Anmeldung (hier ohne Belang)
        weiter(10)
        // Verbunden: verbunden + Fähigkeiten (Band neu) – entprellt ein Lauf.
        val netz = ShadowNetwork.newInstance(42)
        verbinden(netz)
        entprellt()
        assertEquals(1, wlanLaeufe)
        assertEquals("die Seite liest nach dem Lauf neu", 1, seite)
        // Signalpegel, Datenrate, Bandbreite und Kanal (dasselbe Band) springen – nichts ist wesentlich.
        listOf(-48, -61, -70, -52, -66).forEachIndexed { i, rssi ->
            rueckruf().onCapabilitiesChanged(netz, faehigkeiten(rssi, 24 + 24 * i, 10_000 * (i + 1), 2_412 + 5 * i))
        }
        assertTrue("kein Signal je Signalpegel-Sprung: $geplant", geplant.isEmpty())
        assertEquals(1, wlanLaeufe)
        assertEquals(1, seite)
        // Getrennt (`svc wifi disable`): ein Lauf, eine Meldung.
        rueckruf().onLost(netz)
        entprellt()
        assertEquals(2, wlanLaeufe)
        assertEquals(2, seite)
        // Neu verbunden (`svc wifi enable`, neuer Handle): ein Lauf, eine Meldung.
        weiter(30)
        verbinden(ShadowNetwork.newInstance(43))
        entprellt()
        assertEquals(3, wlanLaeufe)
        assertEquals(3, seite)
        // Ein anderer Wächter läuft: der WLAN-Seite wird nichts gemeldet.
        bereich.laufen(Waechter.BLUETOOTH_KOPPLUNG)
        assertEquals(1, andereLaeufe)
        assertEquals(3, seite)
        // „Check now“ (Gesamtlauf): auch dieser WLAN-Lauf meldet es (die Seite liest ohnehin neu).
        bereich.alle()
        assertEquals(4, wlanLaeufe)
        assertEquals(4, seite)
    }
}
